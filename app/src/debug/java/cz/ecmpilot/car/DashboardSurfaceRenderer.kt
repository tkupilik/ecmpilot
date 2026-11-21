// Adapted from Android Dash contributors (2026), BSD-3-Clause. See third_party/android-dash-LICENSE.
package cz.ecmpilot.car

import android.graphics.Canvas
import android.graphics.Rect
import android.util.Log
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import cz.ecmpilot.dashboard.DashboardCatalog
import cz.ecmpilot.dashboard.TelemetrySnapshot
import cz.ecmpilot.dashboard.DashboardPainter
import cz.ecmpilot.dashboard.DashboardAction
import cz.ecmpilot.dashboard.ConsumptionPager

/** Transient controls never resize the grid; a genuine split-screen pane changes its viewport. */
class DashboardSurfaceRenderer(private val onAction: (DashboardAction) -> Unit = {}) : SurfaceCallback {
    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var density = 1f
    private var stableArea: Rect? = null
    private var latest = DashboardCatalog.empty()
    private var textScale = 1f
    private var smallTextScale = 1f
    private var page = 0
    private var distanceKm = 50
    private var consumptionView=0
    private val painter = DashboardPainter()
    private val pager = ConsumptionPager()
    private val handler=Handler(Looper.getMainLooper())
    private var lastScroll=Long.MIN_VALUE
    private val frame=object : Runnable {
        override fun run() {
            pager.advance(SystemClock.uptimeMillis())?.let { onAction(DashboardAction.ConsumptionView(it)) }
            draw()
            if(pager.animating)handler.postDelayed(this,16)
        }
    }
    // SurfaceCallback has no finger-up event; a quiet scroll stream ends a slow drag.
    private val finishDrag=Runnable { settle() }
    private fun settle(velocity: Float=0f) {
        handler.removeCallbacks(finishDrag)
        pager.release(SystemClock.uptimeMillis(),painter.consumptionWidth,64*density,velocity/density)
        handler.removeCallbacks(frame);handler.post(frame)
    }
    private fun resetGesture() {
        handler.removeCallbacks(finishDrag);handler.removeCallbacks(frame)
        pager.reset();lastScroll=Long.MIN_VALUE
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        if (surface !== container.surface) surface?.release()
        if (width != container.width || height != container.height) { resetGesture();stableArea = null }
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
    fun detach() { resetGesture();surface?.release(); surface = null; stableArea = null }
    override fun onClick(x: Float, y: Float) {
        if(!pager.dragging && !pager.animating)painter.hit(x,y)?.let(onAction)
    }
    override fun onScroll(distanceX: Float,distanceY: Float) {
        if(page!=1 || pager.animating)return
        lastScroll=SystemClock.uptimeMillis()
        pager.drag(-distanceX,-distanceY,painter.consumptionWidth,8*density)
        draw()
        handler.removeCallbacks(finishDrag);handler.postDelayed(finishDrag,160)
    }
    override fun onFling(velocityX: Float,velocityY: Float) {
        if(page!=1 || pager.animating || kotlin.math.abs(velocityX)<kotlin.math.abs(velocityY)*1.5f)return
        val afterSettledScroll=!pager.dragging && lastScroll!=Long.MIN_VALUE && SystemClock.uptimeMillis()-lastScroll<500
        if(!afterSettledScroll)settle(velocityX)
    }
    fun update(snapshot: TelemetrySnapshot, scale: Float = 1f, selectedPage: Int = 0, smallScale: Float = 1f, distance: Int = 50, view: Int=0) {
        if(page!=selectedPage || consumptionView!=view)resetGesture()
        pager.sync(view)
        latest = snapshot; textScale = scale; page = selectedPage; smallTextScale = smallScale;distanceKm=distance;consumptionView=view;draw()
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
            // Brand/status and host actions share one header. Its height is the
            // entire header, not extra padding above a second row of tabs.
            painter.render(canvas, area, latest, textScale, page = page, headerTabs = false,
                minimumHeaderHeightPx = 88 * density,smallTextScale = smallTextScale,distanceKm=distanceKm,consumptionView=pager.view,consumptionOffset=pager.offset)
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
