package cz.ecmpilot.model

import com.google.gson.JsonObject

/** Gateway-owned settings. Credentials are kept only in memory and never logged. */
data class GatewayApSettings(val revision: Long, val enabled: Boolean, val autoOff: Boolean,
    val ssid: String, val password: String) {
    fun valid() = revision in 1..Int.MAX_VALUE.toLong() && ssid.toByteArray(Charsets.UTF_8).size in 1..32 &&
        ssid.none { it.code < 32 || it.code == 127 } && password.length in 8..63 && password.all { it.code in 32..126 }
    fun args() = JsonObject().apply {
        addProperty("rev", revision); addProperty("enabled", enabled); addProperty("auto_off", autoOff)
        addProperty("ssid", ssid); addProperty("password", password)
    }
    override fun toString() = "GatewayApSettings(revision=$revision, enabled=$enabled, autoOff=$autoOff, credentials=<redacted>)"
}
fun gatewayApError(code: String): String = when(code) {
    "settings_conflict" -> "Access point settings changed. Reload before saving again."
    "wrong_boot" -> "Gateway restarted. Reload before saving again."
    "storage_error" -> "The gateway could not save the access point settings."
    "invalid_argument" -> "Use a network name of 1–32 bytes and a password of 8–63 ASCII characters."
    else -> "Access point settings could not be saved ($code)."
}
