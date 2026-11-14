package cz.ecmpilot.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cz.ecmpilot.dashboard.*
import cz.ecmpilot.model.PilotState

private class DashboardView(context: Context) : View(context) {
    var snapshot = DashboardCatalog.empty()
    var display = DisplaySettings(DashboardCatalog.defaults)
    private val painter = DashboardPainter()
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // AndroidView's canvas can include the rest of the Compose sheet.
        val checkpoint = canvas.save()
        try {
            canvas.clipRect(0, 0, width, height)
            painter.render(canvas,Rect(0,0,width,height),snapshot,display.textScale,
                page=display.phonePage,smallTextScale=display.smallTextScale)
        } finally { canvas.restoreToCount(checkpoint) }
    }
}

@Composable internal fun DashboardContent(state: PilotState, settings: DashboardSettings) {
    val display by settings.state.collectAsState()
    val page = display.phonePage
    val selected = display.pages[page]
    Text("Android Auto dashboard",fontWeight=FontWeight.SemiBold)
    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        repeat(2) { index -> FilterChip(page == index,{ settings.setPage(index) },label={ Text("Page ${index+1}") },modifier=Modifier.testTag("dashboard-page-$index")) }
    }
    AndroidView(factory={ DashboardView(it) },update={ view ->
        view.display=display; view.snapshot=DashboardCatalog.snapshot(state,selected); view.invalidate()
    },modifier=Modifier.fillMaxWidth().aspectRatio(1.75f).testTag("dashboard-preview"))
    Text("Number size",fontWeight=FontWeight.Medium)
    Slider(display.textScale,{ settings.scale(it,display.smallTextScale) },valueRange=.85f..1.2f,modifier=Modifier.testTag("dashboard-number-size"))
    Text("Small text size",fontWeight=FontWeight.Medium)
    Slider(display.smallTextScale,{ settings.scale(display.textScale,it) },valueRange=.85f..1.5f,modifier=Modifier.testTag("dashboard-text-size"))
    Text("Page ${page+1}: ${selected.size} / 8 values",fontWeight=FontWeight.SemiBold)
    val ordered = selected.mapNotNull { DashboardCatalog.byId[it] } + DashboardCatalog.all.filter { it.id !in selected }
    ordered.forEach { metric ->
        val index = selected.indexOf(metric.id)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Checkbox(index >= 0,{ settings.select(page,metric.id,it) },
                enabled=if (index >= 0) selected.size > 1 else selected.size < 8,
                modifier=Modifier.testTag("dashboard-select-${metric.id}"))
            Text(metric.title,Modifier.weight(1f))
            if (index >= 0) {
                TextButton({ settings.move(page,metric.id,-1) },enabled=index>0,contentPadding=PaddingValues(6.dp)) { Text("Up") }
                TextButton({ settings.move(page,metric.id,1) },enabled=index<selected.lastIndex,contentPadding=PaddingValues(6.dp)) { Text("Down") }
            }
        }
    }
}
