package io.github.aryeh95.radarcount.engine

/** All times are active recording time. Pauses never age the five-minute window. */
@kotlinx.serialization.Serializable
data class RideStats(
    val count: Int = 0,
    val elapsedMs: Long = 0,
    val distanceM: Double? = null,
    val lastFive: Int = 0,
    val sincePassMs: Long? = null,
    val sincePassM: Double? = null,
    val averageMps: Double? = null,
    val maximumMps: Double? = null,
    val measured: Int = 0
) {
    fun density(imperial: Boolean): Double? = distanceM?.takeIf { it >= 100 }?.let {
        count * (if (imperial) 1609.344 else 1000.0) / it
    }
}

internal class RideAccumulator {
    private val recent = ArrayDeque<Long>()
    private var count = 0
    private var lastTime: Long? = null
    private var lastDistance: Double? = null
    private var sum = 0.0
    private var maximum: Double? = null
    private var measured = 0

    fun record(ms: Long, distance: Double?, speeds: List<Double?>, riderMps: Double) {
        if (speeds.isEmpty()) return
        lastTime = ms
        lastDistance = distance
        count += speeds.size
        for (speed in speeds) {
            recent.addLast(ms)
            if (speed == null) continue
            val road = speed + riderMps
            sum += road
            maximum = maxOf(maximum ?: road, road)
            measured++
        }
    }

    fun snapshot(ms: Long, distance: Double?): RideStats {
        while (recent.isNotEmpty() && recent.first() <= ms - 300_000L) recent.removeFirst()
        return RideStats(count, ms, distance, recent.size,
            lastTime?.let { (ms - it).coerceAtLeast(0) },
            lastDistance?.let { start -> distance?.let { (it - start).coerceAtLeast(0.0) } },
            if (measured == 0) null else sum / measured, maximum, measured)
    }
}
