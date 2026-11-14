package cz.ecmpilot

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import cz.ecmpilot.model.*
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
    private val demoSession = object : ExternalResource() {
        override fun before() {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                original = app.repository.state.value.settings
                originalPage = app.dashboard.state.value.phonePage
                app.repository.saveSettings(original.copy(source=Source.DEMO,scene=DemoScene.CHARGING,theme=ThemeMode.DARK))
            }
        }
        override fun after() {
            // Activity has stopped before real settings are restored.
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                app.dashboard.setPage(originalPage)
                app.repository.saveSettings(original)
            }
        }
    }
    private val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(demoSession).around(ui)

    @Test fun previewBothPages() {
        ui.waitUntil(15000) { app.repository.state.value.connected && app.repository.state.value.obd.isNotEmpty() }
        ui.homeMenu("menu-dashboard").performClick()
        ui.onNodeWithText("Android Auto dashboard").assertIsDisplayed()
        ui.onNodeWithTag("dashboard-preview").assertExists()
        repeat(2) { index ->
            ui.onNodeWithTag("dashboard-page-$index").performClick().assertIsSelected()
            ui.waitForIdle()
            val bitmap=ui.onRoot().captureToImage().asAndroidBitmap()
            File(ui.activity.getExternalFilesDir(null),"dashboard-demo-page-${index+1}.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))
            }
        }
        ui.onNodeWithTag("dashboard-page-0").performClick()
        ui.onNodeWithTag("dashboard-select-soc_pct").performScrollTo().assertIsOn()
        ui.onNodeWithText("Close").performScrollTo().performClick()
    }
}
