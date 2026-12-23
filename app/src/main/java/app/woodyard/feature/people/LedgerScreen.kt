package app.woodyard.feature.people

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt

/**
 * One person's ledger. Same frame for everyone; the summary on top changes with the type:
 * buyers see what they owe, workshops their advance, labourers advance and wages.
 */
@Composable
fun LedgerScreen(personId: String) {
    val repo = useRepo()
    val person = useLive(personId) { repo.person(personId) }
    Screen(
        top = { PersonTopBar(person.data) },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        spacing = 16.dp,
        bottom = { person.data?.let { LedgerActions(it) } },
    ) {
        QueryView(person, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonStats(2); SkeletonList(4) }
        }) { p ->
            if (p == null) return@QueryView EmptyState(WyIcons.Person, "Person not found", "They may have been removed.")
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (p.type) {
                    PersonType.Workshop -> AdvanceCard(p, "Used in bills", note = "When the bills are more than the advance, it shows \"You owe ${p.name}\".")
                    PersonType.Labourer -> LabourBalances(p)
                    else -> OwesBanner(p)
                }
                LedgerTabs(p)
            }
        }
    }
}

/** Buyers and others: green banner "They owe you Rs 303,600" or "You owe them". */
@Composable
private fun OwesBanner(p: Person) {
    val theyOwe = if (p.type == PersonType.Buyer) p.balance >= 0 else p.balance < 0
    BannerCard {
        Text(if (theyOwe) "They owe you" else "You owe them", style = WyType.BannerLabel)
        Text(Fmt.rs(p.balance), style = ts(32, 800, Color.White, letterSpacing = (-0.02).em))
        if (p.lastActivity.isNotBlank()) Text(p.lastActivity.replaceFirstChar(Char::uppercase), style = WyType.BannerLabel)
    }
}

/** Advance given, used (bills or wages) and left, with a bar. */
@Composable
private fun AdvanceCard(p: Person, usedLabel: String, note: String? = null) {
    val left = p.advanceLeft
    Card(padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (left >= 0) "Advance left with ${p.name}" else "You owe ${p.name}", Modifier.weight(1f), style = WyType.BodyMuted)
            Text(Fmt.rs(left), style = ts(26, 700, if (left >= 0) Wy.Primary700 else Wy.MoneyOut))
        }
        val share = if (p.advanceGiven > 0) (left.toFloat() / p.advanceGiven).coerceIn(0f, 1f) else 0f
        ProgressTrack(share)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Advance given", Fmt.rs(p.advanceGiven), Wy.Text, Modifier.weight(1f))
            Figure(usedLabel, Fmt.rs(p.advanceUsed), Wy.Text, Modifier.weight(1f))
            Figure("Left", Fmt.rs(left), if (left >= 0) Wy.Primary700 else Wy.MoneyOut, Modifier.weight(1f))
        }
        if (note != null) Text(note, style = WyType.Muted)
    }
}

/** Wages still due and advance left are separate balances, not the net person balance. */
@Composable
private fun LabourBalances(p: Person) {
    val visible = can(Permission.SeeAdvance)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LabourBalanceCard(
            "Wages to pay him", p.wagesDue, Wy.MoneyOut,
            "Paid", p.wagesSettled, p.wagesEarned, visible,
            Modifier.weight(1f).fillMaxHeight(),
        )
        LabourBalanceCard(
            "Advance left", p.advanceLeft, Wy.Primary700,
            "Cut", p.advanceUsed, p.advanceGiven, visible,
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun LabourBalanceCard(
    label: String, amount: Long, color: Color, progressLabel: String,
    part: Long, total: Long, visible: Boolean, modifier: Modifier,
) {
    Card(modifier, padding = PaddingValues(14.dp), spacing = 8.dp) {
        Text(label, style = WyType.Label)
        Text(money(Permission.SeeAdvance, Fmt.rsMinus(amount)), style = ts(24, 800, if (visible) color else Wy.Muted))
        if (visible) {
            ProgressTrack(if (total > 0) part.toFloat() / total else 0f)
            Text("${tr(progressLabel)} ${Fmt.rs(part)} ${tr("of")} ${Fmt.rs(total)}", style = WyType.Muted)
        }
    }
}

@Composable
private fun Figure(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = WyType.Muted)
        Text(value, style = ts(14, 700, color))
    }
}

private enum class LedgerTab { Ledger, Second, Photos, Details }

/** Ledger | Trucks/Stock/Jobs | Photos | Details. The tab lives here, not in the screen. */
@Composable
private fun LedgerTabs(p: Person) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val second = when (p.type) {
        PersonType.Buyer, PersonType.TruckOwner -> "Trucks"
        PersonType.Workshop -> "Stock"
        else -> "Jobs"
    }
    val labels = listOf("Ledger", second, "Photos", "Details")
    SegmentedTabs(labels.indices.map { it to labels[it] }, tab, { tab = it })
    when (LedgerTab.entries[tab]) {
        LedgerTab.Ledger -> LedgerLines(p, null)
        LedgerTab.Second -> LedgerLines(p, if (second == "Trucks") "Truck" else if (second == "Stock") "Stock in" else "Wages earned")
        LedgerTab.Photos -> LedgerLines(p, null, photosOnly = true)
        LedgerTab.Details -> Details(p)
    }
}

@Composable
private fun LedgerLines(p: Person, startsWith: String?, photosOnly: Boolean = false) {
    val repo = useRepo()
    QueryView(useLive(p.id) { repo.ledger(p.id) }) { all ->
        val lines = all.filter { (startsWith == null || if (startsWith == "Wages earned") it.isWagesEarned() else it.title.startsWith(startsWith)) && (!photosOnly || it.hasSlip) }
        if (lines.isEmpty()) EmptyState(WyIcons.History, "Nothing here yet", "Entries with ${p.name} show here.")
        else Card { lines.forEachIndexed { i, l ->
            if (p.type == PersonType.Labourer || p.type == PersonType.Workshop) LedgerActivityRow(l, p, i == lines.lastIndex)
            else LineRow(l, p.type, i == lines.lastIndex)
        } }
    }
}

@Composable
private fun LineRow(l: LedgerLine, type: PersonType, last: Boolean) {
    val withRs = type != PersonType.Buyer
    val color = when {
        l.change == 0L -> Wy.Label
        l.balanceLabel == "Wages due" -> Wy.Text
        l.change > 0 -> if (type == PersonType.Buyer) Wy.MoneyIn else Wy.Primary700
        else -> Wy.MoneyOut
    }
    val amount = if (l.change == 0L) "" else Fmt.sign(l.change > 0) + (if (withRs) Fmt.rs(l.change) else Fmt.int(kotlin.math.abs(l.change)))
    ListRow(
        l.title,
        subtitle = listOfNotNull(l.detail.ifBlank { null }, l.partPaid).joinToString(" · ").ifBlank { null },
        last = last,
        titleLines = 2,
        titleStyle = WyType.Body.let { if (l.cancelled) it.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else it },
        leading = { Text(Fmt.dayMonth(l.date), Modifier.width(48.dp), style = ts(13, 600, Wy.Muted)) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(amount, style = ts(14, 700, color))
                Text("${l.balanceLabel} ${Fmt.int(kotlin.math.abs(l.balanceAfter))}", style = WyType.Muted, textAlign = TextAlign.End)
            }
        },
    )
}

@Composable
private fun Details(p: Person) {
    Card(padding = PaddingValues(16.dp), spacing = 10.dp) {
        InfoRow("Phone", p.phone.ifBlank { "—" })
        if (p.phone2.isNotBlank()) InfoRow("Second phone", p.phone2)
        InfoRow("City", p.place)
        if (p.area.isNotBlank()) InfoRow(if (p.type == PersonType.Workshop) "Workshop address" else "Address", p.area)
        if (p.fatherName.isNotBlank()) InfoRow(if (p.type == PersonType.Workshop) "Owner name" else "Father's name", p.fatherName)
        if (p.cnic.isNotBlank()) InfoRow("CNIC", p.cnic)
        if (!p.rate.isNullOrBlank()) InfoRow(if (p.type == PersonType.Workshop) "Sawdust price per munn" else "Usual rate", p.rateLabel)
        if (p.note.isNotBlank()) InfoRow("Note", p.note)
    }
}

/** Bottom buttons change with the type: Take payment, Give advance, Pay wages. */
@Composable
private fun LedgerActions(p: Person) {
    val router = LocalRouter.current
    val money = can(Permission.AddMoney)
    // No bar at all when this person may add nothing here.
    val other = when (p.type) {
        PersonType.Labourer -> null
        PersonType.Workshop -> Permission.AddStockIn
        PersonType.Buyer -> Permission.SendTrucks
        else -> Permission.AddExpenses
    }
    if (!money && (other == null || !can(other))) return
    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        when (p.type) {
            PersonType.Labourer -> {
                OutlineButton("Give advance", { router.push(Route.GiveAdvance(p.id)) }, Modifier.weight(1f), padding = 10.dp)
                PrimaryButton("Pay wages", { router.push(Route.PayWages(p.id)) }, Modifier.weight(1f), ButtonSize.Block, padding = 10.dp)
            }
            PersonType.Workshop -> {
                if (can(Permission.AddStockIn)) ChipButton("+ Stock in", { router.push(Route.StockIn(workshopId = p.id)) }) // this workshop is already chosen on the pick-ups
                if (money) PrimaryButton("Give advance", { router.push(Route.GiveAdvance(p.id)) }, Modifier.weight(1f), size = app.woodyard.ui.components.ButtonSize.Hero)
            }
            PersonType.Buyer -> {
                if (can(Permission.SendTrucks)) ChipButton("+ Truck", { router.push(Route.SendTruck()) })
                Spacer(Modifier.weight(1f))
                if (money) PrimaryButton("Take payment", { router.push(Route.Payment(p.id, moneyIn = true)) })
            }
            else -> {
                if (can(Permission.AddExpenses)) ChipButton("+ Expense", { router.push(Route.Expense) })
                Spacer(Modifier.weight(1f))
                if (money) PrimaryButton("Pay", { router.push(Route.Payment(p.id)) })
            }
        }
    }
}
