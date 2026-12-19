package io.github.aryeh95.radarcount.datatypes

import io.github.aryeh95.radarcount.data.SpeedSetting
import io.github.aryeh95.radarcount.engine.Units
import io.github.aryeh95.radarcount.engine.TargetTracker

internal enum class Stage { CLEAR, APPROACH, PASSED, OFFLINE }
internal enum class Motion { APPROACH, PASS, CLEAR, RESUME, EXPIRE, NONE }

/** Values actually visible on the tile. Used for rendering and as the redraw key. */
internal data class SmartRadar(
    val stage: Stage,
    val count: Int,
    val speed: String,
    val distance: String,
    val speedLabel: String,
    val distanceLabel: String,
    val behind: Int,
    val threat: Int,
    val showIcons: Boolean,
    val rate: String
) {
    val hasCaptions: Boolean get() = speedLabel.isNotEmpty() || distanceLabel.isNotEmpty()

    fun motionFrom(old: SmartRadar?, enabled: Boolean = true): Motion = when {
        !enabled -> Motion.NONE
        old == null || stage == Stage.OFFLINE || old.stage == Stage.OFFLINE -> Motion.NONE
        stage == Stage.APPROACH && old.stage == Stage.CLEAR -> Motion.APPROACH
        stage == Stage.PASSED && old.stage == Stage.APPROACH && count > old.count -> Motion.PASS
        stage == Stage.CLEAR && old.stage == Stage.APPROACH -> Motion.CLEAR
        stage == Stage.CLEAR && old.stage == Stage.PASSED -> Motion.EXPIRE
        stage == Stage.APPROACH && old.stage == Stage.PASSED -> Motion.RESUME
        else -> Motion.NONE
    }

    /**
     * True while a pass is being decided and this frame would only blank the car that just went
     * alongside: the radar goes clear, or it keeps the threat raised with no range or speed left.
     * The approaching frame stays on screen so the pass report starts from the last real values.
     */
    fun bridgesPass(old: SmartRadar?, pendingClose: Boolean): Boolean =
        pendingClose && old?.stage == Stage.APPROACH && old.count == count &&
            (stage == Stage.CLEAR || (stage == Stage.APPROACH && speed == "--" && distance == "--"))

    companion object {
        fun of(input: FieldDataType.RenderInput, now: Long): SmartRadar =
            scene(input, ComboDataType.held(input, now))

        fun scene(input: FieldDataType.RenderInput, hold: TargetTracker.Pass?): SmartRadar {
            val s = input.settings
            val traffic = input.state.traffic
            val imperial = input.useImperial
            val absolute = s.comboSpeedMode == SpeedSetting.ABSOLUTE
            val stage = when {
                !input.connected -> Stage.OFFLINE
                traffic != null -> Stage.APPROACH
                hold != null -> Stage.PASSED
                else -> Stage.CLEAR
            }
            val speed = when (stage) {
                Stage.APPROACH -> input.closingSpeedMps?.let {
                    Units.speed(it + (if (absolute) input.riderSpeedMps else 0.0), imperial)
                }
                Stage.PASSED -> PassHold.shownSpeed(requireNotNull(hold), imperial, absolute)
                else -> null
            }
            val distance = traffic?.nearestM?.takeIf { it > 0 }?.let { Units.distanceValue(it, imperial) }
            val rate = if (stage == Stage.CLEAR)
                VehiclesPerHourDataType.format(input.stats.count, input.rideTimeMs) else "--"
            val unit = if (s.showRadarUnits) Units.speedUnitCaption(imperial) else ""
            val speedLabel = if (s.showRadarSpeedType) {
                val type = if (absolute) "VEHICLE" else "RELATIVE"
                if (unit.isEmpty()) type else "$type $unit"
            } else unit
            return SmartRadar(stage, input.passCount, speed?.toString() ?: "--", distance?.toString() ?: "--",
                speedLabel, if (s.showRadarUnits) Units.distanceUnitCaption(imperial) else "",
                if (s.showBehind) traffic?.vehicles ?: 0 else 0,
                if (s.showBehind && s.trafficColors) traffic?.level ?: 0 else 0, s.radarIcon, rate)
        }
    }
}
