package cz.ecmpilot

import android.app.Application
import cz.ecmpilot.data.PilotRepository

class PilotApplication : Application() {
    val repository by lazy { PilotRepository(this) }
    val dashboard by lazy { cz.ecmpilot.dashboard.DashboardSettings(this) }
    override fun onCreate() {
        super.onCreate()
        repository.setPermissions(cz.ecmpilot.data.localNetworkPermitted(this),cz.ecmpilot.data.GatewayBle.permitted(this))
        CarConnectionBridge.install(this)
    }
}
