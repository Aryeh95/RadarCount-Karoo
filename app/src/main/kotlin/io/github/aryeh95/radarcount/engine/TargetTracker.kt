package io.github.aryeh95.radarcount.engine

import java.util.Locale
import kotlin.math.abs

/**
 * Tracks individual radar targets across packets and decides when one has
 * passed the rider.
 *
 * Why not just watch the nearest range: the Karoo delivers packets in
 * bursts, sometimes without any ranges at all ("threat, no targets"), and
 * the target count jitters (one car can show up as 1, 3, 3, 2, 1 targets in
 * five seconds). Counting every drop in the target count both misses real
 * passes and overcounts clusters.
 *
 * Instead each reported range is matched to a track from the previous
 * packet (closest range within a tolerance that grows with elapsed time).
 * A track counts as a pass if it was observed at least [minSamples] times
 * and came within [closeThresholdM]. It must also have looked like a pass
 * at some point: the radar flagged it as approaching fast (threat level 2
 * or more), or it was closing at [minPassClosingMps] or more when last
 * seen, or it was seen alongside at [alongsideRangeM]. A car that sits
 * behind the rider at the rider's speed farther back than that, and then
 * drops off the radar without doing any of those, is a follower, not a
 * pass.
 *
 * There is deliberately no "was still closing when it vanished" rule. A car
 * that closes to 15 or 37 m and then drops off the radar has not passed: it
 * has stopped in a queue behind the rider, settled in to follow, turned off,
 * or been lost because the rider turned. Side-by-side video showed every
 * count made that way to be a car that never came alongside, and a car
 * that really passes always drives the range down to a few metres first.
 *
 * [alongsideRangeM] is set by the beam, not by how fast the car was
 * going. The radar is Doppler: it reports a target only while the range
 * is changing, so a car matching the rider's speed vanishes without ever
 * passing, and a genuine pass can creep up with no closing speed and no
 * threat flag. What a pass cannot avoid is driving the range down. As the
 * car draws level its bearing swings out of the rear beam, so with the
 * metre or two of lateral separation an overtake actually uses, the last
 * range the radar reports is a few metres, and the sensor's own floor is
 * about three. Only an overtake gets that close behind a moving bicycle,
 * so a car seen there counts whatever its speed. Nine metres matches
 * mybiketraffic.com, which counts a run of ranges that ends under ten,
 * so the device and the site agree; the price is a car that settles
 * nine metres back and goes quiet, which counts once as if it passed.
 *
 * A car that gets inside [alongsideRangeM] counts on a single sample,
 * whichever bin its first echo landed in. It was following at the rider's speed, invisible to a Doppler
 * radar, and has just pulled out; the beam loses it within a few
 * hundred milliseconds, which is fewer packets than [minSamples] asks
 * for. A queue's lead car is missed without this.
 *
 * Turns are handled with the rider's heading, when [updateHeading] is fed:
 * a target that was already behind the rider before a turn through
 * [turnThresholdDeg] and vanishes during or just after it has gone
 * straight on, not past, so it is not counted. A target first seen close
 * ([crossingFirstRangeM] or less) and briefly right after a turn is a car
 * crossing the radar cone on the road just left. A car on the new road
 * that appears at normal radar range and passes is counted as usual.
 *
 * A track that has come within [closeThresholdM] is counted as soon as it
 * has been missing for [closeLostMs]: a car that close and then gone has
 * passed, and the radar cannot see it once it is alongside. The counted
 * track lingers as a ghost until [lostMs] so a range that reappears close
 * to it (a radar dropout) re-attaches without counting again. Tracks that
 * vanish farther out keep the full [lostMs] wait, because there a dropout
 * and a pass look alike.
 *
 * A ghost takes back a range at or nearer than where the car vanished. One
 * range bin farther back is allowed only within [GHOST_FLICKER_MS] of the
 * last echo: a long vehicle's reflection wobbles between the 3 m and 6 m
 * bins as its body goes by, and without this a semi counts twice. After a
 * longer gap a range one bin back is treated as the next car, so a queued
 * car that pulls out right behind a counted one still gets its own track.
 *
 * The closing speed of the nearest track is estimated from its range
 * history once it spans [minSpeedSpanMs]: start to end at first, a
 * least-squares slope from [slopeSpanMs], which filters the burst-timing
 * artefacts that produced nonsense speeds before. The estimate freezes
 * once the car is inside [speedFreezeRangeM]: the last few samples before
 * a pass are the noisiest, so the speed at the pass is the approach speed.
 *
 * Not thread-safe: call from a single thread.
 */
class TargetTracker(
    @Volatile var closeThresholdM: Int = 9,
    private val minSamples: Int = 2,
    private val lostMs: Long = 1_800L,
    private val closeLostMs: Long = 700L,
    /**
     * History a track needs before its closing speed is known. Until
     * [slopeSpanMs] the speed is the range change from the first sample to
     * the last: a least-squares slope over one second fitted 20 m/s for a car
     * doing 8, because a new track's first samples come in bursts and the
     * fit weights the burst, while the two ends of the history do not care
     * how the samples between them were spaced.
     */
    private val minSpeedSpanMs: Long = 1_000L,
    /** History from which the least-squares slope is used instead. */
    private val slopeSpanMs: Long = 2_000L,
    private val speedWindowMs: Long = 3_000L,
    private val maxSpeedMps: Double = 40.0,
    private val speedFreezeRangeM: Int = 10,
    private val minPassClosingMps: Double = 2.5,
    /** Range at which a car is alongside: set by the beam edge, not by speed. */
    private val alongsideRangeM: Int = 9,
    private val fastThreatLevel: Int = 2,
    private val turnThresholdDeg: Double = 45.0,
    private val turnWindowMs: Long = 6_000L,
    private val turnHoldMs: Long = 4_000L,
    private val afterTurnMs: Long = 12_000L,
    private val crossingFirstRangeM: Int = 30
) {

    private class Track(range: Int, nowMs: Long) {
        var range = range
        val firstRange = range
        var minRange = range
        var firstSeenMs = nowMs
        var lastSeenMs = nowMs
        var samples = 1
        /** Pass decision already made (counted or rejected); the track is a ghost. */
        var resolved = false
        /** Closing speed captured when the car came inside the freeze range. */
        var frozenSpeedMps: Double? = null
        /** Closing speed estimate as of the last observation. */
        var lastSpeedMps = 0.0
        /** Highest radar threat level reported while this track was seen. */
        var maxThreat = 0
        /** (timestampMs, rangeM) history for speed estimation */
        val history = ArrayDeque<Pair<Long, Int>>()

        init {
            history.addLast(nowMs to range)
        }

        fun observe(newRange: Int, nowMs: Long, threat: Int, freezeRangeM: Int, estimate: (ArrayDeque<Pair<Long, Int>>) -> Double) {
            // Ignore duplicate packets delivered within a burst
            if (nowMs - lastSeenMs >= MIN_SAMPLE_GAP_MS) {
                samples++
            }
            if (frozenSpeedMps == null && newRange < freezeRangeM) {
                val v = estimate(history)
                if (v > 0.0) frozenSpeedMps = v
            }
            range = newRange
            if (newRange < minRange) minRange = newRange
            lastSeenMs = nowMs
            history.addLast(nowMs to newRange)
            if (threat > maxThreat) maxThreat = threat
            lastSpeedMps = frozenSpeedMps ?: estimate(history)
        }

        fun isPass(
            closeThresholdM: Int, minSamples: Int,
            minClosingMps: Double, alongsideM: Int, fastThreat: Int
        ): Boolean {
            if (samples < minSamples && minRange > alongsideM) return false
            val lookedLikePass = maxThreat >= fastThreat || lastSpeedMps >= minClosingMps || minRange <= alongsideM
            if (!lookedLikePass) return false
            return minRange <= closeThresholdM
        }
    }

    companion object {
        private const val MIN_SAMPLE_GAP_MS = 250L
        /** Samples a speed needs at the least, so two packets of a burst never make one. */
        private const val MIN_SPEED_SAMPLES = 3
        /** Heading drift that marks the start of a turn. */
        private const val TURN_START_DEG = 10.0
        /** Base matching tolerance; ranges are quantised to ~3 m */
        private const val MATCH_BASE_M = 12.0
        /** How much farther back than its last range a ghost may re-attach a target. */
        private const val GHOST_BEHIND_M = 2
        /** Within this gap a ghost may also take a range one bin farther back (a long vehicle's flicker). */
        private const val GHOST_FLICKER_MS = 500L
        /** One range bin (3.125 m) farther back, with rounding slack. */
        private const val GHOST_FLICKER_BEHIND_M = 4
        /** Extra tolerance per second elapsed (a relative speed of 30 m/s) */
        private const val MATCH_PER_SEC_M = 30.0
    }

    private val tracks = ArrayList<Track>()

    /** (timestampMs, heading in degrees) over the last [turnWindowMs]. */
    private val headings = ArrayDeque<Pair<Long, Double>>()
    /** When the first heading of the ride arrived; turns are not judged until a full window has passed. */
    private var firstHeadingMs = -1L
    /** A detected turn: when the heading started to swing, and when it passed [turnThresholdDeg]. */
    private class Turn(val startMs: Long, val detectedMs: Long)
    private val turns = ArrayDeque<Turn>()

    /** Diagnostic sink: one line per track decision or ghost re-attach. */
    @Volatile var trace: ((String) -> Unit)? = null

    /** Diagnostics for ride-file analysis: how often each veto fires. */
    var turnCount = 0
        private set
    var rejectedTurnedAway = 0
        private set
    var rejectedCrossingAfterTurn = 0
        private set
    var rejectedNotPass = 0
        private set

    /** Feed the rider's heading (0-360). Call whenever the Karoo reports it. */
    fun updateHeading(degrees: Double, nowMs: Long) {
        if (firstHeadingMs < 0) firstHeadingMs = nowMs
        headings.addLast(nowMs to degrees)
        while (headings.size > 1 && nowMs - headings.first().first > turnWindowMs) headings.removeFirst()
        val oldest = headings.first().second
        // Until a full window has elapsed since the first heading, "oldest"
        // is the first sample of the ride and a heading fix settling in reads
        // as a turn. Measured from the first sample, not the oldest kept one:
        // the deque is trimmed to the window, so the oldest kept sample is
        // never older than the window and that test would never pass.
        val windowFull = nowMs - firstHeadingMs >= turnWindowMs
        if (windowFull && angleDiff(oldest, degrees) >= turnThresholdDeg) {
            if (turns.isEmpty() || nowMs - turns.last().detectedMs > 1_000L) {
                // The turn started at the last sample still on the old heading.
                val start = headings.lastOrNull { angleDiff(oldest, it.second) < TURN_START_DEG }?.first ?: headings.first().first
                turns.addLast(Turn(start, nowMs))
                turnCount++
            }
            // Measure the next turn from here. Otherwise the samples from before this corner
            // stay in the window for its whole length and the straight road after it keeps
            // reading as a new turn every second, stretching the turn vetoes past the corner.
            while (headings.size > 1) headings.removeFirst()
        }
        while (turns.isNotEmpty() && nowMs - turns.first().detectedMs > afterTurnMs + turnWindowMs + 60_000L) turns.removeFirst()
    }

    private fun angleDiff(a: Double, b: Double): Double {
        val d = Math.abs(a - b) % 360.0
        return if (d > 180.0) 360.0 - d else d
    }

    /** Was a turn detected within [fromMs, toMs]? */
    private fun turnedBetween(fromMs: Long, toMs: Long): Boolean = turns.any { it.detectedMs in fromMs..toMs }

    /** Was a turn detected within [fromMs, toMs] that had started after [trackedSinceMs]? */
    private fun turnedAwayFrom(trackedSinceMs: Long, fromMs: Long, toMs: Long): Boolean =
        turns.any { it.detectedMs in fromMs..toMs && it.startMs > trackedSinceMs }

    /** Number of currently tracked targets (ghosts of counted cars excluded). */
    val activeCount: Int get() = tracks.count { !it.resolved }

    /**
     * The ranges of the cars still being tracked, ghosts of counted cars left out: what the FIT
     * file's range field shows. A raw packet differs in two ways that each make
     * mybiketraffic.com count a car twice: a counted car's echo that comes back alongside, which a
     * ghost absorbs here, and an empty packet while a car is close, which a track bridges.
     */
    fun trackedRangesM(): List<Int> = tracks.filter { !it.resolved }.map { it.range }

    /**
     * The most recent pass decision, for showing a car's speed after it has
     * gone by.
     *
     * @property seq        increments once per packet that decides a pass; never reset
     * @property atMs       time of the deciding packet
     * @property closingMps the car's approach speed captured at the decision,
     *                      or null when it was never measured (seen for under
     *                      [minSpeedSpanMs], or a single alongside sample).
     *                      With several passes on one packet, the highest
     *                      known speed.
     * @property riderMps   the rider's speed on the deciding packet
     * @property cars       passes decided on that packet
     */
    data class Pass(val seq: Int, val atMs: Long, val closingMps: Double?, val riderMps: Double, val cars: Int)

    /**
     * The last pass, or null. Written by every pass decision (also while
     * the ride is paused), so a later pass with an unknown speed replaces an
     * earlier known one. Cleared once a live car with a measured speed is on
     * the radar, and by [clear] and [dropPass].
     */
    var lastPass: Pass? = null
        private set
    private var passSeq = 0
    // Export every confirmed speed, including unknowns, without changing pass decisions.
    internal var confirmedSpeeds: List<Double?> = emptyList()
        private set
    internal var visibleClosingMps: Double? = null
        private set

    /**
     * Feed one radar packet.
     *
     * @param rangesM ranges of all reported targets in metres (may be empty
     *                when the radar reports a threat without ranges)
     * @param nowMs   packet time in milliseconds
     * @param threat  the radar's threat level for this packet (0-3)
     * @param riderMps the rider's speed, recorded with a pass decided on this packet
     * @return number of targets that ended as passes on this packet
     */
    fun update(rangesM: List<Int>, nowMs: Long, threat: Int = 0, riderMps: Double = 0.0): Int {
        // --- match reported ranges to existing tracks (closest pair first) ---
        val unmatchedRanges = rangesM.filter { it > 0 }.toMutableList()
        val matched = HashSet<Track>()

        // Live tracks are matched first; ghosts of counted cars only get the
        // ranges no live track could take. Otherwise a ghost sitting at 3 m
        // steals the final alongside reading of the car behind it, and that
        // car ends up looking as if it never came alongside.
        for (ghostPhase in listOf(false, true)) while (unmatchedRanges.isNotEmpty()) {
            var bestTrack: Track? = null
            var bestRange = -1
            var bestDelta = Double.MAX_VALUE
            for (t in tracks) {
                if (t in matched || t.resolved != ghostPhase) continue
                // Past lostMs a track is only waiting to be decided and
                // removed below; after a stream gap that long a new range is
                // a new car, even right where a counted one vanished.
                if (nowMs - t.lastSeenMs > lostMs) continue
                val dtSec = (nowMs - t.lastSeenMs).coerceAtLeast(0) / 1000.0
                // A ghost only re-attaches a range right next to where the
                // car vanished; a new car farther out must start a new track.
                val tol = if (t.resolved) MATCH_BASE_M else MATCH_BASE_M + MATCH_PER_SEC_M * dtSec
                for (r in unmatchedRanges) {
                    // Prefer the interpretation where targets approach: a
                    // range increase is penalised so a new closer car is
                    // not mistaken for an old one jumping backwards.
                    val d = if (r > t.range) (r - t.range) * 2.0 else (t.range - r).toDouble()
                    // A counted car's ghost only takes back a dropout, which
                    // reappears where it was or nearer. One bin farther back
                    // is still the same vehicle if the gap is short (a long
                    // body flickering between bins); after a longer gap it is
                    // the next car in the queue.
                    if (t.resolved) {
                        val gapMs = nowMs - t.lastSeenMs
                        val maxBehind = if (gapMs <= GHOST_FLICKER_MS) GHOST_FLICKER_BEHIND_M else GHOST_BEHIND_M
                        if (r - t.range > maxBehind) continue
                    }
                    if (abs(r - t.range) <= tol && d < bestDelta) {
                        bestDelta = d; bestTrack = t; bestRange = r
                    }
                }
            }
            if (bestTrack == null) break
            if (bestTrack.resolved) trace?.invoke("REATTACH,${nowMs},${bestTrack.range},${bestRange},${nowMs - bestTrack.lastSeenMs}")
            bestTrack.observe(bestRange, nowMs, threat, speedFreezeRangeM, ::estimateClosingSpeed)
            matched.add(bestTrack)
            unmatchedRanges.remove(bestRange)
        }

        // --- leftover ranges become new tracks ---
        for (r in unmatchedRanges) {
            tracks.add(Track(r, nowMs).also { it.maxThreat = threat })
        }

        // --- decide passes and expire tracks not seen recently ---
        var passed = 0
        // Speeds of the cars passed on this packet, captured now: a ghost
        // re-attach rewrites lastSpeedMps and the history is trimmed below.
        val passSpeeds = ArrayList<Double?>()
        val it = tracks.iterator()
        while (it.hasNext()) {
            val t = it.next()
            if (t in matched) continue
            val missingMs = nowMs - t.lastSeenMs
            if (!t.resolved) {
                val closeCar = t.minRange <= closeThresholdM
                val decideNow = missingMs > (if (closeCar) closeLostMs else lostMs)
                if (decideNow) {
                    // Was behind the rider before the turn and vanished during or just after it: went straight on.
                    val turnedAway = turnedAwayFrom(t.firstSeenMs, t.lastSeenMs - turnHoldMs, nowMs)
                    // Brief, first seen close, right after a turn: a car crossing the cone on the road just left.
                    val crossingAfterTurn = t.samples <= 3 && t.firstRange <= crossingFirstRangeM &&
                        turnedBetween(t.firstSeenMs - afterTurnMs, t.firstSeenMs)
                    val looksLikePass = t.isPass(closeThresholdM, minSamples, minPassClosingMps, alongsideRangeM, fastThreatLevel)
                    val pass = !turnedAway && !crossingAfterTurn && looksLikePass
                    trace?.invoke(
                        "TRACK,${nowMs},${t.firstRange},${t.minRange},${t.range},${t.samples},${t.lastSeenMs - t.firstSeenMs}," +
                            "${t.maxThreat},${String.format(Locale.US, "%.2f", t.lastSpeedMps)},${if (pass) "pass" else if (turnedAway) "turnedAway" else if (crossingAfterTurn) "crossing" else "notPass"}"
                    )
                    if (pass) {
                        passed++
                        // 0.0 means the history never spanned minSpeedSpanMs: unknown, not a standstill.
                        passSpeeds.add(t.frozenSpeedMps ?: t.lastSpeedMps.takeIf { v -> v > 0.0 })
                    } else if (turnedAway) rejectedTurnedAway++
                    else if (crossingAfterTurn) rejectedCrossingAfterTurn++
                    else rejectedNotPass++
                    t.resolved = true
                }
            }
            if (missingMs > lostMs) it.remove()
        }

        // trim speed histories
        for (t in tracks) {
            while (t.history.size > 1 && nowMs - t.history.first().first > speedWindowMs) {
                t.history.removeFirst()
            }
        }

        confirmedSpeeds = passSpeeds
        // A missing track stays eligible for counting and FIT, never for a different car’s display.
        val nearest = rangesM.filter { it > 0 }.minOrNull()
        visibleClosingMps = tracks.firstOrNull {
            !it.resolved && it.range == nearest && it.lastSeenMs == nowMs
        }?.let { speedOf(it) }

        if (passed > 0) {
            lastPass = Pass(++passSeq, nowMs, passSpeeds.filterNotNull().maxOrNull(), riderMps, passed)
        }
        // A car with a measured speed is on the radar now. The passed car's own
        // track is resolved, so this is another car and its live speed wins.
        // Requiring ranges or a threat (the fields' own live condition) keeps
        // a vanished far track that is still waiting for its decision from
        // ending the pass early on a clear radar.
        if (lastPass != null && (rangesM.any { r -> r > 0 } || threat > 0) && nearestClosingSpeedMps() != null) {
            lastPass = null
        }

        return passed
    }

    private fun nearestTrack(): Track? = tracks.filter { !it.resolved }.minByOrNull { it.range }

    /** Range of the nearest tracked target in metres, or 0 if none. */
    fun nearestRangeM(): Int = nearestTrack()?.range ?: 0

    /**
     * Estimated closing speed of the nearest target in m/s (positive =
     * approaching), or null when there is no target or not yet enough
     * history to fit a slope. Null means "not known yet" and is distinct
     * from a real 0, which means the car is holding station or falling
     * back. Once the car is inside [speedFreezeRangeM] the estimate holds
     * at its approach value instead of chasing the noisy last samples.
     */
    fun nearestClosingSpeedMps(): Double? {
        return nearestTrack()?.let(::speedOf)
    }

    private fun speedOf(t: Track): Double? {
        t.frozenSpeedMps?.let { return it }
        if (!hasSpeedEstimate(t.history)) return null
        return estimateClosingSpeed(t.history)
    }

    /** True once [h] has enough samples over enough time for a speed. */
    private fun hasSpeedEstimate(h: ArrayDeque<Pair<Long, Int>>): Boolean =
        h.size >= MIN_SPEED_SAMPLES && h.last().first - h.first().first >= minSpeedSpanMs

    private fun estimateClosingSpeed(h: ArrayDeque<Pair<Long, Int>>): Double {
        if (!hasSpeedEstimate(h)) return 0.0
        val spanMs = h.last().first - h.first().first
        if (spanMs < slopeSpanMs) {
            val closing = (h.first().second - h.last().second) * 1000.0 / spanMs
            return closing.coerceIn(0.0, maxSpeedMps) + 0.0
        }
        // Least-squares slope of range over time; less sensitive to
        // per-sample jitter than the first/last endpoints.
        val t0 = h.first().first
        val n = h.size
        var sumT = 0.0; var sumR = 0.0; var sumTT = 0.0; var sumTR = 0.0
        for ((ts, r) in h) {
            val x = (ts - t0) / 1000.0
            sumT += x; sumR += r; sumTT += x * x; sumTR += x * r
        }
        val denom = n * sumTT - sumT * sumT
        if (denom <= 0.0) return 0.0
        val slope = (n * sumTR - sumT * sumR) / denom
        // + 0.0 normalises the -0.0 that a flat slope produces.
        return (-slope).coerceIn(0.0, maxSpeedMps) + 0.0
    }

    /**
     * Drop all tracks without counting anything (radar disconnected or
     * streaming stopped).
     */
    fun clear() {
        tracks.clear()
        lastPass = null
    }

    /**
     * Forget the last pass but keep the tracks (radar searching): cars that
     * go by before it streams again are never recorded, so the held speed
     * may no longer be the latest pass's.
     */
    fun dropPass() {
        lastPass = null
    }

    /** Forget the heading history (ride start). */
    fun resetHeading() {
        headings.clear()
        turns.clear()
        firstHeadingMs = -1L
    }

    /** Reset the diagnostic counters (start of a ride). */
    fun resetDiagnostics() {
        turnCount = 0
        rejectedTurnedAway = 0
        rejectedCrossingAfterTurn = 0
        rejectedNotPass = 0
    }

    /** Test hook: has a turn been detected at or after [sinceMs]? */
    internal fun turnedSince(sinceMs: Long): Boolean = turns.any { it.detectedMs >= sinceMs }
}
