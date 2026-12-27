package app.woodyard.feature.home

import app.woodyard.data.StockSum
import app.woodyard.data.Whose
import app.woodyard.data.owners
import app.woodyard.app.can
import app.woodyard.ui.components.SplitBar
import app.woodyard.ui.components.dotBefore
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import app.woodyard.ui.overlay.choices
import app.woodyard.ui.overlay.MenuItem
import app.woodyard.ui.overlay.MenuGroup
import app.woodyard.ui.overlay.DropDown
import app.woodyard.app.useAuth
import app.woodyard.ui.components.InkRow
import androidx.compose.runtime.computedStateOf
import app.woodyard.ui.components.GlassPill
import app.woodyard.ui.components.EqualCards
import androidx.compose.ui.text.style.TextOverflow
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.app.LocalAccess
import app.woodyard.app.money
import app.woodyard.data.model.Permission
import androidx.compose.foundation.layout.aspectRatio
import app.woodyard.ui.components.SkeletonStats
import app.woodyard.ui.components.SkeletonBanner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.woodyard.data.HomeSummary
import app.woodyard.data.Query
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.SkeletonList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.app.tr
import app.woodyard.app.useRepo
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Role
import app.woodyard.data.useLive
import app.woodyard.feature.auth.BusinessTitle
import app.woodyard.feature.common.visual
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.navigation.BalanceTab
import app.woodyard.ui.components.BannerCard
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.IconButton
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.ListRow
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.QueryView
import app.woodyard.ui.components.SectionHeader
import app.woodyard.ui.components.StatCard
import app.woodyard.ui.components.TabScreen
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import app.woodyard.util.Fmt
import java.time.LocalDate

/**
 * Home. The screen itself holds no data: each block below subscribes to only what it shows,
 * so a new entry re-draws the "Today" list and nothing else.
 */
@Composable
fun HomeScreen(summary: State<Query<HomeSummary>>?) {
    // Staff who may not see money totals get the simple Home (their warehouse, today, no money).
    val access = LocalAccess.current
    if (access.role != Role.Owner && !access.can(Permission.SeeMoneyTotals)) return StaffHomeScreen()

    val router = LocalRouter.current
    // Do not show the dashboard until we know whether this business is still being set up.
    if (summary == null) return LoadingHome()
    val dashboard by remember(summary, access.role) {
        computedStateOf {
            summary.value.data?.let { access.role != Role.Owner || it.setupDone } == true
        }
    }
    var justSetUp by remember { mutableStateOf(false) }
    if (!dashboard) {
        val home = summary.value.data ?: return LoadingHome(summary.value)
        return SetupScreen(home) { justSetUp = true }
    }

    TabScreen(header = { HomeHeader() }) {
        OfflineNotice()
        if (justSetUp) Notice("You are ready.", "Start with your first stock in.", NoticeKind.Success)
        StockBanner()
        MoneyCards(summary)
        QuickActions(Quick.StockIn, Quick.SendTruck, Quick.Payment, Quick.Expense)
        SectionHeader(tr("Today"), Modifier.padding(top = 2.dp), action = tr("Day book")) { router.push(Route.DayBook) }
        TodayList()
    }
}

@Composable
private fun LoadingHome(summary: Query<HomeSummary> = Query()) {
    Screen(top = { HomeHeader(actions = {}) }) {
        QueryView(summary, loading = {
            SkeletonBanner()
            SkeletonStats(4)
            SkeletonList(3)
        }) {}
    }
}

@Composable
internal fun HomeHeader(actions: @Composable () -> Unit = { HomeActions() }) {
    Row(
        Modifier.fillMaxWidth().height(WySize.Header).padding(horizontal = WySize.Gutter),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) { BusinessMenu { DateAndSync() } }
        InkRow(before = 14.dp, content = actions)
    }
}

/** The business, and for an owner the way to the others: a tap on it opens the list, where one more can be added. */
@Composable
private fun BusinessMenu(under: @Composable () -> Unit) {
    val auth = useAuth()
    val router = LocalRouter.current
    val scope = rememberCoroutineScope()
    val open = auth.business.collectAsState().value
    val all = useLive(open?.id) { auth.businesses() }.data.orEmpty()
    if (open?.role != Role.Owner && all.size < 2) return BusinessTitle(under = under)
    DropDown("Switch business", {
        listOf(
            choices(null, all.map { it.id to it.name }, open?.id) { id -> if (id != null && id != open?.id) scope.launch { auth.openBusiness(id); router.reset(Route.Home) } },
            MenuGroup(null, listOf(MenuItem("Add business", end = WyIcons.Plus) { router.push(Route.SetUpBusiness) })),
        )
    }, start = true) { show ->
        BusinessTitle(Modifier.press(onClick = show), after = { WyIcon(WyIcons.ChevronDown, 18.dp, Wy.Muted) }, under = under)
    }
}

@Composable
private fun HomeActions() {
    val router = LocalRouter.current
    IconButton(WyIcons.Search, "Search", { router.push(Route.Search) }, color = Wy.Text)
    IconButton(WyIcons.Bell, "Reminders", { router.push(Route.Reminders) }, color = Wy.Text)
}

/** "Wednesday, 23 Dec" under the business name, with a dot that says whether everything is saved. Listens to sync status only. */
@Composable
private fun DateAndSync() {
    val repo = useRepo()
    val sync = useLive { repo.sync() }.data
    val router = LocalRouter.current
    val today = LocalDate.now()
    val problem = sync?.problem != null
    val offline = sync != null && !sync.online
    val dot = when {
        problem -> Wy.MoneyOut
        offline -> Wy.Warning
        else -> Wy.Online
    }
    val status = tr(if (problem) "Not sent" else if (offline) "Offline" else "All saved")
    Row(
        Modifier.then(if (problem) Modifier.press { router.push(Route.SyncProblem) } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${Fmt.weekday(today)}, ${Fmt.dayMonth(today)}", style = WyType.Muted, maxLines = 1)
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot).semantics { contentDescription = status })
        if (problem || offline) Text(status, style = ts(13, 600, dot), maxLines = 1)
    }
}

/** While there is no internet: how many entries wait on this phone. */
@Composable
private fun OfflineNotice() {
    val repo = useRepo()
    val sync = useLive { repo.sync() }.data
    if (sync == null || sync.online) return
    Notice(
        "No internet. ${sync.waiting} entries waiting.",
        "Everything is saved on this phone. It will send by itself when the internet is back.",
        NoticeKind.Offline,
    )
}

/** Big green card. One warehouse: what came in and went out today. More: the total and a bar split between them. */
@Composable
private fun StockBanner() {
    val repo = useRepo()
    val router = LocalRouter.current
    val warehouses = useLive { repo.warehouses() }
    val lots = useLive { repo.lots() }
    // Both first, so the card does not grow under the finger.
    if (warehouses.data == null && warehouses.error == null || lots.loading) return SkeletonBanner()
    val seesOwners = can(Permission.SeeProfit)
    val owners = remember(warehouses.data, lots.data, seesOwners) {
        if (!seesOwners) null else warehouses.data.orEmpty().map { lots.data.orEmpty().owners(it) }
            .fold(StockSum(0.0, 0) to StockSum(0.0, 0)) { (mine, shared), (m, s) -> mine + m to shared + s }.takeIf { it.second.kg > 0.001 }
    }
    if (warehouses.data?.size == 1) {
        val today = LocalDate.now()
        val entries = useLive(today) { repo.entries(today) }.data.orEmpty()
        return WarehouseBanner(warehouses.data, entries, owners) { router.push(Route.Warehouses) }
    }
    BannerCard(onClick = { router.push(Route.Warehouses) }) {
        val list = warehouses.data.orEmpty()
        val total = list.sumOf { it.stockKg }
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(tr("Total sawdust in stock"), style = ts(13, 500, Wy.OnBanner))
                Text(
                    buildAnnotatedString {
                        append(Fmt.munn(total, unit = false) + " ")
                        withStyle(SpanStyle(fontSize = 16.sp, fontWeight = ts(16, 600).fontWeight, color = Wy.OnBanner, letterSpacing = 0.em)) { append(tr("munn")) }
                    },
                    Modifier.padding(top = 2.dp),
                    style = ts(36, 800, Color.White, letterSpacing = (-0.02).em),
                )
            }
            GlassPill("= ${Fmt.num(total)} kg")
        }
        StockBar(list.map { it.stockKg })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            list.take(3).forEachIndexed { i, w ->
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(barShade(i)))
                        Text(w.city, style = WyType.BannerLabel, maxLines = 1)
                    }
                    Text(Fmt.munn(w.stockKg, unit = false), Modifier.padding(top = 2.dp), style = WyType.BannerValue)
                }
            }
        }
        owners?.let { (mine, shared) -> BannerOwners(mine, shared) }
    }
}

/** What is there now: how much is only yours and how much is shared, with what it cost. White and amber, as green would not show on the banner. */
@Composable
internal fun BannerOwners(mine: StockSum, shared: StockSum) {
    SplitBar(listOf(mine.kg to Color.White, shared.kg to Wy.Shared), height = 10.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple(Whose.Mine, mine, Color.White), Triple(Whose.Shared, shared, Wy.Shared)).forEach { (whose, sum, color) ->
            Column(Modifier.weight(1f)) {
                Text(whose.label, Modifier.dotBefore(color), style = WyType.BannerLabel, maxLines = 1)
                Text(Fmt.munn(sum.kg), Modifier.padding(top = 2.dp), style = WyType.BannerValue, maxLines = 1)
                if (can(Permission.SeeMoneyTotals)) Text(Fmt.rs(sum.cost), style = WyType.BannerLabel, maxLines = 1)
            }
        }
    }
}

internal fun barShade(i: Int) = when (i) {
    0 -> Color.White
    1 -> Color.White.copy(alpha = .65f)
    else -> Color.White.copy(alpha = .2f)
}

/** 10 px bar split by warehouse share, 3 px gaps. */
@Composable
private fun StockBar(parts: List<Double>) {
    val total = parts.sum().takeIf { it > 0 } ?: return
    Row(Modifier.fillMaxWidth().height(10.dp).clip(Pill), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        parts.forEachIndexed { i, kg ->
            if (kg > 0) Box(Modifier.weight((kg / total).toFloat()).fillMaxHeight().background(barShade(i)))
        }
    }
}

/** 2 x 2 money cards. Each opens the list behind its number. */
@Composable
private fun MoneyCards(summary: State<Query<HomeSummary>>) {
    val router = LocalRouter.current
    QueryView(summary.value, loading = { SkeletonStats(4) }) { s ->
        Column(verticalArrangement = Arrangement.spacedBy(WySize.FieldGap)) {
            EqualCards { half ->
                StatCard(tr("Cash in hand"), money(Permission.SeeMoneyTotals, Fmt.rsMinus(s.cashInHand)), half, if (s.cashInHand < 0) Wy.MoneyOut else Wy.Text) { router.push(Route.DayBook) }
                StatCard(tr("Advance given"), money(Permission.SeeAdvance, Fmt.rs(s.advanceGiven)), half, Wy.Primary700) { router.push(Route.Balances(BalanceTab.Advance)) }
            }
            EqualCards { half ->
                StatCard(tr("To take (buyers)"), money(Permission.SeeBuyerBalances, Fmt.rs(s.toTake)), half, Wy.Online) { router.push(Route.Balances(BalanceTab.ToTake)) }
                StatCard(tr("To give (wages, rent)"), money(Permission.SeeAdvance, Fmt.rs(s.toGive)), half, Wy.ToGive) { router.push(Route.Balances(BalanceTab.ToGive)) }
            }
        }
    }
}

/** The entries that are one tap away on Home, for the owner and for staff. */
internal enum class Quick(val label: String, val icon: WyIconPath, val route: Route, val needs: Permission) {
    StockIn("Stock in", WyIcons.StockIn, Route.StockIn(), Permission.AddStockIn),
    SendTruck("Send truck", WyIcons.Truck, Route.SendTruck(), Permission.SendTrucks),
    Payment("Payment", WyIcons.Cash, Route.Payment(), Permission.AddMoney),
    Expense("Expense", WyIcons.Receipt, Route.Expense, Permission.AddExpenses),
    Move("Move", WyIcons.Move, Route.MoveStock(), Permission.MoveStock),
}

/** Four white tiles under the money cards. */
@Composable
internal fun QuickActions(vararg actions: Quick) {
    val router = LocalRouter.current
    val access = LocalAccess.current
    val allowed = actions.filter { access.can(it.needs) }
    if (allowed.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        allowed.forEach { a ->
            Column(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f) // always square, so every tile is the same size on any phone
                    .softShadow(rounded(20))
                    .background(Wy.Card, rounded(20))
                    .press { router.push(a.route) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                WyIcon(a.icon, 22.dp, Wy.Primary700)
                Text(tr(a.label), style = ts(13, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Today's entries. Listens to today's entries only. */
@Composable
private fun TodayList() {
    val repo = useRepo()
    val router = LocalRouter.current
    val today = LocalDate.now()
    QueryView(useLive(today) { repo.entries(today) }) { entries ->
        val shown = entries.filter { it.kind == EntryKind.StockIn || it.kind == EntryKind.Truck }.ifEmpty { entries }.take(3)
        Card {
            shown.forEachIndexed { i, e ->
                val (icon, tone) = when (e.kind) {
                    EntryKind.StockIn -> WyIcons.ArrowDown to Tones.Green
                    EntryKind.Truck -> WyIcons.TruckBody to Tones.Buyer
                    else -> e.kind.visual()
                }
                ListRow(
                    e.title,
                    subtitle = e.detail,
                    last = i == shown.lastIndex,
                    titleStyle = WyType.Body,
                    divider = Wy.Line,
                    cancelled = e.status == EntryStatus.Cancelled,
                    onClick = {
                        router.push(
                            when {
                                e.kind == EntryKind.Truck && e.refId != null -> Route.TruckDetail(e.refId)
                                e.kind == EntryKind.StockIn && e.status != EntryStatus.Cancelled -> Route.StockInDetail(e.id)
                                else -> Route.DayBook
                            },
                        )
                    },
                    leading = { IconCircle(icon, tone) },
                    trailing = { Text(Fmt.rs(e.amount), style = WyType.Body) },
                )
            }
        }
    }
}
