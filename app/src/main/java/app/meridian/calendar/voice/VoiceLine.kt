package app.meridian.calendar.voice

import app.meridian.calendar.data.SettingsStore
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formatSpokenRemaining
import app.meridian.calendar.model.nextOccurrence
import java.time.ZonedDateTime
import kotlin.math.abs

data class VoiceLine(val spoken: String, val subtitle: String)

object VoiceLines {
    /** The single line spoken on a fresh launch, with synchronized subtitle. */
    fun forLaunch(now: Long, next: MeridianEvent?, settings: SettingsStore): VoiceLine {
        val address = settings.addressName.trim().ifEmpty { "Boss" }
        if (next != null) {
            val delta = next.nextOccurrence(now) - now
            when {
                delta in 0..86_400_000L -> {
                    val body = "$address, the event ${next.title} is close to happening. ${formatSpokenRemaining(delta)}."
                    return VoiceLine(body, body)
                }
                delta in 0..7 * 86_400_000L -> {
                    val body = "$address, ${next.title} is scheduled ${formatSpokenRemaining(delta)}."
                    return VoiceLine(body, body)
                }
            }
        }
        val hour = ZonedDateTime.now().hour
        val variant = abs((now / 86_400_000L) % 3).toInt()
        val body = when {
            hour in 5..11 -> listOf(
                "Good morning, $address. How is your day, $address?",
                "Good morning, $address. Your schedule is in order.",
                "Good morning, $address. I am monitoring your calendar."
            )[variant]
            hour in 12..17 -> listOf(
                "Good afternoon, $address. How is your day, $address?",
                "Good afternoon, $address. Nothing requires your attention yet.",
                "Good afternoon, $address. Everything remains on schedule."
            )[variant]
            hour in 18..22 -> listOf(
                "Good evening, $address. The day is nearly complete.",
                "Good evening, $address. How is your day, $address?",
                "Good evening, $address. Your schedule is settled."
            )[variant]
            else -> listOf(
                "Good night, $address. I will keep watch over your calendar.",
                "The hour is late, $address. Rest well.",
                "How is your day, $address?"
            )[variant]
        }
        return VoiceLine(body, body)
    }

    /** Likely lines pre-synthesized into the cache so playback starts immediately. */
    fun predicted(address: String, nextEvents: List<MeridianEvent>, now: Long): List<VoiceLine> {
        val a = address.trim().ifEmpty { "Boss" }
        val out = mutableListOf<VoiceLine>()
        for (prefix in listOf("Good morning", "Good afternoon", "Good evening", "Good night")) {
            out += VoiceLine("$prefix, $a. How is your day, $a?", "$prefix, $a. How is your day, $a?")
            out += VoiceLine("$prefix, $a. Your schedule is in order.", "$prefix, $a. Your schedule is in order.")
        }
        for (phrase in listOf(
            "in 10 seconds", "in 30 seconds", "in 5 minutes", "in 1 hour",
            "in 3 hours", "in 1 day", "in 2 days"
        )) {
            val line = "$a, the event Meeting is close to happening. $phrase."
            out += VoiceLine(line, line)
        }
        nextEvents.take(3).forEach { event ->
            val delta = event.nextOccurrence(now) - now
            if (delta > 0 && delta <= 7 * 86_400_000L) {
                val line = "$a, the event ${event.title} is close to happening. ${formatSpokenRemaining(delta)}."
                out += VoiceLine(line, line)
            }
        }
        return out.distinctBy { it.spoken }
    }
}
