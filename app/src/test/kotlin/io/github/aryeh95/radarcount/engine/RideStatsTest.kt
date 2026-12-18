package io.github.aryeh95.radarcount.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class RideStatsTest {
    @Test fun busiestWindowSlidesAndIncludesUnknownSpeeds() {
        val ride = RideAccumulator(java.time.LocalDateTime.parse("2026-12-18T15:07:39"))
        ride.record(0, null, listOf(null, null), 0.0)
        ride.record(599_000, null, listOf(10.0), 0.0)
        assertThat(ride.snapshot(599_999, null).busiestTen).isNull()
        ride.record(600_000, null, listOf(null, null, null), 0.0)
        val stats = ride.snapshot(2_000_000, null)
        assertThat(stats.busiestTen).isEqualTo(4)
        assertThat(stats.startTime).isEqualTo("15:07")
        assertThat(stats.rideDate).isEqualTo("2026-12-18")
        assertThat(stats.lastFive).isEqualTo(0)
    }

    @Test fun percentileUsesUnroundedRoadSpeedsAndSurvivesSaving() {
        val ride = RideAccumulator()
        ride.record(0, null, listOf(null), 3.0)
        assertThat(ride.snapshot(0, null).percentile85Mps).isNull()
        ride.record(1000, null, (19 downTo 1).map { it.toDouble() } + 99.0, 3.5)
        val stats = ride.snapshot(600_000, null)
        assertThat(stats.percentile85Mps).isEqualTo(20.5)
        assertThat(stats.maximumMps).isEqualTo(102.5)
        val json = kotlinx.serialization.json.Json
        val serializer = RideStats.serializer()
        assertThat(json.decodeFromString(serializer, json.encodeToString(serializer, stats))).isEqualTo(stats)
        assertThat(json.decodeFromString(serializer, """{"count":5}""").rideDate).isNull()
    }

    @Test fun separateWindowsAndUnknownSpeeds() {
        val first = RideAccumulator()
        first.record(1000, 500.0, listOf(10.0, null, 20.0), 5.0)
        val stats = first.snapshot(300999, 1500.0)
        assertThat(stats.count).isEqualTo(3)
        assertThat(stats.measured).isEqualTo(2)
        assertThat(stats.averageMps).isEqualTo(20.0)
        assertThat(stats.maximumMps).isEqualTo(25.0)
        assertThat(stats.lastFive).isEqualTo(3)
        assertThat(stats.sincePassM).isEqualTo(1000.0)
        assertThat(first.snapshot(301000, null).lastFive).isEqualTo(0)
        assertThat(RideAccumulator().snapshot(0, null).count).isEqualTo(0)
    }

    @Test fun disappearingLeaderDoesNotLendSpeedToFollower() {
        val t = TargetTracker()
        t.update(listOf(28), 0)
        t.update(listOf(18), 500)
        t.update(listOf(8), 1000)
        assertThat(t.visibleClosingMps).isEqualTo(20.0)
        t.update(listOf(65), 1150)
        assertThat(t.nearestClosingSpeedMps()).isEqualTo(20.0)
        assertThat(t.visibleClosingMps).isNull()
        assertThat(t.update(listOf(60), 1800)).isEqualTo(1)
    }

    @Test fun roundOnce() {
        assertThat(Units.speed(5.4 + 3.4, false)).isEqualTo(32)
        assertThat(Units.speed(5.4, false) + Units.speed(3.4, false)).isEqualTo(31)
    }
}
