package app.woodyard.feature.records

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.components.PickButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.overlay.Sheet
import app.woodyard.util.Fmt
import java.time.LocalDate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.CheckBox
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.press
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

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
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Last 7 days", false, { start = today.minusDays(6); end = today })
                Chip("This month", false, { start = today.withDayOfMonth(1); end = today })
                Chip("Last month", false, {
                    val first = today.withDayOfMonth(1).minusMonths(1)
                    start = first; end = first.withDayOfMonth(first.lengthOfMonth())
                })
            }
            Text("From", style = WyType.Muted)
            PickButton(Fmt.date(start), { picking = 1 })
            Text("To", style = WyType.Muted)
            PickButton(Fmt.date(end), { picking = 2 })
            PrimaryButton("Show report", { onPick(start, end); onClose() }, Modifier.fillMaxWidth(), ButtonSize.Block)
        }
    }
}
