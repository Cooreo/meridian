package app.meridian.calendar.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

enum class Category(val label: String, val hex: Long) {
    WORK("Work", 0xFF6FA8C7),
    PERSONAL("Personal", 0xFF8FA6BD),
    MILESTONE("Milestone", 0xFFC9A86A),
    TRAVEL("Travel", 0xFF7FB2A8),
    FINANCE("Finance", 0xFF9E97BF),
    HEALTH("Health", 0xFFB08A8A),
    OTHER("Other", 0xFF7C8BA0);

    companion object {
        fun fromName(name: String?): Category = values().firstOrNull { it.name == name } ?: OTHER
    }
}

enum class RepeatRule(val label: String) {
    NONE("Does not repeat"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly");

    companion object {
        fun fromName(name: String?): RepeatRule = values().firstOrNull { it.name == name } ?: NONE
    }
}

data class MeridianEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val startEpochMs: Long,
    val timeZoneId: String = ZoneId.systemDefault().id,
    val category: Category = Category.WORK,
    val importance: Int = 3,
    val notes: String = "",
    val repeat: RepeatRule = RepeatRule.NONE,
    val reminderSeconds: List<Int> = listOf(3600),
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val dismissedAtEpochMs: Long? = null
) {
    init {
        require(title.isNotBlank()) { "Event title must not be blank" }
        require(importance in 1..5) { "Importance must be 1..5" }
    }

    val zone: ZoneId get() = safeZone(timeZoneId)

    companion object {
        fun fromZonedDateTime(zdt: ZonedDateTime, title: String, category: Category, importance: Int): MeridianEvent =
            MeridianEvent(
                title = title,
                startEpochMs = zdt.toInstant().toEpochMilli(),
                timeZoneId = zdt.zone.id,
                category = category,
                importance = importance
            )
    }
}

fun safeZone(id: String): ZoneId = try { ZoneId.of(id) } catch (_: Exception) { ZoneId.systemDefault() }

/** Occurrence at or after [now] (with a one-second grace for the instant of completion). */
fun MeridianEvent.nextOccurrence(now: Long = System.currentTimeMillis()): Long {
    if (repeat == RepeatRule.NONE) return startEpochMs
    val graceNow = now - 1_000L
    if (startEpochMs >= graceNow) return startEpochMs
    val startZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(startEpochMs), zone)
    val nowZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(graceNow), zone)
    val steps = when (repeat) {
        RepeatRule.DAILY -> ChronoUnit.DAYS.between(startZdt.toLocalDate(), nowZdt.toLocalDate()) + 1
        RepeatRule.WEEKLY -> ChronoUnit.WEEKS.between(startZdt.toLocalDate(), nowZdt.toLocalDate()) + 1
        RepeatRule.MONTHLY -> ChronoUnit.MONTHS.between(
            startZdt.toLocalDate().withDayOfMonth(1), nowZdt.toLocalDate().withDayOfMonth(1)) + 1
        RepeatRule.YEARLY -> ChronoUnit.YEARS.between(
            startZdt.toLocalDate().withDayOfYear(1), nowZdt.toLocalDate().withDayOfYear(1)) + 1
        RepeatRule.NONE -> 0
    }
    var candidate = advanceOccurrence(startZdt, steps.coerceAtLeast(1))
    var guard = 0
    while (candidate.toInstant().toEpochMilli() < graceNow && guard < 1000) {
        candidate = advanceOccurrence(candidate, 1)
        guard++
    }
    return candidate.toInstant().toEpochMilli()
}

private fun MeridianEvent.advanceOccurrence(zdt: ZonedDateTime, periods: Long): ZonedDateTime {
    if (periods == 0L) return zdt
    return when (repeat) {
        RepeatRule.DAILY -> zdt.plusDays(periods)
        RepeatRule.WEEKLY -> zdt.plusWeeks(periods)
        RepeatRule.MONTHLY -> {
            val target = zdt.toLocalDate().plusMonths(periods)
            val day = minOf(zdt.dayOfMonth, YearMonth.of(target.year, target.month).lengthOfMonth())
            ZonedDateTime.of(target.withDayOfMonth(day), zdt.toLocalTime(), zone)
        }
        RepeatRule.YEARLY -> {
            val year = zdt.year + periods.toInt()
            val day = minOf(zdt.dayOfMonth, YearMonth.of(year, zdt.month).lengthOfMonth())
            ZonedDateTime.of(LocalDate.of(year, zdt.month, day), zdt.toLocalTime(), zone)
        }
        RepeatRule.NONE -> zdt
    }
}

/** Previous occurrence, or creation time for non-repeating events. */
fun MeridianEvent.progressAnchor(occurrence: Long): Long {
    if (repeat == RepeatRule.NONE) return createdAtEpochMs.coerceAtMost(occurrence)
    val occZdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(occurrence), zone)
    return advanceOccurrence(occZdt, -1).toInstant().toEpochMilli().coerceAtMost(occurrence)
}

fun MeridianEvent.progress(now: Long = System.currentTimeMillis(), occurrence: Long = nextOccurrence(now)): Float {
    if (occurrence <= now) return 1f
    val anchor = progressAnchor(occurrence)
    val span = occurrence - anchor
    if (span <= 0L) return 1f
    return ((now - anchor).toDouble() / span.toDouble()).coerceIn(0.0, 1.0).toFloat()
}

fun MeridianEvent.formattedDate(occurrence: Long = nextOccurrence()): String {
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(occurrence), zone)
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())
    return "${zdt.format(date)} · ${zdt.format(time)}"
}

/** Time remaining formatted with units appropriate to the distance. */
fun formatRemaining(deltaMs: Long): String {
    if (deltaMs <= 0L) return "00:00:00"
    val totalSeconds = deltaMs / 1000L
    val years = totalSeconds / (365L * 86400L)
    val months = (totalSeconds % (365L * 86400L)) / (30L * 86400L)
    val days = totalSeconds / 86400L
    val hours = (totalSeconds % 86400L) / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        years >= 1 -> plural(years, "year") + if (months > 0) ", " + plural(months, "month") else ""
        days >= 1 -> plural(days, "day") + if (hours > 0) ", " + plural(hours, "hour") else ""
        else -> "%02d:%02d:%02d".format(hours, minutes, seconds)
    }
}

/** Compact display form used in narrow progress bars. */
fun formatRemainingCompact(deltaMs: Long): String {
    if (deltaMs <= 0L) return "00:00:00"
    val totalSeconds = deltaMs / 1000L
    val years = totalSeconds / (365L * 86400L)
    val months = (totalSeconds % (365L * 86400L)) / (30L * 86400L)
    val days = totalSeconds / 86400L
    val hours = (totalSeconds % 86400L) / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        years >= 1 -> "${years}y ${months}m"
        days >= 1 -> "${days}d ${hours}h"
        else -> "%02d:%02d:%02d".format(hours, minutes, seconds)
    }
}

/** Formal spoken phrasing for the voice assistant. */
fun formatSpokenRemaining(deltaMs: Long): String {
    if (deltaMs <= 0L) return "now"
    val totalSeconds = deltaMs / 1000L
    val years = totalSeconds / (365L * 86400L)
    val months = (totalSeconds % (365L * 86400L)) / (30L * 86400L)
    val days = totalSeconds / 86400L
    val hours = (totalSeconds % 86400L) / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        years >= 1 -> "in " + plural(years, "year") + if (months > 0) " and " + plural(months, "month") else ""
        days >= 1 -> "in " + plural(days, "day") + if (hours > 0) " and " + plural(hours, "hour") else ""
        hours >= 1 -> "in " + plural(hours, "hour") + if (minutes > 0) " and " + plural(minutes, "minute") else ""
        minutes >= 1 -> "in " + plural(minutes, "minute") + if (seconds > 0) " and " + plural(seconds, "second") else ""
        else -> "in " + plural(seconds, "second")
    }
}

fun plural(n: Long, unit: String): String = "$n $unit" + if (n == 1L) "" else "s"

fun MeridianEvent.localDateKey(occurrence: Long): String {
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(occurrence), zone)
    return "%04d-%02d-%02d".format(zdt.year, zdt.monthValue, zdt.dayOfMonth)
}

fun localDateKeyOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zone)
    return "%04d-%02d-%02d".format(zdt.year, zdt.monthValue, zdt.dayOfMonth)
}

fun dayOfWeekOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): DayOfWeek =
    ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zone).dayOfWeek

fun timeOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalTime =
    ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zone).toLocalTime()

fun dateOf(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zone).toLocalDate()

fun daysBetween(a: LocalDate, b: LocalDate): Long = ChronoUnit.DAYS.between(a, b)

fun durationLabel(seconds: Int): String = when {
    seconds < 60 -> "$seconds seconds"
    seconds % 3600 == 0 -> "${seconds / 3600} hours"
    seconds % 60 == 0 -> "${seconds / 60} minutes"
    else -> "$seconds seconds"
}

fun absDuration(ms: Long): Long = kotlin.math.abs(ms)
