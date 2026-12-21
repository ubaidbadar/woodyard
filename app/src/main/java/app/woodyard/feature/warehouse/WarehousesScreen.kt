package app.woodyard.feature.warehouse

import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextAlign
import app.woodyard.ui.components.card
import app.woodyard.ui.components.SkeletonBanner
import app.woodyard.ui.overlay.Sheet
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.overlay.Overlay
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.MenuRow
import app.woodyard.ui.components.CompactStats
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.BannerCard
import app.woodyard.app.tr
import app.woodyard.ui.theme.WySize
import app.woodyard.data.model.Permission
import app.woodyard.app.money
import app.woodyard.app.can
import app.woodyard.ui.components.SkeletonList
import app.woodyard.ui.components.SkeletonStats
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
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
import app.woodyard.feature.common.DetailIdentity
import app.woodyard.feature.common.PhotoThumb
import app.woodyard.feature.common.PhotoViewer
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.ProgressTrack
import app.woodyard.ui.components.DashedButton
import app.woodyard.ui.components.EmptyState
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Pill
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
                // With warehouses already listed, the plus in the top bar is enough.
                if (list.isEmpty() && can(Permission.ManageStaff)) DashedButton(
                    "Add warehouse", { router.push(Route.AddWarehouse) }, height = 52.dp, radius = 26.dp,
                    icon = WyIcons.Plus, color = Wy.Text, fontSize = 15, weight = 600,
                )
            }
        }
    }
}

/** White cards like "Cash in hand" on Home (rehan: no banner here). */
@Composable
private fun TotalCards(list: List<Warehouse>) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NoteCard("All warehouses", Fmt.munn(list.sumOf { it.stockKg }, unit = false), "munn", Fmt.count(list.size, "warehouse"), Modifier.weight(1f))
        NoteCard("Stock value", money(Permission.SeeMoneyTotals, Fmt.rs(list.sumOf { Math.round(it.stockKg / Fmt.KG_PER_MUNN * it.avgCostPerMunn) })), null, "all warehouses", Modifier.weight(1f))
    }
}

/** Label, a big number (with a small unit), and a muted line under it. */
@Composable
private fun NoteCard(label: String, value: String, unit: String?, note: String, modifier: Modifier) {
    Card(modifier, padding = WySize.PagePadding) {
        Text(label, style = ts(13, 500, Wy.Label))
        Text(
            buildAnnotatedString {
                append(value)
                if (unit != null) withStyle(SpanStyle(fontSize = 14.sp, fontWeight = ts(14, 500).fontWeight)) { append(" $unit") }
            },
            Modifier.padding(top = 2.dp),
            style = WyType.TabTitle,
        )
        Text(note, style = WyType.Muted)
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
                Text("${w.city} · In charge ${w.inCharge ?: "nobody"}", style = WyType.Muted)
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
    TabScreen(header = {
        TopBar("Warehouse") {
            warehouses.data?.firstOrNull { it.id == warehouseId }?.let { WarehouseMenu(it) }
        }
    }) {
        QueryView(warehouses, loading = { WarehouseSkeleton() }) { list ->
            val w = list.firstOrNull { it.id == warehouseId }
            if (w == null) {
                EmptyState(WyIcons.Warehouse, "Warehouse not found", "It may have been removed.")
                return@QueryView
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Identity(w)
                StockBanner(w)
                if (can(Permission.MoveStock)) Actions(w)
                MonthStats(w.id)
                Movements(w.id)
            }
        }
    }
}

/** Owner tools behind the three dots, like the menu on a workshop. */
@Composable
private fun WarehouseMenu(w: Warehouse) {
    if (!can(Permission.ManageStaff)) return
    val router = LocalRouter.current
    Overlay(trigger = { tools ->
        IconButton(WyIcons.MoreVertical, "More actions", tools.show, modifier = Modifier.card(Pill))
    }) { tools ->
        fun open(route: Route) {
            tools.hide()
            router.push(route)
        }
        Sheet(w.name, tools.hide) {
            Card {
                MenuRow(WyIcons.Edit, "Edit warehouse", onClick = { open(Route.EditWarehouse(w.id)) }, trailing = null)
                MenuRow(WyIcons.Trend, "Units and conversion", onClick = { open(Route.Units) }, last = true, trailing = null)
            }
        }
    }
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
        PhotoViewer(photo, w.name) { open ->
            PhotoThumb(photo, modifier.press(onClick = open), CircleShape)
        }
    } else PhotoThumb(photo, modifier, CircleShape)
}

/** Photo, name and address (opens the map). */
@Composable
private fun Identity(w: Warehouse) {
    val uri = LocalUriHandler.current
    val maps = when {
        w.pin.isNotBlank() -> "geo:${w.pin}?q=${w.pin}"
        w.address.isNotBlank() -> "geo:0,0?q=" + java.net.URLEncoder.encode("${w.address}, ${w.city}", "UTF-8")
        else -> null
    }
    DetailIdentity(
        name = w.name,
        subtitle = listOf(w.city, w.address).filter { it.isNotBlank() }.distinct().joinToString(" · ") +
            if (maps != null) " · Map" else "",
        leading = { WarehousePhoto(w, 56.dp, detail = true) },
        onSubtitleClick = maps?.let { link -> { runCatching { uri.openUri(link) }; Unit } },
    )
}

/** What is in stock and what it is worth. The average rate is money too, so it hides with the value. */
@Composable
private fun StockBanner(w: Warehouse) {
    BannerCard(spacing = 12.dp) {
        Column {
            Text("${tr("In stock")} · ${w.city}", style = ts(14, 600, Wy.OnBanner))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Fmt.munn(w.stockKg, unit = false), Modifier.alignByBaseline(), style = ts(38, 800, Color.White, letterSpacing = (-0.02).em))
                Text("munn", Modifier.alignByBaseline(), style = ts(16, 700, Wy.OnBanner))
                Text(
                    "= ${Fmt.num(w.stockKg)} ${tr("kg")}", Modifier.weight(1f).alignByBaseline(),
                    style = ts(13, 600, Wy.OnBanner), textAlign = TextAlign.End,
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .28f)))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Stock value", Modifier.weight(1f).alignByBaseline(), style = ts(14, 600, Wy.OnBanner))
                Text(
                    money(Permission.SeeMoneyTotals, Fmt.rs(Math.round(w.stockKg / Fmt.KG_PER_MUNN * w.avgCostPerMunn))),
                    Modifier.alignByBaseline(), style = ts(20, 800, Color.White),
                )
            }
            if (can(Permission.SeeMoneyTotals)) Text(
                "${Fmt.rs(w.avgCostPerMunn)} ${tr("per munn average")}", Modifier.fillMaxWidth(),
                style = ts(13, 400, Wy.OnBanner), textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun Actions(w: Warehouse) {
    val router = LocalRouter.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PrimaryButton(
            "Move stock", { router.push(Route.MoveStock(w.id)) },
            Modifier.weight(1f), ButtonSize.Block, icon = WyIcons.Move, padding = 10.dp,
        )
        OutlineButton(
            "Correct", { router.push(Route.StockCorrection(w.id)) },
            Modifier.weight(1f), icon = WyIcons.Edit, padding = 10.dp,
        )
    }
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

/** Green for stock coming in, red for stock going out, grey for corrections. */
@Composable
private fun MovementRow(e: Entry, last: Boolean) {
    val router = LocalRouter.current
    val day = if (e.date == LocalDate.now()) "Today" else Fmt.dayMonth(e.date)
    val plus = e.weightKg > 0
    val tone = when {
        e.kind == EntryKind.Correction -> Tones.Off
        plus -> Tones.Green
        else -> Tones.Danger
    }
    ListRow(
        e.title,
        subtitle = "$day · ${e.detail.substringAfterLast(" · ")}",
        last = last,
        titleStyle = WyType.Body,
        onClick = { if (e.refId != null && e.kind == EntryKind.Truck) router.push(Route.TruckDetail(e.refId)) },
        leading = { IconCircle(movementIcon[e.kind] ?: WyIcons.History, tone, 40.dp, 18.dp) },
        trailing = {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    (if (plus) "+" else "−") + Fmt.munn(kotlin.math.abs(e.weightKg), unit = false),
                    style = ts(14, 700, if (plus) Wy.MoneyIn else Wy.MoneyOut),
                )
                Text("munn", style = WyType.Muted)
            }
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
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SkeletonList(1, circle = 56.dp, inCard = false)
        SkeletonBanner()
        SkeletonList(3)
    }
}
