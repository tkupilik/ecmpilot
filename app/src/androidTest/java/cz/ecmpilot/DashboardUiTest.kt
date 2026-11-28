package cz.ecmpilot

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cz.ecmpilot.model.*
import cz.ecmpilot.dashboard.HistoryDistances
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import java.io.File

/** Select demo before Activity startup; no real connection starts during a UI test. */
class DashboardUiTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as PilotApplication
    private lateinit var original: Settings
    private var originalPage = 0
    private var originalDistance = 200
    private var originalConsumption = 0
    private val demoSession = object : ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                original = app.repository.state.value.settings
                originalPage = app.dashboard.state.value.phonePage
                originalDistance = app.dashboard.state.value.distanceKm
                originalConsumption = app.dashboard.state.value.consumptionView
                app.repository.saveSettings(original.copy(source=Source.DEMO,scene=DemoScene.CHARGING,theme=ThemeMode.DARK))
            }
        }
        override fun after() {
            // Activity has stopped before real settings are restored.
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                app.dashboard.setPage(originalPage)
                app.dashboard.distance(originalDistance)
                app.dashboard.consumptionView(originalConsumption)
                app.repository.saveSettings(original)
            }
        }
    }
    private val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(demoSession).around(ui)

    @Test fun previewAllThreeTabs() {
        ui.waitUntil(15000) { app.repository.state.value.connected && app.repository.state.value.obd.isNotEmpty() }
        ui.homeMenu("menu-dashboard").performClick()
        ui.onNodeWithText("Android Auto dashboard").assertIsDisplayed()
        ui.onNodeWithTag("dashboard-preview").assertExists()
        repeat(3) { index ->
            ui.onNodeWithTag("dashboard-page-$index").performClick().assertIsSelected()
            ui.waitForIdle()
            val bitmap=ui.onRoot().captureToImage().asAndroidBitmap()
            File(ui.activity.getExternalFilesDir(null),"dashboard-demo-page-${index+1}.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }
        ui.runOnIdle { app.dashboard.consumptionView(0) }
        ui.onNodeWithTag("dashboard-page-1").performClick()
        repeat(3) { view ->
            if(view>0)ui.onNodeWithTag("dashboard-page-1").performScrollTo().performClick()
            ui.runOnIdle { org.junit.Assert.assertEquals(view,app.dashboard.state.value.consumptionView) }
            ui.waitForIdle()
            val bitmap=ui.onNodeWithTag("dashboard-preview").captureToImage().asAndroidBitmap()
            File(ui.activity.getExternalFilesDir(null),"dashboard-energy-$view.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }
        HistoryDistances.options.forEach { km -> ui.onNodeWithTag("dashboard-zoom-$km").performScrollTo().performClick().assertIsSelected() }
        ui.onNodeWithTag("dashboard-page-0").performScrollTo().performClick()
        ui.onNodeWithTag("dashboard-select-soc_pct").performScrollTo().assertIsOn()
        ui.onNodeWithText("Close").performScrollTo().performClick()
    }
}
