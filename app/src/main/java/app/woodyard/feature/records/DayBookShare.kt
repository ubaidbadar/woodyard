package app.woodyard.feature.records

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.data.export.PdfLook
import app.woodyard.data.model.Permission
import app.woodyard.feature.common.PdfChoices
import app.woodyard.feature.common.ShareOption
import app.woodyard.feature.common.defaultPdfLanguage
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import java.time.LocalDate

/** Share button of the Day book: the day as a PDF. Stock is always in it, money only when ticked (and allowed). */
@Composable
fun DayBookShareButton(day: LocalDate) {
    if (!can(Permission.Export)) return
    var money by rememberSaveable { mutableStateOf(false) }
    var look by rememberSaveable { mutableStateOf(PdfLook.Phone) }
    var language by rememberSaveable { mutableStateOf(defaultPdfLanguage()) }
    Overlay(trigger = { tools -> IconButton(WyIcons.Share, "Share day book", tools.show, iconSize = 20.dp) }) { tools ->
        Sheet("Share day book", tools.hide) {
            PdfChoices(look, { look = it }, language, { language = it })
            Text("Include", style = WyType.BodyStrong)
            ShareOption("Stock bought and sold", "Always included", true, locked = true)
            if (can(Permission.SeeMoneyTotals)) ShareOption("Money in and out", "Totals and an amount on each entry", money) { money = !money }
            BusinessPdfButton(day, day, emptySet(), money, look, language, tools.hide)
        }
    }
}
