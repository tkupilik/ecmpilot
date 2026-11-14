package cz.ecmpilot.dashboard

import cz.ecmpilot.model.*
import java.util.Locale

data class MetricValue(val id: String, val title: String, val value: Double?, val unit: String,
    val decimals: Int = 1, val stale: Boolean = false, val text: String? = null) {
    fun formatted(): String = text ?: value?.takeIf { it.isFinite() }?.let {
        String.format(Locale.UK, "%.${decimals}f", it)
    } ?: "-"
    val estimated = false
    val candidate = false
    val partial = false
}
data class TelemetrySnapshot(val values: List<MetricValue>, val demo: Boolean = false, val status: String? = null)
data class DashboardMetric(val id: String, val title: String, val unit: String, val decimals: Int)

/** Sources feed the same display contract; the renderer never schedules CAN or UDS. */
object DashboardCatalog {
    val info = listOf(
        DashboardMetric("soc_pct", "SOC", "%", 0), DashboardMetric("range_km", "Range", "km", 0),
        DashboardMetric("outside_c", "Ambient temperature", "\u00b0C", 1),
        DashboardMetric("aux_battery_soc_pct", "12V SOC", "%", 0),
        DashboardMetric("aux_battery_voltage_v", "12V voltage", "V", 1),
        DashboardMetric("odometer_km", "Odometer", "km", 0))
    val all = info + ObdFields.all.map { DashboardMetric("obd.${it.key}", it.label, it.unit, it.decimals) } + listOf(
        DashboardMetric("charging", "Charging", "", 0), DashboardMetric("preconditioning", "Preconditioning", "", 0),
        DashboardMetric("remaining", "Time remaining", "min", 0), DashboardMetric("locked", "Doors & locks", "", 0))
    val byId = all.associateBy { it.id }
    val defaults = listOf(listOf("soc_pct", "range_km", "obd.energy_remaining_kwh", "obd.battery_average_c", "outside_c", "aux_battery_soc_pct", "charging", "preconditioning"),
        listOf("obd.voltage_v", "obd.current_a", "obd.cell_min_v", "obd.cell_max_v", "obd.heater_outlet_c", "obd.heater_setpoint_c", "obd.coolant_c", "obd.inverter_c"))
    fun empty() = TelemetrySnapshot(emptyList(), status = "Waiting for gateway")
    fun snapshot(s: PilotState, ids: List<String>): TelemetrySnapshot = TelemetrySnapshot(ids.mapNotNull { id ->
        val def = byId[id] ?: return@mapNotNull null
        val v = s.vehicle
        val reading = if (id.startsWith("obd.")) s.obd[id.removePrefix("obd.")] else v?.reading(id)
        val text = when (id) {
            "charging" -> v?.charge?.state?.takeUnless { it == "unknown" }?.replaceFirstChar { it.uppercase() }
            "preconditioning" -> v?.climate?.state?.takeUnless { it == "unknown" }?.replaceFirstChar { it.uppercase() }
            "locked" -> s.details?.body?.lockingState?.let { s.details.body.lockLabel }
            else -> null
        }
        val stamp = when (id) { "charging" -> v?.charge?.stamp; "preconditioning" -> v?.climate?.stamp
            "remaining" -> v?.charge?.remainingStamp; "locked" -> s.details?.body?.lockStamp; else -> reading?.stamp }
        val value = if (id == "remaining") v?.charge?.remainingMin else reading?.value
        MetricValue(id, def.title, value, def.unit, def.decimals,
            !s.connected || stamp?.fresh(s.nowMs, 300_000) != true, text)
    }, s.settings.source == Source.DEMO, if (!s.connected) "Gateway offline" else if (s.gatewayAddress == "Bluetooth") "Gateway connected via Bluetooth" else "Gateway connected")
}
