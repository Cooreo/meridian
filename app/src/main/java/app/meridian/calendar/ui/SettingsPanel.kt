package app.meridian.calendar.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.data.ThemeMode
import app.meridian.calendar.voice.VoiceDiagnostics

@Composable
fun SettingsPanel(
    settings: SettingsStore,
    diagnostics: VoiceDiagnostics,
    importLauncher: ActivityResultLauncher<Intent>,
    onExport: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var address by remember { mutableStateOf(settings.addressName) }
    var status by remember { mutableStateOf("") }
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text("Settings", color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))
            Text("FORM OF ADDRESS", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            OutlinedTextField(value = address, onValueChange = { address = it },
                label = { Text("Address the user as") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Button(onClick = { settings.addressName = address; status = "Address updated." }) {
                Text("Save address")
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(Modifier.height(12.dp))
            ToggleRow("Mute voice", "Subtitles remain visible when voice is muted.",
                settings.voiceMuted) { settings.voiceMuted = it; if (it) status = "Voice muted. Subtitles remain visible." }
            ToggleRow("Voice assistant visual", "Show the fluid blob on a fresh launch.",
                settings.blobEnabled) { settings.blobEnabled = it }
            ToggleRow("Reduced motion", "Minimise animation in the application.",
                settings.compactMotion) { settings.compactMotion = it }
            Spacer(Modifier.height(14.dp))
            Text("APPEARANCE", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { mode ->
                    FilterChip(selected = settings.themeMode == mode,
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); settings.themeMode = mode },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.sp) })
                }
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(Modifier.height(12.dp))
            Text("VOICE ENGINE", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            val latency = diagnostics.lastLatencyMs?.let { "${it} ms" } ?: "not measured"
            Text(
                "Engine: ${diagnostics.engineName}\nCached lines: ${diagnostics.cachedLines}\n" +
                    "Last speech onset: $latency (${diagnostics.lastSource})\n" +
                    "On-device synthesis; no network or accounts.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 18.sp
            )
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(Modifier.height(12.dp))
            Text("DATA", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) { Text("Export backup", fontSize = 12.sp) }
                OutlinedButton(onClick = {
                    importLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/json"
                    })
                }, modifier = Modifier.weight(1f)) { Text("Import backup", fontSize = 12.sp) }
            }
            Spacer(Modifier.height(12.dp))
            Text("UPDATES", color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            OutlinedButton(onClick = onCheckUpdate) { Text("Check for updates", fontSize = 12.sp) }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(status, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text("Meridian stores all events on this device only.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clickable {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onChange(!checked)
        }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
