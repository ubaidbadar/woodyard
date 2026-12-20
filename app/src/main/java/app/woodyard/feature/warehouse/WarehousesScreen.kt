package app.woodyard.feature.warehouse

import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonBanner
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Warehouse
import app.woodyard.data.useLive
import app.woodyard.feature.home.GlassPill
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Chip
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.MainTab
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.TabHeader
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tone
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

@Composable
private fun WarehousesHeader() {
    val router = LocalRouter.current
    TabHeader("Warehouses") { IconButton(WyIcons.Plus, "Add warehouse", { router.push(Route.AddWarehouse) }, color = Wy.Text) }
}

/** Warehouses tab: total, then one card per warehouse with its share of all stock. */
@Composable
fun WarehousesScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    TabScreen(MainTab.Warehouses, header = { WarehousesHeader() }) {
        QueryView(useLive { repo.warehouses() }, loading = { WarehousesSkeleton() }) { list ->
            val total = list.sumOf { it.stockKg }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TotalBanner(list)
                if (list.isEmpty()) EmptyState(WyIcons.Warehouse, "No warehouse yet", "Add the place where you keep sawdust.")
                list.forEach { w -> WarehouseCard(w, total) { router.push(Route.WarehouseDetail(w.id)) } }
                DashedButton(
                    "Add warehouse", { router.push(Route.AddWarehouse) }, height = 52.dp, radius = 26.dp,
                    icon = WyIcons.Plus, color = Wy.Text, fontSize = 15, weight = 600,
                )
            }
        }
    }
}

@Composable
private fun TotalBanner(list: List<Warehouse>) {
    BannerCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("All warehouses", style = ts(13, 400, Wy.OnBanner))
                BigMunn(list.sumOf { it.stockKg }, 34)
            }
            Text(
                "${Fmt.count(list.size, "warehouse")}\n${Fmt.rs(list.sumOf { Math.round(it.stockKg / Fmt.KG_PER_MUNN * it.avgCostPerMunn) })} value",
                style = ts(13, 400, Wy.OnBanner),
                textAlign = TextAlign.End,
            )
        }
    }
}

/** "1,200 munn" with a smaller unit, white on green. */
@Composable
internal fun BigMunn(kg: Double, size: Int) {
    Text(
        buildAnnotatedString {
            append(Fmt.munn(kg, unit = false) + " ")
            withStyle(SpanStyle(fontSize = 16.sp, fontWeight = ts(16, 600).fontWeight, letterSpacing = 0.em)) { append("munn") }
        },
        style = ts(size, 800, Color.White, letterSpacing = (-0.02).em),
    )
}

@Composable
private fun WarehouseCard(w: Warehouse, total: Double, onClick: () -> Unit) {
    val share = if (total > 0) w.stockKg / total else 0.0
    Card(onClick = onClick, padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconCircle(WyIcons.Warehouse, Tones.Green, 44.dp, 22.dp)
            Column(Modifier.weight(1f)) {
                Text(w.name, style = ts(16, 600))
                Text("${w.city} · In charge ${w.inCharge ?: "nobody"}", style = WyType.Muted)
            }
            WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                buildAnnotatedString {
                    append(Fmt.munn(w.stockKg, unit = false) + " ")
                    withStyle(SpanStyle(fontSize = 14.sp, color = Wy.Muted, fontWeight = ts(14, 600).fontWeight)) { append("munn") }
                },
                Modifier.weight(1f),
                style = ts(24, 800),
            )
            Text("${Math.round(share * 100)}% of all stock", style = WyType.Muted)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(Pill).background(Wy.Line)) {
            Box(Modifier.fillMaxWidth(share.toFloat()).fillMaxHeight().background(Wy.Primary))
        }
    }
}

// ---------- One warehouse ----------

/** Warehouse detail, still inside the Warehouses tab: city chips switch between warehouses. */
@Composable
fun WarehouseDetailScreen(warehouseId: String) {
    val repo = useRepo()
    TabScreen(MainTab.Warehouses, header = { WarehousesHeader() }) {
        CityChips(warehouseId)
        QueryView(useLive(warehouseId) { repo.warehouses() }, loading = { WarehousesSkeleton(stats = true) }) { list ->
            val w = list.firstOrNull { it.id == warehouseId } ?: return@QueryView
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                DetailBanner(w)
                WarehouseActions(w)
                MonthCards(w.id)
                Movements(w.id)
            }
        }
    }
}

@Composable
private fun CityChips(current: String) {
    val repo = useRepo()
    val router = LocalRouter.current
    val list = useLive { repo.warehouses() }.data.orEmpty()
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { w -> Chip(w.city, w.id == current, { if (w.id != current) router.replace(Route.WarehouseDetail(w.id)) }) }
    }
}

@Composable
private fun DetailBanner(w: Warehouse) {
    BannerCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                val uri = LocalUriHandler.current
                val maps = when {
                    w.pin.isNotBlank() -> "geo:${w.pin}?q=${w.pin}"
                    w.address.isNotBlank() -> "geo:0,0?q=" + java.net.URLEncoder.encode("${w.address}, ${w.city}", "UTF-8")
                    else -> null
                }
                Text(
                    listOf(w.name, w.address).filter { it.isNotBlank() }.joinToString(" · ") + if (maps != null) " · Map" else "",
                    if (maps != null) Modifier.press { runCatching { uri.openUri(maps) } } else Modifier,
                    style = ts(13, 500, Wy.OnBanner),
                )
                BigMunn(w.stockKg, 36)
            }
            GlassPill("= ${Fmt.num(w.stockKg)} kg")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassStat("Average cost", "Rs ${w.avgCostPerMunn} / munn", Modifier.weight(1f))
            GlassStat("Stock value", Fmt.rs(Math.round(w.stockKg / Fmt.KG_PER_MUNN * w.avgCostPerMunn)), Modifier.weight(1f))
        }
    }
}

@Composable
private fun GlassStat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(rounded(14)).background(Color.White.copy(alpha = .2f))
            .border(1.dp, Color.White.copy(alpha = .35f), rounded(14)).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = ts(13, 400, Wy.OnBanner))
        Text(value, style = ts(16, 700, Color.White))
    }
}

/** Move / Correct / Edit icon tiles. */
@Composable
private fun WarehouseActions(w: Warehouse) {
    val router = LocalRouter.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ActionTile("Move", WyIcons.Move, Modifier.weight(1f)) { router.push(Route.MoveStock(w.id)) }
        ActionTile("Correct", WyIcons.Trend, Modifier.weight(1f)) { router.push(Route.StockCorrection(w.id)) }
        ActionTile("Edit", WyIcons.Edit, Modifier.weight(1f)) { router.push(Route.AddWarehouse) }
    }
}

@Composable
private fun ActionTile(label: String, icon: WyIconPath, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.softShadow(rounded(20)).background(Wy.Card, rounded(20)).press(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WyIcon(icon, 22.dp, Wy.Primary700)
        Text(label, style = ts(13, 600))
    }
}

/** In, out and costs this month. Reads one small counter document. */
@Composable
private fun MonthCards(warehouseId: String) {
    val repo = useRepo()
    val month = YearMonth.now()
    val m = useLive(warehouseId, month) { repo.warehouseMonth(warehouseId, month) }.data ?: return SkeletonStats(3, columns = 3)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallStat("In this month", Fmt.munn(m.inKg, unit = false), Wy.MoneyIn, Modifier.weight(1f))
        SmallStat("Out this month", Fmt.munn(m.outKg, unit = false), Wy.MoneyOut, Modifier.weight(1f))
        SmallStat("Costs", Fmt.rs(m.costs), Wy.Text, Modifier.weight(1f))
    }
}

@Composable
private fun SmallStat(label: String, value: String, color: Color, modifier: Modifier) {
    Card(modifier, padding = PaddingValues(12.dp)) {
        Text(label, style = WyType.Muted)
        Text(value, style = ts(16, 800, color))
    }
}

@Composable
private fun Movements(warehouseId: String) {
    val repo = useRepo()
    SectionHeader("Stock movements", note = "in munn")
    QueryView(useLive(warehouseId) { repo.movements(warehouseId) }) { list ->
        if (list.isEmpty()) EmptyState(WyIcons.History, "No movements yet", "Stock in, trucks and moves for this warehouse show here.")
        else Card { list.forEachIndexed { i, e -> MovementRow(e, i == list.lastIndex) } }
    }
}

private val movementIcon = mapOf(
    EntryKind.StockIn to WyIcons.StockIn,
    EntryKind.Truck to WyIcons.Upload,
    EntryKind.Move to WyIcons.Move,
    EntryKind.Correction to WyIcons.Trend,
)

@Composable
private fun MovementRow(e: Entry, last: Boolean) {
    val router = LocalRouter.current
    val day = if (e.date == LocalDate.now()) "Today" else Fmt.dayMonth(e.date)
    ListRow(
        e.title,
        subtitle = "$day · ${e.detail.substringAfterLast(" · ")}",
        last = last,
        titleStyle = ts(14, 600),
        divider = Color.Transparent,
        onClick = { if (e.refId != null && e.kind == EntryKind.Truck) router.push(Route.TruckDetail(e.refId)) },
        leading = { IconCircle(movementIcon[e.kind] ?: WyIcons.History, Tone(Wy.Card, Wy.Label), 40.dp) },
        trailing = {
            val plus = e.weightKg > 0
            Text(
                (if (plus) "+" else "−") + Fmt.munn(kotlin.math.abs(e.weightKg), unit = false),
                style = ts(14, 700, if (plus) Wy.MoneyIn else Wy.MoneyOut),
            )
        },
    )
}

/** Banner, then month numbers (detail) or warehouse cards (list), while the warehouses load. */
@Composable
private fun WarehousesSkeleton(stats: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(if (stats) 14.dp else 12.dp)) {
        SkeletonBanner(pills = if (stats) 0 else 2)
        if (stats) SkeletonStats(3, columns = 3) else SkeletonList(2, circle = 44.dp)
    }
}
