package app.woodyard.feature.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.PeriodChoice
import app.woodyard.data.UserError
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.export.PdfLook
import app.woodyard.data.export.Report
import app.woodyard.data.model.Business
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.press
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** One tick box of a share sheet. A [locked] one is always included and cannot be changed. */
@Composable
internal fun ShareOption(title: String, detail: String, checked: Boolean, locked: Boolean = false, onClick: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().then(if (locked) Modifier else Modifier.press(onClick = onClick)).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(checked)
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(15, 600))
            Text(detail, style = WyType.Muted)
        }
    }
}

/** From and To days, with a few quick ranges. */
@Composable
internal fun RangeSheet(from: LocalDate, to: LocalDate, onPick: (LocalDate, LocalDate) -> Unit, onClose: () -> Unit) {
    var start by remember { mutableStateOf(from) }
    var end by remember { mutableStateOf(to) }
    var picking by remember { mutableStateOf(0) } // 0 = this sheet, 1 = choosing From, 2 = choosing To
    val today = LocalDate.now()
    when (picking) {
        1 -> DateSheet(start, { start = it; if (end.isBefore(it)) end = it }, { picking = 0 })
        2 -> DateSheet(end, { end = it; if (start.isAfter(it)) start = it }, { picking = 0 })
        else -> Sheet("Choose dates", onClose) {
            ScrollRow {
                Chip("Last 7 days", false, { start = today.minusDays(6); end = today })
                listOf(PeriodChoice.ThisMonth, PeriodChoice.LastMonth).forEach { choice ->
                    Chip(choice.label, false, { choice.range(today, start, end)?.let { start = it.first; end = it.second } })
                }
            }
            Text("From", style = WyType.Muted)
            PickButton(Fmt.date(start), { picking = 1 })
            Text("To", style = WyType.Muted)
            PickButton(Fmt.date(end), { picking = 2 })
            PrimaryButton("Show report", { onPick(start, end); onClose() }, Modifier.fillMaxWidth(), ButtonSize.Block)
        }
    }
}

/** Look and language of a PDF, chosen each time it is shared. */
@Composable
internal fun PdfChoices(look: PdfLook, onLook: (PdfLook) -> Unit, language: PdfLanguage, onLanguage: (PdfLanguage) -> Unit) {
    Text("Look", style = WyType.BodyStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PdfLook.entries.forEach { Chip(it.label, look == it, { onLook(it) }) }
    }
    Text(
        if (look == PdfLook.Statement) "A formal page for printing and for partners." else "One long page that reads well on a phone.",
        style = WyType.Muted,
    )
    Text("Language", style = WyType.BodyStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PdfLanguage.entries.forEach { Chip(it.label, language == it, { onLanguage(it) }) }
    }
}

/** A PDF starts in the app's own language, but the person it is sent to may read the other one. */
internal fun defaultPdfLanguage() = if (app.woodyard.app.AppLanguage.urdu) PdfLanguage.Urdu else PdfLanguage.English

/** Period chips of a report or ledger: the quick ranges in [options], then "Pick dates". */
@Composable
internal fun PeriodRow(
    options: List<PeriodChoice>, selected: PeriodChoice, from: LocalDate, to: LocalDate,
    onSelect: (PeriodChoice) -> Unit, onDates: (LocalDate, LocalDate) -> Unit,
) {
    ScrollRow {
        options.forEach { Chip(it.label, selected == it, { onSelect(it) }) }
        Overlay(trigger = { tools ->
            val picked = selected == PeriodChoice.Dates
            Chip(if (picked) "${Fmt.dayMonth(from)} to ${Fmt.dayMonth(to)}" else PeriodChoice.Dates.label, picked, tools.show)
        }) { tools ->
            RangeSheet(from, to, onDates, tools.hide)
        }
    }
}

/**
 * The one "Share PDF" button: builds the report for the current business, draws it in the chosen look and opens the
 * phone's share menu. It shows its own progress and errors. [fileName] is cleaned up and gets ".pdf".
 */
@Composable
internal fun SharePdfButton(look: PdfLook, fileName: (Business) -> String, onShared: () -> Unit = {}, report: suspend (Business) -> Report) {
    val auth = useAuth()
    val share = useShareFile()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    error?.let { Notice(it, kind = NoticeKind.Error) }
    PrimaryButton(
        if (busy) "Preparing PDF…" else "Share PDF",
        {
            busy = true
            error = null
            scope.launch {
                try {
                    val business = auth.business.value ?: throw UserError("Choose a business first.")
                    val bytes = renderBusinessPdf(auth, business, report(business), look)
                    share(safeFileName(fileName(business)) + ".pdf", Exports.PDF, bytes)
                    onShared()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message ?: "Could not prepare PDF."
                } finally {
                    busy = false
                }
            }
        },
        Modifier.fillMaxWidth(), ButtonSize.Block, enabled = !busy,
    )
}

/** Letters, digits and dashes only, so every app that receives the file can keep its name. */
internal fun safeFileName(name: String): String = name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "WoodYard" }

/** The message as it will be sent. */
@Composable
internal fun TextPreview(text: String) {
    Text("Preview", style = WyType.BodyStrong)
    Card(padding = PaddingValues(14.dp)) { Text(text, style = ts(13, 400)) }
}

/** Opens WhatsApp with [text] ready to send. */
@Composable
internal fun WhatsAppButton(text: String, onShared: () -> Unit) {
    val uri = LocalUriHandler.current
    PrimaryButton(
        "Share on WhatsApp",
        {
            uri.openUri("https://wa.me/?text=" + URLEncoder.encode(text, "UTF-8"))
            onShared()
        },
        Modifier.fillMaxWidth(), ButtonSize.Block,
    )
}
