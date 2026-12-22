package app.woodyard.feature.records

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.UserError
import app.woodyard.data.export.Exports
import app.woodyard.data.model.Permission
import app.woodyard.data.useLive
import app.woodyard.data.export.PdfLook
import app.woodyard.platform.renderBusinessPdf
import app.woodyard.platform.useShareFile
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class ReportPeriod(val label: String) { ThisMonth("This month"), LastMonth("Last month"), ThreeMonths("3 months"), Dates("Pick dates") }

/**
 * Business report: money in and out, stock bought and sold, and every entry of the chosen days and warehouses,
 * as a PDF. It lives with the other reports; the money lines are a tick box like in the stock report.
 */
@Composable
fun BusinessReportScreen() {
    val repo = useRepo()
    val auth = useAuth()
    val sharePdf = useShareFile()
    val scope = rememberCoroutineScope()
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val canMoney = can(Permission.SeeMoneyTotals)
    var period by rememberSaveable { mutableStateOf(ReportPeriod.ThisMonth) }
    var from by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var to by rememberSaveable { mutableStateOf(LocalDate.now()) }
    var chosen by rememberSaveable { mutableStateOf<List<String>>(ArrayList()) }
    var money by rememberSaveable { mutableStateOf(true) }
    var look by rememberSaveable { mutableStateOf(PdfLook.Statement) }
    var language by rememberSaveable { mutableStateOf(defaultPdfLanguage()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Screen(top = { TopBar("Business report") }, spacing = 14.dp) {
        if (!can(Permission.Export)) {
            EmptyState(WyIcons.FileDown, "Not available", "Ask the owner to share this report with you.")
            return@Screen
        }
        Text("Days", style = WyType.BodyStrong)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReportPeriod.entries.filter { it != ReportPeriod.Dates }.forEach { p -> Chip(p.label, period == p, { period = p }) }
            Overlay(trigger = { tools ->
                Chip(if (period == ReportPeriod.Dates) "${Fmt.dayMonth(from)} to ${Fmt.dayMonth(to)}" else "Pick dates", period == ReportPeriod.Dates, tools.show)
            }) { tools ->
                RangeSheet(from, to, { f, t -> period = ReportPeriod.Dates; from = f; to = t }, tools.hide)
            }
        }
        Text("Warehouses", style = WyType.BodyStrong)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("All", chosen.isEmpty(), { chosen = ArrayList() })
            warehouses.forEach { w ->
                Chip(w.name, w.id in chosen, { chosen = ArrayList(if (w.id in chosen) chosen - w.id else chosen + w.id) })
            }
        }
        PdfChoices(look, { look = it }, language, { language = it })
        Text("Include", style = WyType.BodyStrong)
        ShareOption("Stock bought and sold", "Always included", true, locked = true)
        if (canMoney) ShareOption("Money in and out", "Totals and an amount on each entry", money) { money = !money }
        error?.let { Notice(it, kind = NoticeKind.Error) }
        PrimaryButton(
            if (busy) "Preparing PDF…" else "Share PDF",
            {
                busy = true
                error = null
                scope.launch {
                    try {
                        val month = YearMonth.now()
                        val (start, end) = when (period) {
                            ReportPeriod.ThisMonth -> month.atDay(1) to LocalDate.now()
                            ReportPeriod.LastMonth -> month.minusMonths(1).let { it.atDay(1) to it.atEndOfMonth() }
                            ReportPeriod.ThreeMonths -> month.minusMonths(2).atDay(1) to LocalDate.now()
                            ReportPeriod.Dates -> if (to.isBefore(from)) to to from else from to to
                        }
                        val business = auth.business.value ?: throw UserError("Choose a business first.")
                        val ids = chosen.toSet()
                        val entries = repo.entriesBetween(start, end)
                        // Stock now is only true today, so it is shown only when the report runs up to today.
                        val stockNow = if (end == LocalDate.now()) warehouses.filter { ids.isEmpty() || it.id in ids }.sumOf { it.stockKg } else null
                        val report = withContext(Dispatchers.Default) {
                            Exports.report(business.name, start, end, entries, warehouses, ids, money && canMoney, stockNow, language)
                        }
                        val bytes = renderBusinessPdf(auth, business, report, look)
                        val name = business.name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "WoodYard" }
                        sharePdf("$name-$start-to-$end.pdf", Exports.PDF, bytes)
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
