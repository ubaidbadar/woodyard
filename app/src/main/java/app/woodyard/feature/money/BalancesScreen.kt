package app.woodyard.feature.money

import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.Rows
import app.woodyard.ui.theme.Tones
import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.Person
import app.woodyard.data.model.owedByMe
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.navigation.BalanceTab
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.TabsCard
import app.woodyard.ui.components.lineBelow
import app.woodyard.ui.components.press
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

private val tabs = listOf(BalanceTab.ToTake to "To take", BalanceTab.Advance to "Advance", BalanceTab.ToGive to "To give")

/** Who owes whom, in three tabs. One people subscription feeds all three. */
@Composable
fun BalancesScreen(start: BalanceTab) {
    val repo = useRepo()
    var tab by rememberSaveable { mutableStateOf(start) }
    Screen(
        top = { TopBar("Balances") },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        spacing = 12.dp,
    ) {
        QueryView(useLive { repo.people() }, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { SkeletonBanner(pills = 0); SkeletonList(4) }
        }) { people ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (tab) {
                    BalanceTab.ToTake -> ToTakeTotal(people)
                    BalanceTab.Advance -> AdvanceTotal(people)
                    BalanceTab.ToGive -> ToGiveTotal(people)
                }
                TabsCard(tabs, tab, { tab = it }) {
                    when (tab) {
                        BalanceTab.ToTake -> ToTakeList(people)
                        BalanceTab.Advance -> AdvanceList(people)
                        BalanceTab.ToGive -> ToGiveList(people)
                    }
                }
            }
        }
    }
}

@Composable
private fun Total(label: String, amount: Long, line: String) {
    BannerCard(padding = 16.dp, spacing = 0.dp) {
        Text(label, style = WyType.BannerLabel)
        Text(Fmt.rs(amount), style = ts(28, 800, Color.White, letterSpacing = (-0.01).em))
        Text(line, style = WyType.BannerLabel)
    }
}

/** What a buyer owes that is not from trucks or payments: the balance before the app, or other entries. */
private val Person.earlierBalance get() = balance - (sold - received)

private val List<Person>.buyers get() = filter { it.type == PersonType.Buyer && it.balance > 0 }.sortedByDescending { it.balance }
private val List<Person>.withAdvance get() = filter { it.advanceLeft > 0 && it.type in setOf(PersonType.Workshop, PersonType.Labourer) }
private val List<Person>.toGive get() = filter { it.owedByMe > 0 }

@Composable
private fun ToTakeTotal(people: List<Person>) {
    val b = people.buyers
    // The total must add up: sold - received + what they owed before the app (opening balance) and other entries.
    val earlier = b.sumOf { it.earlierBalance }
    Total(
        "Total to take from buyers", b.sumOf { it.balance },
        listOfNotNull(
            "${tr("Sold")} ${Fmt.rs(b.sumOf { it.sold })}", "${tr("Received")} ${Fmt.rs(b.sumOf { it.received })}",
            if (earlier != 0L) "${tr("Earlier balance")} ${Fmt.rsMinus(earlier)}" else null,
        ).joinToString(" · "),
    )
}

@Composable
private fun AdvanceTotal(people: List<Person>) {
    val a = people.withAdvance
    val w = a.filter { it.type == PersonType.Workshop }.sumOf { it.advanceLeft }
    val l = a.filter { it.type == PersonType.Labourer }.sumOf { it.advanceLeft }
    Total("Advance still given out", w + l, "Workshops ${Fmt.rs(w)} · Labour ${Fmt.rs(l)}")
}

@Composable
private fun ToGiveTotal(people: List<Person>) {
    val list = people.toGive
    // Same number as Home. Monthly warehouse rent is listed below as a reminder, not added here.
    Total("Total you have to give", list.sumOf { it.owedByMe }, "${list.size} ${if (list.size == 1) "person" else "people"} · wages, truck rent and unpaid bills")
}

// ---------- lists, inside the card with the tabs ----------

@Composable
private fun Heading(title: String, note: String) =
    SectionHeader(title, Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 2.dp), note = note)

@Composable
private fun Nobody(title: String, body: String) = EmptyState(WyIcons.Check, title, body, Modifier.padding(vertical = 16.dp), fill = false)

@Composable
private fun ToTakeList(people: List<Person>) {
    val list = people.buyers
    if (list.isEmpty()) return Nobody("Nobody owes you", "When you send a truck, the buyer shows here until they pay.")
    Heading("Buyers", "Green bar = received")
    Rows(list, { it.id }) { p, last ->
        ProgressRow(
            last,
            p, "${p.city} · ${p.lastActivity.ifBlank { "no payment yet" }}", "To take", p.balance, Wy.MoneyIn,
            part = if (p.sold > 0) p.received.toFloat() / p.sold else 0f, barColor = Wy.MoneyIn,
            figures = listOfNotNull(
                "Sold" to p.sold, "Received" to p.received,
                ("Earlier balance" to p.earlierBalance).takeIf { p.earlierBalance != 0L },
                "Still to take" to p.balance,
            ),
        )
    }
}

@Composable
private fun AdvanceList(people: List<Person>) {
    val a = people.withAdvance
    if (a.isEmpty()) return Nobody("No advance given out", "Advances to workshops and labourers show here.")
    listOf(
        Triple(PersonType.Workshop, "Workshops", "Cut from their sawdust bills"),
        Triple(PersonType.Labourer, "Labourers", "Cut when you pay wages"),
    ).forEach { (type, title, note) ->
        val list = a.filter { it.type == type }
        if (list.isEmpty()) return@forEach
        Heading(title, note)
        Rows(list, { it.id }) { p, last ->
            ProgressRow(
                last,
                p, p.city, "Advance left", p.advanceLeft, Wy.Primary700,
                part = if (p.advanceGiven > 0) p.advanceLeft.toFloat() / p.advanceGiven else 0f, barColor = Wy.Primary,
                figures = listOf(
                    "Given" to p.advanceGiven,
                    (if (type == PersonType.Workshop) "Used in bills" else "Cut from wages") to p.advanceUsed,
                    "Left" to p.advanceLeft,
                ),
            )
        }
    }
}

/** A name with the main figure on the right, a bar and three small figures. */
@Composable
private fun ProgressRow(
    last: Boolean, p: Person, line: String, label: String, amount: Long, color: Color,
    part: Float, barColor: Color, figures: List<Pair<String, Long>>,
) {
    val router = LocalRouter.current
    Column(
        Modifier.fillMaxWidth().lineBelow(Wy.LineSoft, shown = !last).press { router.push(Route.Ledger(p.id)) }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(Fmt.initials(p.name), p.type.tone, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(p.name, style = WyType.Section)
                Text(line, style = WyType.Muted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(label, style = WyType.Muted)
                Text(Fmt.rs(amount), style = ts(17, 700, color))
            }
        }
        ProgressTrack(part, fillColor = barColor)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rows(figures, { it.first }) { (name, value), end -> Figure(name, Fmt.rs(value), Modifier.weight(1f), color = if (end) color else Wy.Text) }
        }
    }
}

@Composable
private fun ToGiveList(people: List<Person>) {
    val router = LocalRouter.current
    val list = people.toGive
    val rents = useRepo().let { r -> useLive { r.warehouses() } }.data.orEmpty().filter { it.rent > 0 }
    if (list.isEmpty() && rents.isEmpty()) return Nobody("You owe nobody", "Wages, rent and unpaid bills show here.")
    val mayPay = can(Permission.AddMoney)
    val mayExpense = can(Permission.AddExpenses)
    Heading("Who to pay", "Tap to pay")
    Rows(list, { it.id }) { p, last ->
        ListRow(
            p.name,
            subtitle = "${p.type.label} · ${p.lastActivity.ifBlank { p.city }}",
            last = last && rents.isEmpty(),
            onClick = if (mayPay) ({ router.push(if (p.type == PersonType.Labourer) Route.PayWages(p.id) else Route.Payment(p.id)) }) else null,
            leading = { Avatar(Fmt.initials(p.name), p.type.tone, 40.dp) },
            trailing = { Text(Fmt.rs(p.owedByMe), style = ts(15, 700, Wy.MoneyOut)) },
        )
    }
    Rows(rents, { it.id }) { w, last ->
        ListRow(
            w.name,
            subtitle = "Monthly rent · reminder, not in total",
            last = last,
            onClick = if (mayExpense) ({ router.push(Route.Expense) }) else null,
            leading = { Avatar(Fmt.initials(w.name), Tones.Green, 40.dp) },
            trailing = { Text(Fmt.rs(w.rent), style = ts(15, 700, Wy.MoneyOut)) },
        )
    }
}
