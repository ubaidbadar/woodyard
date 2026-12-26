package app.woodyard.feature.truck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.app.can
import app.woodyard.app.tr
import app.woodyard.app.useAuth
import app.woodyard.app.useRepo
import app.woodyard.data.Lot
import app.woodyard.data.Postings
import app.woodyard.data.SaleDraft
import app.woodyard.data.StockSide
import app.woodyard.data.model.Business
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.Truck
import app.woodyard.data.model.Warehouse
import app.woodyard.data.othersOwned
import app.woodyard.data.ownBusinessPerson
import app.woodyard.data.sale
import app.woodyard.data.take
import app.woodyard.data.useLive
import app.woodyard.feature.common.FooterTotal
import app.woodyard.feature.common.RateButton
import app.woodyard.feature.common.RowField
import app.woodyard.feature.common.WarehousePick
import app.woodyard.feature.common.WeightBoxes
import app.woodyard.feature.common.changeUnit
import app.woodyard.feature.common.rateLabel
import app.woodyard.feature.common.rowKg
import app.woodyard.feature.common.rowValues
import app.woodyard.feature.settings.SwitchLine
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SumLine
import app.woodyard.ui.components.TabsCard
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TopBarDate
import app.woodyard.ui.components.lineAbove
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormSaveBar
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormValues
import app.woodyard.ui.form.live
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.overlay.PickMenu
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import app.woodyard.data.model.WeightUnit
import java.time.LocalDate

/** The one row of the form, which has its weight and rate the way a row of Send truck has. */
private const val SOLD = "sold"

private object S {
    const val From = "warehouseId"
    const val Date = "date"
    const val Business = "businessId"
    const val Into = "toWarehouseId"
    const val Rate = "saleRate"
    const val Paid = "paidNow"
}

/** What the form counts with: the stock, whose it is, and the other businesses with the price each paid last. */
private class Books(val warehouses: List<Warehouse>, val lots: List<Lot>, val others: List<Business>, val people: Map<String, Person>) {
    fun business(v: FormValues) = others.firstOrNull { it.id == v.string(S.Business) } ?: others.firstOrNull()
    fun usual(v: FormValues): Long = business(v)?.let { people[ownBusinessPerson(it.id)]?.ratePerMunn } ?: 0
    fun rate(v: FormValues): Long = v.number(S.Rate).toLong().takeIf { it > 0 } ?: usual(v)
    fun from(v: FormValues) = warehouses.firstOrNull { it.id == v.string(S.From) }

    fun draft(v: FormValues) = business(v)?.let {
        SaleDraft(v.string(S.From), v.get(S.Date), v.rowKg(SOLD), rate(v), v.bool(S.Paid), it.id, it.name, v.string(S.Into))
    }

    /** The sale as it stands on the page; null until it can be counted. */
    fun sale(v: FormValues): Truck? {
        val d = draft(v)?.takeIf { it.kg > 0 && it.ratePerMunn > 0 } ?: return null
        val from = from(v) ?: return null
        return Postings.sale("", d, from, lots.take(from, d.kg), "")
    }
}

/** Sells stock to another business of the same owner. One weight and one rate: whose sawdust it was, the app knows. It is saved here as sold and there as a stock in. */
@Composable
fun SellStockScreen() {
    val repo = useRepo()
    val auth = useAuth()
    val router = LocalRouter.current
    val open = auth.business.collectAsState().value
    val owned = useLive(open?.id) { auth.businesses() }.data
    val warehouses = useLive { repo.warehouses() }.data.orEmpty()
    val lots = useLive { repo.lots() }.data.orEmpty()
    val people = useLive { repo.people() }.data.orEmpty()
    val books = remember(warehouses, lots, people, owned, open) { Books(warehouses, lots, owned.orEmpty().othersOwned(open), people.associateBy { it.id }) }
    Form(
        defaultValues = rowValues(listOf(SOLD)) + mapOf(
            "munn:$SOLD" to "", "kg:$SOLD" to "", S.From to "", S.Date to LocalDate.now(), S.Business to "", S.Into to "", S.Rate to "", S.Paid to true,
        ),
        onSubmit = {
            val sold = repo.sellStock(books.draft(data)!!)
            router.replace(
                Route.Saved(
                    body = "It is sold here, and it is in stock there.",
                    rows = listOf("Sold to" to sold.number, "Weight" to Fmt.munnAndKg(sold.kg), "Total" to Fmt.rs(sold.sale), "You keep" to Fmt.rsMinus(sold.profit)),
                    again = "Sell more" to Route.SellStock,
                ),
            )
        },
    ) {
        SalePage(books)
        SheetHost(watch<String>(RowField.Asking).ifEmpty { null }, portal = true) {
            val v = form.read(S.Business, S.Rate)
            RateSheet(
                books.business(v)?.name.orEmpty(), form.read(RowField.Unit, "munn:$SOLD", "kg:$SOLD").rowKg(SOLD), books.rate(v), books.usual(v),
                { setValue(S.Rate, it) }, { setValue(RowField.Asking, "") },
            )
        }
    }
}

private val saleFields = arrayOf(S.From, S.Date, S.Business, S.Into, S.Rate, S.Paid, RowField.Unit, "munn:$SOLD", "kg:$SOLD")

@Composable
private fun FormScope.SalePage(books: Books) {
    val router = LocalRouter.current
    Screen(
        top = {
            TopBar("Sell stock", onBack = { router.back() }) {
                TopBarDate(register(S.Date))
                WarehousePick(books.warehouses, "From")
            }
        },
        spacing = WySize.SectionGap,
        bottom = { FormSaveBar { TotalAndSave(books, Modifier.weight(1f)) } },
    ) {
        TabsCard(WeightUnit.entries.map { it to it.label }, watch(RowField.Unit), { form.changeUnit(it) }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Weight", style = ts(15, 600))
                    books.from(form.read(S.From))?.let { Text("${Fmt.munn(it.stockKg)} ${tr("in stock")}", style = WyType.Muted) }
                }
                WeightBoxes(SOLD, tr("Weight"))
            }
        }
        Card(padding = PaddingValues(WySize.Gutter), spacing = 12.dp) {
            SellTo(books)
            Line("Price", Modifier.lineAbove(Wy.Line)) { RateButton(SOLD) { rateLabel(books.rate(form.read(S.Business, S.Rate)), form.read(RowField.Unit, "munn:$SOLD", "kg:$SOLD").rowKg(SOLD)) } }
            val paid = register<Boolean>(S.Paid)
            SwitchLine("Paid now", null, paid.value, Modifier.lineAbove(Wy.Line), paid.onChange)
        }
    }
}

/** Which business, and which of its warehouses; with only one there is nothing to choose. */
@Composable
private fun FormScope.SellTo(books: Books) {
    val repo = useRepo()
    val v = form.read(S.Business)
    val to = books.business(v) ?: return
    val into = register<String>(S.Into)
    val there = useLive(to.id) { repo.warehousesOf(to.id) }.data
    LaunchedEffect(to.id, there) { if (there != null && there.none { it.id == into.value }) into.value = there.firstOrNull()?.id.orEmpty() }
    Line("Sell to") {
        if (books.others.size < 2) Text(to.name, style = WyType.BodyStrong)
        else PickMenu("Sell to", books.others.map { it.id to it.name }, to.id, { setValue(S.Business, it) })
    }
    when {
        there == null -> {}
        there.isEmpty() -> Text("Add a warehouse in that business first.", style = ts(13, 600, Wy.MoneyOut))
        there.size > 1 -> Line("Its warehouse", Modifier.lineAbove(Wy.Line)) { PickMenu("Its warehouse", there.map { it.id to it.name }, into.value, into.onChange) }
    }
}

@Composable
private fun Line(label: String, modifier: Modifier = Modifier, end: @Composable () -> Unit) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = WyType.BodyRegular)
    end()
}

/** The weight and what it is sold for (a tap shows who gets what), and the one button, which says what is missing. */
@Composable
private fun FormScope.TotalAndSave(books: Books, button: Modifier) {
    val kg = live { form.read(RowField.Unit, "munn:$SOLD", "kg:$SOLD").rowKg(SOLD) }
    val now = live { books.sale(form.read(*saleFields)) }
    val ready = watch<String>(S.Into).isNotEmpty() && books.others.isNotEmpty()
    val tooMuch = kg > (books.from(form.read(S.From))?.stockKg ?: 0.0) + 0.001
    if (kg > 0) Overlay(trigger = { FooterTotal(kg, now?.sale ?: 0, onClick = it.show) }) { tools ->
        if (now != null) Sheet("Who gets what", tools.hide) { StockSides(now, books.people, "${now.number} ${tr("pays")}") }
    }
    PrimaryButton(
        when { kg <= 0 -> "Type a weight to save"; tooMuch -> "More than in stock"; now == null -> "Add rate"; else -> "Save" },
        { if (now == null) setValue(RowField.Asking, SOLD) else submit() }, button, enabled = kg > 0 && !tooMuch && ready, loading = loading,
    )
}

/** What each part of the sawdust brought: the partner's, with his share, and yours. [paid] says what the buyer's side of it is. */
@Composable
internal fun StockSides(t: Truck, people: Map<String, Person>, paid: String) {
    val sides = t.money.stockSides
    sides.forEachIndexed { i, s ->
        val name = s.part.partnerId?.let { people[it]?.name ?: tr("Partner") }
        Column(if (i > 0) Modifier.lineAbove(Wy.Line) else Modifier, Arrangement.spacedBy(8.dp)) {
            if (sides.size > 1 || name != null) Text(if (name != null) "${tr("With")} $name, ${Fmt.munn(s.part.kg)}" else "${tr("Mine")}, ${Fmt.munn(s.part.kg)}", style = WyType.Section)
            SumLine(paid, Fmt.rs(s.taking))
            SumLine("Workshop and labour", "− ${Fmt.rs(s.part.cost)}")
            if (name != null) SumLine("$name ${tr("gets")} ${s.part.percent}%", Fmt.rs(s.share))
            Total(if (name != null && s.profit >= 0) "${tr("You keep")} ${100 - s.part.percent}%" else tr("You keep"), s)
        }
    }
    if (sides.size > 1) Row(Modifier.lineAbove(Wy.Line)) {
        Text("You keep in total", Modifier.weight(1f), style = WyType.Section)
        Text(Fmt.rsMinus(t.profit), style = ts(18, 800, if (t.profit < 0) Wy.MoneyOut else Wy.Text))
    }
}

@Composable
private fun Total(label: String, s: StockSide) = Row {
    Text(label, Modifier.weight(1f), style = WyType.BodyStrong)
    Text(Fmt.rsMinus(s.kept), style = ts(15, 700, if (s.kept < 0) Wy.MoneyOut else Wy.Text))
}

/** Shown only to the owner of two businesses. */
@Composable
internal fun maySellStock(): Boolean {
    val auth = useAuth()
    val open = auth.business.collectAsState().value
    return can(Permission.SendTrucks) && useLive(open?.id) { auth.businesses() }.data.orEmpty().othersOwned(open).isNotEmpty()
}
