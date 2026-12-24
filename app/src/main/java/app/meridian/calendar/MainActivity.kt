package app.meridian.calendar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.Category
import app.meridian.calendar.model.RepeatRule
import app.meridian.calendar.model.formatRemaining
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.ui.MeridianTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedButton
import app.meridian.calendar.reminders.ReminderScheduler
import app.meridian.calendar.ui.BlobOverlay
import app.meridian.calendar.ui.EventEditor
import app.meridian.calendar.ui.FillingBar
import app.meridian.calendar.ui.ListView
import app.meridian.calendar.ui.MonthView
import app.meridian.calendar.ui.OrbitView
import app.meridian.calendar.ui.SettingsPanel
import app.meridian.calendar.ui.rememberAmplitude
import app.meridian.calendar.ui.rememberMotionMs
import app.meridian.calendar.ui.rememberNowTick
import app.meridian.calendar.updates.UpdateChecker
import app.meridian.calendar.updates.UpdateInfo
import app.meridian.calendar.voice.VoiceLine
import app.meridian.calendar.voice.VoiceLines
import app.meridian.calendar.widget.NextEventWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class View { ORBIT, LIST, MONTH }

class MainActivity : ComponentActivity() {
    private val app: MeridianApplication get() = application as MeridianApplication
    private var importLauncher: androidx.activity.result.ActivityResultLauncher<Intent>? = null
    private var updateInfo: UpdateInfo? = null
    private var pendingLine by mutableStateOf<VoiceLine?>(null)
    private var amplitude by mutableFloatStateOf(0f)
    private var notificationGranted by mutableStateOf(false)

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        val json = app.events.exportJson()
        runCatching {
            contentResolver.openFileDescriptor(uri, "w")?.use { fd ->
                FileOutputStream(fd.fileDescriptor).use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
        }
    }

    private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationGranted = granted
        if (granted) ReminderScheduler.rescheduleAll(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        notificationGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (Build.VERSION.SDK_INT >= 33 && !notificationGranted) requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)

        importLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val uri = result.data?.data ?: return@registerForActivityResult
            runCatching {
                val text = contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) } ?: return@runCatching
                val count = app.events.importJson(text)
                ReminderScheduler.rescheduleAll(this)
                toast("Restored $count events.")
            }.onFailure { toast("Import failed: ${it.message}") }
        }

        val now = System.currentTimeMillis()
        val events = app.events.events.value
        val next = events.map { it to it.nextOccurrence(now) }
            .filter { (_, occ) -> occ >= now - 1_000L }
            .minByOrNull { it.second }?.first
        app.tts.start()
        app.tts.preGenerate(VoiceLines.predicted(app.settings.addressName, events, now))

        // Voice assistant blob appears once on a fresh open unless muted or disabled.
        if (!app.settings.blobShownThisProcess && app.settings.blobEnabled) {
            app.settings.blobShownThisProcess = true
            val line = VoiceLines.forLaunch(now, next, app.settings)
            pendingLine = line
            if (app.settings.voiceMuted) {
                app.tts.stop()
            } else {
                app.tts.play(line, onAmplitude = { amplitude = it }, onFinish = { amplitude = 0f })
            }
        }

        // Quietly check for updates on launch; never show an error offline.
        Thread {
            val found = runCatching { UpdateChecker.latestAvailable() }.getOrNull()
                if (found != null) { val info = found
                val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
                if (info.versionCode > current) {
                    runOnUiThread { updateInfo = info }
                }
            }
        }.apply { isDaemon = true; name = "meridian-update-check" }.start()

        setContent {
            MeridianTheme {
                MeridianScreen(
                    initialEventId = intent?.getStringExtra("event_id")
                )
            }
        }
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun haptic() {
        val v = getSystemService(Vibrator::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        else @Suppress("DEPRECATION") v.vibrate(12L)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MeridianScreen(initialEventId: String?) {
        val events by app.events.events.collectAsState()
        val settings = remember { app.settings }
        val now = rememberNowTick()
        val motionMs = rememberMotionMs()
        val haptics = LocalHapticFeedback.current
        val context = LocalContext.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        var view by remember { mutableStateOf(View.ORBIT) }
        var searchOpen by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var categoryFilters by remember { mutableStateOf(emptySet<app.meridian.calendar.model.Category>()) }
        var editing by remember { mutableStateOf<MeridianEvent?>(null) }
        var editorOpen by remember { mutableStateOf(false) }
        var settingsOpen by remember { mutableStateOf(false) }
        var clusterEvents by remember { mutableStateOf<List<MeridianEvent>?>(null) }
        var selectedEvent by remember { mutableStateOf<MeridianEvent?>(null) }
        var updateDialog by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateStatus by remember { mutableStateOf<String?>(null) }
        var showUpdateBanner by remember { mutableStateOf(updateInfo) }
        var dismissedUpdate by remember { mutableStateOf<Int?>(null) }
        var completedEvent by remember { mutableStateOf<Pair<MeridianEvent, Long>?>(null) }

        LaunchedEffect(initialEventId) {
            if (initialEventId != null) {
                selectedEvent = app.events.get(initialEventId)
            }
        }
        LaunchedEffect(updateInfo) {
            if (updateInfo != null && dismissedUpdate != updateInfo?.versionCode) showUpdateBanner = updateInfo
        }

        fun openEditor(event: MeridianEvent?) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            editing = event
            editorOpen = true
        }

        fun save(event: MeridianEvent) {
            if (editing == null) app.events.add(event) else app.events.update(event)
            ReminderScheduler.rescheduleAll(this)
            NextEventWidget.refresh(this)
            editorOpen = false
            editing = null
        }

        fun delete(event: MeridianEvent) {
            app.events.delete(event.id)
            ReminderScheduler.rescheduleAll(this)
            NextEventWidget.refresh(this)
            editorOpen = false
            editing = null
            selectedEvent = null
        }

        val filtered = remember(events, now, query, categoryFilters) {
            events.filter { e ->
                (categoryFilters.isEmpty() || e.category in categoryFilters) &&
                    (query.isBlank() || e.title.contains(query, true) || e.notes.contains(query, true))
            }
        }
        val next = remember(events, now) {
            events.map { it to it.nextOccurrence(now) }
                .filter { (_, occ) -> occ >= now - 1_000L }
                .minByOrNull { it.second }
        }

        LaunchedEffect(now, next) {
            val current = next
            if (current != null && current.second <= now && now - current.second < 3_000L) {
                completedEvent = current
            } else if (completedEvent != null && now - completedEvent!!.second >= 3_000L) {
                completedEvent = null
            }
        }
        BackHandler(enabled = editorOpen || settingsOpen || clusterEvents != null || selectedEvent != null || searchOpen) {
            when {
                editorOpen -> editorOpen = false
                settingsOpen -> settingsOpen = false
                clusterEvents != null -> clusterEvents = null
                selectedEvent != null -> selectedEvent = null
                searchOpen -> { searchOpen = false; query = "" }
            }
        }

        Scaffold(
            topBar = {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("MERIDIAN", color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.4.sp)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            haptic(); settingsOpen = true
                        }) { Text("Settings", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        IconButton(onClick = { haptic(); searchOpen = !searchOpen }) {
                            Text("Search", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    // Full-width signature filling progress bar for the next event.
                    // On completion it holds the finished state briefly, then hands over.
                    val shown = completedEvent ?: next
                    if (shown != null) {
                        FillingBar(event = shown.first, now = now, occurrence = shown.second,
                            onOpen = { selectedEvent = shown.first })
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(58.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { openEditor(null) },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text("No upcoming events — select + to schedule",
                                modifier = Modifier.padding(horizontal = 18.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                        }
                    }
                    if (showUpdateBanner != null && dismissedUpdate != showUpdateBanner?.versionCode) {
                        Row(
                            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer)
                                .clickable { updateDialog = showUpdateBanner }
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Update available — version ${showUpdateBanner?.versionCode}",
                                color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 12.sp,
                                modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                dismissedUpdate = showUpdateBanner?.versionCode
                                showUpdateBanner = null
                            }) { Text("Later", fontSize = 11.sp) }
                        }
                    }
                    if (searchOpen) {
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            label = { Text("Search events and notes") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Category.values().forEach { c ->
                                androidx.compose.material3.FilterChip(
                                    selected = c in categoryFilters,
                                    onClick = {
                                        categoryFilters = if (c in categoryFilters) categoryFilters - c else categoryFilters + c
                                    },
                                    label = { Text(c.label, fontSize = 11.sp) }
                                )
                            }
                            if (categoryFilters.isNotEmpty()) {
                                TextButton(onClick = { categoryFilters = emptySet() }) { Text("Clear", fontSize = 11.sp) }
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        View.values().forEach { v ->
                            val label = when (v) {
                                View.ORBIT -> "Orbit"; View.LIST -> "List"; View.MONTH -> "Month"
                            }
                            androidx.compose.material3.FilterChip(
                                selected = view == v,
                                onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); view = v },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(onClick = { openEditor(null) }) {
                    Text("+", fontSize = 24.sp, fontWeight = FontWeight.Light)
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                AnimatedContent(
                    targetState = view,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(if (motionMs == 0) 0 else motionMs)) togetherWith
                            fadeOut(animationSpec = tween(if (motionMs == 0) 0 else motionMs))
                    },
                    label = "view"
                ) { current ->
                    when (current) {
                        View.ORBIT -> OrbitView(filtered, now,
                            onSelect = { selectedEvent = it },
                            onCluster = { clusterEvents = it })
                        View.LIST -> ListView(filtered, now, onOpen = { selectedEvent = it })
                        View.MONTH -> MonthView(filtered, now, onOpen = { selectedEvent = it })
                    }
                }
            }
        }

        // Overlays
        pendingLine?.let { line ->
            BlobOverlay(
                line = line,
                amplitude = rememberAmplitude(amplitude),
                onDismiss = { app.tts.stop(); amplitude = 0f; pendingLine = null }
            )
        }

        selectedEvent?.let { event ->
            EventDetail(event, now, onEdit = { openEditor(event) }, onClose = { selectedEvent = null },
                onDelete = { delete(event) })
        }

        clusterEvents?.let { group ->
            AlertDialog(
                onDismissRequest = { clusterEvents = null },
                title = { Text("${group.size} events in this sector") },
                text = {
                    LazyColumn {
                        items(group, key = { it.id }) { e ->
                            Row(Modifier.fillMaxWidth().clickable {
                                clusterEvents = null
                                selectedEvent = e
                            }.padding(vertical = 10.dp)) {
                                Column {
                                    Text(e.title, fontWeight = FontWeight.Medium)
                                    Text(e.formattedDate(e.nextOccurrence(now)), fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { clusterEvents = null }) { Text("Close") } }
            )
        }

        if (editorOpen) {
            ModalBottomSheet(sheetState = sheetState, onDismissRequest = { editorOpen = false }) {
                EventEditor(initial = editing, now = now, onSave = ::save,
                    onDelete = ::delete, onDismiss = { editorOpen = false })
            }
        }
        if (settingsOpen) {
            ModalBottomSheet(sheetState = sheetState, onDismissRequest = { settingsOpen = false }) {
                SettingsPanel(
                    settings = settings,
                    diagnostics = app.tts.diagnostics,
                    importLauncher = importLauncher!!,
                    onExport = {
                        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                        exportLauncher.launch("meridian-backup-$stamp.json")
                    },
                    onCheckUpdate = {
                        Thread {
                            val result = runCatching { UpdateChecker.latestAvailable() }.getOrNull()
                            runOnUiThread {
                                if (result == null) {
                                    updateStatus = "No update available at this time."
                                } else if (result.versionCode <= packageManager.getPackageInfo(packageName, 0).longVersionCode) {
                                    updateStatus = "Meridian is up to date."
                                } else {
                                    updateDialog = result
                                }
                            }
                        }.apply { isDaemon = true }.start()
                    },
                    onDismiss = { settingsOpen = false }
                )
            }
        }
        updateDialog?.let { info ->
            AlertDialog(
                onDismissRequest = { updateDialog = null },
                title = { Text("Update available") },
                text = {
                    Text("Version ${info.versionCode} (${info.fileName}, ${info.sizeBytes / 1024 / 1024} MB) is available. " +
                        "Export a backup from Settings before updating. The download will be " +
                        "verified for package name, signature and version before installation.")
                },
                confirmButton = {
                    TextButton(onClick = {
                        updateDialog = null
                        updateStatus = "Downloading…"
                        Thread {
                            try {
                                val file = UpdateChecker.downloadDirect(context, info)
                                val check = UpdateChecker.verifyCandidate(context, file)
                                runOnUiThread {
                                    if (!check.ok) { updateStatus = check.reason }
                                    else {
                                        updateStatus = check.reason
                                        UpdateChecker.install(context, file)
                                    }
                                }
                            } catch (e: Exception) {
                                runOnUiThread { updateStatus = "Update unavailable: ${e.message}" }
                            }
                        }.apply { isDaemon = true; name = "meridian-install" }.start()
                    }) { Text("Download and install") }
                },
                dismissButton = { TextButton(onClick = { updateDialog = null }) { Text("Not now") } }
            )
        }
        if (updateStatus != null) {
            AlertDialog(
                onDismissRequest = { updateStatus = null },
                title = { Text("Update") },
                text = { Text(updateStatus ?: "") },
                confirmButton = { TextButton(onClick = { updateStatus = null }) { Text("Close") } }
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun EventDetail(
        event: MeridianEvent,
        now: Long,
        onEdit: () -> Unit,
        onClose: () -> Unit,
        onDelete: () -> Unit
    ) {
        val occ = event.nextOccurrence(now)
        ModalBottomSheet(onDismissRequest = onClose) {
            Column(Modifier.fillMaxWidth().padding(20.dp).verticalScroll(rememberScrollState())) {
                Text(event.title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                Text(event.formattedDate(occ), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${formatRemaining(occ - now)} remaining · ${event.category.label} · Importance ${event.importance}/5",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (event.repeat != RepeatRule.NONE) {
                    Text("Repeats ${event.repeat.label.lowercase()}", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (event.notes.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(event.notes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Button(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = onDelete) { Text("Delete") }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    override fun onDestroy() {
        app.tts.stop()
        super.onDestroy()
    }
}
