package app.woodyard.feature.records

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

/** Share button of the Day book: the day as a PDF. Stock is always in it, money only when ticked (and allowed). */
@Composable
fun DayBookShareButton(day: LocalDate) {
    if (!can(Permission.Export)) return
    var money by rememberSaveable { mutableStateOf(false) }
    val pdf = rememberPdfChoice(PdfLook.Phone)
    ShareSheet("Share day book", pdf, "Stock bought and sold", options = {
        if (can(Permission.SeeMoneyTotals)) ShareOption("Money in and out", "Totals and an amount on each entry", money) { money = !money }
    }) { close -> BusinessPdfButton(day, day, emptySet(), money, pdf, close) }
}
