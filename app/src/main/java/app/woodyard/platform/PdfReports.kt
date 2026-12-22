package app.woodyard.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import app.woodyard.data.AuthRepository
import app.woodyard.data.UserError
import app.woodyard.data.export.CellTone
import app.woodyard.data.export.Report
import app.woodyard.data.export.TileTone
import app.woodyard.data.model.Business
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Both export screens use the selected business's own cached or remote logo, never another workspace's. */
suspend fun renderBusinessPdf(auth: AuthRepository, business: Business, report: Report): ByteArray {
    val logo = business.logoPhotoId?.let { id ->
        try {
            PhotoFiles.load(id) { auth.businessLogo(business.id, it) }
                ?: throw UserError("Could not load the business logo. Try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw UserError("Could not load the business logo. Try again.")
        }
    }
    return withContext(Dispatchers.Default) { renderPdf(report, logo) }
}

/** Compact A5 pages, selectable text, and a single small embedded image (rather than raster pages). */
internal fun renderPdf(report: Report, logoBytes: ByteArray? = null): ByteArray {
    val logo = logoBytes?.let(::pdfLogo)
    return try {
        PdfReportRenderer(report, logo).render()
    } finally {
        logo?.recycle()
    }
}

/** A 40pt mark needs only 144px even for high-density viewing. Keep aspect ratio and white paper. */
private fun pdfLogo(bytes: ByteArray): Bitmap {
    val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?: throw UserError("Could not load the business logo. Try again.")
    return try {
        val scale = minOf(1f, 144f / maxOf(source.width, source.height))
        val bitmap = Bitmap.createBitmap(
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            drawBitmap(source, null, RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        bitmap.setHasAlpha(false)
        bitmap
    } finally {
        source.recycle()
    }
}

/**
 * One look for every WoodYard PDF: a green accent bar, the business mark and name, a large title, summary tiles,
 * optional chips, then a table with a tinted header. Small A5 pages so they read well on a phone.
 */
private class PdfReportRenderer(private val report: Report, private val logo: Bitmap?) {
    private companion object {
        const val WIDTH = 420
        const val HEIGHT = 595
        const val MARGIN = 20
        const val CONTENT = WIDTH - 2 * MARGIN
        const val BOTTOM = HEIGHT - 44
        const val ACCENT = 5
        const val LOGO_SIZE = 40
        const val GAP = 8
        const val ROW_PADDING = 6
        const val CELL_INSET = 8
        const val INK = 0xFF101828.toInt()
        const val MUTED = 0xFF5B6270.toInt()
        const val RULE = 0xFFE4E7EC.toInt()
        const val GREEN = 0xFF689F38.toInt()
        const val GREEN_DARK = 0xFF3E6E22.toInt()
        const val RED = 0xFFB42318.toInt()
        const val TINT = 0xFFF3F8EC.toInt()
        const val BAND = 0xFFF2F4F7.toInt()
        val DEFAULT_WEIGHTS = listOf(15, 38, 19, 25)
    }

    private fun text(size: Float, bold: Boolean = false, color: Int = INK) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            this.color = color
        }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private val body = text(12.5f)
    private val label = text(10.5f, true, MUTED)
    private val subtitle = text(12f, color = MUTED)
    private val headerText = text(9.5f, true, MUTED)
    private val title = text(22f, true)
    private val brand = text(17f, true)
    private val footerText = text(10f, color = MUTED)
    private val chipName = text(11.5f)
    private val chipValue = text(11.5f, true, GREEN_DARK)
    private val rule = Paint().apply { color = RULE; strokeWidth = 0.8f }
    private val chipLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = RULE; style = Paint.Style.STROKE; strokeWidth = 1f }
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private val canvas get() = checkNotNull(page).canvas
    private var pageNumber = 0
    private var y = 0
    private val madeOn = LocalDate.now().format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))

    private data class Column(val x: Int, val width: Int, val right: Boolean = false)

    /** The first column holds text on the left, the others hold numbers on the right. */
    private val columns: List<Column> = run {
        val weights = report.weights.ifEmpty { DEFAULT_WEIGHTS }
        val room = CONTENT - 2 * CELL_INSET - GAP * (weights.size - 1)
        var x = MARGIN + CELL_INSET
        weights.mapIndexed { i, w ->
            val width = if (i == weights.lastIndex) MARGIN + CONTENT - CELL_INSET - x else room * w / weights.sum()
            Column(x, width, right = i > 0).also { x += width + GAP }
        }
    }
    private val introColumn = Column(MARGIN, CONTENT)

    private fun toneOf(i: Int) = report.tones.getOrElse(i) { if (i >= 2) CellTone.Sign else CellTone.Plain }

    /** First line in the column's own style, any further lines small and muted; money signs get colour. */
    private fun styled(value: String, tone: CellTone): CharSequence {
        val newline = value.indexOf('\n')
        val first = if (newline < 0) value else value.substring(0, newline)
        val out = SpannableString(value)
        val color = when {
            tone == CellTone.Good -> GREEN_DARK
            tone == CellTone.Sign && first.startsWith("+") -> GREEN_DARK
            tone == CellTone.Sign && first.startsWith("\u2212") -> RED
            else -> null
        }
        if (color != null && first.isNotEmpty()) {
            out.setSpan(ForegroundColorSpan(color), 0, first.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(StyleSpan(Typeface.BOLD), 0, first.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (newline >= 0 && newline + 1 < value.length) {
            out.setSpan(ForegroundColorSpan(MUTED), newline + 1, value.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            out.setSpan(AbsoluteSizeSpan(11), newline + 1, value.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return out
    }

    private fun layout(value: CharSequence, paint: TextPaint, column: Column, maxLines: Int? = null): StaticLayout =
        StaticLayout.Builder.obtain(value, 0, value.length, paint, column.width)
            .setTextDirection(if (column.right) TextDirectionHeuristics.LTR else TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setAlignment(if (column.right) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
            .apply { if (maxLines != null) setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END) }
            .build()

    private fun paintLayout(layout: StaticLayout, x: Int, top: Int, start: Int = 0, end: Int = layout.lineCount) {
        val first = layout.getLineTop(start)
        val last = layout.getLineTop(end)
        canvas.save()
        // Clip only overflow fragments. Text is still drawn as text, not a bitmap.
        if (start != 0 || end != layout.lineCount) {
            canvas.clipRect(x.toFloat(), top.toFloat(), (x + layout.width).toFloat(), (top + last - first).toFloat())
        }
        canvas.translate(x.toFloat(), (top - first).toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    private fun finishPage() {
        page?.let(doc::finishPage)
        page = null
    }

    private fun initials(name: String): String =
        name.split(' ', '-').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "W" }

    private fun newPage(table: Boolean) {
        finishPage()
        page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++pageNumber).create())
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), ACCENT.toFloat(), fill(GREEN))
        y = ACCENT + 16
        val nameColumn = Column(MARGIN + LOGO_SIZE + 10, CONTENT - LOGO_SIZE - 10)
        val name = layout(report.businessName, brand, nameColumn, maxLines = 2)
        val headerHeight = maxOf(name.height, LOGO_SIZE)
        if (logo != null) {
            val scale = LOGO_SIZE.toFloat() / maxOf(logo.width, logo.height)
            val w = logo.width * scale
            val h = logo.height * scale
            val left = MARGIN + (LOGO_SIZE - w) / 2f
            val top = y + (headerHeight - h) / 2f
            canvas.drawBitmap(logo, null, RectF(left, top, left + w, top + h), imagePaint)
        } else {
            // No logo uploaded: a green mark with the business initials, so every PDF still has one.
            val top = y + (headerHeight - LOGO_SIZE) / 2f
            canvas.drawRoundRect(RectF(MARGIN.toFloat(), top, (MARGIN + LOGO_SIZE).toFloat(), top + LOGO_SIZE), 10f, 10f, fill(GREEN))
            val mark = text(15f, true, Color.WHITE)
            val letters = initials(report.businessName)
            canvas.drawText(letters, MARGIN + (LOGO_SIZE - mark.measureText(letters)) / 2f, top + LOGO_SIZE / 2f + 5f, mark)
        }
        paintLayout(name, nameColumn.x, y + (headerHeight - name.height) / 2)
        y += headerHeight + 12
        horizontalRule()
        y += 14
        // Footer on every page: when and by what, and the page number.
        canvas.drawLine(MARGIN.toFloat(), (HEIGHT - 30).toFloat(), (WIDTH - MARGIN).toFloat(), (HEIGHT - 30).toFloat(), rule)
        canvas.drawText("Made with WoodYard \u00b7 $madeOn", MARGIN.toFloat(), (HEIGHT - 14).toFloat(), footerText)
        val pageLabel = "Page $pageNumber"
        canvas.drawText(pageLabel, WIDTH - MARGIN - footerText.measureText(pageLabel), (HEIGHT - 14).toFloat(), footerText)
        if (table) {
            val continuation = layout("${report.title} \u00b7 continued", subtitle, introColumn, maxLines = 2)
            paintLayout(continuation, MARGIN, y)
            y += continuation.height + 8
            tableHeader()
        }
    }

    private fun horizontalRule() {
        canvas.drawLine(MARGIN.toFloat(), y.toFloat(), (WIDTH - MARGIN).toFloat(), y.toFloat(), rule)
    }

    private fun tableHeader() {
        val layouts = columns.mapIndexed { i, col -> layout(report.header.getOrElse(i) { "" }.uppercase(Locale.ENGLISH), headerText, col) }
        val height = layouts.maxOf { it.height } + 12
        canvas.drawRoundRect(RectF(MARGIN.toFloat(), y.toFloat(), (WIDTH - MARGIN).toFloat(), (y + height).toFloat()), 6f, 6f, fill(BAND))
        layouts.forEachIndexed { i, l -> paintLayout(l, columns[i].x, y + 6) }
        y += height + 2
    }

    /** Summary tiles: a short label over a large value, three to a row at most. */
    private fun tiles() {
        val items = report.totals
        if (items.isEmpty()) return
        val perRow = when (items.size) { 1 -> 1; 2 -> 2; 3 -> 3; 4 -> 2; else -> 3 }
        val width = (CONTENT - GAP * (perRow - 1)) / perRow
        items.chunked(perRow).forEachIndexed { rowIndex, rowItems ->
            val labelColumn = Column(0, width - 20)
            val laid = rowItems.map { layout(it.first, label, labelColumn, maxLines = 1) }
            val height = 10 + laid.maxOf { it.height } + 3 + 22 + 9
            rowItems.forEachIndexed { i, (_, value) ->
                val left = MARGIN + i * (width + GAP)
                canvas.drawRoundRect(RectF(left.toFloat(), y.toFloat(), (left + width).toFloat(), (y + height).toFloat()), 10f, 10f, fill(TINT))
                paintLayout(laid[i], left + 10, y + 10)
                val tone = report.totalTones.getOrElse(rowIndex * perRow + i) { TileTone.Plain }
                val paint = text(17f, true, when (tone) { TileTone.Good -> GREEN_DARK; TileTone.Bad -> RED; TileTone.Plain -> INK })
                while (paint.measureText(value) > width - 20 && paint.textSize > 10f) paint.textSize -= 0.5f
                canvas.drawText(value, (left + 10).toFloat(), (y + 10 + laid.maxOf { it.height } + 3 + 17).toFloat(), paint)
            }
            y += height + GAP
        }
    }

    /** Small outlined pills with a name and a bold figure, wrapped over as many lines as needed. */
    private fun chips() {
        if (report.chips.isEmpty()) return
        y += 2
        val heading = layout(report.chipsTitle, label, introColumn, maxLines = 1)
        paintLayout(heading, MARGIN, y)
        y += heading.height + 6
        var x = MARGIN
        report.chips.forEach { (name, value) ->
            val width = chipName.measureText("$name ") + chipValue.measureText(value) + 20
            if (x + width > WIDTH - MARGIN && x > MARGIN) { x = MARGIN; y += 26 }
            canvas.drawRoundRect(RectF(x.toFloat(), y.toFloat(), x + width, (y + 20).toFloat()), 10f, 10f, chipLine)
            canvas.drawText("$name ", x + 10f, y + 14f, chipName)
            canvas.drawText(value, x + 10f + chipName.measureText("$name "), y + 14f, chipValue)
            x += (width + 6).toInt()
        }
        y += 26 + 4
    }

    /** Wrap all fields including money, and split an exceptionally long row only at line boundaries. */
    private fun tableRow(values: List<String>) {
        val layouts = columns.mapIndexed { i, col -> layout(styled(values.getOrElse(i) { "" }, toneOf(i)), body, col) }
        val padding = ROW_PADDING
        val fullHeight = layouts.maxOf { it.height } + padding * 2 + 1
        if (fullHeight <= 390 && y + fullHeight > BOTTOM) newPage(table = true)

        val starts = IntArray(layouts.size)
        while (layouts.indices.any { starts[it] < layouts[it].lineCount }) {
            val available = BOTTOM - y - padding * 2 - 1
            val ends = IntArray(layouts.size) { i ->
                val l = layouts[i]
                var end = starts[i]
                while (end < l.lineCount && l.getLineTop(end + 1) - l.getLineTop(starts[i]) <= available) end++
                end
            }
            // Do not leave half a line at the bottom or advance any column before the others.
            if (layouts.indices.any { starts[it] < layouts[it].lineCount && starts[it] == ends[it] }) {
                newPage(table = true)
                continue
            }
            var height = 0
            layouts.forEachIndexed { i, l ->
                if (starts[i] < ends[i]) {
                    paintLayout(l, columns[i].x, y + padding, starts[i], ends[i])
                    height = maxOf(height, l.getLineTop(ends[i]) - l.getLineTop(starts[i]))
                }
                starts[i] = ends[i]
            }
            y += height + padding * 2
            horizontalRule()
            y += 1
            if (layouts.indices.any { starts[it] < layouts[it].lineCount }) newPage(table = true)
        }
    }

    fun render(): ByteArray {
        try {
            newPage(table = false)
            val heading = layout(report.title, title, introColumn, maxLines = 3)
            paintLayout(heading, MARGIN, y)
            y += heading.height + 2
            if (report.subtitle.isNotBlank()) {
                val sub = layout(report.subtitle, subtitle, introColumn, maxLines = 3)
                paintLayout(sub, MARGIN, y)
                y += sub.height
            }
            y += 12
            tiles()
            chips()
            y += 4
            if (y + 60 > BOTTOM) newPage(table = true) else tableHeader()
            report.rows.forEach { tableRow(it) }
            finishPage()
            return ByteArrayOutputStream().use { doc.writeTo(it); it.toByteArray() }
        } finally {
            finishPage()
            doc.close()
        }
    }
}
