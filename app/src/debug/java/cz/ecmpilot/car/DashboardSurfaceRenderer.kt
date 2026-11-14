// Adapted from Android Dash contributors (2026), BSD-3-Clause. See third_party/android-dash-LICENSE.
package cz.ecmpilot.car

import android.graphics.Canvas
import android.graphics.Rect
import android.util.Log
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import cz.ecmpilot.dashboard.DashboardCatalog
import cz.ecmpilot.dashboard.TelemetrySnapshot
import cz.ecmpilot.dashboard.DashboardPainter

/** Transient controls never resize the grid; a genuine split-screen pane changes its viewport. */
class DashboardSurfaceRenderer : SurfaceCallback {
    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var density = 1f
    private var stableArea: Rect? = null
    private var latest = DashboardCatalog.empty()
    private var textScale = 1f
    private var smallTextScale = 1f
    private var page = 0
    private val painter = DashboardPainter()

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        if (surface !== container.surface) surface?.release()
        if (width != container.width || height != container.height) stableArea = null
        surface = container.surface; width = container.width; height = container.height
        density = (container.dpi / 160f).takeIf { it > 0 } ?: 1f
        Log.d("DashboardSurface", "Surface ${width}x$height dpi=${container.dpi}")
        draw()
    }
    override fun onSurfaceDestroyed(container: SurfaceContainer) { detach() }
    // Ignore touch-driven visible-area changes. A substantially narrower stable area is the
    // actual Coolwalk split pane, although the backing Surface may still be full-width.
    override fun onVisibleAreaChanged(area: Rect) { Log.d("DashboardSurface", "Visible $area") }
    override fun onStableAreaChanged(area: Rect) {
        Log.d("DashboardSurface", "Stable $area")
        stableArea = area.takeUnless { it.isEmpty }?.let(::Rect)
        draw()
    }
    fun detach() { surface?.release(); surface = null; stableArea = null }
    fun update(snapshot: TelemetrySnapshot, scale: Float = 1f, selectedPage: Int = 0, smallScale: Float = 1f) {
        latest = snapshot; textScale = scale; page = selectedPage; smallTextScale = smallScale; draw()
    }
    fun renderPreview(canvas: Canvas, previewWidth: Int, previewHeight: Int, snapshot: TelemetrySnapshot, scale: Float, smallScale: Float = 1f) {
        painter.render(canvas, Rect(0, 0, previewWidth, previewHeight), snapshot, scale, smallTextScale = smallScale)
    }
    private fun draw() {
        val target = surface?.takeIf { it.isValid } ?: return
        var canvas: Canvas? = null
        try {
            canvas = target.lockCanvas(null)
            val pane = stableArea?.takeIf { it.width() < width * .8f }
            val area = if (pane != null) Rect(pane.left.coerceAtLeast(0), 0,
                pane.right.coerceAtMost(width), pane.bottom.coerceAtMost(height))
                else Rect(0, 0, width, height)
            painter.render(canvas, area, latest, textScale, page = page, smallTextScale = smallTextScale,
                minimumHeaderPx = if (pane == null) 88 * density else 0f)
        } catch (e: RuntimeException) {
            Log.d("DashboardSurface", "Surface is unavailable during a host transition", e)
        } finally {
            if (canvas != null) {
                try { target.unlockCanvasAndPost(canvas) }
                catch (e: RuntimeException) { Log.d("DashboardSurface", "Host detached the Surface", e) }
            }
        }
    }
}
