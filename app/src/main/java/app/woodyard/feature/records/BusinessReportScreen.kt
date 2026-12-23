package app.woodyard.feature.records

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.useRepo
import app.woodyard.data.PeriodChoice
import app.woodyard.data.export.Exports
import app.woodyard.data.export.PdfLanguage
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.feature.common.PdfChoices
import app.woodyard.feature.common.PeriodRow
import app.woodyard.feature.common.ShareOption
import app.woodyard.feature.common.SharePdfButton
import app.woodyard.feature.common.defaultPdfLanguage
import app.woodyard.feature.common.safeFileName
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.ScrollRow
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.WyType
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Business report: money in and out, stock bought and sold, and every entry of the chosen days and warehouses,
 * as a PDF. It lives with the other reports; the money lines are a tick box like in the stock report.
 */
@Composable
fun BusinessReportScreen() {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val canMoney = can(Permission.SeeMoneyTotals)
    var period by rememberSaveable { mutableStateOf(PeriodChoice.ThisMonth) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var chosen by rememberSaveable { mutableStateOf<List<String>>(ArrayList()) }
    var money by rememberSaveable { mutableStateOf(true) }
    var look by rememberSaveable { mutableStateOf(PdfLook.Statement) }
    var language by rememberSaveable { mutableStateOf(defaultPdfLanguage()) }
    // Every choice of this screen has both ends, so the range is never null.
    val (start, end) = period.range(LocalDate.now(), from, to) ?: (from to to)

    Screen(top = { TopBar("Business report") }, spacing = 14.dp) {
        if (!can(Permission.Export)) {
            EmptyState(WyIcons.FileDown, "Not available", "Ask the owner to share this report with you.")
            return@Screen
        }
        Text("Days", style = WyType.BodyStrong)
        PeriodRow(
            listOf(PeriodChoice.ThisMonth, PeriodChoice.LastMonth, PeriodChoice.ThreeMonths), period, from, to,
            { period = it }, { f, t -> period = PeriodChoice.Dates; from = f; to = t },
        )
        Text("Warehouses", style = WyType.BodyStrong)
        ScrollRow {
            Chip("All", chosen.isEmpty(), { chosen = ArrayList() })
            warehouses.forEach { w ->
                Chip(w.name, w.id in chosen, { chosen = ArrayList(if (w.id in chosen) chosen - w.id else chosen + w.id) })
            }
        }
        PdfChoices(look, { look = it }, language, { language = it })
        Text("Include", style = WyType.BodyStrong)
        ShareOption("Stock bought and sold", "Always included", true, locked = true)
        if (canMoney) ShareOption("Money in and out", "Totals and an amount on each entry", money) { money = !money }
        BusinessPdfButton(start, end, chosen.toSet(), money, look, language)
    }
}

/** "Share PDF" with the entries of these days, for the Business report and the Day book. No [ids] means every warehouse. */
@Composable
internal fun BusinessPdfButton(
    start: LocalDate, end: LocalDate, ids: Set<String>, money: Boolean, look: PdfLook, language: PdfLanguage, onShared: () -> Unit = {},
) {
    val repo = useRepo()
    val canMoney = can(Permission.SeeMoneyTotals)
    SharePdfButton(look, { "${safeFileName(it.name)}-$start-to-$end" }, onShared) { business ->
        val entries = repo.entriesBetween(start, end)
        val warehouses = repo.warehouses().first()
        val people = repo.people().first()
        // Stock now is only true today, so it is shown only when the report runs up to today.
        val stockNow = if (end == LocalDate.now()) warehouses.filter { ids.isEmpty() || it.id in ids }.sumOf { it.stockKg } else null
        withContext(Dispatchers.Default) {
            Exports.report(business.name, start, end, entries, warehouses, ids, money && canMoney, stockNow, language, people)
        }
    }
}
