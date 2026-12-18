package io.github.aryeh95.radarcount.datatypes.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.widget.RemoteViews
import io.github.aryeh95.radarcount.R
import io.github.aryeh95.radarcount.datatypes.FieldFont
import io.github.aryeh95.radarcount.datatypes.Motion
import io.github.aryeh95.radarcount.datatypes.SmartRadar
import io.github.aryeh95.radarcount.datatypes.Stage
import io.hammerhead.karooext.models.ViewConfig

/** All geometry is relative to the reported tile, including the animation pivots. */
internal class SmartBitmaps(config: ViewConfig, private val colors: FieldColors.Palette) {
    private val w = config.viewSize.first.coerceAtLeast(1)
    private val h = config.viewSize.second.coerceAtLeast(1)
    private val text = FieldText()
    private val size = minOf(h.toFloat(), w * .72f)
    private val label = minOf(size * .17f, 30f)

    private val speedCaptionWidth = .44f

    // Use the same abbreviation on approach and pass, based on the narrower approach column.
    private fun speedCaption(value: String): String =
        if (value.startsWith("RELATIVE") && text.width(value, FieldFont.LABEL, label) > w * speedCaptionWidth - 5f)
            "REL" + value.removePrefix("RELATIVE")
        else value

    private inner class Tile(private val context: Context) {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val ink = mutableListOf<Rect>()

        private fun fittedSize(value: String, width: Float, px: Float, font: FieldFont): Float {
            val room = (w * width - 5).coerceAtLeast(1f)
            return px * minOf(1f, room / text.width(value, font, px).coerceAtLeast(1f))
        }

        fun captionSize(speed: String, distance: String) = minOf(
            fittedSize(speed, speedCaptionWidth, label, FieldFont.LABEL),
            fittedSize(distance, .48f, label, FieldFont.LABEL)
        )

        fun put(value: String, x: Float, y: Float, width: Float, px: Float = label,
                color: Int = colors.label, font: FieldFont = FieldFont.LABEL) =
            drawText(value, x, y, fittedSize(value, width, px, font), color, font)

        fun drawText(value: String, x: Float, y: Float, px: Float,
                     color: Int = colors.label, font: FieldFont = FieldFont.LABEL) {
            val bounds = text.ink(value, font, px)
            ink += text.draw(canvas, value, font, px, x * w,
                y * h - (bounds.top + bounds.bottom) / 2f, Paint.Align.CENTER, color)
        }

        fun vehicleHeader(connected: Boolean, showIcons: Boolean) {
            val title = "VEHICLES"
            if (!showIcons) return put(title, .5f, .125f, .96f)
            val px = minOf(label, w * .96f * label / (text.width(title, FieldFont.LABEL, label) + label * 1.2f))
            val iconSize = px.toInt().coerceAtLeast(1)
            val gap = px * .2f
            val titleWidth = text.width(title, FieldFont.LABEL, px)
            val left = ((w - titleWidth - gap - iconSize) / 2).toInt()
            val top = (h * .125f - iconSize / 2f).toInt()
            car(left, top, iconSize, if (connected) colors.icon else colors.text)
            put(title, .5f + (iconSize + gap) / (2 * w), .125f, (titleWidth + 5f) / w, px)
        }

        private fun car(left: Int, top: Int, iconSize: Int, tint: Int) {
            val icon = checkNotNull(context.getDrawable(R.drawable.ic_car)).mutate()
            icon.setTint(tint)
            icon.setBounds(left, top, left + iconSize, top + iconSize)
            icon.draw(canvas)
            ink += Rect(icon.bounds)
        }

        fun compactCount(count: Int, passed: Boolean, showIcons: Boolean) {
            // Center the whole footer. At the top keep the digits clear of the BACK badge.
            val side = (size * .25f).toInt()
            val inset = side + (side * .12f).toInt()
            val x = if (passed && showIcons) .5f + inset / (2f * w) else .5f
            number(count.toString(), x, if (passed) .86f else .135f, .30f, .272f)
            if (!showIcons) return
            val digits = ink.last()
            car(digits.left - inset, digits.centerY() - side / 2, side, colors.text)
        }

        fun number(value: String, x: Float, y: Float, width: Float, scale: Float, color: Int = colors.text) =
            put(value, x, y, width, size * scale, color, FieldFont.VALUE)

        fun frame(tint: Int? = null): FieldFrame =
            FieldViews.tile(context, ComboImage(null, FieldImage(bitmap, ink)), tint)
    }

    fun summary(context: Context, cells: List<Pair<String, String>>): FieldFrame = Tile(context).apply {
        cells.forEachIndexed { index, (name, value) ->
            val x = if (index % 2 == 0) .25f else .75f
            val y = if (index < 2) 0f else .5f
            put(name, x, y + .105f, .47f, minOf(27f, size * .135f))
            number(value, x, y + .32f, .46f, .32f)
        }
    }.frame()

    private enum class Part { COUNT, SPEED, RANGE, LABELS }

    private fun Tile.draw(s: SmartRadar, parts: Set<Part>) {
        val idle = s.stage == Stage.CLEAR || s.stage == Stage.OFFLINE
        if (Part.COUNT in parts) {
            if (idle) number(s.count.toString(), .5f, .53f, .98f, .68f)
            else compactCount(s.count, s.stage == Stage.PASSED, s.showIcons)
        }
        if (idle) {
            if (Part.LABELS in parts) {
                vehicleHeader(s.stage == Stage.CLEAR, s.showIcons)
                put(when {
                    s.stage == Stage.OFFLINE -> "RADAR OFFLINE"
                    else -> "${s.rate} / HOUR"
                }, .5f, .89f, .96f)
            }
            return
        }
        if (s.stage == Stage.PASSED) {
            if (Part.LABELS in parts) {
                val caption = if (s.speedLabel.isEmpty()) "PASSED" else "PASSED  ·  ${speedCaption(s.speedLabel)}"
                put(caption, .5f, .12f, .97f)
            }
            if (Part.SPEED in parts) number(s.speed, .5f, .47f, .95f, .57f, colors.held)
            return
        }
        // Keep both readings aligned when only the speed type remains.
        val valueY = if (s.hasCaptions) .735f else .62f
        val scale = if (s.hasCaptions) .47f else .57f
        val valueWidth = if (s.hasCaptions) .48f else .44f
        // Measure the pair together even when a transition draws only one column.
        val speedTitle = speedCaption(s.speedLabel)
        val captionPx = if (s.hasCaptions) captionSize(speedTitle, s.distanceLabel) else label
        if (Part.SPEED in parts) {
            if (speedTitle.isNotEmpty()) drawText(speedTitle, .25f, .385f, captionPx)
            number(s.speed, .25f, valueY, valueWidth, scale)
        }
        if (Part.RANGE in parts) {
            if (s.distanceLabel.isNotEmpty()) drawText(s.distanceLabel, .75f, .385f, captionPx)
            number(s.distance, .75f, valueY, valueWidth, scale)
            canvas.drawRect(w / 2f - 1, h * .316f, w / 2f + 1, h * .93f, Paint().apply { color = colors.label })
        }
        if (Part.LABELS in parts && s.behind > 1) {
            // Reserve space for the count in the middle even when it reaches four digits.
            val badge = FieldColors.behindBadge(s.threat, colors.text == android.graphics.Color.WHITE)
            val height = minOf(h * .235f, 42f, w * .135f)
            val width = minOf(w * .33f, height * 3.35f)
            val right = w - minOf(w * .018f, 8f)
            val cy = h * .135f
            canvas.drawRoundRect(right - width, cy - height / 2, right, cy + height / 2,
                height * .17f, height * .17f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badge.background })
            put("${s.behind} BACK", (right - width / 2) / w, .135f, (width - 3f) / w,
                height * .72f, badge.foreground, FieldFont.HEADER)
        }
    }

    fun still(context: Context, s: SmartRadar, debug: Boolean): FieldFrame =
        Tile(context).apply { draw(s, Part.entries.toSet()) }.frame(if (debug) FieldColors.DEBUG_TINT else null)

    /** Only state transitions use layered RemoteViews. Ordinary samples send a single bitmap. */
    fun transition(context: Context, s: SmartRadar, old: SmartRadar, enabled: Boolean): RemoteViews? {
        val motion = s.motionFrom(old, enabled)
        val layout = when (motion) {
            Motion.APPROACH -> R.layout.radar_enter
            Motion.CLEAR -> R.layout.radar_exit
            Motion.PASS -> R.layout.radar_pass
            Motion.RESUME -> R.layout.radar_resume
            Motion.EXPIRE -> R.layout.radar_expire
            Motion.NONE -> return null
        }
        // Keep even the five-layer pass frame under a conservative transaction budget.
        val scale = minOf(1.0, kotlin.math.sqrt(200000.0 / (w.toDouble() * h * (if (motion == Motion.PASS) 5 else 3))))
        val views = RemoteViews(context.packageName, layout)
        fun layer(id: Int, flipper: Int, scene: SmartRadar, vararg parts: Part) {
            val tile = Tile(context).apply { draw(scene, parts.toSet()) }
            val bitmap = if (scale == 1.0) tile.bitmap else Bitmap.createScaledBitmap(tile.bitmap,
                (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
            views.setImageViewBitmap(id, bitmap)
            if (flipper != 0) views.setDisplayedChild(flipper, 1)
        }
        layer(R.id.new_count, R.id.count_flip, s, Part.COUNT)
        when (motion) {
            Motion.APPROACH, Motion.RESUME -> layer(R.id.incoming, R.id.in_flip, s, Part.SPEED, Part.RANGE, Part.LABELS)
            Motion.CLEAR, Motion.EXPIRE -> {
                layer(R.id.outgoing, R.id.out_flip, old, Part.SPEED, Part.RANGE, Part.LABELS)
                layer(R.id.incoming, R.id.in_flip, s, Part.LABELS)
            }
            Motion.PASS -> {
                layer(R.id.old_count, R.id.old_flip, old, Part.COUNT)
                layer(R.id.outgoing, R.id.out_flip, old, Part.RANGE)
                if (old.hasCaptions) layer(R.id.incoming, R.id.in_flip, s, Part.SPEED)
                else layer(R.id.incoming_digits, R.id.digits_flip, s, Part.SPEED)
                layer(R.id.caption, R.id.caption_flip, s, Part.LABELS)
            }
            Motion.NONE -> Unit
        }
        return views
    }
}
