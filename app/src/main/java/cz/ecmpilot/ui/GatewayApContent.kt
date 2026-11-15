package cz.ecmpilot.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cz.ecmpilot.model.*

@Composable
internal fun GatewayApContent(s: PilotState, onSave: (GatewayApSettings) -> Unit, onReload: () -> Unit) {
    HorizontalDivider(Modifier.padding(top = 10.dp))
    Text("Wi-Fi access point", fontWeight = FontWeight.SemiBold)
    if ("wifi_ap" !in (s.info?.fields ?: emptySet())) {
        Text("Requires gateway firmware with access point settings support.", style = MaterialTheme.typography.bodySmall)
        return
    }
    val status = s.wifiAp
    var draft by remember(s.gatewayId, s.boot) { mutableStateOf<GatewayApSettings?>(null) }
    var dirty by remember(s.gatewayId, s.boot) { mutableStateOf(false) }
    var submitted by remember(s.gatewayId, s.boot) { mutableStateOf(false) }
    var showPassword by remember(s.gatewayId, s.boot) { mutableStateOf(false) }
    LaunchedEffect(status, s.wifiApSaving, s.wifiApSavedRevision, s.wifiApError) {
        if (status != null && (!dirty || submitted && !s.wifiApSaving && s.wifiApError == null && s.wifiApSavedRevision == status.revision)) {
            draft = status; dirty = false
        }
        if (submitted && !s.wifiApSaving) submitted = false
    }
    val value = draft
    if (value == null) { Text("Reading access point settings."); return }
    val editable = s.connected && !s.wifiApSaving && s.command?.pending != true &&
        (s.settings.source != Source.UDP || s.connectionPermitted && s.info?.security == "lab-plain")
    Text("Use the gateway's Wi-Fi network for a direct connection. Bluetooth remains available when this network is off.", style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Enable access point", Modifier.weight(1f))
        Switch(value.enabled, { draft = value.copy(enabled = it); dirty = true }, enabled = editable,
            modifier = Modifier.testTag("ap-enabled"))
    }
    OutlinedTextField(value.ssid, { draft = value.copy(ssid = it); dirty = true }, label = { Text("Network name (SSID)") },
        enabled = editable, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("ap-ssid"))
    OutlinedTextField(value.password, { draft = value.copy(password = it); dirty = true }, label = { Text("Password") },
        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") } },
        enabled = editable, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("ap-password"))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Turn off when connected to Wi-Fi", Modifier.weight(1f))
        Switch(value.autoOff, { draft = value.copy(autoOff = it); dirty = true }, enabled = editable,
            modifier = Modifier.testTag("ap-auto-off"))
    }
    Text("The access point becomes available when the gateway cannot connect to a saved Wi-Fi network.", style = MaterialTheme.typography.bodySmall)
    if (dirty && !value.valid()) Text("Use a network name of 1–32 bytes and a password of 8–63 ASCII characters.",
        color = MaterialTheme.colorScheme.error)
    s.wifiApError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("ap-error")) }
    if (!dirty && s.wifiApSavedRevision == status?.revision) Text("Saved on gateway.", modifier = Modifier.testTag("ap-saved"))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { submitted = true; onSave(value) }, enabled = editable && dirty && value.valid(),
            modifier = Modifier.weight(1f).testTag("ap-save")) { Text(if (s.wifiApSaving) "Saving…" else "Save access point") }
        TextButton(onClick = { dirty = false; submitted = false; draft = status; onReload() }, enabled = s.connected && !s.wifiApSaving,
            modifier = Modifier.testTag("ap-reload")) { Text("Reload") }
    }
}
