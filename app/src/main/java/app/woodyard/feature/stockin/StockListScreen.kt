package app.woodyard.feature.stockin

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.can
import app.woodyard.app.money
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.StockInRecord
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.sourceName
import app.woodyard.data.useLive
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SearchBar
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

/** Every stock in that was saved, newest first, with all it cost. A tap opens one in full. */
@Composable
fun StockListScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    val stock = useLive { repo.stockList() }
    val people = useLive { repo.people() }.data.orEmpty()
    val byId = remember(people) { people.associateBy { it.id } }
    var text by rememberSaveable { mutableStateOf("") }
    val all = stock.data.orEmpty()
    val shown = remember(all, byId, text) { all.about(text.trim(), byId) }
    Screen(
        top = {
            TopBar("Stock list") {
                if (can(Permission.AddStockIn)) IconButton(WyIcons.Plus, "Stock in", { router.push(Route.StockIn()) }, color = Wy.Text)
            }
        },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        RecordList(
            shown, { it.id }, PaddingValues(16.dp), 16.dp,
            header = {
                SearchBar(text, { text = it }, "Workshop or labourer", bordered = false)
                if (text.isBlank() && all.isNotEmpty()) MonthBanner(all)
            },
            empty = {
                QueryView(stock) {
                    if (text.isBlank()) EmptyState(WyIcons.StockIn, "No stock yet", "Every stock in you save shows here.")
                    else EmptyState(WyIcons.Search, "Nothing found", "Try another name.")
                }
            },
        ) { r, last -> StockRow(r, byId, last) }
    }
}

/** Those with a workshop, seller or labourer of this name. */
private fun List<StockInRecord>.about(name: String, people: Map<String, Person>) = if (name.isEmpty()) this else filter { r ->
    r.pickups.any { it.seller.orEmpty().contains(name, true) } || (r.pickups.map { it.workshopId } + r.labourerIds).any { people[it]?.names?.has(name) == true }
}

@Composable
private fun MonthBanner(all: List<StockInRecord>) {
    val month = remember(all) { all.filter { YearMonth.from(it.date) == YearMonth.from(LocalDate.now()) } }
    @Composable fun rupees(of: (StockInRecord) -> Long) = money(Permission.SeeMoneyTotals, Fmt.rs(month.sumOf(of)))
    BannerCard(padding = 16.dp, spacing = 12.dp) {
        Text("Collected this month", style = WyType.BannerLabel)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Fmt.munn(month.sumOf { it.kg }), Modifier.weight(1f), style = ts(28, 800, Color.White, letterSpacing = (-0.01).em))
            Text(rupees { it.total }, style = ts(18, 700, Color.White))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Part("Sawdust", rupees { it.sawdust }, Modifier.weight(1f))
            Part("Wages", rupees { it.wagesTotal }, Modifier.weight(1f))
            Part("Expenses", rupees { it.otherCosts }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Part(label: String, value: String, modifier: Modifier) = Column(modifier) {
    Text(label, style = WyType.BannerLabel)
    Text(value, style = ts(15, 700, Color.White), maxLines = 1)
}

/** The weight, the day and who it came from; at the end all it cost, and how much of that was other expenses. */
@Composable
private fun StockRow(r: StockInRecord, people: Map<String, Person>, last: Boolean) {
    val router = LocalRouter.current
    val from = remember(r, people) { r.pickups.map { it.sourceName(people) }.distinct() }
    ListRow(
        Fmt.munn(r.kg),
        subtitle = "${Fmt.dayMonth(r.date)} \u00b7 ${from.joinToString(", ") { tr(it) }}",
        last = last,
        onClick = { router.push(Route.StockInDetail(r.id)) },
        leading = { IconCircle(WyIcons.StockIn, Tones.Green, 40.dp) },
        trailing = {
            if (can(Permission.SeeMoneyTotals)) EndFigure(Fmt.rs(r.total), if (r.otherCosts > 0) "${tr("Expenses")} ${Fmt.rs(r.otherCosts)}" else null, Wy.Text)
        },
    )
}
