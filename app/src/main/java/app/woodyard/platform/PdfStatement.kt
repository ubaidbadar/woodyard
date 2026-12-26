package app.woodyard.platform

import android.text.style.StyleSpan
import android.text.style.ForegroundColorSpan
import android.text.SpannableString
import android.text.Spannable
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import app.woodyard.data.export.CellTone
import app.woodyard.data.export.Report
import app.woodyard.data.export.TileTone
import app.woodyard.platform.PdfColors.BAND
import app.woodyard.platform.PdfColors.GREEN_BAND
import app.woodyard.platform.PdfColors.GREEN_DARK
import app.woodyard.platform.PdfColors.GREEN_SOFT
import app.woodyard.platform.PdfColors.INK
import app.woodyard.platform.PdfColors.MUTED
import app.woodyard.platform.PdfColors.RED
import app.woodyard.platform.PdfColors.RED_SOFT
import app.woodyard.platform.PdfColors.RULE
import app.woodyard.platform.PdfColors.SOFT

/**
 * The formal look: small A5 pages, a line under the header, the details as one plain line under the title, a
 * strip of figures, then a table whose header and totals row are rounded at the top and bottom. Money in is green,
 * money out is red. Long tables continue on more pages with the header row repeated.
 */
internal class PdfStatementRenderer(private val report: Report, private val logo: Bitmap?) {
    private companion object {
        const val W = 420
        const val H = 595
        const val M = 18
        const val CONTENT = W - 2 * M
        const val BOTTOM = H - 50
        const val CELL_PAD = 5
        const val ROW_PAD = 4
        const val COLUMN_GAP = 6

        /** The room a table needs to begin: its header and the first rows. */
        const val TABLE_START = 60
    }

    private val ink = PdfInk(report.urdu)
    private val body = ink.paint(10f)
    private val head = ink.paint(8.5f, true, MUTED)
    private val small = ink.paint(8.5f, color = MUTED)
    private val titlePaint = ink.paint(20f, true)
    private val subtitlePaint = ink.paint(10f, color = MUTED)
    private val rule = ink.stroke(RULE, 1f)

    private lateinit var doc: PdfDocument
    private var page: PdfDocument.Page? = null
    private val canvas: Canvas get() = checkNotNull(page).canvas
    private var pageNumber = 0
    private var totalPages = 0
    private var y = 0f

    /** Counts the pages first so every footer can say "Page 2 of 3". */
    fun render(): ByteArray {
        run(0)
        return run(pageNumber)
    }

    private fun run(total: Int): ByteArray {
        totalPages = total
        pageNumber = 0
        doc = PdfDocument()
        try {
            newPage(continued = false)
            intro()
            table(report.header, report.weights, report.tones, report.rows, report.totalsRow, report.textColumns, roundLast = report.totalsRow.isEmpty(), repeat = true)
            chipsTable()
            report.extras.forEach { extraTable(it.title, listOf(it.header.first, it.header.second), it.rows) }
            finishPage()
            return doc.toBytes()
        } finally {
            finishPage()
            doc.close()
        }
    }

    private fun finishPage() {
        page?.let(doc::finishPage)
        page = null
    }

    private fun newPage(continued: Boolean) {
        finishPage()
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++pageNumber).create())
        y = 16f
        val markSize = 34f
        val right = ink.layout(report.words.kind, ink.paint(8.5f, true, GREEN_DARK).apply { if (!report.urdu) letterSpacing = 0.1f }, 150, Edge.End, 1)
        val printed = ink.layout(report.words.printed, ink.paint(9.5f, color = MUTED), 150, Edge.End, 1)
        val rightHeight = right.height + printed.height
        val nameWidth = CONTENT - markSize.toInt() - 10 - 150 - 8
        val name = ink.layout(report.businessName, ink.paint(14f, true), nameWidth, Edge.Start, 2)
        val headerHeight = maxOf(markSize, name.height.toFloat(), rightHeight.toFloat())
        ink.mark(canvas, M.toFloat(), y + (headerHeight - markSize) / 2f, markSize, W, logo, report.businessName)
        ink.draw(canvas, name, M + markSize + 10, y + (headerHeight - name.height) / 2f, W)
        ink.draw(canvas, right, (M + CONTENT - 150).toFloat(), y + (headerHeight - rightHeight) / 2f, W)
        ink.draw(canvas, printed, (M + CONTENT - 150).toFloat(), y + (headerHeight - rightHeight) / 2f + right.height, W)
        y += headerHeight + 8
        ink.line(canvas, M.toFloat(), y, CONTENT.toFloat(), W, rule)
        y += 8
        // Footer on every page: the note, and which page of how many.
        val pageText = if (totalPages > 0) "${report.words.page} $pageNumber ${report.words.of} $totalPages" else "${report.words.page} $pageNumber"
        val pageLayout = ink.layout(pageText, small, 90, Edge.End, 1)
        val note = ink.layout(report.words.note, small, CONTENT - 100, Edge.Start, 2)
        val footerTop = (H - 10 - maxOf(pageLayout.height, note.height)).toFloat()
        ink.draw(canvas, note, M.toFloat(), footerTop, W)
        ink.draw(canvas, pageLayout, (M + CONTENT - 90).toFloat(), footerTop, W)
        if (continued) {
            val line = ink.layout("${report.title} \u00b7 ${report.words.continuedTitle}", subtitlePaint, CONTENT, Edge.Start, 2)
            ink.draw(canvas, line, M.toFloat(), y, W)
            y += line.height + 4
        }
    }

    private fun intro() {
        val title = ink.layout(report.title, titlePaint, CONTENT, Edge.Start, 2)
        ink.draw(canvas, title, M.toFloat(), y, W)
        y += title.height + 2
        if (report.subtitle.isNotBlank()) {
            val sub = ink.layout(report.subtitle, subtitlePaint, CONTENT, Edge.Start, 3)
            ink.draw(canvas, sub, M.toFloat(), y, W)
            y += sub.height
        }
        y += 8
        strip()
        figures()
    }

    /** The figures as separate tiles; the last one is tinted by its colour. */
    private fun strip() {
        val items = report.totals
        if (items.isEmpty()) return
        val gap = 6
        val width = (CONTENT - gap * (items.size - 1)) / items.size
        val labels = items.map { ink.layout(it.first, small, width - 18, Edge.Start, 2) }
        val values = items.mapIndexed { i, (_, v) ->
            val tone = report.totalTones.getOrElse(i) { TileTone.Plain }
            val paint = ink.paint(12f, true, when (tone) { TileTone.Good -> GREEN_DARK; TileTone.Bad -> RED; TileTone.Plain -> INK })
            while (paint.measureText(v) > width - 18 && paint.textSize > 7f) paint.textSize -= 0.5f
            paint
        }
        // Measured from the laid out text, so the space under the figure matches the space above the label.
        val amounts = items.mapIndexed { i, (_, v) -> ink.layout(v, values[i], width - 18, Edge.Start, 1) }
        val labelHeight = labels.maxOf { it.height }
        val height = 7 + labelHeight + amounts.maxOf { it.height } + 7
        items.indices.forEach { i ->
            val x = (M + i * (width + gap)).toFloat()
            val tone = report.totalTones.getOrElse(i) { TileTone.Plain }
            val tint = if (i == items.lastIndex) when (tone) { TileTone.Good -> GREEN_SOFT; TileTone.Bad -> RED_SOFT; TileTone.Plain -> SOFT } else SOFT
            ink.rect(canvas, x, y, width.toFloat(), height.toFloat(), W, 8f, ink.fill(tint))
            ink.draw(canvas, labels[i], x + 9, y + 7, W)
            ink.draw(canvas, amounts[i], x + 9, y + 7 + labelHeight.toFloat(), W)
        }
        y += height + 10
    }

    /** A few stock figures in one line, such as bought, sold and in stock now. */
    private fun figures() {
        if (report.chipsList || report.chips.isEmpty()) return
        val width = CONTENT / report.chips.size
        val layouts = report.chips.map { (name, value) ->
            val text = SpannableString("$name $value")
            text.setSpan(StyleSpan(Typeface.BOLD), name.length + 1, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(INK), name.length + 1, text.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ink.layout(text, ink.paint(10f, color = MUTED), width, Edge.Start, 2)
        }
        layouts.forEachIndexed { i, l -> ink.draw(canvas, l, (M + i * width).toFloat(), y, W) }
        y += layouts.maxOf { it.height } + 4
    }

    private fun chipsTable() {
        if (report.chipsList && report.chips.isNotEmpty())
            extraTable(report.chipsTitle, listOf(report.chipsHeader, report.chipsValue.ifBlank { report.header.getOrElse(1) { "" } }), report.chips)
    }

    private fun extraTable(title: String, header: List<String>, rows: List<Pair<String, String>>) {
        val heading = ink.layout(title, ink.paint(11f, true), CONTENT, Edge.Start, 1)
        // The heading goes to the next page together with its table, never alone at the end of a page.
        if (y + 12 + heading.height + 6 + TABLE_START > BOTTOM) newPage(continued = true)
        y += 12
        ink.draw(canvas, heading, M.toFloat(), y, W)
        y += heading.height + 6
        table(
            header, listOf(70, 30), listOf(CellTone.Plain, CellTone.Plain),
            rows.map { listOf(it.first, it.second) }, emptyList(), 1, roundLast = true, repeat = false,
        )
    }

    private fun roundedBand(top: Float, height: Float, color: Int, roundTop: Boolean, roundBottom: Boolean) {
        val l = M.toFloat()
        val r = 8f
        val path = Path().apply {
            addRoundRect(
                RectF(l, top, l + CONTENT, top + height),
                floatArrayOf(
                    if (roundTop) r else 0f, if (roundTop) r else 0f, if (roundTop) r else 0f, if (roundTop) r else 0f,
                    if (roundBottom) r else 0f, if (roundBottom) r else 0f, if (roundBottom) r else 0f, if (roundBottom) r else 0f,
                ),
                Path.Direction.CW,
            )
        }
        canvas.drawPath(path, ink.fill(color))
    }

    private fun table(
        header: List<String>, weights: List<Int>, tones: List<CellTone>, rows: List<List<String>>, totals: List<String>,
        textColumns: Int, roundLast: Boolean, repeat: Boolean,
    ) {
        val count = header.size
        if (count == 0) return
        val sum = (weights.takeIf { it.size == count } ?: List(count) { 1 }).sum()
        val w = weights.takeIf { it.size == count } ?: List(count) { 1 }
        val room = CONTENT - 2 * CELL_PAD - COLUMN_GAP * (count - 1)
        val widths = w.map { room * it / sum }
        val xs = widths.indices.map { i -> M + CELL_PAD + widths.take(i).sum() + COLUMN_GAP * i }
        fun edge(i: Int) = if (i < textColumns) Edge.Start else Edge.End
        fun toneOf(i: Int) = tones.getOrElse(i) { CellTone.Plain }

        /** The cells of one row. Empty ones are left out: an empty Urdu line would make the row too tall. */
        fun lay(cells: List<CharSequence>, paint: TextPaint, maxLines: Int?) =
            cells.mapIndexed { i, c -> if (c.isEmpty()) null else ink.layout(c, paint, widths[i], edge(i), maxLines) }

        /** The first lines of all cells sit on one baseline, whatever their fonts and letter heights. */
        fun baseline(cells: List<StaticLayout?>) = cells.maxOf { it?.getLineBaseline(0) ?: 0 }

        fun heightOf(cells: List<StaticLayout?>): Float {
            val base = baseline(cells)
            return cells.maxOf { l -> if (l == null) 0 else base - l.getLineBaseline(0) + l.height } + 2f * ROW_PAD
        }

        fun drawCells(cells: List<StaticLayout?>) {
            val base = baseline(cells)
            cells.forEachIndexed { i, l ->
                if (l != null) ink.draw(canvas, l, xs[i].toFloat(), y + ROW_PAD + base - l.getLineBaseline(0), W)
            }
        }

        fun drawRow(cells: List<CharSequence>, background: Int?, roundTop: Boolean, roundBottom: Boolean, maxLines: Int?) {
            val layouts = lay(cells, body, maxLines)
            val height = heightOf(layouts)
            if (background != null) roundedBand(y, height, background, roundTop, roundBottom)
            drawCells(layouts)
            y += height
        }

        fun headerRow() {
            val layouts = lay(header, head, 2)
            val height = heightOf(layouts)
            roundedBand(y, height, BAND, roundTop = true, roundBottom = false)
            drawCells(layouts)
            y += height
        }

        fun rowHeight(row: List<String>) =
            heightOf(lay(row.mapIndexed { i, c -> ink.cell(c, toneOf(i), titleColumn = i == textColumns - 1) }, body, 4))

        if (y + TABLE_START > BOTTOM) newPage(continued = true)
        headerRow()
        rows.forEachIndexed { index, row ->
            val padded = List(count) { row.getOrElse(it) { "" } }
            if (y + rowHeight(padded) > BOTTOM) {
                if (repeat) {
                    val note = ink.layout(report.words.continued, ink.paint(9f, color = MUTED), CONTENT, Edge.Center, 1)
                    ink.draw(canvas, note, M.toFloat(), y + 6, W)
                }
                newPage(continued = true)
                headerRow()
            }
            val last = index == rows.lastIndex && totals.isEmpty()
            drawRow(
                padded.mapIndexed { i, c -> ink.cell(c, toneOf(i), titleColumn = i == textColumns - 1) },
                if (index % 2 == 0) SOFT else null, roundTop = false, roundBottom = last && roundLast, maxLines = 4,
            )
        }
        if (totals.isNotEmpty()) {
            val padded = List(count) { totals.getOrElse(it) { "" } }
            val bold = padded.mapIndexed { i, c -> ink.cell(c, if (i >= textColumns) toneOf(i) else CellTone.Plain, titleColumn = true) }
            val height = heightOf(lay(bold, body, 2))
            if (y + height > BOTTOM) {
                newPage(continued = true)
                headerRow()
            }
            drawRow(bold, GREEN_BAND, roundTop = false, roundBottom = true, maxLines = 2)
        }
    }
}
