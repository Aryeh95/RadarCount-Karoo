package io.github.aryeh95.radarcount.engine

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class RideStatsTest {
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
