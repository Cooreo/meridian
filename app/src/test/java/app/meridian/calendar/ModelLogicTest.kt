package app.meridian.calendar

import app.meridian.calendar.model.Category
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.RepeatRule
import app.meridian.calendar.model.formatRemainingCompact
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.model.progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ModelLogicTest {
    @Test
    fun tenSecondEventProgressAndFormat() {
        val start = 1_700_000_000_000L
        val event = MeridianEvent(title = "Launch", startEpochMs = start, createdAtEpochMs = start - 10_000L)
        assertEquals(0f, event.progress(start - 10_000L, start), 0.001f)
        assertEquals(0.5f, event.progress(start - 5_000L, start), 0.001f)
        assertEquals(1f, event.progress(start, start), 0.001f)
        assertEquals("00:00:10", formatRemainingCompact(10_000L))
    }

    @Test
    fun tenYearEventAndRepeatClamp() {
        val now = 1_700_000_000_000L
        val event = MeridianEvent(title = "Horizon", startEpochMs = now + 10L * 365 * 86_400_000L,
            createdAtEpochMs = now, repeat = RepeatRule.YEARLY, timeZoneId = "Europe/Warsaw")
        assertTrue(formatRemainingCompact(event.startEpochMs - now).contains("y"))
        val leap = MeridianEvent(title = "Leap", startEpochMs = ZonedDateTime.of(2024, 2, 29, 9, 0, 0, 0, ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(),
            repeat = RepeatRule.YEARLY, timeZoneId = "Europe/Warsaw")
        val occ2025 = leap.nextOccurrence(ZonedDateTime.of(2025, 3, 1, 0, 0, 0, 0, ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli())
        assertEquals(28, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(occ2025), leap.zone).dayOfMonth)
    }

    @Test
    fun categoryAndRepeatNamesRoundTrip() {
        Category.values().forEach { assertEquals(it, Category.fromName(it.name)) }
        RepeatRule.values().forEach { assertEquals(it, RepeatRule.fromName(it.name)) }
    }
}
