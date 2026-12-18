package io.github.aryeh95.radarcount.data

import android.content.Context
import io.github.aryeh95.radarcount.engine.RideStats
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Only the last completed recording session. No coordinates or raw radar packets. */
object LastRide {
    private fun store(context: Context) = context.getSharedPreferences("ride_summary", Context.MODE_PRIVATE)

    // Karoo also reports Idle after a brief start/stop. Ignore empty sessions from older builds too.
    private fun reportable(stats: RideStats) = stats.elapsedMs > 0L &&
        (stats.count > 0 || stats.elapsedMs >= 60_000L || (stats.distanceM ?: 0.0) >= 100.0)

    fun save(context: Context, stats: RideStats) {
        if (!reportable(stats)) return
        store(context).edit().putString("last", Json.encodeToString(stats)).apply()
    }

    fun load(context: Context): RideStats? =
        store(context).getString("last", null)?.let { runCatching { Json.decodeFromString<RideStats>(it) }.getOrNull() }
            ?.takeIf(::reportable)
}
