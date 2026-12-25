package app.meridian.calendar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.meridian.calendar.R
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formatRemainingCompact
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.nextOccurrence
import java.io.File
import java.io.FileOutputStream

/** Renders an event as a shareable near-black / amber countdown card. */
object ShareCard {
    fun render(context: Context, event: MeridianEvent, now: Long = System.currentTimeMillis()): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#08090C"))

        val display = ResourcesCompat.getFont(context, R.font.display_bold) ?: Typeface.DEFAULT_BOLD
        val body = ResourcesCompat.getFont(context, R.font.body_regular) ?: Typeface.DEFAULT
        val mono = ResourcesCompat.getFont(context, R.font.mono_medium) ?: Typeface.MONOSPACE

        // Ambient horizon glow and orbital rings.
        c.drawPaint(Paint().apply {
            shader = RadialGradient(w / 2f, 420f, 10f, w / 2f, 420f, 700f,
                longArrayOf(Color.parseColor("#2A1B0B").toLong(), Color.TRANSPARENT.toLong()), floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP)
        })
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#33E9A24B")
        }
        listOf(180f, 270f, 360f, 450f).forEach { r ->
            c.drawCircle(w / 2f, 420f, r, ringPaint)
        }
        c.drawCircle(w / 2f, 420f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E9A24B")
        })

        fun textPaint(font: Typeface, size: Float, color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = font
            textSize = size
            this.color = color
        }
        val ivory = Color.parseColor("#F3EFE6")
        val muted = Color.parseColor("#9D988E")
        val amber = Color.parseColor("#E9A24B")

        c.drawText("MERIDIAN  ·  EVENT HORIZON", 90f, 120f, textPaint(body, 26f, amber))
        val occ = event.nextOccurrence(now)
        val remaining = formatRemainingCompact(occ - now)
        val countPaint = textPaint(mono, 108f, ivory).apply {
            shader = LinearGradient(90f, 0f, w - 90f, 0f,
                intArrayOf(amber, Color.parseColor("#FFC97A")), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawText(remaining, 90f, 1080f, countPaint)
        c.drawText("REMAINING", 90f, 1135f, textPaint(body, 24f, muted))

        // Event title wrapped to two lines.
        val titlePaint = textPaint(display, 74f, ivory)
        var line = ""
        var y = 900f
        event.title.forEach { ch ->
            val test = line + ch
            if (titlePaint.measureText(test) > w - 180f) {
                c.drawText(line.trim(), 90f, y, titlePaint)
                y += 88f
                line = ch.toString()
            } else line = test
        }
        if (line.isNotBlank()) c.drawText(line.trim(), 90f, y.coerceAtMost(900f + 88f), titlePaint)

        c.drawText(event.formattedDate(occ), 90f, 1220f, textPaint(body, 30f, muted))
        c.drawText("${event.category.label.uppercase()}  ·  IMPORTANCE ${event.importance}/5",
            90f, 1270f, textPaint(body, 24f, amber))
        return bmp
    }

    /** Writes the card to cache and returns a content URI suitable for ACTION_SEND. */
    fun shareUri(context: Context, event: MeridianEvent, now: Long = System.currentTimeMillis()): android.net.Uri {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "meridian-${event.id.take(8)}.png")
        FileOutputStream(file).use { out ->
            render(context, event, now).compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
