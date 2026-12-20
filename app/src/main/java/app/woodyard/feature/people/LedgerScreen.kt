package app.woodyard.feature.people

import app.woodyard.data.model.Permission
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.rememberCoroutineScope
import app.woodyard.platform.useShareFile
import app.woodyard.platform.renderPdf
import app.woodyard.data.export.Exports
import app.woodyard.app.useAuth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.useRepo
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.Person
import app.woodyard.data.model.owedByMe
import app.woodyard.data.model.PersonType
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ChipButton
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.InfoRow
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SegmentedTabs
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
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
    val router = LocalRouter.current
    val person = useLive(personId) { repo.person(personId) }
    Screen(
        top = {
            TopBar("Ledger") {
                IconButton(WyIcons.Edit, "Edit person", { router.push(Route.PersonForm(personId)) }, iconSize = 20.dp)
            }
        },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        spacing = 16.dp,
        bottom = { person.data?.let { LedgerActions(it) } },
    ) {
        QueryView(person, loading = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) { SkeletonList(1, circle = 64.dp, inCard = false); SkeletonStats(2); SkeletonList(4) }
        }) { p ->
            if (p == null) return@QueryView EmptyState(WyIcons.Person, "Person not found", "They may have been removed.")
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                PersonHeader(p)
                ContactActions(p)
                when (p.type) {
                    PersonType.Workshop -> AdvanceCard(p, "Used in bills", note = "When the bills are more than the advance, it shows \"You owe ${p.name}\".")
                    PersonType.Labourer -> {
                        AdvanceCard(p, "Cut from wages")
                        WagesCard(p)
                    }
                    else -> OwesBanner(p)
                }
                LedgerTabs(p)
            }
        }
    }
}

@Composable
private fun PersonHeader(p: Person) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(Fmt.initials(p.name), p.type.tone, 64.dp, 20)
        Column {
            Text(p.name, style = ts(20, 800))
            Text(listOf(p.types.joinToString(", ") { it.label }, p.city, p.phone).filter { it.isNotBlank() }.joinToString(" · "), style = WyType.Muted)
            if (p.fatherName.isNotBlank()) Text("Father: ${p.fatherName}", style = WyType.Muted)
        }
    }
}

/** Call, WhatsApp, Share, Remind. Each opens the phone's own app. */
@Composable
private fun ContactActions(p: Person) {
    val uri = LocalUriHandler.current
    val router = LocalRouter.current
    val number = p.phone.filter(Char::isDigit)
    val intl = if (number.startsWith("0")) "92" + number.drop(1) else number
    val repo = useRepo()
    val auth = useAuth()
    val share = useShareFile()
    val scope = rememberCoroutineScope()
    val sharePdf: () -> Unit = {
        scope.launch {
            val lines = repo.ledger(p.id).first()
            val business = auth.business.value?.name ?: "WoodYard"
            val bytes = withContext(Dispatchers.Default) { renderPdf(Exports.ledger(business, p, p.balanceWords(), lines)) }
            share("${p.name.replace(Regex("[^A-Za-z0-9]+"), "-")}-ledger.pdf", Exports.PDF, bytes)
        }
    }
    Row {
        Action("Call", WyIcons.Phone, Modifier.weight(1f)) { if (number.isNotEmpty()) uri.openUri("tel:$number") }
        Action("WhatsApp", WyIcons.Message, Modifier.weight(1f)) { if (number.isNotEmpty()) uri.openUri("https://wa.me/$intl") }
        if (can(Permission.Export)) Action("Share PDF", WyIcons.Share, Modifier.weight(1f), sharePdf)
        Action("Remind", WyIcons.Bell, Modifier.weight(1f)) { router.push(Route.Reminders) }
    }
}

@Composable
private fun Action(label: String, icon: WyIconPath, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.press(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Wy.Card).border(1.dp, Wy.BarBorder, CircleShape),
            contentAlignment = Alignment.Center,
        ) { WyIcon(icon, 20.dp, Wy.Primary700) }
        Text(label, style = ts(13, 600, Wy.Label))
    }
}

private fun Person.balanceWords(): String = when {
    balance == 0L -> "all settled"
    type == PersonType.Buyer || type == PersonType.Workshop -> if (balance > 0) "owes ${Fmt.rs(balance)}" else "we owe ${Fmt.rs(balance)}"
    else -> if (balance > 0) "we owe ${Fmt.rs(balance)}" else "owes ${Fmt.rs(balance)}"
}

/** Buyers and others: green banner "They owe you Rs 303,600" or "You owe them". */
@Composable
private fun OwesBanner(p: Person) {
    val theyOwe = if (p.type == PersonType.Buyer) p.balance >= 0 else p.balance < 0
    BannerCard {
        Text(if (theyOwe) "They owe you" else "You owe them", style = ts(13, 400, Wy.OnBanner))
        Text(Fmt.rs(p.balance), style = ts(32, 800, Color.White, letterSpacing = (-0.02).em))
        if (p.lastActivity.isNotBlank()) Text(p.lastActivity.replaceFirstChar(Char::uppercase), style = ts(13, 400, Wy.OnBanner))
    }
}

/** Advance given, used (bills or wages) and left, with a bar. */
@Composable
private fun AdvanceCard(p: Person, usedLabel: String, note: String? = null) {
    val left = p.advanceLeft
    Card(padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(if (left >= 0) "Advance left with ${p.name}" else "You owe ${p.name}", Modifier.weight(1f), style = ts(14, 400, Wy.Muted))
            Text(Fmt.rs(left), style = ts(26, 700, if (left >= 0) Wy.Primary700 else Wy.MoneyOut))
        }
        val share = if (p.advanceGiven > 0) (left.toFloat() / p.advanceGiven).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().height(8.dp).clip(Pill).background(Wy.BarBorder)) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(Wy.Primary))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Advance given", Fmt.rs(p.advanceGiven), Wy.Text, Modifier.weight(1f))
            Figure(usedLabel, Fmt.rs(p.advanceUsed), Wy.Text, Modifier.weight(1f))
            Figure("Left", Fmt.rs(left), if (left >= 0) Wy.Primary700 else Wy.MoneyOut, Modifier.weight(1f))
        }
        if (note != null) Text(note, style = WyType.Muted)
    }
}

/** Labourer: wages earned, settled and still due. */
@Composable
private fun WagesCard(p: Person) {
    Card(padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            // His balance: wages and opening balance, less advance and cash paid.
            Text(if (p.balance >= 0) "You owe him" else "He owes you", Modifier.weight(1f), style = ts(14, 400, Wy.Muted))
            Text(Fmt.rs(p.balance), style = ts(22, 700, if (p.balance >= 0) Wy.MoneyOut else Wy.MoneyIn))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Wages earned", Fmt.rs(p.wagesEarned), Wy.Text, Modifier.weight(1f))
            Figure("Already settled", Fmt.rs(p.wagesSettled), Wy.Text, Modifier.weight(1f))
            Figure("Advance left", Fmt.rs(p.advanceLeft), Wy.Primary700, Modifier.weight(1f))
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
        val lines = all.filter { (startsWith == null || it.title.startsWith(startsWith)) && (!photosOnly || it.hasSlip) }
        if (lines.isEmpty()) EmptyState(WyIcons.History, "Nothing here yet", "Entries with ${p.name} show here.")
        else Card { lines.forEachIndexed { i, l -> LineRow(l, p.type, i == lines.lastIndex) } }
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
    val amount = if (l.change == 0L) "" else (if (l.change > 0) "+" else "−") + (if (withRs) Fmt.rs(l.change) else Fmt.int(kotlin.math.abs(l.change)))
    ListRow(
        l.title,
        subtitle = l.detail.ifBlank { null },
        last = last,
        titleLines = 2,
        titleStyle = ts(14, 600).let { if (l.cancelled) it.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough) else it },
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
    SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
        when (p.type) {
            PersonType.Labourer -> {
                ChipButton("Give advance", { router.push(Route.GiveAdvance(p.id)) }, padding = 16.dp)
                PrimaryButton("Pay wages", { router.push(Route.PayWages(p.id)) }, Modifier.weight(1f), size = app.woodyard.ui.components.ButtonSize.Hero)
            }
            PersonType.Workshop -> {
                ChipButton("+ Stock in", { router.push(Route.StockIn(workshopId = p.id)) }) // this workshop is already chosen on the pick-ups
                PrimaryButton("Give advance", { router.push(Route.GiveAdvance(p.id)) }, Modifier.weight(1f), size = app.woodyard.ui.components.ButtonSize.Hero)
            }
            PersonType.Buyer -> {
                ChipButton("+ Truck", { router.push(Route.SendTruck()) })
                Spacer(Modifier.weight(1f))
                PrimaryButton("Take payment", { router.push(Route.Payment(p.id, moneyIn = true)) })
            }
            else -> {
                ChipButton("+ Expense", { router.push(Route.Expense) })
                Spacer(Modifier.weight(1f))
                PrimaryButton("Pay", { router.push(Route.Payment(p.id)) })
            }
        }
    }
}
