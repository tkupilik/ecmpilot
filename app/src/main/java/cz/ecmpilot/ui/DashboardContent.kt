package cz.ecmpilot.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.os.SystemClock
import android.view.VelocityTracker
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import cz.ecmpilot.dashboard.*
import cz.ecmpilot.model.PilotState

private class DashboardView(context: Context) : View(context) {
    var snapshot = DashboardCatalog.empty()
    var display = DisplaySettings(DashboardCatalog.defaults)
    var action: (DashboardAction) -> Unit = {}
    private var pressX = 0f
    private var pressY = 0f
    private var lastX=0f
    private var lastY=0f
    private var swiped = false
    private val painter = DashboardPainter()
    private val pager = ConsumptionPager()
    private var velocity: VelocityTracker?=null
    override fun onDetachedFromWindow() {
        velocity?.recycle();velocity=null;pager.reset();super.onDetachedFromWindow()
    }
    private fun settle(velocityX: Float=0f) {
        pager.release(SystemClock.uptimeMillis(),painter.consumptionWidth,64*resources.displayMetrics.density,velocityX/resources.displayMetrics.density)
        postInvalidateOnAnimation()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        pager.sync(display.consumptionView)
        if(display.phonePage!=1)pager.reset()
        pager.advance(SystemClock.uptimeMillis())?.let { action(DashboardAction.ConsumptionView(it)) }
        if(pager.animating)postInvalidateOnAnimation()
        // AndroidView's canvas can include the rest of the Compose sheet.
        val checkpoint = canvas.save()
        try {
            canvas.clipRect(0, 0, width, height)
            painter.render(canvas,Rect(0,0,width,height),snapshot,display.textScale,
                page=display.phonePage,smallTextScale=display.smallTextScale,distanceKm=display.distanceKm,consumptionView=pager.view,consumptionOffset=pager.offset)
        } finally { canvas.restoreToCount(checkpoint) }
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if(painter.hit(event.x,event.y)==null && display.phonePage!=1)return false
                if(pager.animating)return false
                pager.reset();pager.sync(display.consumptionView)
                velocity?.recycle();velocity=VelocityTracker.obtain().also { it.addMovement(event) }
                pressX=event.x;pressY=event.y;lastX=event.x;lastY=event.y
                swiped=false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx=event.x-pressX;val dy=event.y-pressY
                val horizontal=kotlin.math.abs(dx)>kotlin.math.abs(dy)*1.5f
                if(display.phonePage==1 && horizontal && kotlin.math.abs(dx)>ViewConfiguration.get(context).scaledTouchSlop)
                    parent?.requestDisallowInterceptTouchEvent(true)
                velocity?.addMovement(event)
                if(display.phonePage==1) {
                    pager.drag(event.x-lastX,event.y-lastY,painter.consumptionWidth,ViewConfiguration.get(context).scaledTouchSlop.toFloat())
                    swiped=swiped || pager.dragging
                    lastX=event.x;lastY=event.y
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val slop=ViewConfiguration.get(context).scaledTouchSlop
                if(swiped) {
                    velocity?.addMovement(event);velocity?.computeCurrentVelocity(1000)
                    settle(velocity?.xVelocity ?: 0f)
                } else if(!pager.animating && kotlin.math.abs(event.x-pressX)<=slop && kotlin.math.abs(event.y-pressY)<=slop) {
                    painter.hit(event.x,event.y)?.let(action);performClick()
                }
                velocity?.recycle();velocity=null
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                velocity?.recycle();velocity=null
                pager.release(SystemClock.uptimeMillis(),painter.consumptionWidth,Float.MAX_VALUE)
                postInvalidateOnAnimation();return true
            }
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick();return true }
}

@Composable internal fun DashboardContent(state: PilotState, settings: DashboardSettings) {
    val display by settings.state.collectAsState()
    val app=androidx.compose.ui.platform.LocalContext.current.applicationContext as cz.ecmpilot.PilotApplication
    val history by app.dashboardHistory.points.collectAsState()
    val trip by app.dashboardHistory.trip.collectAsState()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var exportStatus by remember { mutableStateOf<String?>(null) }
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if(uri!=null)scope.launch {
            exportStatus=try {
                val stream=requireNotNull(context.contentResolver.openOutputStream(uri))
                app.dashboardHistory.export(stream);"Energy log saved."
            } catch(e:Exception) {"Could not save energy log: ${e.message}"}
        }
    }
    val page = display.phonePage
    val selected = display.pages[0]
    Text("Android Auto dashboard",fontWeight=FontWeight.SemiBold)
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        DashboardTabs.titles.forEachIndexed { index,title -> FilterChip(page == index,{ settings.activateTab(index) },label={ Text(title) },modifier=Modifier.testTag("dashboard-page-$index")) }
    }
    AndroidView(factory={ DashboardView(it) },update={ view ->
        view.display=display; view.snapshot=DashboardCatalog.snapshot(state,selected,history,trip)
        view.action={ settings.activate(it) };view.invalidate()
    },modifier=Modifier.fillMaxWidth().aspectRatio(1.75f).testTag("dashboard-preview"))
    if(page==1 && display.consumptionView!=0) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        HistoryDistances.options.forEach { km -> FilterChip(display.distanceKm==km,{settings.distance(km)},
            label={Text("$km km")},modifier=Modifier.testTag("dashboard-zoom-$km")) }
    }
    Text("Number size",fontWeight=FontWeight.Medium)
    Slider(display.textScale,{ settings.scale(it,display.smallTextScale) },valueRange=.85f..1.2f,modifier=Modifier.testTag("dashboard-number-size"))
    Text("Small text size",fontWeight=FontWeight.Medium)
    Slider(display.smallTextScale,{ settings.scale(display.textScale,it) },valueRange=.85f..1.5f,modifier=Modifier.testTag("dashboard-text-size"))
    TextButton({ export.launch("ecmpilot-energy.csv") }) { Text("Export energy log") }
    exportStatus?.let { Text(it) }
    if(page!=0)return
    Text("Overview: ${selected.size} / 10 values",fontWeight=FontWeight.SemiBold)
    val ordered = selected.mapNotNull { DashboardCatalog.byId[it] } + DashboardCatalog.all.filter { it.id !in selected }
    ordered.forEach { metric ->
        val index = selected.indexOf(metric.id)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Checkbox(index >= 0,{ settings.select(0,metric.id,it) },
                enabled=if (index >= 0) selected.size > 1 else selected.size < 10,
                modifier=Modifier.testTag("dashboard-select-${metric.id}"))
            Text(metric.title,Modifier.weight(1f))
            if (index >= 0) {
                TextButton({ settings.move(0,metric.id,-1) },enabled=index>0,contentPadding=PaddingValues(6.dp)) { Text("Up") }
                TextButton({ settings.move(0,metric.id,1) },enabled=index<selected.lastIndex,contentPadding=PaddingValues(6.dp)) { Text("Down") }
            }
        }
    }
}
