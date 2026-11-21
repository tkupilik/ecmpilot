package cz.ecmpilot

import androidx.car.app.connection.CarConnection

/** Projection lifetime keeps GW/ELM alive even when another AA app is shown. */
object CarConnectionBridge {
    private var connection: CarConnection? = null
    fun install(app: PilotApplication) {
        if (connection != null) return
        connection = CarConnection(app).also { car ->
            car.type.observeForever { type ->
                val active=type == CarConnection.CONNECTION_TYPE_PROJECTION
                app.dashboardHistory.setAaConnected(active)
                app.repository.setConsumer("android-auto",active)
                cz.ecmpilot.car.AaSessionService.connected(app,active)
            }
        }
    }
}
