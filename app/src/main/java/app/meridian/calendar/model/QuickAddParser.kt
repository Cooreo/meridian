package app.meridian.calendar.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.regex.Pattern

/**
 * Parses a single line of natural text into a tentative event ("Dentist tomorrow 15:00",
 * "Call mom next Friday at 10am", "Standup in 2 hours"). Never saves on its own:
 * the UI shows the parsed preview and lets the user edit before saving.
 */
object QuickAddParser {
    data class Draft(val event: MeridianEvent, val summary: String)

    private val isoDate = Pattern.compile("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val relative = Pattern.compile(
        """\bin\s+(\d+)\s+(second|minute|hour|day|week|month|year)s?\b""", Pattern.CASE_INSENSITIVE
    )
    private val time24 = Pattern.compile("""\b(\d{1,2}):(\d{2})\b""")
    private val time12 = Pattern.compile("""\b(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""", Pattern.CASE_INSENSITIVE)
    private val weekdays = listOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")

    fun parse(input: String, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): Draft? {
        val raw = input.trim()
        if (raw.length < 3) return null
        val lower = raw.lowercase(Locale.getDefault())
        var working = raw
        val baseNow = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        var date: LocalDate? = null
        var time: LocalTime? = null
        var defaultTime: LocalTime? = null

        val iso = isoDate.matcher(lower)
        if (iso.find()) {
            date = LocalDate.of(iso.group(1).toInt(), iso.group(2).toInt(), iso.group(3).toInt())
            working = removeSpan(working, iso.start(), iso.end())
        }
        val t12 = time12.matcher(lower)
        if (t12.find()) {
            var hour = t12.group(1).toInt()
            val minute = t12.group(2)?.toInt() ?: 0
            val pm = t12.group(3).equals("pm", ignoreCase = true)
            if (hour in 1..12) {
                hour = when {
                    pm && hour != 12 -> hour + 12
                    !pm && hour == 12 -> 0
                    else -> hour
                }
                time = LocalTime.of(hour, minute.coerceIn(0, 59))
                working = removeSpan(working, t12.start(), t12.end())
            }
        }
        if (time == null) {
            val t24 = time24.matcher(lower)
            if (t24.find()) {
                val hour = t24.group(1).toInt()
                val minute = t24.group(2).toInt()
                if (hour in 0..23 && minute in 0..59) {
                    time = LocalTime.of(hour, minute)
                    working = removeSpan(working, t24.start(), t24.end())
                }
            }
        }
        val rel = relative.matcher(lower)
        if (rel.find() && date == null) {
            val amount = rel.group(1).toLong().coerceAtMost(100_000)
            val unit = when (rel.group(2)) {
                "second" -> ChronoUnit.SECONDS
                "minute" -> ChronoUnit.MINUTES
                "hour" -> ChronoUnit.HOURS
                "day" -> ChronoUnit.DAYS
                "week" -> ChronoUnit.WEEKS
                "month" -> ChronoUnit.MONTHS
                else -> ChronoUnit.YEARS
            }
            val target = baseNow.plus(amount, unit)
            date = target.toLocalDate()
            if (time == null) {
                time = if (unit == ChronoUnit.SECONDS || unit == ChronoUnit.MINUTES || unit == ChronoUnit.HOURS)
                    target.toLocalTime().truncatedTo(ChronoUnit.MINUTES) else LocalTime.of(9, 0)
            }
            working = removeSpan(working, rel.start(), rel.end())
        }
        if (date == null) {
            when {
                Regex("""\btomorrow\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate().plusDays(1)
                    defaultTime = LocalTime.of(9, 0)
                    working = Pattern.compile("""\btomorrow\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                Regex("""\btonight\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate()
                    defaultTime = LocalTime.of(20, 0)
                    working = Pattern.compile("""\btonight\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                Regex("""\btoday\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate()
                    defaultTime = baseNow.toLocalTime().plusHours(1).truncatedTo(ChronoUnit.HOURS)
                    working = Pattern.compile("""\btoday\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                Regex("""\bnext\s+week\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate().plusWeeks(1)
                    defaultTime = LocalTime.of(9, 0)
                    working = Pattern.compile("""\bnext\s+week\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                Regex("""\bnext\s+month\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate().plusMonths(1)
                    defaultTime = LocalTime.of(9, 0)
                    working = Pattern.compile("""\bnext\s+month\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                Regex("""\bnext\s+year\b""").containsMatchIn(lower) -> {
                    date = baseNow.toLocalDate().plusYears(1)
                    defaultTime = LocalTime.of(9, 0)
                    working = Pattern.compile("""\bnext\s+year\b""", Pattern.CASE_INSENSITIVE)
                        .matcher(working).replaceFirst("").trim()
                }
                else -> {
                    for (day in weekdays) {
                        val pattern = Pattern.compile("""\b(?:next\s+)?$day\b""", Pattern.CASE_INSENSITIVE)
                        val m = pattern.matcher(lower)
                        if (m.find()) {
                            val targetDay = java.time.DayOfWeek.valueOf(day.uppercase(Locale.getDefault()))
                            var candidate = baseNow.toLocalDate()
                            while (candidate.dayOfWeek != targetDay || !candidate.isAfter(baseNow.toLocalDate())) {
                                candidate = candidate.plusDays(1)
                            }
                            date = candidate
                            defaultTime = LocalTime.of(9, 0)
                            working = pattern.matcher(working).replaceFirst("").trim()
                            break
                        }
                    }
                }
            }
        }
        val resolvedDate = date ?: baseNow.toLocalDate().plusDays(1)
        val resolvedTime = time ?: defaultTime ?: LocalTime.of(9, 0)
        val zdt = ZonedDateTime.of(resolvedDate, resolvedTime, zone)
        val title = working
            .replace(Regex("""(?i)\b(?:at|on|due)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ',', '.', ';', ':', '-')
        if (title.length < 2) return null
        val category = guessCategory(title)
        val importance = if (category == Category.MILESTONE || title.contains("deadline", true)) 5 else 3
        val event = MeridianEvent(
            title = title.replaceFirstChar { it.uppercase(Locale.getDefault()) },
            startEpochMs = zdt.toInstant().toEpochMilli(),
            timeZoneId = zone.id,
            category = category,
            importance = importance,
            notes = "Added from quick text"
        )
        return Draft(event, "${event.title} · ${event.formattedDate(event.startEpochMs)}")
    }

    /** Blank the matched span without shifting indices used by later patterns. */
    private fun removeSpan(text: String, start: Int, end: Int): String =
        text.take(start) + " ".repeat((end - start).coerceAtLeast(0)) + text.drop(end)

    private fun guessCategory(title: String): Category {
        val t = title.lowercase(Locale.getDefault())
        return when {
            Regex("""\b(dentist|doctor|hospital|pharmacy|medicine|therapy|gym|health)\b""").containsMatchIn(t) -> Category.HEALTH
            Regex("""\b(flight|train|airport|hotel|trip|travel|vacation|boarding)\b""").containsMatchIn(t) -> Category.TRAVEL
            Regex("""\b(rent|tax|bank|invoice|pay|payment|salary|budget|bill)\b""").containsMatchIn(t) -> Category.FINANCE
            Regex("""\b(wedding|launch|graduation|birthday|anniversary|milestone)\b""").containsMatchIn(t) -> Category.MILESTONE
            Regex("""\b(meeting|standup|deadline|client|work|project|interview|presentation|call|board|review)\b""").containsMatchIn(t) -> Category.WORK
            Regex("""\b(dinner|lunch|coffee|party|friends|family|date)\b""").containsMatchIn(t) -> Category.PERSONAL
            else -> Category.OTHER
        }
    }
}
