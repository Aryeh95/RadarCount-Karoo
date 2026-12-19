package io.github.aryeh95.radarcount.datatypes

import com.google.common.truth.Truth.assertThat
import io.github.aryeh95.radarcount.data.SpeedSetting
import io.github.aryeh95.radarcount.engine.RadarStatus
import org.junit.jupiter.api.Test

class SmartRadarTest {
    private val approach = FieldDataType.PREVIEW_INPUT
    private val clear = approach.copy(state = RadarStatus.Live.CLEAR, closingSpeedMps = null)
    private val report = clear.copy(passCount = 49, lastPass = FieldDataType.previewPass(1, 1000))
    private val live = SmartRadar.of(approach, 0)
    private val idle = SmartRadar.of(clear, 0)
    private val passed = SmartRadar.of(report, 1100)

    @Test fun hidingRadarUnitsPreservesConversionsAndSpeedMode() {
        for (imperial in listOf(true, false)) for (mode in SpeedSetting.entries) {
            for (input in listOf(approach, report)) {
                val settings = input.settings.copy(comboSpeedMode = mode)
                val sample = input.copy(useImperial = imperial, settings = settings)
                val shown = SmartRadar.of(sample, 1100)
                val hidden = SmartRadar.of(sample.copy(settings = settings.copy(showRadarUnits = false)), 1100)
                assertThat(shown.speedLabel).isEqualTo(if (imperial) "MPH" else "KPH")
                assertThat(hidden).isEqualTo(shown.copy(speedLabel = "", distanceLabel = ""))
                val type = if (mode == SpeedSetting.RELATIVE) "RELATIVE" else "VEHICLE"
                val typed = settings.copy(showRadarSpeedType = true)
                assertThat(SmartRadar.of(sample.copy(settings = typed), 1100))
                    .isEqualTo(shown.copy(speedLabel = "$type ${shown.speedLabel}"))
                assertThat(SmartRadar.of(sample.copy(settings = typed.copy(showRadarUnits = false)), 1100))
                    .isEqualTo(hidden.copy(speedLabel = type))
                assertThat(hidden.motionFrom(shown)).isEqualTo(Motion.NONE)
            }
        }
    }

    @Test fun rateStartsAtTenMinutesOfRecording() {
        assertThat(VehiclesPerHourDataType.format(1, 120_000)).isEqualTo("--")
        assertThat(VehiclesPerHourDataType.format(1, 599_999)).isEqualTo("--")
        assertThat(VehiclesPerHourDataType.format(1, 600_000)).isEqualTo("6.0")
        assertThat(SmartRadar.of(clear.copy(rideTimeMs = 0), 0).rate).isEqualTo("--")
    }

    @Test fun threatChangeIsInstantAndRespectsPreferences() {
        val high = FieldDataType.highThreat(approach)
        val alert = SmartRadar.of(high, 0)
        assertThat(alert.threat).isEqualTo(3)
        assertThat(alert.motionFrom(live)).isEqualTo(Motion.NONE)
        val muted = SmartRadar.of(high.copy(settings = high.settings.copy(trafficColors = false)), 0)
        assertThat(muted.threat).isEqualTo(0)
        assertThat(muted.behind).isEqualTo(2)
        val hidden = SmartRadar.of(high.copy(settings = high.settings.copy(showBehind = false)), 0)
        assertThat(hidden.behind).isEqualTo(0)
        assertThat(hidden.threat).isEqualTo(0)
    }

    @Test fun pendingPassHoldsTheApproachInsteadOfBlankReadings() {
        // As the car goes alongside, the radar can keep the threat raised with no range.
        val blank = SmartRadar.of(approach.copy(state = RadarStatus.Live(level = 2, vehicles = 1, nearestM = 0),
            closingSpeedMps = null), 0)
        assertThat(blank.stage).isEqualTo(Stage.APPROACH)
        assertThat(blank.speed to blank.distance).isEqualTo("--" to "--")
        assertThat(blank.bridgesPass(live, pendingClose = true)).isTrue()
        assertThat(idle.bridgesPass(live, pendingClose = true)).isTrue()
        // Nothing pending, a counted pass, or a car first seen without a range shows as it is.
        assertThat(blank.bridgesPass(live, pendingClose = false)).isFalse()
        assertThat(blank.copy(count = live.count + 1).bridgesPass(live, pendingClose = true)).isFalse()
        assertThat(blank.bridgesPass(idle, pendingClose = true)).isFalse()
        // Measuring speed keeps its distance, so it is a real reading.
        assertThat(live.copy(speed = "--").bridgesPass(live, pendingClose = true)).isFalse()
        assertThat(passed.bridgesPass(live, pendingClose = true)).isFalse()
    }

    @Test fun vanishDoesNotReport() {
        assertThat(idle.motionFrom(live)).isEqualTo(Motion.CLEAR)
        assertThat(passed.motionFrom(live)).isEqualTo(Motion.PASS)
        assertThat(idle.motionFrom(passed)).isEqualTo(Motion.EXPIRE)
    }

    @Test fun unmeasuredFollowerInterruptsReport() {
        val next = SmartRadar.of(report.copy(state = approach.state), 1200)
        assertThat(next.stage).isEqualTo(Stage.APPROACH)
        assertThat(next.speed).isEqualTo("--")
        assertThat(next.motionFrom(passed)).isEqualTo(Motion.RESUME)
    }

    @Test fun successivePassRestartsTimerWithoutAnimation() {
        val next = report.copy(passCount = 50, lastPass = FieldDataType.previewPass(2, 4000).copy(closingMps = 12.0))
        val updated = SmartRadar.of(next, 6500)
        assertThat(updated.stage).isEqualTo(Stage.PASSED)
        assertThat(updated.speed).isNotEqualTo(passed.speed)
        assertThat(updated.motionFrom(passed)).isEqualTo(Motion.NONE)
        assertThat(SmartRadar.of(next, 9000).stage).isEqualTo(Stage.CLEAR)
    }

    @Test fun valuesNeverAnimate() {
        assertThat(live.copy(speed = "39", distance = "5", behind = 1, count = 50).motionFrom(live)).isEqualTo(Motion.NONE)
    }

    @Test fun firstFrameAndDisabledAreInstant() {
        for (frame in listOf(live, idle, passed)) {
            assertThat(frame.motionFrom(null)).isEqualTo(Motion.NONE)
            for (other in listOf(live, idle, passed)) {
                assertThat(frame.motionFrom(other, enabled = false)).isEqualTo(Motion.NONE)
            }
        }
    }
}
