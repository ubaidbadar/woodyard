package app.woodyard.feature.common

import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.SheetButton
import kotlinx.coroutines.CoroutineScope
import app.woodyard.ui.components.LinkText
import app.woodyard.data.AuthRepository
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import app.woodyard.app.AppLanguage
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.press
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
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

/** The share icon of a page's top bar and its sheet: how the PDF looks, what is in it ([always], then the [options] to tick), and [send], the button. */
@Composable
internal fun ShareSheet(title: String, pdf: PdfChoice, always: String, options: @Composable () -> Unit, send: @Composable (close: () -> Unit) -> Unit) =
    Overlay(trigger = { tools -> IconButton(WyIcons.Share, title, tools.show, iconSize = 20.dp) }) { tools ->
        Sheet(title, tools.hide) {
            PdfChoices(pdf)
            Text("Include", style = WyType.BodyStrong)
            ShareOption(always, "Always included", true, locked = true)
            options()
            send(tools.hide)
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
            SheetButton("Show report", { onPick(start, end); onClose() })
        }
    }
}

/** Look and language of a PDF, chosen each time it is shared. */
@Stable
internal class PdfChoice(look: MutableState<PdfLook>, language: MutableState<PdfLanguage>) {
    var look by look
    var language by language
}

/** Starts in [look] and the app's own language, but the person it is sent to may read the other one. */
@Composable
internal fun rememberPdfChoice(look: PdfLook): PdfChoice {
    val chosenLook = rememberSaveable { mutableStateOf(look) }
    val language = rememberSaveable { mutableStateOf(if (AppLanguage.urdu) PdfLanguage.Urdu else PdfLanguage.English) }
    return remember(chosenLook, language) { PdfChoice(chosenLook, language) }
}

@Composable
internal fun PdfChoices(pdf: PdfChoice) {
    Text("Look", style = WyType.BodyStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PdfLook.entries.forEach { Chip(it.label, pdf.look == it, { pdf.look = it }) }
    }
    Text(
        if (pdf.look == PdfLook.Statement) "A formal page for printing and for partners." else "One long page that reads well on a phone.",
        style = WyType.Muted,
    )
    Text("Language", style = WyType.BodyStrong)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PdfLanguage.entries.forEach { Chip(it.label, pdf.language == it, { pdf.language = it }) }
    }
}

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

/** Builds a PDF for the open business and hands it over. One at a time; [busy] and [error] are for the button that asked. */
@Stable
internal class PdfSender(private val auth: AuthRepository, private val scope: CoroutineScope, private val share: (String, String, ByteArray, String?) -> Unit) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** [fileName] is cleaned up and gets ".pdf". With [whatsapp], a number, it goes to that chat instead of the share menu. */
    fun send(look: PdfLook, fileName: (Business) -> String, whatsapp: String? = null, onShared: () -> Unit = {}, report: suspend (Business) -> Report) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val business = auth.business.value ?: throw UserError("Choose a business first.")
                val bytes = renderBusinessPdf(auth, business, report(business), look)
                share(safeFileName(fileName(business)) + ".pdf", Exports.PDF, bytes, whatsapp)
                onShared()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not prepare PDF."
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberPdfSender(): PdfSender {
    val auth = useAuth()
    val scope = rememberCoroutineScope()
    val share = useShareFile()
    return remember(auth, scope) { PdfSender(auth, scope, share) }
}

/**
 * The one "Share PDF" button: builds the report in the chosen look and opens the phone's share menu. It shows its own
 * progress and errors. With [whatsapp], the number of the person it is about, sending it to their chat comes first.
 */
@Composable
internal fun SharePdfButton(look: PdfLook, fileName: (Business) -> String, onShared: () -> Unit = {}, whatsapp: String? = null, report: suspend (Business) -> Report) {
    val pdf = rememberPdfSender()
    val send = { to: String? -> pdf.send(look, fileName, to, onShared, report) }
    pdf.error?.let { Notice(it, kind = NoticeKind.Error) }
    SheetButton(
        when { pdf.busy -> "Preparing PDF…"; whatsapp != null -> "Send on WhatsApp"; else -> "Share PDF" },
        { send(whatsapp) }, enabled = !pdf.busy,
    )
    if (whatsapp != null) LinkText("Share another way", { send(null) }, Modifier.fillMaxWidth(), enabled = !pdf.busy)
}

/** Letters, digits and dashes only, so every app that receives the file can keep its name. */
internal fun safeFileName(name: String): String = name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "WoodYard" }
