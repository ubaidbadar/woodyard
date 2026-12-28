package app.woodyard.feature.truck

import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.ScrollRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.Days
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckStep
import app.woodyard.data.paid
import app.woodyard.data.useLive
import app.woodyard.feature.stockin.DayCircle
import app.woodyard.feature.stockin.ListDays
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SearchTopBar
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.StatLines
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.dotBefore
import app.woodyard.ui.components.rememberPageSearch
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

/** Which orders the list shows. */
private enum class Orders(val label: String) { All("All"), Open("Open"), Completed("Completed"), Cancelled("Cancelled") }

/** A sale to another business of yours has nothing to complete: it is finished once it is paid. Neither has a truck that came back with all of it. */
private fun Truck.finished(paid: Long) = completed != null || allBack || (soldTo != null && paid >= sale)

private fun Truck.isIn(orders: Orders, paid: Long) = when (orders) {
    Orders.All -> true
    Orders.Cancelled -> cancelled
    else -> !cancelled && finished(paid) == (orders == Orders.Completed)
}

/** The trucks of the chosen days, newest first: who they went to, what is received of the bill and what is left. A tap opens one in full. */
@Composable
fun TruckListScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val search = rememberPageSearch()
    val query = useLive { repo.trucks() }
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    val all = remember(query.data) { query.data.orEmpty().sortedByDescending { it.date } }
    val paid = remember(all, people) { all.paid(people) }
    var chosen by rememberSaveable { mutableStateOf<Days?>(null) }
    // Until some are chosen: this month, or the newest that has any, so the page is not empty on the first of a month.
    val days = chosen ?: remember(all) { Days.wholeMonth(all.maxOfOrNull { YearMonth.from(it.date) } ?: YearMonth.now(), LocalDate.now()) }
    var orders by rememberSaveable { mutableStateOf(Orders.All) }
    val words = search.text.trim()
    val finding = words.isNotEmpty()
    val found = remember(all, days, byId, words) { if (finding) all.filter { it.about(words, byId) } else all.filter { it.date in days } }
    val shown = remember(found, paid, orders, finding) {
        if (finding) found else found.filter { it.isIn(orders, paid[it.id] ?: 0) }
    }
    val month = finding || remember(shown) { shown.distinctBy { YearMonth.from(it.date) }.size > 1 }
    Screen(
        top = {
            SearchTopBar("Trucks", search, "Buyer or truck number", tab = true, before = { ListDays(days, all.map { it.date }, "truck", "trucks") { chosen = it } }) {
                if (can(Permission.SendTrucks)) IconButton(WyIcons.Plus, "Send truck", { router.push(Route.SendTruck()) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        RecordList(
            shown, { it.id }, WySize.ScreenPadding, WySize.SectionGap,
            header = {
                if (!finding && found.isNotEmpty()) {
                    TruckTotals(found.filterNot { it.cancelled }, paid)
                    ScrollRow { Orders.entries.forEach { o -> Chip(o.label, orders == o, { orders = o }) } }
                }
            },
            empty = {
                QueryView(query, loading = {
                    Column(verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) { SkeletonSummary(); SkeletonList(4) }
                }) {
                    when {
                        finding -> EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                        all.isEmpty() -> EmptyState(WyIcons.Truck, "No trucks yet", "Every truck you send shows here.")
                        found.isEmpty() -> EmptyState(WyIcons.Truck, "No trucks on these days", "Tap the date at the top to choose other days.")
                        orders == Orders.Cancelled -> EmptyState(WyIcons.Truck, "Nothing cancelled", "A truck you cancel stays here.", fill = false)
                        orders == Orders.Open -> EmptyState(WyIcons.Truck, "No open orders", "Every order of these days is completed.", fill = false)
                        else -> EmptyState(WyIcons.Truck, "Nothing completed yet", "Open a truck and tap Complete order when the buyer has paid.", fill = false)
                    }
                }
            },
        ) { t, last, part -> TruckRow(t, byId, paid[t.id], month, last, part) }
    }
}

/** Its name, its number plate, its driver or one of its buyers has these words. */
private fun Truck.about(words: String, people: Map<String, Person>) =
    name(people).contains(words, true) || number.contains(words, true) || driver.contains(words, true) || drops.any { people[it.buyerId]?.names?.has(words) == true }

/** How many went, what they were sold for, and how much of that is received, let go and left. */
@Composable
private fun TruckTotals(list: List<Truck>, paid: Map<String, Long>) {
    val bill = list.sumOf { it.bill }
    val received = list.sumOf { paid[it.id] ?: 0 }
    val letGo = list.sumOf { it.letGo }
    Card(padding = WySize.PagePadding, spacing = WySize.SectionGap) {
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            Column(Modifier.weight(1f)) {
                StatLines("Sent", "${list.size}", Wy.Primary700, Fmt.munnAndKg(list.sumOf { it.kg }), 22, if (list.size == 1) "truck" else "trucks")
            }
            Column(Modifier.weight(1f)) {
                StatLines("Total sale", money(Permission.SeeRates, Fmt.rs(bill)), note = if (list.any { it.weighed }) weightChange(list.sumOf { it.factoryKg - it.kg }, "at factory") else null, size = 22)
            }
        }
        if (can(Permission.SeeRates) && can(Permission.SeeBuyerBalances)) Received(bill, received, letGo)
    }
}

/** The bar of a bill, with what is received, let go and still to take under it. */
@Composable
internal fun Received(bill: Long, received: Long, letGo: Long, bar: Boolean = true, given: Long = 0) {
    val left = (bill - letGo - received).coerceAtLeast(0)
    // He gave more than the bill is now: a truck that came back.
    val advance = (given - (bill - letGo)).coerceAtLeast(0)
    if (bar) ProgressTrack(if (bill > 0) received.toFloat() / bill else 0f, trackColor = Tones.Danger.bg)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DotLine("Received", Fmt.rs(received + advance), Wy.Primary)
        if (letGo > 0) DotLine("Let go", Fmt.rs(letGo), Wy.Icon)
        if (advance > 0) DotLine("His advance with you", Fmt.rs(advance), Wy.Primary, Wy.MoneyIn)
        else if (left > 0 || letGo == 0L) DotLine("Left to take", Fmt.rs(left), Wy.MoneyOut, if (left > 0) Wy.MoneyOut else Wy.Text)
    }
}

@Composable
private fun DotLine(label: String, value: String, dot: Color, color: Color = Wy.Text) = Row {
    Text(label, Modifier.weight(1f).dotBefore(dot), style = WyType.BodyRegular)
    Text(value, style = WyType.BodyStrong.copy(color = color))
}

/** "105 kg less", "60 kg more" or "Same weight". */
internal fun weightChange(kg: Double, where: String = ""): String {
    val words = when {
        kg > -0.005 && kg < 0.005 -> return tr("Same weight")
        kg < 0 -> "less"
        else -> "more"
    }
    return listOf(Fmt.kg(kotlin.math.abs(kg)), tr(words), tr(where)).filter { it.isNotEmpty() }.joinToString(" ")
}

/** The day in a circle, or a tick once it is finished; who it went to and the weight; at the end the bill and what is left of it. */
@Composable
private fun TruckRow(t: Truck, people: Map<String, Person>, paid: Long?, month: Boolean, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    val done = t.finished(paid ?: 0) && !t.allBack
    val left = t.sale - (paid ?: 0)
    val state = when {
        t.returned != null -> if (t.allBack) null else "${Fmt.munnAndKg(t.backKg)} ${tr("came back")}"
        t.weighed -> weightChange(t.factoryKg - t.kg)
        t.step != TruckStep.Delivered -> tr("On road")
        else -> null
    }
    val seen = can(Permission.SeeRates) && can(Permission.SeeBuyerBalances) && paid != null
    ListRow(
        t.name(people), modifier,
        subtitle = listOfNotNull(Fmt.dayMonth(t.date).takeIf { done }, if (t.allBack) "${Fmt.munnAndKg(t.backKg)} ${tr("came back")}" else Fmt.munnAndKg(t.factoryKg), state.takeIf { !done && !t.cancelled }).joinToString(" · "),
        subtitleLines = 2, last = last, cancelled = t.cancelled,
        onClick = { router.push(Route.TruckDetail(t.id)) },
        leading = { if (done) IconCircle(WyIcons.Check, Tone(Color.White, Wy.Primary), 40.dp, 18.dp, 3f) else DayCircle(t.date, null, month) },
        trailing = {
            EndFigure(
                money(Permission.SeeRates, Fmt.rs(t.sale)),
                if (t.cancelled) tr("Cancelled") else if (t.allBack) tr("Returned") else if (done) tr("Completed") else if (!seen) null else if (left > 0) "${tr("Left")} ${Fmt.rs(left)}" else tr("Paid"),
                Wy.Text, noteColor = if (t.cancelled) Wy.Muted else if (t.allBack) Wy.Warning else if (done || left <= 0) Wy.Primary700 else Wy.MoneyOut,
            )
        },
    )
}
