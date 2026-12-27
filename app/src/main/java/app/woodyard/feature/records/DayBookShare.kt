package app.woodyard.feature.records

import app.woodyard.app.useRepo
import app.woodyard.data.export.Exports
import app.woodyard.feature.common.PdfChoice
import app.woodyard.feature.common.SharePdfButton
import app.woodyard.feature.common.safeFileName
import app.woodyard.feature.common.ShareSheet
import app.woodyard.feature.common.rememberPdfChoice
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.woodyard.app.can
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.Permission
import app.woodyard.feature.common.ShareOption
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Share button of the Day book: the day as a PDF. Stock is always in it, money only when ticked (and allowed). */
@Composable
fun DayBookShareButton(day: LocalDate) {
    if (!can(Permission.Export)) return
    var money by rememberSaveable { mutableStateOf(false) }
    val pdf = rememberPdfChoice(PdfLook.Phone)
    ShareSheet("Share day book", pdf, "Stock bought and sold", options = {
        if (can(Permission.SeeMoneyTotals)) ShareOption("Money in and out", "Totals and an amount on each entry", money) { money = !money }
    }) { close -> DayPdfButton(day, money, pdf, close) }
}

/** "Share PDF" with the entries of this day. */
@Composable
private fun DayPdfButton(day: LocalDate, money: Boolean, pdf: PdfChoice, onShared: () -> Unit) {
    val repo = useRepo()
    val canMoney = can(Permission.SeeMoneyTotals)
    SharePdfButton(pdf.look, { "${safeFileName(it.name)}-$day-to-$day" }, onShared) { business ->
        val entries = repo.entriesBetween(day, day)
        val warehouses = repo.warehouses().first()
        val people = repo.people().first()
        // Stock now is only true today, so it is shown only on the page of today.
        val stockNow = if (day == LocalDate.now()) warehouses.sumOf { it.stockKg } else null
        withContext(Dispatchers.Default) {
            Exports.report(business.name, day, day, entries, warehouses, emptySet(), money && canMoney, stockNow, pdf.language, people)
        }
    }
}
