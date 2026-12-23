package app.woodyard.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.LineHeightSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.core.content.res.ResourcesCompat
import app.woodyard.R
import app.woodyard.data.export.CellTone
import app.woodyard.ui.theme.Brand
import app.woodyard.util.Fmt
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

/** Fonts for the PDFs. Urdu needs Noto Nastaliq Urdu, which ships with the app; without a context the system fonts are used. */
object PdfFonts {
    private var context: Context? = null
    private val cache = HashMap<Int, Typeface?>()

    fun init(c: Context) {
        context = c.applicationContext
    }

    private fun font(id: Int): Typeface? = cache.getOrPut(id) {
        try {
            context?.let { ResourcesCompat.getFont(it, id) }
        } catch (_: Exception) {
            null
        }
    }

    fun latin(bold: Boolean): Typeface =
        font(if (bold) R.font.plus_jakarta_sans_bold else R.font.plus_jakarta_sans_regular)
            ?: if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT

    fun urdu(bold: Boolean): Typeface =
        font(if (bold) R.font.noto_nastaliq_urdu_semibold else R.font.noto_nastaliq_urdu_regular)
            ?: if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
}

internal object PdfColors {
    const val INK = Brand.Ink.toInt()
    const val MUTED = Brand.Muted.toInt()
    const val RULE = Brand.Rule.toInt()
    const val GREEN = Brand.Green.toInt()
    const val GREEN_DARK = Brand.GreenDark.toInt()
    const val GREEN_SOFT = Brand.GreenSoft.toInt()
    const val GREEN_BAND = Brand.GreenBand.toInt()
    const val RED = Brand.Red.toInt()
    const val RED_SOFT = Brand.RedSoft.toInt()
    const val SOFT = 0xFFF8FAFC.toInt()
    const val BAND = 0xFFEEF1F5.toInt()
}

internal enum class Edge { Start, End, Center }

/** Paints, text layout and small drawing helpers shared by both looks. [urdu] flips everything right to left. */
internal class PdfInk(val urdu: Boolean) {
    /**
     * PDF text is set in points, so letter widths must not be rounded to whole units: without these flags
     * words run together and letters sit unevenly.
     */
    private fun textPaint() = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
        .apply { hinting = Paint.HINTING_OFF }

    fun paint(size: Float, bold: Boolean = false, color: Int = PdfColors.INK): TextPaint =
        textPaint().apply {
            textSize = size
            typeface = if (urdu) PdfFonts.urdu(bold) else PdfFonts.latin(bold)
            this.color = color
        }

    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun stroke(color: Int, width: Float = 1f) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = width }

    /**
     * Nastaliq asks for lines two and a half times the text size, which leaves big empty bands in a table.
     * Each Urdu line is as tall as its own letters need (tall strokes such as \u06AF reach far higher than
     * most), and never shorter than a minimum that keeps rows even.
     */
    private fun fittedLines(paint: TextPaint) = LineHeightSpan { text, start, end, _, _, fm ->
        val letters = Rect()
        val line = text.substring(start, end).trimEnd()
        paint.getTextBounds(line, 0, line.length, letters)
        fm.ascent = -ceil(maxOf(paint.textSize * 1.1f, -letters.top + 1f)).toInt()
        fm.descent = ceil(maxOf(paint.textSize * 0.45f, letters.bottom + 1f)).toInt()
        fm.top = fm.ascent
        fm.bottom = fm.descent
    }

    fun layout(value: CharSequence, paint: TextPaint, width: Int, edge: Edge = Edge.Start, maxLines: Int? = null): StaticLayout {
        val text = if (urdu) SpannableString(value).apply { setSpan(fittedLines(paint), 0, length, Spannable.SPAN_INCLUSIVE_INCLUSIVE) } else value
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setIncludePad(!urdu)
            .setTextDirection(if (urdu) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setAlignment(
                when (edge) {
                    Edge.Start -> Layout.Alignment.ALIGN_NORMAL
                    Edge.End -> Layout.Alignment.ALIGN_OPPOSITE
                    Edge.Center -> Layout.Alignment.ALIGN_CENTER
                },
            )
            .apply { if (maxLines != null) setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END) }
            .build()
    }

    /** Left edge of a box drawn at [x] (measured from the start side) of [width], on a page [page] wide. */
    fun left(x: Float, width: Float, page: Int): Float = if (urdu) page - x - width else x

    fun draw(canvas: Canvas, layout: StaticLayout, x: Float, y: Float, page: Int) {
        canvas.save()
        canvas.translate(left(x, layout.width.toFloat(), page), y)
        layout.draw(canvas)
        canvas.restore()
    }

    fun rect(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, page: Int, radius: Float, paint: Paint) {
        val l = left(x, w, page)
        canvas.drawRoundRect(RectF(l, y, l + w, y + h), radius, radius, paint)
    }

    fun line(canvas: Canvas, x: Float, y: Float, w: Float, page: Int, paint: Paint) {
        val l = left(x, w, page)
        canvas.drawLine(l, y, l + w, y, paint)
    }

    /** The logo, or a green square with the business initials when none was uploaded. */
    fun mark(canvas: Canvas, x: Float, y: Float, size: Float, page: Int, logo: Bitmap?, name: String) {
        val l = left(x, size, page)
        if (logo != null) {
            val scale = size / maxOf(logo.width, logo.height)
            val w = logo.width * scale
            val h = logo.height * scale
            val dx = l + (size - w) / 2f
            val dy = y + (size - h) / 2f
            canvas.drawBitmap(logo, null, RectF(dx, dy, dx + w, dy + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRoundRect(RectF(l, y, l + size, y + size), size * 0.26f, size * 0.26f, fill(PdfColors.GREEN))
            val letters = Fmt.initials(name).ifBlank { "W" }
            val p = textPaint().apply { textSize = size * 0.38f; typeface = PdfFonts.latin(true); color = Color.WHITE }
            canvas.drawText(letters, l + (size - p.measureText(letters)) / 2f, y + size / 2f + p.textSize * 0.35f, p)
        }
    }

    /** Colour of a figure: money in green, money out red; a leading minus is always red. */
    fun toneColor(first: String, tone: CellTone): Int? {
        val text = first.trimStart('\u2066')
        return when {
            tone == CellTone.Bad -> PdfColors.RED
            tone == CellTone.Good -> if (text.startsWith("\u2212")) PdfColors.RED else PdfColors.GREEN_DARK
            tone == CellTone.Sign && text.startsWith("+") -> PdfColors.GREEN_DARK
            tone == CellTone.Sign && text.startsWith("\u2212") -> PdfColors.RED
            else -> null
        }
    }

    /**
     * A table cell: the first line in the column's style (bold and coloured for money, bold for the title column),
     * any further lines small and muted. An empty money cell shows a dash.
     */
    fun cell(value: String, tone: CellTone, titleColumn: Boolean): CharSequence {
        val text = if (value.isEmpty() && (tone == CellTone.Good || tone == CellTone.Bad)) "\u2014" else value
        val newline = text.indexOf('\n')
        val first = if (newline < 0) text else text.substring(0, newline)
        val out = SpannableString(text)
        val color = if (value.isEmpty()) PdfColors.MUTED else toneColor(first, tone)
        if (first.isNotEmpty() && (color != null || titleColumn)) {
            out.setSpan(StyleSpan(Typeface.BOLD), 0, first.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (color != null) out.setSpan(ForegroundColorSpan(color), 0, first.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (newline >= 0 && newline + 1 < text.length) {
            out.setSpan(ForegroundColorSpan(PdfColors.MUTED), newline + 1, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(RelativeSizeSpan(0.85f), newline + 1, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }
}

/** The finished document as bytes, ready to share. */
internal fun PdfDocument.toBytes(): ByteArray = ByteArrayOutputStream().use { writeTo(it); it.toByteArray() }

/** A table cell is written "Title\nDetail": the first line, and the rest if there is any. */
internal fun String.titleAndDetail(): Pair<String, String?> =
    substringBefore('\n') to substringAfter('\n', "").takeIf { it.isNotBlank() }
