package cz.ecmpilot.car

import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import cz.ecmpilot.PilotApplication
import cz.ecmpilot.R
import cz.ecmpilot.dashboard.DashboardCatalog
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine

class DashboardCarScreen(context: CarContext) : Screen(context) {
    private val app = context.applicationContext as PilotApplication
    private val renderer = DashboardSurfaceRenderer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var updates: Job? = null
    private var lastPage = -1
    init {
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(renderer)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                app.repository.setConsumer("car-screen", true)
                updates = scope.launch {
                    combine(app.repository.state, app.dashboard.state) { state, display -> state to display }
                        .collect { (state, display) ->
                            renderer.update(DashboardCatalog.snapshot(state, display.pages[display.carPage]), display.textScale, display.carPage, display.smallTextScale)
                            if (lastPage != display.carPage) { lastPage = display.carPage; invalidate() }
                        }
                }
            }
            override fun onStop(owner: LifecycleOwner) { updates?.cancel(); updates=null; app.repository.setConsumer("car-screen",false) }
            override fun onDestroy(owner: LifecycleOwner) { app.repository.setConsumer("car-screen",false); renderer.detach(); scope.cancel() }
        })
    }
    override fun onGetTemplate(): Template {
        val page = app.dashboard.state.value.carPage
        val icon = if (page == 0) R.drawable.ic_next_page else R.drawable.ic_previous_page
        val action = Action.Builder().setTitle(if (page == 0) "Page 2" else "Page 1")
            .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext,icon)).build())
            .setOnClickListener { app.dashboard.setPage(1-page,car=true) }
        if (carContext.carAppApiLevel >= 4) action.setFlags(Action.FLAG_PRIMARY)
        return NavigationTemplate.Builder().setActionStrip(ActionStrip.Builder().addAction(action.build()).build()).build()
    }
}
