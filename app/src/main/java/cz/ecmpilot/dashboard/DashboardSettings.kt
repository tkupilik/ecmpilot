package cz.ecmpilot.dashboard

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DisplaySettings(val pages: List<List<String>>, val textScale: Float = 1.05f,
    val phonePage: Int = 0, val carPage: Int = 0, val smallTextScale: Float = 1.2f)
object DashboardPages {
    const val count = 2
    const val capacity = 8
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
    private val mutable = MutableStateFlow(DisplaySettings(
        DashboardPages.restore(List(2) { prefs.getString("page_$it", null)?.split(',') }),
        prefs.getFloat("text_scale", 1.05f).coerceIn(.85f,1.2f),
        carPage = prefs.getInt("car_page",0).coerceIn(0,1),
        smallTextScale = prefs.getFloat("small_scale",1.2f).coerceIn(.85f,1.5f)))
    val state = mutable.asStateFlow()
    fun select(page: Int, id: String, selected: Boolean) = pages(DashboardPages.select(mutable.value.pages,page,id,selected))
    fun move(page: Int, id: String, offset: Int) = pages(DashboardPages.move(mutable.value.pages,page,id,offset))
    private fun pages(value: List<List<String>>) {
        mutable.value = mutable.value.copy(pages=value)
        prefs.edit { value.forEachIndexed { i, ids -> putString("page_$i",ids.joinToString(",")) } }
    }
    fun setPage(page: Int, car: Boolean = false) {
        if (page !in 0..1) return
        mutable.value = if (car) mutable.value.copy(carPage=page) else mutable.value.copy(phonePage=page)
        if (car) prefs.edit { putInt("car_page",page) }
    }
    fun scale(numbers: Float, small: Float) {
        mutable.value=mutable.value.copy(textScale=numbers.coerceIn(.85f,1.2f),smallTextScale=small.coerceIn(.85f,1.5f))
        prefs.edit { putFloat("text_scale",mutable.value.textScale); putFloat("small_scale",mutable.value.smallTextScale) }
    }
}
