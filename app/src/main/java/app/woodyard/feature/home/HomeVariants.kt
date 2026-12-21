package app.woodyard.feature.home

import app.woodyard.ui.theme.WySize
import app.woodyard.data.model.Permission
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.PrimaryButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.useRepo
import app.woodyard.data.HomeSummary
import app.woodyard.ui.components.GlassBox
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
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
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

// ---------- First time: 3 setup steps ----------

private data class SetupStep(val title: String, val hint: String, val done: Boolean, val route: Route)

/** Home for a brand-new business: two steps, then the normal Home appears. */
@Composable
fun EmptyHomeScreen(summary: HomeSummary) {
    val steps = listOf(
        SetupStep("Add your first warehouse", "City, name, who is in charge", summary.hasWarehouse, Route.AddWarehouse),
        SetupStep("Add workshops", "Name, phone, photo, city", summary.hasWorkshop, Route.WorkshopForm()),
    )
    val next = steps.indexOfFirst { !it.done }
    val router = LocalRouter.current
    val repo = useRepo()
    val scope = rememberCoroutineScope()
    var skipping by remember { mutableStateOf(false) }
    var skipError by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().background(Wy.Page).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = WySize.Gutter), verticalAlignment = Alignment.CenterVertically) {
            Text("WoodYard", Modifier.weight(1f), style = ts(20, 800, Wy.Primary700))
            SavedDot()
            // Settings (account, language, dark mode, log out) must be reachable before the first entry too.
            IconButton(WyIcons.Settings, "Settings", { router.push(Route.Settings) }, color = Wy.Label)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = WySize.Gutter, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Let us get started", style = ts(26, 800))
                Text("2 small steps to get your business ready.", Modifier.padding(top = 4.dp), style = ts(15, 400, Wy.Muted))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.forEach { Box(Modifier.weight(1f).height(6.dp).clip(rounded(3)).background(if (it.done) Wy.MoneyIn else Wy.Border)) }
            }
            Card {
                steps.forEachIndexed { i, step -> SetupRow(i, step, i == next, i == steps.lastIndex) }
            }
            if (summary.hasWarehouse) {
                PrimaryButton("Skip for now", {
                    skipping = true
                    skipError = null
                    scope.launch {
                        try {
                            repo.skipOnboarding()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            skipError = e.message ?: "Could not save. Try again."
                        } finally {
                            skipping = false
                        }
                    }
                }, Modifier.fillMaxWidth(), ButtonSize.Block, loading = skipping)
                Text("You can add workshops and entries later.", style = WyType.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                skipError?.let { FieldError(it) }
            }
            Card(padding = PaddingValues(18.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconCircle(WyIcons.Warehouse, Tones.Green, 56.dp, 28.dp)
                    Text("No stock yet", style = WyType.Button)
                    Text(
                        "When you add stock, your warehouses, balances and today's entries will show here.",
                        Modifier.widthIn(max = 250.dp),
                        style = WyType.Muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupRow(index: Int, step: SetupStep, isNext: Boolean, last: Boolean) {
    val router = LocalRouter.current
    ListRow(
        step.title,
        subtitle = step.hint,
        last = last,
        modifier = if (isNext) Modifier.background(Wy.Primary50) else Modifier,
        titleStyle = if (step.done) ts(15, 700, Wy.Icon).copy(textDecoration = TextDecoration.LineThrough) else WyType.Section,
        onClick = { router.push(step.route) },
        leading = {
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(
                    when {
                        step.done -> Wy.MoneyIn
                        isNext -> Wy.Primary
                        else -> Wy.Icon
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (step.done) WyIcon(WyIcons.Check, 18.dp, Color.White, 3f)
                else Text("${index + 1}", style = ts(14, 700, Color.White))
            }
        },
        trailing = {
            if (step.done) Tag("Done", Tones.Success) else WyIcon(WyIcons.ChevronRight, 18.dp, Wy.Muted)
        },
    )
}

@Composable
private fun SavedDot() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Wy.MoneyIn))
        Text("All saved", style = ts(13, 600, Tones.Success.fg))
    }
}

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
            Tag(app.woodyard.app.LocalAccess.current.role.label, Tones.Off.copy(fg = Wy.Nav))
            app.woodyard.ui.components.IconButton(WyIcons.Bell, "Reminders", { router.push(Route.Reminders) }, color = Wy.Text)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) { DateAndSync() }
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

/** Banner for the assistant's own warehouse, with today's in and out. */
@Composable
private fun WarehouseBanner(warehouses: List<Warehouse>?, entries: List<Entry>) {
    if (warehouses == null) return SkeletonBanner()
    val warehouse = warehouses.firstOrNull() ?: return
    val (inKg, outKg) = remember(entries, warehouse.id) {
        var incoming = 0.0
        var outgoing = 0.0
        for (entry in entries) if (entry.warehouseId == warehouse.id) {
            if (entry.weightKg > 0) incoming += entry.weightKg else outgoing -= entry.weightKg
        }
        incoming to outgoing
    }
    BannerCard(spacing = 12.dp) {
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
            GlassBox("Came in today", "+" + Fmt.munn(inKg), Modifier.weight(1f))
            GlassBox("Went out today", Fmt.munn(outKg), Modifier.weight(1f))
        }
    }
}

/** Today's entries in the assistant's warehouse, shown as weight not money. */
@Composable
private fun StaffToday(warehouse: Warehouse?, entries: app.woodyard.data.Query<List<Entry>>) {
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
