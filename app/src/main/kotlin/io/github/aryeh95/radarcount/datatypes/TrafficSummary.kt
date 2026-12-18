package io.github.aryeh95.radarcount.datatypes

import android.content.Context
import io.github.aryeh95.radarcount.RadarCountExtension
import io.github.aryeh95.radarcount.datatypes.render.FieldColors
import io.github.aryeh95.radarcount.datatypes.render.FieldFrame
import io.github.aryeh95.radarcount.datatypes.render.SmartBitmaps
import io.github.aryeh95.radarcount.engine.Units
import io.hammerhead.karooext.models.ViewConfig
import java.util.Locale

class TrafficSummary(service: RadarCountExtension) : FieldDataType(service, TYPE_ID) {
    companion object {
        const val TYPE_ID = "traffic-summary"

        private fun values(input: RenderInput): List<Pair<String, String>> {
            val s = input.stats
            val imperial = input.useImperial
            val density = s.density(imperial)?.let { String.format(Locale.US, "%.1f", it) }
            val since = s.sincePassMs?.let { ms ->
                val seconds = ms / 1000
                String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
            }
            val distance = s.sincePassM?.let {
                if (it < 1000) Units.distanceLabel(it.toInt(), imperial)
                else String.format(Locale.US, "%.1f%s", it / (if (imperial) 1609.344 else 1000.0), if (imperial) "mi" else "km")
            }
            return listOf(
                (if (input.connected) "LAST 5 MIN" else "5 MIN · OFFLINE") to
                    (if (s.elapsedMs > 0) s.lastFive.toString() else "--"),
                (if (imperial) "PER MILE" else "PER KM") to (density ?: "--"),
                "LAST PASS" to (since ?: "--"),
                "SINCE PASS" to (distance ?: "--")
            )
        }

        fun render(context: Context, input: RenderInput, config: ViewConfig): FieldFrame =
            SmartBitmaps(config, FieldColors.palette(context, input.settings.theme)).summary(context, values(input))
    }

    override fun key(context: Context, input: RenderInput, config: ViewConfig): Any =
        listOf(values(input), input.settings.theme, FieldColors.systemNight(context))

    override fun frame(context: Context, input: RenderInput, config: ViewConfig) = render(context, input, config)
}
