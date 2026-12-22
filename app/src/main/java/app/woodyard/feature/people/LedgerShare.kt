package app.woodyard.feature.people

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.UserError
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.Person
import app.woodyard.feature.records.PdfChoices
import app.woodyard.feature.records.RangeSheet
import app.woodyard.feature.records.ShareOption
import app.woodyard.feature.records.defaultPdfLanguage
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class LedgerPeriod { All, ThisMonth, LastMonth, Dates }

/**
 * Share a person's ledger as a PDF: pick the days it covers and what it carries. Amounts and dates are always
 * there; the notes on each line (which can name labourers) and the running balance are tick boxes.
 */
@Composable
fun LedgerShareSheet(person: Person, onClose: () -> Unit) {
    val repo = useRepo()
    val auth = useAuth()
    val sharePdf = useShareFile()
    val scope = rememberCoroutineScope()
    val today = LocalDate.now()
    var period by remember { mutableStateOf(LedgerPeriod.All) }
    var from by remember { mutableStateOf(today.withDayOfMonth(1)) }
    var to by remember { mutableStateOf(today) }
    var details by remember { mutableStateOf(false) }
    var balance by remember { mutableStateOf(true) }
    var look by remember { mutableStateOf(PdfLook.Statement) }
    var language by remember { mutableStateOf(defaultPdfLanguage()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Sheet("Share ledger PDF", onClose) {
        Text("Period", style = WyType.BodyStrong)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", period == LedgerPeriod.All, { period = LedgerPeriod.All })
            Chip("This month", period == LedgerPeriod.ThisMonth, { period = LedgerPeriod.ThisMonth })
            Chip("Last month", period == LedgerPeriod.LastMonth, { period = LedgerPeriod.LastMonth })
            Overlay(trigger = { tools ->
                Chip(if (period == LedgerPeriod.Dates) "${Fmt.dayMonth(from)} to ${Fmt.dayMonth(to)}" else "Pick dates", period == LedgerPeriod.Dates, tools.show)
            }) { tools ->
                RangeSheet(from, to, { f, t -> period = LedgerPeriod.Dates; from = f; to = t }, tools.hide)
            }
        }
        PdfChoices(look, { look = it }, language, { language = it })
        Text("Include", style = WyType.BodyStrong)
        ShareOption("Dates and amounts", "Always included", true, locked = true)
        ShareOption("Balance after each line", "A running balance column", balance) { balance = !balance }
        ShareOption("Notes on each line", "What each line was for, such as who collected", details) { details = !details }
        error?.let { Notice(it, kind = NoticeKind.Error) }
        PrimaryButton(
            if (busy) "Preparing PDF…" else "Share PDF",
            {
                busy = true
                error = null
                scope.launch {
                    try {
                        val business = auth.business.value ?: throw UserError("Choose a business first.")
                        val range = when (period) {
                            LedgerPeriod.All -> null
                            LedgerPeriod.ThisMonth -> today.withDayOfMonth(1) to today
                            LedgerPeriod.LastMonth -> today.withDayOfMonth(1).minusMonths(1).let { it to it.withDayOfMonth(it.lengthOfMonth()) }
                            LedgerPeriod.Dates -> if (to.isBefore(from)) to to from else from to to
                        }
                        val all = repo.ledger(person.id).first()
                        val lines = if (range == null) all else all.filter { !it.date.isBefore(range.first) && !it.date.isAfter(range.second) }
                        val report = Exports.ledger(business.name, person, lines, range, Exports.LedgerOptions(details, balance), language)
                        val bytes = renderBusinessPdf(auth, business, report, look)
                        sharePdf("${person.name.replace(Regex("[^A-Za-z0-9]+"), "-")}-ledger.pdf", Exports.PDF, bytes)
                        onClose()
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
}
