package app.meridian.calendar.data

import android.content.Context
import app.meridian.calendar.model.Category
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.RepeatRule
import app.meridian.calendar.model.nextOccurrence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** On-device JSON store. No accounts, analytics or network synchronization. */
class EventStore(context: Context) {
    private val file = File(context.filesDir, "events.json")
    private val _events = MutableStateFlow<List<MeridianEvent>>(emptyList())
    val events: StateFlow<List<MeridianEvent>> = _events.asStateFlow()
    private val listeners = mutableListOf<() -> Unit>()

    init { reload() }

    fun reload() {
        _events.value = try {
            if (!file.exists()) emptyList() else parse(JSONObject(file.readText(Charsets.UTF_8)))
        } catch (_: Exception) {
            // Preserve the damaged file for manual recovery rather than losing data.
            runCatching { File(contextFilesParent, "events.corrupt.${System.currentTimeMillis()}").writeBytes(file.readBytes()) }
            emptyList()
        }
    }

    private val contextFilesParent: File get() = file.parentFile ?: File("/")

    fun add(event: MeridianEvent): MeridianEvent {
        val saved = event.copy(id = event.id.ifBlank { UUID.randomUUID().toString() })
        _events.value = (_events.value + saved).sortedBy { it.nextOccurrence() }
        persist()
        return saved
    }

    fun update(event: MeridianEvent) {
        _events.value = _events.value.map { if (it.id == event.id) event else it }.sortedBy { it.nextOccurrence() }
        persist()
    }

    fun delete(id: String) {
        _events.value = _events.value.filterNot { it.id == id }
        persist()
    }

    fun get(id: String): MeridianEvent? = _events.value.firstOrNull { it.id == id }

    fun exportJson(): String {
        val root = JSONObject()
        root.put("format", "meridian-backup")
        root.put("schemaVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())
        val arr = JSONArray()
        _events.value.forEach { arr.put(serialize(it)) }
        root.put("events", arr)
        return root.toString(2)
    }

    /** Replaces contents with imported backup; returns number of events restored. */
    fun importJson(json: String): Int {
        val root = JSONObject(json)
        require(root.optString("format") == "meridian-backup") { "Not a Meridian backup file" }
        val arr = root.getJSONArray("events")
        val imported = ArrayList<MeridianEvent>(arr.length())
        for (i in 0 until arr.length()) {
            imported.add(deserialize(arr.getJSONObject(i)))
        }
        _events.value = imported.sortedBy { it.nextOccurrence() }
        persist()
        return imported.size
    }

    fun onChange(listener: () -> Unit) { listeners.add(listener) }
    fun notifyChange() { listeners.forEach { runCatching { it() } } }

    private fun persist() {
        val tmp = File(file.parentFile, "events.json.tmp")
        tmp.writeText(exportJson(), Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText(Charsets.UTF_8))
            tmp.delete()
        }
        notifyChange()
    }

    companion object {
        fun serialize(e: MeridianEvent): JSONObject = JSONObject().apply {
            put("id", e.id)
            put("title", e.title)
            put("startEpochMs", e.startEpochMs)
            put("timeZoneId", e.timeZoneId)
            put("category", e.category.name)
            put("importance", e.importance)
            put("notes", e.notes)
            put("repeat", e.repeat.name)
            put("reminderSeconds", JSONArray(e.reminderSeconds))
            put("createdAtEpochMs", e.createdAtEpochMs)
            if (e.dismissedAtEpochMs != null) put("dismissedAtEpochMs", e.dismissedAtEpochMs)
        }

        fun deserialize(o: JSONObject): MeridianEvent {
            val reminders = ArrayList<Int>()
            val arr = o.optJSONArray("reminderSeconds")
            if (arr != null) for (i in 0 until arr.length()) reminders.add(arr.getInt(i))
            return MeridianEvent(
                id = o.optString("id", UUID.randomUUID().toString()),
                title = o.getString("title"),
                startEpochMs = o.getLong("startEpochMs"),
                timeZoneId = o.optString("timeZoneId", "UTC"),
                category = Category.fromName(o.optString("category")),
                importance = o.optInt("importance", 3).coerceIn(1, 5),
                notes = o.optString("notes", ""),
                repeat = RepeatRule.fromName(o.optString("repeat")),
                reminderSeconds = reminders.distinct().sorted().filter { it >= 0 },
                createdAtEpochMs = o.optLong("createdAtEpochMs", System.currentTimeMillis()),
                dismissedAtEpochMs = if (o.has("dismissedAtEpochMs")) o.getLong("dismissedAtEpochMs") else null
            )
        }

        fun parse(root: JSONObject): List<MeridianEvent> {
            val arr = root.getJSONArray("events")
            val out = ArrayList<MeridianEvent>(arr.length())
            for (i in 0 until arr.length()) {
                runCatching { out.add(deserialize(arr.getJSONObject(i))) }
            }
            return out
        }
    }
}
