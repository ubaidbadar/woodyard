package app.woodyard.feature.home

import app.woodyard.data.Query
import app.woodyard.app.LocalAccess
import app.woodyard.ui.theme.WySize
import app.woodyard.data.model.Permission
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.useRepo
import app.woodyard.ui.components.GlassBox
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.useLive
import app.woodyard.feature.common.visual
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.Tag
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

// ---------- Assistant: one warehouse, no money totals ----------

private val staffActions = listOf(
    QuickAction("Stock in", WyIcons.StockIn, Route.StockIn(), Permission.AddStockIn),
    QuickAction("Send truck", WyIcons.Truck, Route.SendTruck(), Permission.SendTrucks),
    QuickAction("Expense", WyIcons.Receipt, Route.Expense, Permission.AddExpenses),
    QuickAction("Move", WyIcons.Move, Route.MoveStock(), Permission.MoveStock),
)

/** Assistant's Home: their warehouse, what came and went today, no profit or balances. */
@Composable
fun StaffHomeScreen() {
    val router = LocalRouter.current
    Column(Modifier.fillMaxSize().background(Wy.Page).statusBarsPadding()) {
        HomeHeader {
            Tag(LocalAccess.current.role.label, Tones.Off.copy(fg = Wy.Nav))
            IconButton(WyIcons.Bell, "Reminders", { router.push(Route.Reminders) }, color = Wy.Text)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            StaffOverview()
        }
    }
}

@Composable
private fun StaffOverview() {
    val repo = useRepo()
    val today = LocalDate.now()
    val warehouses = useLive { repo.warehouses() }.data
    val entries = useLive(today) { repo.entries(today) }
    Box(Modifier.padding(horizontal = WySize.Gutter)) { WarehouseBanner(warehouses, entries.data.orEmpty()) }
    Column(Modifier.padding(horizontal = WySize.Gutter, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        QuickActions(staffActions)
        Notice(
            "Some things are hidden for you.",
            "The owner decides who can see money, balances and other warehouses.",
            NoticeKind.Info,
        )
        StaffToday(warehouses?.firstOrNull(), entries)
    }
}

/** Banner of the only warehouse, or the assistant's own, with today's in and out. */
@Composable
internal fun WarehouseBanner(warehouses: List<Warehouse>?, entries: List<Entry>, onClick: (() -> Unit)? = null) {
    if (warehouses == null) return SkeletonBanner()
    val warehouse = warehouses.firstOrNull() ?: return
    val (inKg, outKg) = remember(entries, warehouse.id) {
        var incoming = 0.0
        var outgoing = 0.0
        for (entry in entries) if (entry.warehouseId == warehouse.id && entry.status != EntryStatus.Cancelled) {
            if (entry.weightKg > 0) incoming += entry.weightKg else outgoing -= entry.weightKg
        }
        incoming to outgoing
    }
    BannerCard(onClick = onClick, spacing = 12.dp) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Sawdust in ${warehouse.name}", style = WyType.BannerLabel)
                Text(
                    buildAnnotatedString {
                        append(Fmt.munn(warehouse.stockKg, unit = false) + " ")
                        withStyle(SpanStyle(fontSize = 16.sp, fontWeight = ts(16, 600).fontWeight, letterSpacing = 0.em)) { append("munn") }
                    },
                    style = ts(36, 800, Color.White, letterSpacing = (-0.02).em),
                )
            }
            GlassPill("= ${Fmt.num(warehouse.stockKg)} kg")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            GlassBox("Came in today", (if (inKg > 0) "+" else "") + Fmt.munn(inKg), Modifier.weight(1f))
            GlassBox("Went out today", Fmt.munn(outKg), Modifier.weight(1f))
        }
    }
}

/** Today's entries in the assistant's warehouse, shown as weight not money. */
@Composable
private fun StaffToday(warehouse: Warehouse?, entries: Query<List<Entry>>) {
    val router = LocalRouter.current
    SectionHeader("Today, ${warehouse?.city.orEmpty()}", action = "All entries") { router.push(Route.DayBook) }
    QueryView(entries) { all ->
        val list = remember(all, warehouse?.id) {
            val kinds = setOf(EntryKind.StockIn, EntryKind.Truck, EntryKind.Expense, EntryKind.Move)
            all.filter { (it.warehouseId == null || it.warehouseId == warehouse?.id) && it.kind in kinds }
        }
        Card {
            list.forEachIndexed { i, e -> StaffRow(e, i == list.lastIndex) }
        }
    }
}

@Composable
private fun StaffRow(e: Entry, last: Boolean) {
    val (icon, tone) = e.kind.visual()
    val right = when {
        e.weightKg > 0 -> "+" + Fmt.munn(e.weightKg)
        e.weightKg < 0 -> "−" + Fmt.munn(-e.weightKg)
        else -> "Added"
    }
    ListRow(
        e.title + if (e.kind == EntryKind.Truck) " loaded" else "",
        subtitle = listOf(e.time, e.detail.substringAfter(" · ", e.detail)).filter { it.isNotBlank() }.joinToString(" · "),
        last = last,
        titleStyle = WyType.Body,
        titleLines = 2,
        leading = { IconCircle(icon, tone, 40.dp) },
        trailing = { Text(right, style = WyType.BodyStrong) },
    )
}
