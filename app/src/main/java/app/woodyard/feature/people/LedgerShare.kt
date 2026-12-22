package app.woodyard.feature.people

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.woodyard.app.useRepo
import app.woodyard.data.PeriodChoice
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.Person
import app.woodyard.feature.common.PdfChoices
import app.woodyard.feature.common.PeriodRow
import app.woodyard.feature.common.ShareOption
import app.woodyard.feature.common.SharePdfButton
import app.woodyard.feature.common.defaultPdfLanguage
import app.woodyard.ui.components.Text
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * Share a person's ledger as a PDF: pick the days it covers and what it carries. Amounts and dates are always
 * there; the notes on each line (which can name labourers) and the running balance are tick boxes.
 */
@Composable
fun LedgerShareSheet(person: Person, onClose: () -> Unit) {
    val repo = useRepo()
    val today = LocalDate.now()
    var period by remember { mutableStateOf(PeriodChoice.All) }
    var from by remember { mutableStateOf(today.withDayOfMonth(1)) }
    var to by remember { mutableStateOf(today) }
    var details by remember { mutableStateOf(false) }
    var balance by remember { mutableStateOf(true) }
    var look by remember { mutableStateOf(PdfLook.Statement) }
    var language by remember { mutableStateOf(defaultPdfLanguage()) }

    Sheet("Share ledger PDF", onClose) {
        Text("Period", style = WyType.BodyStrong)
        PeriodRow(
            listOf(PeriodChoice.All, PeriodChoice.ThisMonth, PeriodChoice.LastMonth), period, from, to,
            { period = it }, { f, t -> period = PeriodChoice.Dates; from = f; to = t },
        )
        PdfChoices(look, { look = it }, language, { language = it })
        Text("Include", style = WyType.BodyStrong)
        ShareOption("Dates and amounts", "Always included", true, locked = true)
        ShareOption("Balance after each line", "A running balance column", balance) { balance = !balance }
        ShareOption("Notes on each line", "What each line was for, such as who collected", details) { details = !details }
        SharePdfButton(look, { "${person.name}-ledger" }, onClose) { business ->
            val range = period.range(today, from, to)
            val all = repo.ledger(person.id).first()
            val lines = if (range == null) all else all.filter { !it.date.isBefore(range.first) && !it.date.isAfter(range.second) }
            Exports.ledger(business.name, person, lines, range, Exports.LedgerOptions(details, balance), language)
        }
    }
}
