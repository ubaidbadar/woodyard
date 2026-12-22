package app.woodyard.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import app.woodyard.data.AuthRepository
import app.woodyard.data.UserError
import app.woodyard.data.export.Report
import app.woodyard.data.model.Business
import java.io.ByteArrayOutputStream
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

/** A 44pt mark needs only 144px even for high-density viewing. Keep aspect ratio and white paper. */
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

private class PdfReportRenderer(private val report: Report, private val logo: Bitmap?) {
    private companion object {
        const val WIDTH = 420
        const val HEIGHT = 595
        const val MARGIN = 16
        const val CONTENT = WIDTH - 2 * MARGIN
        const val BOTTOM = HEIGHT - 30
        const val LOGO_SIZE = 44
        const val GAP = 6
        const val ROW_PADDING = 3
    }

    // The existing print-friendly light palette, independent of the phone's theme.
    private fun text(size: Float, bold: Boolean = false, color: Int = 0xFF101828.toInt()) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            this.color = color
        }

    private val body = text(12f)
    private val strong = text(12f, true)
    private val muted = text(11f, color = 0xFF5B6270.toInt())
    private val title = text(16f, true)
    private val brand = text(18f, true)
    private val rule = Paint().apply { color = 0xFFE4E7EC.toInt(); strokeWidth = 0.6f }
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private val canvas get() = checkNotNull(page).canvas
    private var pageNumber = 0
    private var y = MARGIN

    private data class Column(val x: Int, val width: Int, val right: Boolean = false)
    // The balance column allows a label plus a monetary value; all columns wrap independently.
    private val columns = if (report.weights.isEmpty()) listOf(
        Column(MARGIN, 43), Column(MARGIN + 43 + GAP, 145),
        Column(MARGIN + 43 + GAP + 145 + GAP, 81, true),
        Column(MARGIN + 43 + GAP + 145 + GAP + 81 + GAP, 101, true),
    ) else weightedColumns(report.weights)

    /** Columns shaped by [weights]: the first holds text on the left, the others hold numbers on the right. */
    private fun weightedColumns(weights: List<Int>): List<Column> {
        val room = CONTENT - GAP * (weights.size - 1)
        var x = MARGIN
        return weights.mapIndexed { i, w ->
            val width = if (i == weights.lastIndex) MARGIN + CONTENT - x else room * w / weights.sum()
            Column(x, width, right = i > 0).also { x += width + GAP }
        }
    }
    private val introColumn = listOf(Column(MARGIN, CONTENT))
    private val totalsColumns = listOf(Column(MARGIN, 100), Column(MARGIN + 100 + GAP, CONTENT - 100 - GAP))

    private fun layout(value: String, paint: TextPaint, column: Column, maxLines: Int? = null): StaticLayout =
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

    private fun newPage(table: Boolean) {
        finishPage()
        page = doc.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++pageNumber).create())
        y = MARGIN
        val nameColumn = if (logo == null) introColumn.single() else Column(MARGIN + LOGO_SIZE + 8, CONTENT - LOGO_SIZE - 8)
        val name = layout(report.businessName, brand, nameColumn, maxLines = 3)
        val headerHeight = maxOf(name.height, if (logo == null) 0 else LOGO_SIZE)
        if (logo != null) {
            val scale = LOGO_SIZE.toFloat() / maxOf(logo.width, logo.height)
            val w = logo.width * scale
            val h = logo.height * scale
            val left = MARGIN + (LOGO_SIZE - w) / 2f
            val top = y + (headerHeight - h) / 2f
            canvas.drawBitmap(logo, null, RectF(left, top, left + w, top + h), imagePaint)
        }
        paintLayout(name, nameColumn.x, y + (headerHeight - name.height) / 2)
        y += headerHeight + 8
        val footer = "WoodYard · page $pageNumber"
        canvas.drawText(footer, MARGIN.toFloat(), (HEIGHT - 12).toFloat(), muted)
        if (table) {
            val continuationTitle = layout(report.title, muted, introColumn.single(), maxLines = 2)
            paintLayout(continuationTitle, MARGIN, y)
            y += continuationTitle.height + 6
            tableHeader()
        }
    }

    private fun horizontalRule() {
        canvas.drawLine(MARGIN.toFloat(), y.toFloat(), (WIDTH - MARGIN).toFloat(), y.toFloat(), rule)
    }

    private fun tableHeader() {
        val layouts = columns.mapIndexed { i, col -> layout(report.header.getOrElse(i) { "" }, strong, col) }
        layouts.forEachIndexed { i, l -> paintLayout(l, columns[i].x, y + ROW_PADDING) }
        y += layouts.maxOf { it.height } + ROW_PADDING * 2
        horizontalRule()
        y += 2
    }

    /** Wrap all fields including money, and split an exceptionally long row only at line boundaries. */
    private fun row(
        values: List<String>, cols: List<Column>, paints: List<TextPaint>, table: Boolean,
        divider: Boolean = false, padding: Int = ROW_PADDING,
    ) {
        val layouts = cols.mapIndexed { i, col -> layout(values.getOrElse(i) { "" }, paints[i], col) }
        val fullHeight = layouts.maxOf { it.height } + padding * 2 + if (divider) 2 else 0
        if (fullHeight <= 390 && y + fullHeight > BOTTOM) newPage(table)

        val starts = IntArray(layouts.size)
        while (layouts.indices.any { starts[it] < layouts[it].lineCount }) {
            val available = BOTTOM - y - padding * 2 - if (divider) 2 else 0
            val ends = IntArray(layouts.size) { i ->
                val l = layouts[i]
                var end = starts[i]
                while (end < l.lineCount && l.getLineTop(end + 1) - l.getLineTop(starts[i]) <= available) end++
                end
            }
            // Do not leave half a line at the bottom or advance any column before the others.
            if (layouts.indices.any { starts[it] < layouts[it].lineCount && starts[it] == ends[it] }) {
                newPage(table)
                continue
            }
            var height = 0
            layouts.forEachIndexed { i, l ->
                if (starts[i] < ends[i]) {
                    paintLayout(l, cols[i].x, y + padding, starts[i], ends[i])
                    height = maxOf(height, l.getLineTop(ends[i]) - l.getLineTop(starts[i]))
                }
                starts[i] = ends[i]
            }
            y += height + padding * 2
            if (divider) {
                horizontalRule()
                y += 2
            }
            if (layouts.indices.any { starts[it] < layouts[it].lineCount }) newPage(table)
        }
    }

    fun render(): ByteArray {
        try {
            newPage(table = false)
            row(listOf(report.title), introColumn, listOf(title), table = false, padding = 0)
            if (report.subtitle.isNotBlank()) row(listOf(report.subtitle), introColumn, listOf(muted), table = false, padding = 2)
            y += 6
            report.totals.forEach { (label, value) ->
                row(listOf(label, value), totalsColumns, listOf(muted, strong), table = false, padding = 1)
            }
            y += 8
            if (y + 54 > BOTTOM) newPage(table = true) else tableHeader()
            report.rows.forEach { row(it, columns, columns.map { body }, table = true, divider = true) }
            finishPage()
            return ByteArrayOutputStream().use { doc.writeTo(it); it.toByteArray() }
        } finally {
            finishPage()
            doc.close()
        }
    }
}
