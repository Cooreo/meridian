package app.meridian.calendar.ui

import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.data.ThemeMode
import app.meridian.calendar.voice.VoiceDiagnostics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPanel(
    settings: SettingsStore,
    diagnostics: VoiceDiagnostics,
    importLauncher: ActivityResultLauncher<Intent>,
    onExport: () -> Unit,
    onCheckUpdate: () -> Unit,
    onThemeChanged: (ThemeMode) -> Unit,
    onMotionChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var address by remember { mutableStateOf(settings.addressName) }
    var status by remember { mutableStateOf("") }
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp)) {
            Text("SETTINGS", style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
            Spacer(Modifier.height(4.dp))
            Text("Make it yours", style = MeridianType.Headline)
            Spacer(Modifier.height(18.dp))
            HorizonFieldLabel("FORM OF ADDRESS")
            OutlinedTextField(value = address, onValueChange = { address = it },
                label = { Text("Address the user as") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick = { settings.addressName = address; status = "Address updated." }) {
                Text("Save address", style = MeridianType.BodyMedium)
            }
            Spacer(Modifier.height(20.dp))
            SectionDivider()
            HorizonFieldLabel("APPEARANCE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.values().forEach { mode ->
                    FilterChip(selected = settings.themeMode == mode,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            settings.themeMode = mode
                            onThemeChanged(mode)
                        },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }, style = MeridianType.Caption) })
                }
            }
            Spacer(Modifier.height(10.dp))
            ToggleRow("Reduced motion", "Minimise animation across the app.", settings.compactMotion) {
                settings.compactMotion = it
                onMotionChanged(it)
            }
            Spacer(Modifier.height(14.dp))
            SectionDivider()
            HorizonFieldLabel("VOICE ASSISTANT")
            ToggleRow("Mute voice", "Subtitles remain visible when voice is muted.",
                settings.voiceMuted) { settings.voiceMuted = it; if (it) status = "Voice muted. Subtitles remain visible." }
            ToggleRow("Launch visual", "Show the fluid blob on a fresh launch.",
                settings.blobEnabled) { settings.blobEnabled = it }
            Spacer(Modifier.height(10.dp))
            val latency = diagnostics.lastLatencyMs?.let { "$it ms" } ?: "not measured"
            Text(
                "Engine: ${diagnostics.engineName}\nCached lines: ${diagnostics.cachedLines}\n" +
                    "Last speech onset: $latency (${diagnostics.lastSource})\n" +
                    "On-device synthesis; no network or accounts.",
                style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), lineHeight = 18.sp
            )
            Spacer(Modifier.height(14.dp))
            SectionDivider()
            HorizonFieldLabel("DATA & UPDATES")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) { Text("Export", style = MeridianType.Caption) }
                OutlinedButton(onClick = {
                    importLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/json"
                    })
                }, modifier = Modifier.weight(1f)) { Text("Import", style = MeridianType.Caption) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) {
                Text("Check for updates", style = MeridianType.Caption)
            }
            if (status.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(status, style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.primary))
            }
            Spacer(Modifier.height(18.dp))
            Text("Meridian stores all events on this device only.",
                style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
    Spacer(Modifier.height(14.dp))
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
            Text(title, style = MeridianType.BodyMedium.copy(color = MaterialTheme.colorScheme.onSurface))
            Text(subtitle, style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
