package cz.ecmpilot.car

import android.graphics.Color
import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.ecmpilot.PilotApplication
import cz.ecmpilot.dashboard.DashboardCatalog
import cz.ecmpilot.dashboard.DashboardTabs
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine

class DashboardCarScreen(context: CarContext) : Screen(context) {
    private val app = context.applicationContext as PilotApplication
    private val renderer = DashboardSurfaceRenderer { app.dashboard.activate(it,car=true) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var updates: Job? = null
    private var lastPage = -1
    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                app.repository.setConsumer("car-screen", true)
                updates = scope.launch {
                    combine(app.repository.state, app.dashboard.state, app.dashboardHistory.points,app.dashboardHistory.trip) { state,display,history,trip -> DashboardCatalog.snapshot(state,display.pages[0],history,trip) to display }
                        .collect { (snapshot,display) ->
                            renderer.update(snapshot, display.textScale, display.carPage, display.smallTextScale,display.distanceKm,display.consumptionView)
                            if (lastPage != display.carPage) {
                                lastPage = display.carPage;invalidate()
                            }
                        }
                }
            }
            override fun onStop(owner: LifecycleOwner) { updates?.cancel(); updates=null; app.repository.setConsumer("car-screen",false) }
            override fun onDestroy(owner: LifecycleOwner) { app.repository.setConsumer("car-screen",false); renderer.detach(); scope.cancel() }
        })
    }
    override fun onGetTemplate(): Template {
        val display = app.dashboard.state.value
        val strip=ActionStrip.Builder()
        // AA owns the only tab row, sharing the branded header with the Surface.
        // Keep tabs visible on hosts supporting persistent actions (Car API 5+).
        DashboardTabs.titles.forEachIndexed { index,title ->
            val action=Action.Builder().setTitle(title).setOnClickListener {app.dashboard.activateTab(index,car=true)}
            if(carContext.carAppApiLevel>=4) {
                val persistent = if(carContext.carAppApiLevel>=5) Action.FLAG_IS_PERSISTENT else 0
                val selected = index==display.carPage
                action.setFlags(persistent or if(selected) Action.FLAG_PRIMARY else 0)
                if(selected) action.setBackgroundColor(CarColor.createCustom(
                    Color.rgb(41,63,86),Color.rgb(41,63,86)))
            }
            strip.addAction(action.build())
        }
        val builder=NavigationTemplate.Builder().setActionStrip(strip.build())
        if(carContext.carAppApiLevel>=2)builder.setMapActionStrip(ActionStrip.Builder().addAction(Action.PAN).build())
        return builder.build()
    }
}
