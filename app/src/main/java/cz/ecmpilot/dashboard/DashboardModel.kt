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
data class ConsumptionDisplay(val points: List<ConsumptionPoint>, val estimate: ConsumptionEstimate,
    val energy: MetricValue,val trip: EnergyTotals=EnergyTotals(),
    val soc: MetricValue?=null,val recentConsumption: MetricValue?=null)
data class HvacDisplay(val readings: Map<String, MetricValue>, val mode: String? = null,
    val equipment: Map<String, String> = emptyMap())
data class TelemetrySnapshot(val values: List<MetricValue>, val demo: Boolean = false, val status: String? = null,
    val consumption: ConsumptionDisplay? = null, val hvac: HvacDisplay? = null)
data class DashboardMetric(val id: String, val title: String, val unit: String, val decimals: Int)

/** Sources feed the same display contract; the renderer never schedules CAN or UDS. */
object DashboardCatalog {
    val info = listOf(
        DashboardMetric("soc_pct", "SOC", "%", 0), DashboardMetric("range_km", "Range", "km", 0),
        DashboardMetric("outside_c", "Ambient temperature", "\u00b0C", 1),
        DashboardMetric("aux_battery_soc_pct", "12V SOC", "%", 0),
        DashboardMetric("aux_battery_voltage_v", "12V voltage", "V", 1),
        DashboardMetric("odometer_km", "Odometer", "km", 0),
        DashboardMetric("instant", "Instant consumption", "kWh/100 km", 1),
        DashboardMetric("avg1", "Average consumption", "kWh/100 km", 1))
    // These source fields have no usable physical measurement on the reviewed vehicle.
    private val unsupported = setOf("compressor_current_a", "coolant_c", "short_loop_c")
    val all = info + ObdFields.all.filter { it.key !in unsupported }.map { DashboardMetric("obd.${it.key}", it.label, it.unit, it.decimals) } + listOf(
        DashboardMetric("charging", "Charging", "", 0), DashboardMetric("preconditioning", "Preconditioning", "", 0),
        DashboardMetric("remaining", "Time remaining", "min", 0), DashboardMetric("locked", "Doors & locks", "", 0))
    val byId = all.associateBy { it.id }
    val defaults = listOf(listOf("soc_pct", "range_km", "obd.energy_remaining_kwh", "obd.battery_average_c", "outside_c", "aux_battery_soc_pct", "instant", "avg1", "charging", "preconditioning"))
    fun empty() = TelemetrySnapshot(emptyList(), status = "Waiting for gateway")
    fun snapshot(s: PilotState, ids: List<String>, history: List<ConsumptionPoint> = emptyList(),trip: EnergyTotals=EnergyTotals()): TelemetrySnapshot = TelemetrySnapshot(ids.mapNotNull { id ->
        val def = byId[id] ?: return@mapNotNull null
        val v = s.vehicle
        val reading = if (id.startsWith("obd.")) s.obd[id.removePrefix("obd.")] else
            if (id == "instant" || id == "avg1") s.details?.trips?.get(id) else v?.reading(id)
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
    }, s.settings.source == Source.DEMO, if (!s.connected) "Gateway offline" else if (s.gatewayAddress == "Bluetooth") "Gateway connected via Bluetooth" else "Gateway connected",
        ConsumptionDisplay(history, ConsumptionMath.estimate(history, s.obd["energy_remaining_kwh"], s.nowMs, s.connected),
            obdMetric(s, "energy_remaining_kwh"),if(s.settings.source==Source.DEMO)DashboardHistoryStore.demoTrip else trip,
            readingMetric(s,"soc_pct","Battery SOC","%",0,s.vehicle?.reading("soc_pct")),
            readingMetric(s,"consumption_history_1","Last 5 min","kWh/100 km",1,s.details?.history?.firstOrNull())),
        HvacDisplay(listOf("hvac_upstream_c", "airflow_gps", "evaporator_c", "evaporator_setpoint_c", "heater_outlet_c", "heater_setpoint_c")
            .associateWith { obdMetric(s, it) }))

    private fun obdMetric(s: PilotState, key: String): MetricValue {
        val field = ObdFields.byKey.getValue(key)
        val value = s.obd[key]
        return MetricValue("obd.$key", field.label, value?.value, field.unit, field.decimals,
            !s.connected || value?.stamp?.fresh(s.nowMs, 300_000) != true)
    }
    private fun readingMetric(s: PilotState,id: String,title: String,unit: String,decimals: Int,reading: Reading?) =
        MetricValue(id,title,reading?.value,unit,decimals,!s.connected || reading?.fresh(s.nowMs,300_000)!=true)
}
