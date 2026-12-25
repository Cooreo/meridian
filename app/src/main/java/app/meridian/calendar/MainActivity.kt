package app.meridian.calendar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.data.ThemeMode
import app.meridian.calendar.model.Category
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.RepeatRule
import app.meridian.calendar.model.formatRemaining
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.reminders.ReminderScheduler
import app.meridian.calendar.ui.BlobOverlay
import app.meridian.calendar.ui.EventEditor
import app.meridian.calendar.ui.FillingBar
import app.meridian.calendar.ui.HorizonFieldLabel
import app.meridian.calendar.ui.ListView
import app.meridian.calendar.ui.MeridianColors
import app.meridian.calendar.ui.MeridianShapes
import app.meridian.calendar.ui.MeridianTheme
import app.meridian.calendar.ui.MeridianType
import app.meridian.calendar.ui.MonthView
import app.meridian.calendar.ui.OrbitView
import app.meridian.calendar.ui.SectionHeading
import app.meridian.calendar.ui.SettingsPanel
import app.meridian.calendar.ui.ShareCard
import app.meridian.calendar.ui.rememberAmplitude
import app.meridian.calendar.ui.rememberMotionMs
import app.meridian.calendar.ui.rememberNowTick
import app.meridian.calendar.updates.UpdateChecker
import app.meridian.calendar.updates.UpdateInfo
import app.meridian.calendar.voice.VoiceLine
import app.meridian.calendar.voice.VoiceLines
import app.meridian.calendar.widget.NextEventWidget
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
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
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var compactMotion by mutableStateOf(false)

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
        if (granted) ReminderScheduler.rescheduleAll(this@MainActivity)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        themeMode = app.settings.themeMode
        compactMotion = app.settings.compactMotion
        notificationGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        // Onboarding explains permissions before requesting them (predictable first launch).
        if (notificationGranted && app.settings.onboardingDone && Build.VERSION.SDK_INT >= 33) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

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

        Thread {
            val found = runCatching { UpdateChecker.latestAvailable() }.getOrNull()
            if (found != null) {
                val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
                if (found.versionCode > current) runOnUiThread { updateInfo = found }
            }
        }.apply { isDaemon = true; name = "meridian-update-check" }.start()

        setContent {
            val dark = app.settings.themeMode == ThemeMode.DARK ||
                (app.settings.themeMode == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme())
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = !dark
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = !dark
            }
            MeridianTheme(themeMode = themeMode) {
                MeridianScreen(
                    initialEventId = intent?.getStringExtra("event_id"),
                    onThemeChanged = { themeMode = it },
                    onMotionChanged = { compactMotion = it }
                )
            }
        }
    }

    private fun toast(message: String) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun MeridianScreen(
        initialEventId: String?,
        onThemeChanged: (ThemeMode) -> Unit,
        onMotionChanged: (Boolean) -> Unit
    ) {
        val events by app.events.events.collectAsState()
        val settings = remember { app.settings }
        val now = rememberNowTick()
        val motionMs = rememberMotionMs(compactMotion)
        val haptics = LocalHapticFeedback.current
        val context = LocalContext.current
        val snackbar = remember { SnackbarHostState() }

        var view by remember { mutableStateOf(View.ORBIT) }
        var searchOpen by remember { mutableStateOf(false) }
        var query by remember { mutableStateOf("") }
        var categoryFilters by remember { mutableStateOf(emptySet<Category>()) }
        var editing by remember { mutableStateOf<MeridianEvent?>(null) }
        var editorOpen by remember { mutableStateOf(false) }
        var settingsOpen by remember { mutableStateOf(false) }
        var onboardingOpen by remember { mutableStateOf(!settings.onboardingDone) }
        var clusterEvents by remember { mutableStateOf<List<MeridianEvent>?>(null) }
        var selectedEvent by remember { mutableStateOf<MeridianEvent?>(null) }
        var daySheet by remember { mutableStateOf<Pair<LocalDate, List<Pair<MeridianEvent, Long>>>?>(null) }
        var updateDialog by remember { mutableStateOf<UpdateInfo?>(null) }
        var updateStatus by remember { mutableStateOf<String?>(null) }
        var showUpdateBanner by remember { mutableStateOf(updateInfo) }
        var dismissedUpdate by remember { mutableStateOf<Int?>(null) }
        var completedEvent by remember { mutableStateOf<Pair<MeridianEvent, Long>?>(null) }
        var undo by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

        LaunchedEffect(initialEventId) {
            if (initialEventId != null) selectedEvent = app.events.get(initialEventId)
        }
        LaunchedEffect(updateInfo) {
            if (updateInfo != null && dismissedUpdate != updateInfo?.versionCode) showUpdateBanner = updateInfo
        }
        LaunchedEffect(undo) {
            val action = undo ?: return@LaunchedEffect
            val result = snackbar.showSnackbar(action.first, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) action.second()
            undo = null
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
        fun remove(event: MeridianEvent, withUndo: Boolean = true) {
            app.events.delete(event.id)
            if (settings.pinnedEventId == event.id) settings.pinnedEventId = null
            ReminderScheduler.rescheduleAll(this)
            NextEventWidget.refresh(this)
            editorOpen = false
            editing = null
            selectedEvent = null
            if (withUndo) undo = "Event deleted" to {
                app.events.add(event)
                ReminderScheduler.rescheduleAll(this)
                NextEventWidget.refresh(this)
            }
        }
        fun complete(event: MeridianEvent, occurrence: Long) {
            val replacement = if (event.repeat == RepeatRule.NONE) {
                app.events.delete(event.id)
                null
            } else {
                val nextOcc = event.copy(startEpochMs = occurrence + 1_000L).nextOccurrence(occurrence + 1_000L)
                val updated = event.copy(startEpochMs = nextOcc)
                app.events.update(updated)
                updated
            }
            if (settings.pinnedEventId == event.id && replacement == null) settings.pinnedEventId = null
            ReminderScheduler.rescheduleAll(this)
            NextEventWidget.refresh(this)
            undo = "Event completed" to {
                if (replacement == null) app.events.add(event) else app.events.update(event)
                ReminderScheduler.rescheduleAll(this)
                NextEventWidget.refresh(this)
            }
        }
        fun duplicate(event: MeridianEvent) {
            val copy = event.copy(
                id = java.util.UUID.randomUUID().toString(),
                title = "${event.title} (copy)",
                startEpochMs = event.startEpochMs + 86_400_000L,
                createdAtEpochMs = System.currentTimeMillis(),
                dismissedAtEpochMs = null
            )
            app.events.add(copy)
            ReminderScheduler.rescheduleAll(this)
            NextEventWidget.refresh(this)
            selectedEvent = null
            undo = "Event duplicated" to { app.events.delete(copy.id) }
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
        val pinned = remember(events, settings.pinnedEventId, now) {
            settings.pinnedEventId?.let { id -> events.firstOrNull { it.id == id } }
        }
        val focus = pinned?.let { it to it.nextOccurrence(now) } ?: next

        LaunchedEffect(now, next) {
            val current = next
            if (current != null && current.second <= now && now - current.second < 3_000L) {
                completedEvent = current
            } else if (completedEvent != null && now - completedEvent!!.second >= 3_000L) {
                completedEvent = null
            }
        }
        BackHandler(enabled = editorOpen || settingsOpen || onboardingOpen || clusterEvents != null ||
            selectedEvent != null || daySheet != null || searchOpen) {
            when {
                onboardingOpen -> onboardingOpen = false
                editorOpen -> editorOpen = false
                settingsOpen -> settingsOpen = false
                clusterEvents != null -> clusterEvents = null
                daySheet != null -> daySheet = null
                selectedEvent != null -> selectedEvent = null
                searchOpen -> { searchOpen = false; query = "" }
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.width(10.dp).height(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MeridianColors.Amber)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("MERIDIAN", style = MeridianType.Title.copy(
                                color = MaterialTheme.colorScheme.onBackground, letterSpacing = 2.2.sp))
                            val hour = ZonedDateTime.now().hour
                            val greeting = when { hour < 12 -> "Good morning"; hour < 18 -> "Good afternoon"; else -> "Good evening" }
                            Text("$greeting, ${settings.addressName}", style = MeridianType.Caption.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                        IconButton(onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            app.tts.stop()
                            val line = VoiceLines.forLaunch(now, next?.first, settings)
                            pendingLine = line
                            if (!settings.voiceMuted) {
                                app.tts.play(line, onAmplitude = { amplitude = it }, onFinish = { amplitude = 0f })
                            }
                        }) { Text("Voice", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) }
                        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); searchOpen = !searchOpen }) {
                            Text("Search", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); settingsOpen = true }) {
                            Text("Settings", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                    }
                }
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { openEditor(null) },
                    containerColor = MeridianColors.Amber,
                    contentColor = MeridianColors.Void,
                    shape = MeridianShapes.chip
                ) { Text("+", style = MeridianType.Headline.copy(color = MeridianColors.Void)) }
            }
        ) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                val wide = maxWidth >= 840.dp
                if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.width(340.dp).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.surface)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            HorizonFieldLabel("EVENT HORIZON")
                            FocusBar(focus, completedEvent, now, pinned != null,
                                onOpen = { selectedEvent = it }, onEmpty = { openEditor(null) })
                            Spacer(Modifier.height(18.dp))
                            ViewSwitcher(view, motionMs) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); view = it }
                            FilterBar(searchOpen, query, categoryFilters,
                                onQuery = { query = it },
                                onToggleCategory = { c ->
                                    categoryFilters = if (c in categoryFilters) categoryFilters - c else categoryFilters + c
                                },
                                onClear = { categoryFilters = emptySet() })
                            Spacer(Modifier.height(16.dp))
                            Text("${filtered.size} events on this device",
                                style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                        }
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            HorizonContent(view, filtered, now, motionMs,
                                onSelect = { selectedEvent = it },
                                onCluster = { clusterEvents = it },
                                onOpen = { selectedEvent = it },
                                onComplete = { e -> complete(e, e.nextOccurrence(now)) },
                                onDelete = { remove(it) },
                                onDaySelected = { date, list -> daySheet = date to list })
                            UpdateBanner(showUpdateBanner, dismissedUpdate,
                                onOpen = { updateDialog = showUpdateBanner },
                                onDismiss = { dismissedUpdate = showUpdateBanner?.versionCode; showUpdateBanner = null })
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        FocusBar(focus, completedEvent, now, pinned != null,
                            onOpen = { selectedEvent = it }, onEmpty = { openEditor(null) })
                        UpdateBanner(showUpdateBanner, dismissedUpdate,
                            onOpen = { updateDialog = showUpdateBanner },
                            onDismiss = { dismissedUpdate = showUpdateBanner?.versionCode; showUpdateBanner = null })
                        FilterBar(searchOpen, query, categoryFilters,
                            onQuery = { query = it },
                            onToggleCategory = { c ->
                                categoryFilters = if (c in categoryFilters) categoryFilters - c else categoryFilters + c
                            },
                            onClear = { categoryFilters = emptySet() })
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ViewSwitcher(view, motionMs) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); view = it }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            HorizonContent(view, filtered, now, motionMs,
                                onSelect = { selectedEvent = it },
                                onCluster = { clusterEvents = it },
                                onOpen = { selectedEvent = it },
                                onComplete = { e -> complete(e, e.nextOccurrence(now)) },
                                onDelete = { remove(it) },
                                onDaySelected = { date, list -> daySheet = date to list })
                        }
                    }
                }
            }
        }

        pendingLine?.let { line ->
            BlobOverlay(line = line, amplitude = rememberAmplitude(amplitude),
                onDismiss = { app.tts.stop(); amplitude = 0f; pendingLine = null })
        }

        selectedEvent?.let { event ->
            EventDetail(event, now, isPinned = settings.pinnedEventId == event.id,
                onEdit = { openEditor(event) },
                onClose = { selectedEvent = null },
                onDelete = { remove(event) },
                onPin = {
                    settings.pinnedEventId = if (settings.pinnedEventId == event.id) null else event.id
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDuplicate = { duplicate(event) },
                onShare = {
                    runCatching {
                        val uri: Uri = ShareCard.shareUri(context, event, now)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, "${event.title} — Meridian countdown")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(send, "Share countdown"))
                    }.onFailure { toast("Could not share: ${it.message}") }
                })
        }

        daySheet?.let { (date, list) ->
            ModalBottomSheet(onDismissRequest = { daySheet = null }) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Text(date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())).uppercase(),
                        style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
                    Text("${date.dayOfMonth} ${date.month.name.lowercase().replaceFirstChar { it.uppercase() }}",
                        style = MeridianType.Headline)
                    Spacer(Modifier.height(14.dp))
                    if (list.isEmpty()) {
                        Text("Nothing scheduled for this day.", style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    } else {
                        list.forEach { (event, occ) ->
                            FillingBar(event, now, occ, rounded = true, modifier = Modifier.padding(bottom = 8.dp),
                                onOpen = { daySheet = null; selectedEvent = event })
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = {
                        daySheet = null
                        openEditor(null)
                    }, modifier = Modifier.fillMaxWidth()) { Text("Add event") }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        clusterEvents?.let { group ->
            AlertDialog(
                onDismissRequest = { clusterEvents = null },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("${group.size} events in this sector", style = MeridianType.Title) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        group.forEach { e ->
                            Row(Modifier.fillMaxWidth().clickable {
                                clusterEvents = null
                                selectedEvent = e
                            }.padding(vertical = 10.dp)) {
                                Column {
                                    Text(e.title, style = MeridianType.BodyMedium)
                                    Text(e.formattedDate(e.nextOccurrence(now)),
                                        style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { clusterEvents = null }) { Text("Close") } }
            )
        }

        if (editorOpen) {
            ModalBottomSheet(
                onDismissRequest = { editorOpen = false },
                containerColor = MaterialTheme.colorScheme.background
            ) {
                EventEditor(
                    initial = editing, now = now, templates = settings.templates,
                    onSave = ::save, onDelete = { remove(it, withUndo = false) },
                    onSaveTemplate = { tpl ->
                        settings.templates = settings.templates.filterNot { it.title == tpl.title } + tpl
                        toast("Template saved: ${tpl.title}")
                    },
                    onDismiss = { editorOpen = false }
                )
            }
        }
        if (settingsOpen) {
            ModalBottomSheet(
                onDismissRequest = { settingsOpen = false },
                containerColor = MaterialTheme.colorScheme.background
            ) {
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
                                val current = packageManager.getPackageInfo(packageName, 0).longVersionCode
                                when {
                                    result == null -> updateStatus = "No update available at this time."
                                    result.versionCode <= current -> updateStatus = "Meridian is up to date."
                                    else -> updateDialog = result
                                }
                            }
                        }.apply { isDaemon = true }.start()
                    },
                    onThemeChanged = onThemeChanged,
                    onMotionChanged = onMotionChanged,
                    onDismiss = { settingsOpen = false }
                )
            }
        }
        if (onboardingOpen) {
            ModalBottomSheet(
                onDismissRequest = { onboardingOpen = false; settings.onboardingDone = true },
                containerColor = MaterialTheme.colorScheme.background
            ) {
                OnboardingSheet(
                    onContinue = {
                        settings.onboardingDone = true
                        onboardingOpen = false
                        if (Build.VERSION.SDK_INT >= 33 && !notificationGranted) {
                            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (Build.VERSION.SDK_INT >= 31) {
                            val am = getSystemService(android.app.AlarmManager::class.java)
                            if (!am.canScheduleExactAlarms()) runCatching {
                                startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                            }
                        }
                        ReminderScheduler.rescheduleAll(this@MainActivity)
                    },
                    onExactAlarms = {
                        if (Build.VERSION.SDK_INT >= 31) runCatching {
                            startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                        }
                    }
                )
            }
        }
        updateDialog?.let { info ->
            AlertDialog(
                onDismissRequest = { updateDialog = null },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Update available", style = MeridianType.Title) },
                text = {
                    Text("Version ${info.versionCode} (${info.fileName}, ${info.sizeBytes / 1024 / 1024} MB) is available. " +
                        "Export a backup from Settings before updating. The download will be " +
                        "verified for package name, signature and version before installation.",
                        style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurface))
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
                                    if (!check.ok) updateStatus = check.reason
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
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Update", style = MeridianType.Title) },
                text = { Text(updateStatus ?: "", style = MeridianType.Body) },
                confirmButton = { TextButton(onClick = { updateStatus = null }) { Text("Close") } }
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun EventDetail(
        event: MeridianEvent,
        now: Long,
        isPinned: Boolean,
        onEdit: () -> Unit,
        onClose: () -> Unit,
        onDelete: () -> Unit,
        onPin: () -> Unit,
        onDuplicate: () -> Unit,
        onShare: () -> Unit
    ) {
        val occ = event.nextOccurrence(now)
        ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp)) {
                Text(event.category.label.uppercase() + if (isPinned) "  ·  PINNED" else "",
                    style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
                Spacer(Modifier.height(6.dp))
                Text(event.title, style = MeridianType.Headline)
                Spacer(Modifier.height(10.dp))
                Text(event.formattedDate(occ), style = MeridianType.BodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                Text("${formatRemaining(occ - now)} remaining · Importance ${event.importance}/5",
                    style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                if (event.repeat != RepeatRule.NONE) {
                    Text("Repeats ${event.repeat.label.lowercase()}",
                        style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
                if (event.reminderSeconds.isNotEmpty()) {
                    Text("${event.reminderSeconds.size} reminder(s) set",
                        style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
                if (event.notes.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(event.notes, style = MeridianType.Body)
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onEdit, modifier = Modifier.weight(1f)) { Text("Edit") }
                    OutlinedButton(onClick = onPin) { Text(if (isPinned) "Unpin" else "Pin") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDuplicate, modifier = Modifier.weight(1f)) { Text("Duplicate", fontSize = 12.sp) }
                    OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Share card", fontSize = 12.sp) }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = onDelete) {
                    Text("Delete event", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.error))
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun FocusBar(
    focus: Pair<MeridianEvent, Long>?,
    completedEvent: Pair<MeridianEvent, Long>?,
    now: Long,
    isPinned: Boolean,
    onOpen: (MeridianEvent) -> Unit,
    onEmpty: () -> Unit
) {
    val shown = completedEvent ?: focus
    if (shown != null) {
        FillingBar(event = shown.first, now = now, occurrence = shown.second,
            pinned = isPinned && shown == focus, onOpen = { onOpen(shown.first) })
    } else {
        Box(
            Modifier.fillMaxWidth().height(62.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onEmpty() },
            contentAlignment = Alignment.CenterStart
        ) {
            Text("No upcoming events — select + to schedule",
                modifier = Modifier.padding(horizontal = 18.dp),
                style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}

@Composable
private fun ViewSwitcher(view: View, motionMs: Int, onChange: (View) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MeridianShapes.chip)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        View.values().forEach { v ->
            val label = when (v) { View.ORBIT -> "Orbit"; View.LIST -> "List"; View.MONTH -> "Month" }
            val selected = view == v
            Box(
                Modifier.weight(1f)
                    .clip(MeridianShapes.chip)
                    .background(if (selected) MeridianColors.Amber else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onChange(v) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, style = MeridianType.Caption.copy(
                    color = if (selected) MeridianColors.Void else MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = 0.6.sp))
            }
        }
    }
}

@Composable
private fun FilterBar(
    active: Boolean,
    query: String,
    filters: Set<Category>,
    onQuery: (String) -> Unit,
    onToggleCategory: (Category) -> Unit,
    onClear: () -> Unit
) {
    if (!active && filters.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        OutlinedTextField(
            value = query, onValueChange = onQuery,
            placeholder = { Text("Search events and notes", style = MeridianType.Caption) },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Category.values().forEach { c ->
                FilterChip(selected = c in filters, onClick = { onToggleCategory(c) },
                    label = { Text(c.label, style = MeridianType.Caption) })
            }
            if (filters.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("Clear", style = MeridianType.Caption) }
            }
        }
    }
}

@Composable
private fun HorizonContent(
    view: View,
    events: List<MeridianEvent>,
    now: Long,
    motionMs: Int,
    onSelect: (MeridianEvent) -> Unit,
    onCluster: (List<MeridianEvent>) -> Unit,
    onOpen: (MeridianEvent) -> Unit,
    onComplete: (MeridianEvent) -> Unit,
    onDelete: (MeridianEvent) -> Unit,
    onDaySelected: (LocalDate, List<Pair<MeridianEvent, Long>>) -> Unit
) {
    AnimatedContent(
        targetState = view,
        transitionSpec = {
            fadeIn(animationSpec = tween(if (motionMs == 0) 0 else motionMs)) togetherWith
                fadeOut(animationSpec = tween(if (motionMs == 0) 0 else motionMs))
        },
        label = "view"
    ) { current ->
        when (current) {
            View.ORBIT -> OrbitView(events, now, onSelect = onSelect, onCluster = onCluster)
            View.LIST -> ListView(events, now, onOpen = onOpen, onComplete = onComplete, onDelete = onDelete)
            View.MONTH -> MonthView(events, now, onOpen = onOpen, onDaySelected = onDaySelected)
        }
    }
}

@Composable
private fun UpdateBanner(
    info: UpdateInfo?,
    dismissed: Int?,
    onOpen: () -> Unit,
    onDismiss: () -> Unit
) {
    if (info == null || dismissed == info.versionCode) return
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primaryContainer)
            .clickable { onOpen() }
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Update available — version ${info.versionCode}",
            style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onPrimaryContainer),
            modifier = Modifier.weight(1f))
        TextButton(onClick = onDismiss) { Text("Later", style = MeridianType.Caption) }
    }
}

@Composable
private fun OnboardingSheet(onContinue: () -> Unit, onExactAlarms: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp)) {
        Text("WELCOME TO MERIDIAN", style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
        Spacer(Modifier.height(6.dp))
        Text("Your event horizon", style = MeridianType.Headline)
        Spacer(Modifier.height(14.dp))
        Text("Time is a horizon, not a grid. Events orbit around now, growing brighter as they approach.",
            style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        Spacer(Modifier.height(18.dp))
        OnboardingRow("Notifications", "Show exact reminders for your events. You can change this later in Settings.")
        OnboardingRow("Exact alarms", "Reminders arrive on time, even when the device is idle. Grant if Android asks.")
        OnboardingRow("On-device voice", "The greeting is synthesised locally. No accounts, no analytics, no cloud.")
        Spacer(Modifier.height(20.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onExactAlarms, modifier = Modifier.fillMaxWidth()) {
            Text("Grant exact alarm permission", style = MeridianType.Caption)
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun OnboardingRow(title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(8.dp).height(8.dp).padding(top = 6.dp)
            .clip(RoundedCornerShape(50)).background(MeridianColors.Amber))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MeridianType.BodyMedium)
            Text(body, style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
        }
    }
}
