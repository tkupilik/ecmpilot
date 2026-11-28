package cz.ecmpilot.dashboard

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DisplaySettings(val pages: List<List<String>>, val textScale: Float = 1.05f,
    val phonePage: Int = 0, val carPage: Int = 0, val smallTextScale: Float = 1.2f, val distanceKm: Int = HistoryDistances.defaultKm,
    val consumptionView: Int = 0)
object HistoryDistances {
    const val defaultKm=200
    val options=listOf(200,500)
    fun restore(km: Int)=km.takeIf {it in options} ?: defaultKm
}
object ConsumptionViews { val titles=listOf("Trip","Distance","History") }
object DashboardTabs { val titles = listOf("Overview", "Consumption", "HVAC") }
object DashboardPages {
    const val count = 1
    const val capacity = 10
    fun restore(pages: List<List<String>?>) = List(count) { page ->
        pages.getOrNull(page)?.filter { it in DashboardCatalog.byId }?.distinct()?.take(capacity)
            ?.takeIf { it.isNotEmpty() } ?: DashboardCatalog.defaults[page]
    }
    fun select(pages: List<List<String>>, page: Int, id: String, selected: Boolean): List<List<String>> {
        if (page !in pages.indices || id !in DashboardCatalog.byId) return pages
        val current = pages[page]
        val next = if (selected && id !in current && current.size < capacity) current + id
            else if (!selected && current.size > 1) current - id else current
        return pages.mapIndexed { index, old -> if (index == page) next else old }
    }
    fun move(pages: List<List<String>>, page: Int, id: String, offset: Int): List<List<String>> {
        val current = pages.getOrNull(page) ?: return pages
        val from = current.indexOf(id); val to = from + offset
        if (from < 0 || to !in current.indices) return pages
        val next = current.toMutableList().apply { add(to, removeAt(from)) }
        return pages.mapIndexed { index, old -> if (index == page) next else old }
    }
}
class DashboardSettings(context: Context) {
    private val prefs = context.getSharedPreferences("dashboard", Context.MODE_PRIVATE)
    private val migrated = prefs.getInt("layout_version", 0) >= 2
    private val restored = DashboardPages.restore(listOf(prefs.getString("page_0", null)?.split(',')))
    private val overview = if (migrated) restored else listOf((restored[0] + DashboardCatalog.defaults[0]).distinct().take(10))
    private val mutable = MutableStateFlow(DisplaySettings(
        overview,
        prefs.getFloat("text_scale", 1.05f).coerceIn(.85f,1.2f),
        carPage = if (migrated) prefs.getInt("car_page",0).coerceIn(0,2) else 0,
        smallTextScale = prefs.getFloat("small_scale",1.2f).coerceIn(.85f,1.5f),
        distanceKm = HistoryDistances.restore(prefs.getInt("distance_km",HistoryDistances.defaultKm)),
        consumptionView=prefs.getInt("consumption_view",0).coerceIn(0,2)))
    init { if (!migrated) prefs.edit { putInt("layout_version",2);putString("page_0",overview[0].joinToString(","));putInt("car_page",0) } }
    val state = mutable.asStateFlow()
    fun select(page: Int, id: String, selected: Boolean) = pages(DashboardPages.select(mutable.value.pages,page,id,selected))
    fun move(page: Int, id: String, offset: Int) = pages(DashboardPages.move(mutable.value.pages,page,id,offset))
    private fun pages(value: List<List<String>>) {
        mutable.value = mutable.value.copy(pages=value)
        prefs.edit { value.forEachIndexed { i, ids -> putString("page_$i",ids.joinToString(",")) } }
    }
    fun setPage(page: Int, car: Boolean = false) {
        if (page !in DashboardTabs.titles.indices) return
        mutable.value = if (car) mutable.value.copy(carPage=page) else mutable.value.copy(phonePage=page)
        if (car) prefs.edit { putInt("car_page",page) }
    }
    /** Re-selecting Consumption advances its view; entering from another tab preserves it. */
    fun activateTab(page: Int, car: Boolean = false) {
        val current=if(car)mutable.value.carPage else mutable.value.phonePage
        if(page==1 && current==1)consumptionView((mutable.value.consumptionView+1)%ConsumptionViews.titles.size)
        else setPage(page,car)
    }
    fun distance(km: Int) {
        if (km !in HistoryDistances.options) return
        mutable.value=mutable.value.copy(distanceKm=km)
        prefs.edit { putInt("distance_km",km) }
    }
    fun activate(action: DashboardAction, car: Boolean = false) {
        when(action) {
            is DashboardAction.Tab -> activateTab(action.index,car)
            is DashboardAction.Distance -> distance(action.km)
            is DashboardAction.ConsumptionView -> consumptionView(action.index)
        }
    }
    fun consumptionView(index: Int) {
        if(index !in ConsumptionViews.titles.indices)return
        mutable.value=mutable.value.copy(consumptionView=index)
        prefs.edit {putInt("consumption_view",index)}
    }
    fun scale(numbers: Float, small: Float) {
        mutable.value=mutable.value.copy(textScale=numbers.coerceIn(.85f,1.2f),smallTextScale=small.coerceIn(.85f,1.5f))
        prefs.edit { putFloat("text_scale",mutable.value.textScale); putFloat("small_scale",mutable.value.smallTextScale) }
    }
}
