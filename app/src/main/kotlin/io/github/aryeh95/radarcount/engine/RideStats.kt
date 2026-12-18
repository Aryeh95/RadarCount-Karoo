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
    val measured: Int = 0,
    /** Local calendar date when recording began. Older summaries have no date. */
    val rideDate: String? = null,
    val percentile85Mps: Double? = null,
    val busiestTen: Int? = null,
    /** Local start time to distinguish same-day recordings. Missing on older reports. */
    val startTime: String? = null
) {
    fun density(imperial: Boolean): Double? = distanceM?.takeIf { it >= 100 }?.let {
        count * (if (imperial) 1609.344 else 1000.0) / it
    }
}

internal class RideAccumulator(start: java.time.LocalDateTime = java.time.LocalDateTime.now()) {
    private val date = start.toLocalDate().toString()
    private val time = start.toLocalTime().withSecond(0).withNano(0).toString()
    private val tenMinutes = ArrayDeque<Long>()
    private var busiest = 0
    private val speedsInOrder = mutableListOf<Double>()
    private val recent = ArrayDeque<Long>()
    private var count = 0
    private var lastTime: Long? = null
    private var lastDistance: Double? = null
    private var sum = 0.0
    // Nearest rank, based only on measured road speeds. Raw samples stay in memory.
    private fun percentile85(): Double? = if (speedsInOrder.isEmpty()) null
        else speedsInOrder[(85 * speedsInOrder.size - 1) / 100]

    fun record(ms: Long, distance: Double?, speeds: List<Double?>, riderMps: Double) {
        if (speeds.isEmpty()) return
        lastTime = ms
        lastDistance = distance
        count += speeds.size
        while (tenMinutes.isNotEmpty() && tenMinutes.first() <= ms - 600_000L) tenMinutes.removeFirst()
        repeat(speeds.size) { tenMinutes.addLast(ms) }
        busiest = maxOf(busiest, tenMinutes.size)
        for (speed in speeds) {
            recent.addLast(ms)
            if (speed == null) continue
            val road = speed + riderMps
            sum += road
            val position = speedsInOrder.binarySearch(road)
            speedsInOrder.add(if (position < 0) position.inv() else position, road)
        }
    }

    fun snapshot(ms: Long, distance: Double?): RideStats {
        while (recent.isNotEmpty() && recent.first() <= ms - 300_000L) recent.removeFirst()
        return RideStats(count, ms, distance, recent.size,
            lastTime?.let { (ms - it).coerceAtLeast(0) },
            lastDistance?.let { start -> distance?.let { (it - start).coerceAtLeast(0.0) } },
            averageMps = if (speedsInOrder.isEmpty()) null else sum / speedsInOrder.size,
            maximumMps = speedsInOrder.lastOrNull(), measured = speedsInOrder.size,
            rideDate = date, startTime = time, percentile85Mps = percentile85(),
            busiestTen = busiest.takeIf { ms >= 600_000L })
    }
}
