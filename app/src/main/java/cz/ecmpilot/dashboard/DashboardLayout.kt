// Adapted from Android Dash contributors (2026), BSD-3-Clause. See third_party/android-dash-LICENSE.
package cz.ecmpilot.dashboard

data class TileBounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Shared geometry rules for an arbitrary host-provided drawing area. */
object DashboardLayout {
    fun tiles(width: Float, height: Float, count: Int, gap: Float): List<TileBounds> {
        if (width <= 0 || height <= 0 || count <= 0) return emptyList()
        val columns = minOf(count, if (width / height >= 1.3f) 5 else 2)
        val rows = (count + columns - 1) / columns
        val spacing = gap.coerceIn(0f, minOf(width / (columns * 3), height / (rows * 3)))
        val tileWidth = (width - spacing * (columns - 1)) / columns
        val tileHeight = (height - spacing * (rows - 1)) / rows
        return List(count) { i ->
            val x = (i % columns) * (tileWidth + spacing)
            val y = (i / columns) * (tileHeight + spacing)
            TileBounds(x, y, x + tileWidth, y + tileHeight)
        }
    }
}
