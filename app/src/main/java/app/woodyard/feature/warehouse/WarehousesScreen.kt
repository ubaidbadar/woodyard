package app.woodyard.feature.warehouse

import app.woodyard.ui.components.RecordList
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.Figure
import app.woodyard.ui.components.SkeletonSummary
import app.woodyard.ui.components.SummaryCard
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.EqualCards
import app.woodyard.ui.components.EndFigure
import app.woodyard.ui.components.lineAbove
import kotlin.math.abs
import java.net.URLEncoder
import androidx.compose.ui.platform.UriHandler
import android.content.ActivityNotFoundException
import app.woodyard.data.model.priceOf
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.CompactStats
import app.woodyard.ui.components.ButtonSize
import app.woodyard.app.tr
import app.woodyard.ui.theme.WySize
import app.woodyard.data.model.Permission
import app.woodyard.app.money
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.woodyard.app.useRepo
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.Warehouse
import app.woodyard.data.useLive
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.press
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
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
    TopBar("Warehouses") {
        if (can(Permission.ManageStaff)) IconButton(WyIcons.Plus, "Add warehouse", { router.push(Route.AddWarehouse) }, color = Wy.Text)
    }
}

/** Warehouses tab: total, then one card per warehouse with its share of all stock. */
@Composable
fun WarehousesScreen() {
    val repo = useRepo()
    val router = LocalRouter.current
    TabScreen(header = { WarehousesHeader() }) {
        QueryView(useLive { repo.warehouses() }, loading = { WarehousesSkeleton() }) { list ->
            val total = list.sumOf { it.stockKg }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TotalCards(list)
                if (list.isEmpty()) EmptyState(WyIcons.Warehouse, "No warehouse yet", "Add the place where you keep sawdust.")
                list.forEach { w -> WarehouseCard(w, total) { router.push(Route.WarehouseDetail(w.id)) } }
            }
        }
    }
}

/** White cards like "Cash in hand" on Home (rehan: no banner here). */
@Composable
private fun TotalCards(list: List<Warehouse>) {
    EqualCards { half ->
        StatCard("All warehouses", Fmt.munn(list.sumOf { it.stockKg }, unit = false), half, note = Fmt.count(list.size, "warehouse"), size = 22, unit = "munn")
        StatCard("Stock value", money(Permission.SeeMoneyTotals, Fmt.rs(list.sumOf { priceOf(it.stockKg, it.avgCostPerMunn) })), half, note = "all warehouses", size = 22)
    }
}

@Composable
private fun WarehouseCard(w: Warehouse, total: Double, onClick: () -> Unit) {
    val share = if (total > 0) w.stockKg / total else 0.0
    Card(onClick = onClick, padding = PaddingValues(16.dp), spacing = 12.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            WarehousePhoto(w, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(w.name, style = ts(16, 600))
                Text("${w.city} · In charge ${w.inCharge ?: "owner"}", style = WyType.Muted)
            }
            WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Icon)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                buildAnnotatedString {
                    append(Fmt.munn(w.stockKg, unit = false) + " ")
                    withStyle(SpanStyle(fontSize = 14.sp, color = Wy.Muted, fontWeight = WyType.Body.fontWeight)) { append("munn") }
                },
                Modifier.weight(1f),
                style = ts(24, 800),
            )
            Text("${Math.round(share * 100)}% of all stock", style = WyType.Muted)
        }
        ProgressTrack(share.toFloat(), trackColor = Wy.Line)
    }
}

// ---------- One warehouse ----------

/** Warehouse detail, still inside the Warehouses tab. Go back to pick another warehouse. */
@Composable
fun WarehouseDetailScreen(warehouseId: String) {
    val repo = useRepo()
    val warehouses = useLive { repo.warehouses() }
    Screen(
        top = { WarehouseTopBar(warehouses.data?.firstOrNull { it.id == warehouseId }) },
        contentPadding = PaddingValues(0.dp),
        scroll = false,
    ) {
        QueryView(warehouses, Modifier.padding(horizontal = WySize.Gutter), loading = { WarehouseSkeleton() }) { list ->
            val w = list.firstOrNull { it.id == warehouseId }
            if (w == null) EmptyState(WyIcons.Warehouse, "Warehouse not found", "It may have been removed.") else WarehousePage(w)
        }
    }
}

/** What is in it and this month, then every movement: only the rows on screen exist. */
@Composable
private fun WarehousePage(w: Warehouse) {
    val repo = useRepo()
    val movements = useLive(w.id) { repo.movements(w.id) }
    RecordList(
        movements.data.orEmpty(), { it.id }, WySize.ListPadding, WySize.SectionGap,
        header = {
            StockCard(w)
            if (can(Permission.MoveStock)) MoveStockButton(w)
            MonthStats(w.id)
            SectionHeader("Stock movements", note = "in munn")
        },
        empty = {
            QueryView(movements) { EmptyState(WyIcons.History, "No movements yet", "Stock in, trucks and moves for this warehouse show here.") }
        },
    ) { e, last, part -> MovementRow(e, last, part) }
}

/** One Edit button for the owner. Units and conversion stay in Settings. */
@Composable
private fun WarehouseEdit(w: Warehouse) {
    if (!can(Permission.ManageStaff)) return
    val router = LocalRouter.current
    IconButton(WyIcons.Edit, "Edit warehouse", { router.push(Route.EditWarehouse(w.id)) }, color = Wy.Text, iconSize = 20.dp)
}

/** Keep the warehouse icon for old records and use the existing round photo thumbnail when available. */
@Composable
private fun WarehousePhoto(w: Warehouse, size: Dp, detail: Boolean = false) {
    val photo = w.photo
    if (photo == null) {
        IconCircle(WyIcons.Warehouse, Tones.Green, size, size / 2)
        return
    }
    val modifier = Modifier.size(size).testTag(if (detail) "warehouse-detail-photo-${w.id}" else "warehouse-list-photo-${w.id}")
    if (detail) {
        PhotoViewer(listOf(photo), w.name) { open ->
            PhotoThumb(photo, modifier.press(onClick = open), CircleShape)
        }
    } else PhotoThumb(photo, modifier, CircleShape)
}

/** Back, photo, name and address (opens the map), then the ⋮ menu. Same header as a person's page. */
@Composable
private fun WarehouseTopBar(w: Warehouse?) {
    if (w == null) return TopBar("")
    val uri = LocalUriHandler.current
    val maps = when {
        w.pin.isNotBlank() -> "geo:${w.pin}?q=${w.pin}"
        w.address.isNotBlank() -> "geo:0,0?q=" + URLEncoder.encode("${w.address}, ${w.city}", "UTF-8")
        else -> null
    }
    TopBar(
        w.name,
        subtitle = listOf(w.city, w.address).filter { it.isNotBlank() }.distinct().joinToString(" · ") +
            if (maps != null) " · Map" else "",
        leading = { WarehousePhoto(w, WySize.HeaderPhoto, detail = true) },
        onSubtitleClick = maps?.let { link -> { uri.openIfPossible(link) } },
    ) {
        if (can(Permission.MoveStock)) {
            val router = LocalRouter.current
            IconButton(WyIcons.Scale, "Correct", { router.push(Route.StockCorrection(w.id)) }, color = Wy.Text, iconSize = 22.dp)
        }
        WarehouseEdit(w)
    }
}

/** What is in stock and what it is worth. The average rate is money too, so it hides with the value. */
@Composable
private fun StockCard(w: Warehouse) {
    SummaryCard("${tr("In stock")} · ${w.city}", Fmt.munn(w.stockKg), "= ${Fmt.num(w.stockKg)} ${tr("kg")}") {
        Row(Modifier.lineAbove(gap = WySize.SectionGap), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("Stock value", money(Permission.SeeMoneyTotals, Fmt.rs(priceOf(w.stockKg, w.avgCostPerMunn))), Modifier.weight(1f))
            if (can(Permission.SeeMoneyTotals)) Figure("Average per munn", Fmt.rs(w.avgCostPerMunn), Modifier.weight(1f))
        }
    }
}

/** Moving needs a second warehouse. Correcting the count is the scale icon at the top. */
@Composable
private fun MoveStockButton(w: Warehouse) {
    val router = LocalRouter.current
    val repo = useRepo()
    if (useLive { repo.warehouses() }.data.orEmpty().size < 2) return
    PrimaryButton(
        "Move stock", { router.push(Route.MoveStock(w.id)) },
        Modifier.fillMaxWidth(), ButtonSize.Block, icon = WyIcons.Move, padding = 10.dp,
    )
}

/** In, out and costs this month. Reads one small counter document. */
@Composable
private fun MonthStats(warehouseId: String) {
    val repo = useRepo()
    val month = YearMonth.now()
    val m = useLive(warehouseId, month) { repo.warehouseMonth(warehouseId, month) }.data ?: return SkeletonStats(3, columns = 3)
    fun signed(kg: Double, sign: String) = (if (kg > 0) sign else "") + Fmt.munn(kg, unit = false)
    CompactStats(
        listOf(
            "In this month" to signed(m.inKg, "+"),
            "Out this month" to signed(m.outKg, "−"),
            "Costs" to Fmt.rs(m.costs),
        ),
        colors = listOf(Wy.MoneyIn, Wy.MoneyOut, Wy.Text),
    )
}

private val movementIcon = mapOf(
    EntryKind.StockIn to WyIcons.StockIn,
    EntryKind.Truck to WyIcons.Upload,
    EntryKind.Move to WyIcons.Move,
    EntryKind.Correction to WyIcons.Trend,
)

/** Green for stock coming in, red for stock going out, grey for corrections. */
@Composable
private fun MovementRow(e: Entry, last: Boolean, modifier: Modifier) {
    val router = LocalRouter.current
    val day = if (e.date == LocalDate.now()) "Today" else Fmt.dayMonth(e.date)
    val plus = e.weightKg > 0
    val tone = when {
        e.kind == EntryKind.Correction -> Tones.Off
        plus -> Tones.Green
        else -> Tones.Danger
    }
    ListRow(
        e.title, modifier,
        subtitle = "$day · ${e.detail.substringAfterLast(" · ")}",
        last = last,
        titleStyle = WyType.Body,
        onClick = { if (e.refId != null && e.kind == EntryKind.Truck) router.push(Route.TruckDetail(e.refId)) },
        leading = { IconCircle(movementIcon[e.kind] ?: WyIcons.History, tone, 40.dp, 18.dp) },
        trailing = {
            EndFigure(Fmt.sign(plus) + Fmt.munn(abs(e.weightKg), unit = false), "munn", if (plus) Wy.MoneyIn else Wy.MoneyOut)
        },
    )
}

/** Stat cards, then warehouse cards, while the list loads. */
@Composable
private fun WarehousesSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonStats(2)
        SkeletonList(2, circle = 44.dp)
    }
}

@Composable
private fun WarehouseSkeleton() {
    Column(Modifier.padding(WySize.ListPadding), verticalArrangement = Arrangement.spacedBy(WySize.SectionGap)) {
        SkeletonSummary()
        SkeletonList(3)
    }
}

/** Opens a map link; a phone without a maps app simply stays where it is. */
private fun UriHandler.openIfPossible(link: String) {
    try { openUri(link) } catch (_: IllegalArgumentException) { } catch (_: ActivityNotFoundException) { }
}
