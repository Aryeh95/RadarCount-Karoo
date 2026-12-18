package io.github.aryeh95.radarcount.engine

import android.util.Log
import io.hammerhead.karooext.KarooSystemService
import io.hammerhead.karooext.models.DataType
import io.hammerhead.karooext.models.OnStreamState
import io.hammerhead.karooext.models.StreamState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Listens to the Karoo's RADAR stream and turns each packet into the
 * [status] the fields show, the ride's pass count and the nearest car's
 * closing speed, with [TargetTracker] deciding what counts as a pass.
 *
 * Every stream event is handled on the SDK's callback thread under one
 * lock, so two packets delivered back to back can never be applied out
 * of order or half-applied.
 */
class RadarFeed(private val karoo: KarooSystemService) {

    private companion object {
        const val TAG = "RadarFeed"
    }

    private val parser = RadarParser(
        levelKey = DataType.Field.RADAR_THREAT_LEVEL,
        errorKey = DataType.Field.RADAR_ERROR,
        rangeKeys = with(DataType.Field) {
            listOf(
                RADAR_TARGET_1_RANGE, RADAR_TARGET_2_RANGE, RADAR_TARGET_3_RANGE, RADAR_TARGET_4_RANGE,
                RADAR_TARGET_5_RANGE, RADAR_TARGET_6_RANGE, RADAR_TARGET_7_RANGE, RADAR_TARGET_8_RANGE,
            )
        },
    )
    private val targetTracker = TargetTracker()
    private val lock = Any()
    /** Publish all values from the same packet together to prevent mixed-target frames. */
    data class Display(
        val status: RadarStatus,
        val count: Int,
        val closing: Double?,
        val pass: TargetTracker.Pass?,
        val pendingClose: Boolean = false,
        val report: TargetTracker.Pass? = null,
        val paused: Boolean = false
    )
    private val _display = MutableStateFlow(Display(RadarStatus.Off, 0, null, null))
    val display = _display.asStateFlow()
    private var lastReport: TargetTracker.Pass? = null
    private fun publish() {
        // A new echo cancels an old Smart report even before its speed is measurable.
        // A disappearing follower cannot resurrect the previous pass.
        if (_status.value != RadarStatus.Live.CLEAR || _lastPass.value == null) lastReport = null
        _display.value = Display(_status.value, _passCount.value, _closingSpeedMps.value, _lastPass.value,
            trackedRangesM.any { it <= targetTracker.closeThresholdM }, lastReport, paused = !countingEnabled)
    }

    // The FIT writer deliberately bridges missing echoes. The screen follows the current packet.
    @Volatile var trackedClosingMps: Double? = null
        private set
    private var ride: RideAccumulator? = null
    private var activeMs = 0L
    private var distance: Double? = null
    private val _stats = MutableStateFlow(RideStats())
    val stats = _stats.asStateFlow()

    fun beginRide(reset: Boolean) = synchronized(lock) {
        if (reset) resetPassCounts()
        activeMs = 0L
        distance = null
        ride = RideAccumulator()
        _stats.value = RideStats()
    }

    fun tick(ms: Long) = synchronized(lock) {
        activeMs = ms
        ride?.let { _stats.value = it.snapshot(ms, distance) }
    }

    fun distance(meters: Double) = synchronized(lock) {
        if (ride != null && meters.isFinite() && meters >= 0) distance = meters
    }

    fun endRide(save: (RideStats) -> Unit) {
        val summary = synchronized(lock) {
            ride = null
            _stats.value
        }
        // The Report tab reads the stored ride as soon as the live stats disappear.
        save(summary)
        _stats.value = RideStats()
    }

    /** The RADAR stream's consumer id while it is open. Read and written under [lock]. */
    private var streamId: String? = null
    /** Set by the first packet and never cleared, so a later dropout reads as Lost rather than Off. */
    private var heardRadar = false
    /** False while the ride is paused: passes are still tracked but not counted, since the FIT file cannot carry them. */
    private var countingEnabled = true

    private val _status = MutableStateFlow<RadarStatus>(RadarStatus.Off)
    val status: StateFlow<RadarStatus> = _status.asStateFlow()

    /**
     * The last packet while the radar is up, for the FIT file; null after
     * an error, a dropout or [stop]. A Searching spell keeps it.
     */
    @Volatile var packet: RadarPacket? = null
        private set

    /**
     * The ranges of the cars being tracked after the last packet, counted cars' ghosts left out
     * (see [TargetTracker.trackedRangesM]); empty with [packet]. The FIT file's range field
     * comes from these rather than the raw packet, so the site counts each car once.
     */
    @Volatile var trackedRangesM: List<Int> = emptyList()
        private set

    /** Vehicles that have passed the rider this ride. */
    private val _passCount = MutableStateFlow(0)
    val passCount: StateFlow<Int> = _passCount.asStateFlow()

    /**
     * How fast the nearest target is closing in m/s, from its range history
     * (the Karoo does not report target speed). Null while no target has
     * been tracked long enough to tell.
     */
    private val _closingSpeedMps = MutableStateFlow<Double?>(null)
    val closingSpeedMps: StateFlow<Double?> = _closingSpeedMps.asStateFlow()

    /**
     * The last pass and its speed (see [TargetTracker.lastPass]), or null.
     * Published while the ride is paused too; null after a radar error,
     * disconnect, search, stop or ride reset.
     */
    private val _lastPass = MutableStateFlow<TargetTracker.Pass?>(null)
    val lastPass: StateFlow<TargetTracker.Pass?> = _lastPass.asStateFlow()

    // Diagnostics written to the FIT file in beta builds so a missed count can
    // be explained from the ride file rather than reconstructed.
    /** Times the tracker was wiped by a radar error or disconnect this ride. */
    @Volatile var trackerClears = 0
        private set
    private val packetsSinceRead = AtomicInteger(0)
    /** The rider's speed in m/s, recorded with each pass so a held absolute speed does not drift. */
    @Volatile var riderSpeedMps = 0.0
    /** Last heading fed to the tracker, or -1 if none yet. */
    @Volatile var lastHeadingDeg = -1.0
        private set

    /** Packets received since the previous call; the FIT writer calls this once a second. */
    fun takePacketCount(): Int = packetsSinceRead.getAndSet(0)
    val turnCount: Int get() = targetTracker.turnCount
    val rejectedTurnedAway: Int get() = targetTracker.rejectedTurnedAway
    val rejectedCrossingAfterTurn: Int get() = targetTracker.rejectedCrossingAfterTurn
    val rejectedNotPass: Int get() = targetTracker.rejectedNotPass

    /** Route tracker trace lines to a sink (a file, in beta builds). */
    fun setTrace(sink: ((String) -> Unit)?) {
        targetTracker.trace = sink
    }

    /** Open the RADAR stream. Paired with [stop] by the extension's sensor demand count. */
    fun start() {
        Log.i(TAG, "Opening the RADAR stream")
        val id = karoo.addConsumer(OnStreamState.StartStreaming(DataType.Type.RADAR)) { event: OnStreamState ->
            synchronized(lock) { onStreamState(event.state); publish() }
        }
        synchronized(lock) { streamId = id }
    }

    /** Close the RADAR stream and forget every target; the pass count stays. */
    fun stop() {
        Log.i(TAG, "Closing the RADAR stream")
        val id = synchronized(lock) { streamId.also { streamId = null } }
        if (id != null) karoo.removeConsumer(id)
        synchronized(lock) { forgetTargets(RadarStatus.Off, fault = false) }
    }

    private fun onStreamState(state: StreamState) {
        when (state) {
            is StreamState.Streaming -> onPacket(state.dataPoint.values)
            is StreamState.NotAvailable -> forgetTargets(if (heardRadar) RadarStatus.Lost else RadarStatus.Off, fault = true)
            is StreamState.Searching -> {
                // Passes during the dropout go unrecorded: no stale held speed after it.
                targetTracker.dropPass()
                _lastPass.value = null
                _status.value = RadarStatus.Searching
            }
            // Nothing to show until it streams, searches or fails.
            is StreamState.Idle -> Unit
        }
    }

    private fun onPacket(values: Map<String, Double>) {
        packetsSinceRead.incrementAndGet()
        parser.errorCode(values)?.let { code ->
            Log.w(TAG, "Radar sent error code $code")
            forgetTargets(RadarStatus.Lost, fault = true)
            return
        }
        val next = parser.parse(values)
        val passed = targetTracker.update(next.rangesM, Clock.nowMs(), next.level, riderMps = riderSpeedMps)
        if (passed > 0 && countingEnabled) {
            _passCount.value += passed
            lastReport = targetTracker.lastPass
            ride?.let {
                it.record(activeMs, distance, targetTracker.confirmedSpeeds, riderSpeedMps)
                _stats.value = it.snapshot(activeMs, distance)
            }
            Log.d(TAG, "Counted $passed, ride total ${_passCount.value}")
        }
        trackedClosingMps = targetTracker.nearestClosingSpeedMps()
        _closingSpeedMps.value = targetTracker.visibleClosingMps
        _lastPass.value = targetTracker.lastPass
        packet = next
        trackedRangesM = targetTracker.trackedRangesM()
        heardRadar = true
        _status.value = RadarStatus.Live.of(next)
    }

    /**
     * Drop every tracked target and what was shown from them. [fault] marks
     * an error or dropout, which the FIT diagnostics count.
     */
    private fun forgetTargets(status: RadarStatus, fault: Boolean) {
        packet = null
        trackedRangesM = emptyList()
        targetTracker.clear()
        if (fault) trackerClears++
        _closingSpeedMps.value = null
        _lastPass.value = null
        trackedClosingMps = null
        _status.value = status
        publish()
    }

    /** Count passes (true) or only track them (false, while the ride is paused). */
    fun setCountingEnabled(enabled: Boolean) = synchronized(lock) {
        if (countingEnabled == enabled) return@synchronized
        countingEnabled = enabled
        // Never replay a held speed from before the pause or an uncounted pass on resume.
        targetTracker.dropPass()
        _lastPass.value = null
        publish()
    }

    /** Feed the rider's heading so the tracker can tell a turn from a pass. */
    fun updateHeading(degrees: Double) {
        lastHeadingDeg = degrees
        synchronized(lock) { targetTracker.updateHeading(degrees, Clock.nowMs()) }
    }

    /** Change how eager the pass counter is. Takes effect on the next packet. */
    fun setSensitivity(closeThresholdM: Int) {
        targetTracker.closeThresholdM = closeThresholdM
    }

    /** Reset the ride pass count (start of a new ride). */
    fun resetPassCounts() {
        synchronized(lock) {
            targetTracker.clear()
            trackedRangesM = emptyList()
            targetTracker.resetHeading()
            targetTracker.resetDiagnostics()
            trackerClears = 0
            _closingSpeedMps.value = null
            trackedClosingMps = null
            _passCount.value = 0
            _lastPass.value = null
            publish()
        }
    }
}
