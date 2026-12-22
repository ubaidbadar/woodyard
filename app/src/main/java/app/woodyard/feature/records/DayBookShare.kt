package app.woodyard.feature.records

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.data.model.Entry
import app.woodyard.data.model.Permission
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.util.Fmt

/** The stock part of the text is always there; money, wages and advances only when [money] is ticked. */
private val stockKinds = setOf(EntryKind.StockIn, EntryKind.Truck, EntryKind.Move)
private val moneyKinds = setOf(EntryKind.MoneyIn, EntryKind.MoneyOut, EntryKind.Advance, EntryKind.Wages, EntryKind.Expense)

private fun rupees(amount: Long) = Fmt.rs(kotlin.math.abs(amount))

/**
 * The WhatsApp text for one day: total stocked in, then one line per stock in, truck or move
 * (time, what, and for a stock in the city, workshops and labourers). With [money] it also has what was
 * paid for the stock and received for trucks, an amount on each line, and the day's other money entries.
 * Without it there are no rupee amounts at all, because the text is often meant for people outside the business.
 */
fun dayBookShareText(dayTitle: String, entries: List<Entry>, money: Boolean = false): String {
    val live = entries.filter { it.status != EntryStatus.Cancelled }
    val stock = live.filter { it.kind in stockKinds }
    val stockedIn = stock.filter { it.kind == EntryKind.StockIn }.sumOf { kotlin.math.abs(it.weightKg) }
    val others = if (money) live.filter { it.kind in moneyKinds } else emptyList()
    return buildString {
        append("Day book ").append(dayTitle)
        if (stock.isEmpty() && others.isEmpty()) {
            append("\n\n").append(if (money) "No entries." else "No stock in or truck entries.")
            return@buildString
        }
        if (stockedIn > 0.0) append("\nStocked in: ").append(Fmt.munn(stockedIn))
        if (money) {
            val paid = stock.filter { it.kind == EntryKind.StockIn && it.amount < 0 }.sumOf { -it.amount }
            val received = stock.filter { it.kind == EntryKind.Truck && it.amount > 0 }.sumOf { it.amount }
            if (paid > 0) append("\nPaid for stock: ").append(rupees(paid))
            if (received > 0) append("\nReceived for trucks: ").append(rupees(received))
        }
        append("\n")
        stock.forEach { e ->
            val detail = if (e.kind == EntryKind.StockIn) e.detail else e.detail.substringAfterLast(" · ")
            val amount = if (money && e.amount != 0L) rupees(e.amount) else ""
            append("\n• ").append(listOf(e.time, e.title).filter { it.isNotBlank() }.joinToString(" · "))
            val second = listOf(detail, amount).filter { it.isNotBlank() }.joinToString(" · ")
            if (second.isNotBlank()) append("\n  ").append(second)
        }
        if (others.isNotEmpty()) {
            append("\n\nMoney in: ").append(rupees(live.filter { it.amount > 0 }.sumOf { it.amount }))
            append("\nMoney out: ").append(rupees(live.filter { it.amount < 0 }.sumOf { -it.amount }))
            append("\n")
            others.forEach { e ->
                append("\n• ").append(listOf(e.time, e.title).filter { it.isNotBlank() }.joinToString(" · "))
                val sign = if (e.amount >= 0) "+" else "\u2212"
                append(" · ").append(sign).append(rupees(e.amount))
            }
        }
    }
}

/** Share button of the Day book: stock is always in the text, money only when ticked (and allowed). */
@Composable
fun DayBookShareButton(dayTitle: String, entries: List<Entry>) {
    val uri = LocalUriHandler.current
    val canMoney = can(Permission.SeeMoneyTotals)
    var money by rememberSaveable { mutableStateOf(false) }
    val text = dayBookShareText(dayTitle, entries, money && canMoney)
    Overlay(trigger = { tools -> IconButton(WyIcons.Share, "Share day book", tools.show, iconSize = 20.dp) }) { tools ->
        Sheet("Share day book", tools.hide) {
            Text("Include", style = WyType.BodyStrong)
            ShareOption("Stock", "Munn and who collected. Always included", true, locked = true)
            if (canMoney) ShareOption("Money", "Amount paid or received on each entry", money) { money = !money }
            Text("Preview", style = WyType.BodyStrong)
            Card(padding = PaddingValues(14.dp)) { Text(text, style = ts(13, 400)) }
            PrimaryButton(
                "Share on WhatsApp",
                {
                    uri.openUri("https://wa.me/?text=" + java.net.URLEncoder.encode(text, "UTF-8"))
                    tools.hide()
                },
                Modifier.fillMaxWidth(), ButtonSize.Block,
            )
        }
    }
}
