package io.github.aryeh95.radarcount.data

import android.content.Context
import io.github.aryeh95.radarcount.engine.RideStats
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Newest first. Slot zero keeps the single-report key used before history. */
object RideHistory {
    private const val LIMIT = 20
    private fun key(slot: Int) = if (slot == 0) "last" else "previous_$slot"
    private fun store(context: Context) = context.getSharedPreferences("ride_summary", Context.MODE_PRIVATE)

    // Karoo also reports Idle after a brief start/stop. Ignore empty sessions from older builds too.
    private fun reportable(stats: RideStats) = stats.elapsedMs > 0L &&
        (stats.count > 0 || stats.elapsedMs >= 60_000L || (stats.distanceM ?: 0.0) >= 100.0)

    @Synchronized
    fun save(context: Context, stats: RideStats) {
        if (!reportable(stats)) return
        val prefs = store(context)
        val edit = prefs.edit()
        // Apply the whole rotation together. Never evict an entry for an empty start/stop.
        for (slot in 1 until LIMIT) {
            edit.putString(key(slot), prefs.getString(key(slot - 1), null))
        }
        edit.putString(key(0), Json.encodeToString(stats)).apply()
    }

    @Synchronized
    fun load(context: Context): List<RideStats> {
        val prefs = store(context)
        return (0 until LIMIT).mapNotNull { slot ->
            val raw = prefs.getString(key(slot), null) ?: return@mapNotNull null
            runCatching { Json.decodeFromString<RideStats>(raw) }.getOrNull()?.takeIf(::reportable)
        }
    }
}
