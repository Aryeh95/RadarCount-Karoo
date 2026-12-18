package io.github.aryeh95.radarcount.data

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * How [Settings] map to DataStore preferences: every key, its default when
 * missing, and how it is written. Pure, so it is tested without a device.
 */
internal object SettingsPreferences {

    private val KEY_UNITS = stringPreferencesKey("units")
    private val KEY_THEME = stringPreferencesKey("theme")
    private val KEY_SENSITIVITY = stringPreferencesKey("sensitivity")
    /** The one speed setting both fields shared before 0.4.0; read only to seed the per-field ones. */
    private val KEY_LEGACY_SPEED = stringPreferencesKey("speed")
    private val KEY_SPEED_MODE = stringPreferencesKey("speed_mode")
    private val KEY_COMBO_SPEED_MODE = stringPreferencesKey("combo_speed_mode")
    private val KEY_SPEED_PASS_HOLD = stringPreferencesKey("speed_pass_hold")
    // Older betas stored one icon preference. Each field inherits it until explicitly saved.
    private val KEY_LEGACY_ICONS = booleanPreferencesKey("show_data_icons")
    private val KEY_RADAR_ICON = booleanPreferencesKey("radar_icon")
    private val KEY_COUNT_ICON = booleanPreferencesKey("count_icon")
    private val KEY_SPEED_ICON = booleanPreferencesKey("speed_icon")
    private val KEY_DISTANCE_ICON = booleanPreferencesKey("distance_icon")
    private val KEY_RATE_ICON = booleanPreferencesKey("rate_icon")
    private val KEY_RADAR_SPEED_TYPE = booleanPreferencesKey("show_radar_speed_type")
    private val KEY_RADAR_UNITS = booleanPreferencesKey("show_radar_units")
    private val KEY_SPEED_TYPE = booleanPreferencesKey("show_speed_type")
    private val KEY_SPEED_UNITS = booleanPreferencesKey("show_speed_units")
    private val KEY_DISTANCE_UNITS = booleanPreferencesKey("show_distance_units")
    private val KEY_COUNT_HEADER = booleanPreferencesKey("count_header")
    private val KEY_SPEED_HEADER = booleanPreferencesKey("speed_header")
    private val KEY_DISTANCE_HEADER = booleanPreferencesKey("distance_header")
    private val KEY_RATE_HEADER = booleanPreferencesKey("rate_header")
    private val KEY_RESET_ON_RIDE_START = booleanPreferencesKey("reset_on_ride_start")
    private val SMART = booleanPreferencesKey("smart_layout")
    private val ANIMATE = booleanPreferencesKey("animate_radar")
    private val BEHIND = booleanPreferencesKey("show_behind")
    private val COLORS = booleanPreferencesKey("traffic_colors")
    private val KEY_COMBO_IDLE = stringPreferencesKey("combo_idle")
    private val KEY_COMBO_ACTIVE = stringPreferencesKey("combo_active")
    private val KEY_COMBO_BADGE = booleanPreferencesKey("combo_badge")
    private val KEY_COMBO_UNITS_IN_CAPTIONS = booleanPreferencesKey("combo_units_in_captions")
    private val KEY_COMBO_CAPTIONS = booleanPreferencesKey("combo_captions")
    private val KEY_COMBO_HEADER = booleanPreferencesKey("combo_header")
    private val KEY_COMBO_PASS_HOLD = stringPreferencesKey("combo_pass_hold")
    private val KEY_DEVELOPER_MODE = booleanPreferencesKey("developer_mode")
    private val KEY_TRACE_TRACKS = booleanPreferencesKey("trace_tracks")
    private val KEY_DEBUG_FIELD_BOUNDS = booleanPreferencesKey("debug_field_bounds")

    /** Field sizes are kept one key per field type: "field_size_" and its type id. */
    private const val FIELD_SIZE_PREFIX = "field_size_"
    /** Where the Radar field's size was kept before every field had one. */
    private val KEY_LEGACY_COMBO_FIELD_SIZE = stringPreferencesKey("combo_field_size")
    private const val COMBO_TYPE_ID = "radar-combo"

    private fun fieldSizeKey(typeId: String) = stringPreferencesKey(FIELD_SIZE_PREFIX + typeId)

    private fun Preferences.speedMode(key: Preferences.Key<String>): SpeedSetting =
        (this[key] ?: this[KEY_LEGACY_SPEED]).enumOr(SpeedSetting.ABSOLUTE)

    fun read(p: Preferences): Settings = Settings(
        units = p[KEY_UNITS].enumOr(UnitsSetting.AUTO),
        theme = p[KEY_THEME].enumOr(ThemeSetting.AUTO),
        sensitivity = p[KEY_SENSITIVITY].enumOr(SensitivitySetting.NORMAL),
        speedMode = p.speedMode(KEY_SPEED_MODE),
        comboSpeedMode = p.speedMode(KEY_COMBO_SPEED_MODE),
        speedPassHold = p[KEY_SPEED_PASS_HOLD].enumOr(PassHoldSetting.OFF),
        radarIcon = p[KEY_RADAR_ICON] ?: p[KEY_LEGACY_ICONS] ?: true,
        countIcon = p[KEY_COUNT_ICON] ?: p[KEY_LEGACY_ICONS] ?: true,
        speedIcon = p[KEY_SPEED_ICON] ?: p[KEY_LEGACY_ICONS] ?: true,
        distanceIcon = p[KEY_DISTANCE_ICON] ?: p[KEY_LEGACY_ICONS] ?: true,
        rateIcon = p[KEY_RATE_ICON] ?: p[KEY_LEGACY_ICONS] ?: true,
        // Preserve the relative-speed cue on upgrade only until a switch value is saved.
        showRadarSpeedType = p[KEY_RADAR_SPEED_TYPE] ?: (p.speedMode(KEY_COMBO_SPEED_MODE) == SpeedSetting.RELATIVE),
        showRadarUnits = p[KEY_RADAR_UNITS] ?: true,
        showSpeedType = p[KEY_SPEED_TYPE] ?: (p.speedMode(KEY_SPEED_MODE) == SpeedSetting.RELATIVE),
        showSpeedUnits = p[KEY_SPEED_UNITS] ?: true,
        showDistanceUnits = p[KEY_DISTANCE_UNITS] ?: true,
        countHeader = p[KEY_COUNT_HEADER] ?: true,
        speedHeader = p[KEY_SPEED_HEADER] ?: true,
        distanceHeader = p[KEY_DISTANCE_HEADER] ?: true,
        rateHeader = p[KEY_RATE_HEADER] ?: true,
        resetOnRideStart = p[KEY_RESET_ON_RIDE_START] ?: true,
        // Keep existing riders on their configured layout until they opt in.
        smartLayout = p[SMART] ?: (p[KEY_COMBO_IDLE] == null && p[KEY_LEGACY_SPEED] == null),
        animateRadar = p[ANIMATE] ?: true,
        showBehind = p[BEHIND] ?: true,
        trafficColors = p[COLORS] ?: true,
        comboIdle = p[KEY_COMBO_IDLE].enumOr(ComboIdleSetting.COUNT),
        comboActive = p[KEY_COMBO_ACTIVE].enumOr(ComboActiveSetting.SPEED_DISTANCE),
        comboBadge = p[KEY_COMBO_BADGE] ?: true,
        comboUnitsInCaptions = p[KEY_COMBO_UNITS_IN_CAPTIONS] ?: true,
        comboCaptions = p[KEY_COMBO_CAPTIONS] ?: true,
        comboHeader = p[KEY_COMBO_HEADER] ?: true,
        comboPassHold = if (p[KEY_COMBO_PASS_HOLD] == null && p[KEY_COMBO_IDLE] == null) PassHoldSetting.S5
            else p[KEY_COMBO_PASS_HOLD].enumOr(PassHoldSetting.OFF),
        developerMode = p[KEY_DEVELOPER_MODE] ?: false,
        traceTracks = p[KEY_TRACE_TRACKS] ?: false,
        debugFieldBounds = p[KEY_DEBUG_FIELD_BOUNDS] ?: false,
        fieldSizes = readFieldSizes(p)
    )

    private fun readFieldSizes(p: Preferences): Map<String, String> {
        val sizes = p.asMap().mapNotNull { (key, value) ->
            if (key.name.startsWith(FIELD_SIZE_PREFIX) && value is String) key.name.removePrefix(FIELD_SIZE_PREFIX) to value else null
        }.toMap()
        val legacy = p[KEY_LEGACY_COMBO_FIELD_SIZE]
        return if (legacy != null && COMBO_TYPE_ID !in sizes) sizes + (COMBO_TYPE_ID to legacy) else sizes
    }

    /**
     * Writes every setting the user chooses. Field sizes are left alone:
     * only [writeFieldSize] writes them, so a settings change made from an
     * older snapshot never puts back a size a field has since reported.
     */
    fun write(p: MutablePreferences, settings: Settings) {
        p[KEY_UNITS] = settings.units.name
        p[KEY_THEME] = settings.theme.name
        p[KEY_SENSITIVITY] = settings.sensitivity.name
        p[KEY_SPEED_MODE] = settings.speedMode.name
        p[KEY_COMBO_SPEED_MODE] = settings.comboSpeedMode.name
        p.remove(KEY_LEGACY_SPEED)
        p[KEY_SPEED_PASS_HOLD] = settings.speedPassHold.name
        p[KEY_RADAR_ICON] = settings.radarIcon
        p[KEY_COUNT_ICON] = settings.countIcon
        p[KEY_SPEED_ICON] = settings.speedIcon
        p[KEY_DISTANCE_ICON] = settings.distanceIcon
        p[KEY_RATE_ICON] = settings.rateIcon
        p.remove(KEY_LEGACY_ICONS)
        p[KEY_RADAR_SPEED_TYPE] = settings.showRadarSpeedType
        p[KEY_RADAR_UNITS] = settings.showRadarUnits
        p[KEY_SPEED_TYPE] = settings.showSpeedType
        p[KEY_SPEED_UNITS] = settings.showSpeedUnits
        p[KEY_DISTANCE_UNITS] = settings.showDistanceUnits
        p[KEY_COUNT_HEADER] = settings.countHeader
        p[KEY_SPEED_HEADER] = settings.speedHeader
        p[KEY_DISTANCE_HEADER] = settings.distanceHeader
        p[KEY_RATE_HEADER] = settings.rateHeader
        p[KEY_RESET_ON_RIDE_START] = settings.resetOnRideStart
        p[SMART] = settings.smartLayout
        p[ANIMATE] = settings.animateRadar
        p[BEHIND] = settings.showBehind
        p[COLORS] = settings.trafficColors
        p[KEY_COMBO_IDLE] = settings.comboIdle.name
        p[KEY_COMBO_ACTIVE] = settings.comboActive.name
        p[KEY_COMBO_BADGE] = settings.comboBadge
        p[KEY_COMBO_UNITS_IN_CAPTIONS] = settings.comboUnitsInCaptions
        p[KEY_COMBO_CAPTIONS] = settings.comboCaptions
        p[KEY_COMBO_HEADER] = settings.comboHeader
        p[KEY_COMBO_PASS_HOLD] = settings.comboPassHold.name
        p[KEY_DEVELOPER_MODE] = settings.developerMode
        p[KEY_TRACE_TRACKS] = settings.traceTracks
        p[KEY_DEBUG_FIELD_BOUNDS] = settings.debugFieldBounds
    }

    /** Records the size field [typeId] was given, as [FieldSizes.encode] gives it. */
    fun writeFieldSize(p: MutablePreferences, typeId: String, encoded: String) {
        p[fieldSizeKey(typeId)] = encoded
        if (typeId == COMBO_TYPE_ID) p.remove(KEY_LEGACY_COMBO_FIELD_SIZE)
    }

    /** Removes every setting the user chooses, so each reads as its default, and keeps the field sizes. */
    fun clearChoices(p: MutablePreferences) {
        for (key in p.asMap().keys.toList()) {
            if (!key.name.startsWith(FIELD_SIZE_PREFIX) && key != KEY_LEGACY_COMBO_FIELD_SIZE) p.remove(key)
        }
    }

    /** The constant this stored name spells, or [default] when unset or not a name this version knows. */
    private inline fun <reified T : Enum<T>> String?.enumOr(default: T): T =
        enumValues<T>().firstOrNull { it.name == this } ?: default
}
