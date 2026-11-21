package cz.ecmpilot.model

/** Coherent GW meter snapshot; raw research fields retain their wire representation. */
data class EnergySample(val sequence: Long, val epoch: Long, val continuous: Boolean?,
    val usedWh: Long?, val recoveredWh: Long?, val balanceWh: Long?,
    val raw: List<Int?>, val stamp: Stamp, val odometer: Reading?) {
    val relativeSocPct get() = raw.getOrNull(4)?.takeIf { it != 1023 }?.times(.125)
}
