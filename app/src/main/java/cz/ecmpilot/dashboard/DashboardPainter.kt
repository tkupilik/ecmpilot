// Adapted from Android Dash contributors (2026), BSD-3-Clause. See third_party/android-dash-LICENSE.
package cz.ecmpilot.dashboard

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import cz.ecmpilot.dashboard.DashboardLayout
import cz.ecmpilot.dashboard.TelemetrySnapshot

/** Shared phone/head-unit drawing. No Car App Library dependency. */
class DashboardPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val background = Color.rgb(16, 23, 34)
    private val panel = Color.rgb(28, 41, 57)
    private val accent = Color.rgb(128, 199, 255)
    private val muted = Color.rgb(163, 180, 201)
    private val amber = Color.rgb(235, 203, 88)

    fun render(canvas: Canvas, area: Rect, snapshot: TelemetrySnapshot, textScale: Float,
               header: Boolean = true, page: Int = 0, smallTextScale: Float = 1f,
               minimumHeaderPx: Float = 0f) {
        canvas.drawColor(background)
        if (area.width() < 80 || area.height() < 100) return
        val portrait = area.width().toFloat() / area.height() < 1.3f
        val scale = minOf(area.width() / (if (portrait) 420f else 800f),
            area.height() / (if (portrait) 880f else 440f)).coerceIn(.5f, 4f)
        val padding = 14f * scale
        val left = area.left + padding
        val top = area.top + padding
        if (header) {
            text(canvas, "eCMPilot · page ${page + 1} / 2", left, top + 23 * scale, 23 * scale, accent, true)
            text(canvas, if (snapshot.demo) "DEMO · simulated data" else snapshot.status ?: "Gateway data",
                left, top + 44 * scale, 13 * scale * smallTextScale, if (snapshot.demo) amber else muted, maxWidth = area.width() - 2 * padding)
        }
        val gridTop = if (header) maxOf(top + 58 * scale, area.top + minimumHeaderPx) else top
        val gridWidth = area.width() - 2 * padding
        val gridHeight = area.bottom - padding - gridTop
        val tiles = DashboardLayout.tiles(gridWidth, gridHeight, snapshot.values.size, 10 * scale)
        for ((index, tile) in tiles.withIndex()) {
            val metric = snapshot.values[index]
            val rect = RectF(left + tile.left, gridTop + tile.top, left + tile.right, gridTop + tile.bottom)
            paint.color = panel; canvas.drawRoundRect(rect, 12 * scale, 12 * scale, paint)
            val color = if (metric.stale) muted else when (metric.id) {
                "energy" -> Color.rgb(196, 178, 255)
                "temp_min", "temp_max", "temp_mean", "max_charge_power" -> Color.rgb(103, 222, 181)
                "max_discharge_power" -> amber
                else -> accent
            }
            paint.color = color
            canvas.drawRoundRect(RectF(rect.left + 12 * scale, rect.top + 8 * scale,
                rect.left + 38 * scale, rect.top + 11 * scale), 2 * scale, 2 * scale, paint)
            val inset = 12 * scale
            val labelSize = minOf(14 * scale * smallTextScale, rect.height() * .22f)
            text(canvas, metric.title, rect.left + inset, rect.top + inset + labelSize + 5 * scale,
                labelSize, muted, maxWidth = rect.width() - 2 * inset)
            val numberSize = minOf(38 * scale * textScale, rect.height() * .36f)
            text(canvas, metric.formatted(), rect.left + inset, rect.top + rect.height() * .72f,
                numberSize, color, true, rect.width() - 2 * inset)
            val suffix = listOfNotNull(metric.unit.takeIf { it.isNotBlank() },
                "est.".takeIf { metric.estimated }, "candidate".takeIf { metric.candidate },
                "partial".takeIf { metric.partial },
                "stale".takeIf { metric.stale }).joinToString(" · ")
            text(canvas, suffix, rect.left + inset, rect.bottom - 10 * scale,
                13 * scale * smallTextScale, muted, maxWidth = rect.width() - 2 * inset)
            if (metric.id == "soc_pct") {
                val track = RectF(rect.left + inset + 28 * scale, rect.bottom - 18 * scale,
                    rect.right - inset, rect.bottom - 11 * scale)
                paint.color = Color.rgb(49, 67, 85); canvas.drawRoundRect(track, 3 * scale, 3 * scale, paint)
                paint.color = color
                val fill = RectF(track)
                fill.right = fill.left + fill.width() * ((metric.value ?: 0.0) / 100).toFloat().coerceIn(0f, 1f)
                canvas.drawRoundRect(fill, 3 * scale, 3 * scale, paint)
            }
        }
    }

    private fun text(canvas: Canvas, value: String, x: Float, baseline: Float, size: Float, color: Int,
                     bold: Boolean = false, maxWidth: Float = Float.POSITIVE_INFINITY) {
        paint.color = color; paint.textSize = size
        paint.typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        val measured = paint.measureText(value)
        if (measured > maxWidth && measured > 0) paint.textSize *= maxWidth.coerceAtLeast(1f) / measured
        canvas.drawText(value, x, baseline, paint)
    }
}
