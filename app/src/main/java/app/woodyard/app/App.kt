package app.woodyard.app

import app.woodyard.feature.truck.SellStockScreen
import app.woodyard.feature.auth.AddPhoneScreen
import androidx.compose.runtime.computedStateOf
import app.woodyard.feature.workshop.WorkshopsScreen
import app.woodyard.feature.workshop.WorkshopDetailScreen
import app.woodyard.feature.settings.StaffPermissionsScreen
import app.woodyard.feature.settings.CitiesScreen
import app.woodyard.feature.settings.BusinessDetailsScreen
import app.woodyard.feature.home.MoreScreen
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.bottomBarSpace
import app.woodyard.ui.components.LocalBottomBarSpace
import app.woodyard.ui.theme.WyMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.woodyard.data.useLiveState
import app.woodyard.navigation.Visit
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import app.woodyard.feature.auth.ChooseBusinessScreen
import app.woodyard.feature.auth.CreateAccountScreen
import app.woodyard.feature.auth.PinLockScreen
import app.woodyard.feature.auth.SetUpBusinessScreen
import app.woodyard.feature.home.HomeScreen
import app.woodyard.feature.records.CancelEntrySheet
import app.woodyard.feature.records.DayBookScreen
import app.woodyard.feature.records.StockReportScreen
import app.woodyard.feature.records.BusinessReportScreen
import app.woodyard.feature.records.RemindersScreen
import app.woodyard.feature.records.ReportsScreen
import app.woodyard.feature.records.SearchScreen
import app.woodyard.feature.records.SlipsScreen
import app.woodyard.feature.money.BalancesScreen
import app.woodyard.feature.money.ExpenseScreen
import app.woodyard.feature.money.PayWagesScreen
import app.woodyard.feature.money.EditPaymentScreen
import app.woodyard.feature.money.PaymentScreen
import app.woodyard.feature.people.PeopleScreen
import app.woodyard.feature.people.LedgerScreen
import app.woodyard.feature.people.PersonFormScreen
import app.woodyard.feature.warehouse.AddWarehouseScreen
import app.woodyard.feature.warehouse.MoveStockScreen
import app.woodyard.feature.warehouse.StockCorrectionScreen
import app.woodyard.feature.warehouse.WarehouseDetailScreen
import app.woodyard.feature.warehouse.WarehousesScreen
import app.woodyard.feature.stockin.StockInDetailScreen
import app.woodyard.feature.stockin.StockListScreen
import app.woodyard.feature.truck.SendTruckScreen
import app.woodyard.feature.truck.TruckDetailScreen
import app.woodyard.feature.stockin.StockInScreen
import app.woodyard.feature.common.SavedScreen
import app.woodyard.feature.home.NewEntrySheet
import app.woodyard.feature.auth.ForgotPasswordScreen
import app.woodyard.feature.auth.LoginScreen
import app.woodyard.feature.settings.AccountScreen
import app.woodyard.feature.settings.AddStaffScreen
import app.woodyard.feature.settings.BackupScreen
import app.woodyard.feature.settings.ChangeLogScreen
import app.woodyard.feature.settings.ExpenseTypesScreen
import app.woodyard.feature.settings.SettingsScreen
import app.woodyard.feature.settings.StaffScreen
import app.woodyard.feature.settings.SyncProblemScreen
import app.woodyard.feature.settings.UnitsScreen
import app.woodyard.feature.auth.ResetPasswordScreen
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.navigation.rememberRouter
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.overlay.PortalHost
import app.woodyard.ui.overlay.SheetHost
import app.woodyard.platform.useReminderAlarms
import app.woodyard.data.useLive
import app.woodyard.data.Query
import app.woodyard.data.HomeSummary
import app.woodyard.data.model.Role
import app.woodyard.data.model.Permission
import app.woodyard.ui.components.BottomNav
import app.woodyard.ui.components.mainTabForRoute
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WoodYardTheme

/** Keeps 9 AM phone alarms in step with the open business's reminders. */
@Composable
private fun ReminderAlarms(businessId: String?) {
    val repo = useRepo()
    val reminders = if (businessId != null) useLive(businessId) { repo.reminders() }.data else null
    useReminderAlarms(reminders)
}

/** The whole app: theme, services, router and the portal for sheets. */
@Composable
fun WoodYardApp(services: Services, start: Route = Route.Login, router: Router = rememberRouter(start)) {
    CompositionLocalProvider(LocalServices provides services, LocalRouter provides router) {
        WoodYardTheme {
            val session by services.auth.session.collectAsState()
            val activeBusiness by services.auth.business.collectAsState()
            val redirect = sessionRedirect(router.root, session != null, activeBusiness != null)
            LaunchedEffect(redirect) { redirect?.let(router::reset) }
            // Dispose the protected screen and any open sheet immediately on loss of access.
            // Do not animate stale data out against a signed-out account.
            if (redirect != null) {
                Column(Modifier.fillMaxSize().background(Wy.Page)) {}
            } else PortalHost(Modifier.background(Wy.Page)) { ProvideAccess(activeBusiness) {
                val secondaryTab = router.root == Route.More || router.root == Route.StockList
                SystemBackHandler(router.canGoBack || secondaryTab, router::leave)
                // Keep the Home snapshot for the open business across tab visits. Neither the
                // dashboard nor the bar flashes while a new owner is still loading setup.
                val repo = useRepo()
                val access = LocalAccess.current
                val currentBusiness = activeBusiness
                val staffHome = currentBusiness != null && currentBusiness.role != Role.Owner && !access.can(Permission.SeeMoneyTotals)
                val homeSummary = if (currentBusiness != null && !staffHome && router.root != Route.ChooseBusiness) {
                    useLiveState(session?.userId, currentBusiness.id) { repo.home() }
                } else null
                // The bar floats over the screens: nothing is painted behind it.
                val ready = barReady(homeSummary, currentBusiness?.role, staffHome)
                ScreenHost(router, homeSummary, ready, Modifier.fillMaxSize())
                // One bar, outside AnimatedContent: no duplicated/fading add button,
                // and selected-tab animations have the previous state to animate from.
                mainTabForRoute(router.screen, router.root, ready)?.let {
                    BottomNav(it, Modifier.align(Alignment.BottomCenter))
                }
                SheetHost(router.sheet) { SheetFor(it) }
                ReminderAlarms(currentBusiness?.id)
            } }
        }
    }
}

/** Home has no bar until the owner is past setup. */
@Composable
private fun barReady(summary: State<Query<HomeSummary>>?, role: Role?, staff: Boolean): Boolean {
    val ready by remember(summary, role, staff) {
        computedStateOf {
            staff || summary?.value?.data?.let { role != Role.Owner || it.setupDone } == true
        }
    }
    return ready
}

// A reset between tabs or a same-level replacement fades. Popping a visit reverses a push.
internal fun screenDirection(from: Visit, to: Visit): Int = when {
    to.key < from.key -> -1
    to.depth > from.depth -> 1
    else -> 0
}

@Composable
private fun ScreenHost(router: Router, summary: State<Query<HomeSummary>>?, barReady: Boolean, modifier: Modifier) {
    ScreenTransition(router.screenVisit, modifier) { visit ->
        // Per visit, so a screen sliding out keeps its own room and does not jump.
        val space = if (mainTabForRoute(visit.route, router.root, barReady) != null) bottomBarSpace() else 0.dp
        CompositionLocalProvider(LocalBottomBarSpace provides space) { ScreenFor(visit, summary) }
    }
}

/** Both visits occupy the same viewport. Only their horizontal positions animate on push/pop. */
@Composable
internal fun ScreenTransition(
    visit: Visit,
    modifier: Modifier = Modifier,
    content: @Composable (Visit) -> Unit,
) {
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(
        visit, modifier.clipToBounds(),
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            val direction = sign * screenDirection(initialState, targetState)
            (if (direction == 0) {
                fadeIn(tween(WyMotion.FadeIn)) togetherWith fadeOut(tween(WyMotion.FadeOut))
            } else {
                slideInHorizontally(tween(WyMotion.Enter)) { direction * it } togetherWith
                    slideOutHorizontally(tween(WyMotion.Enter)) { -direction * it }
            }).using(null) // Prevent size interpolation from shifting content vertically.
        },
        label = "screen",
        contentKey = { it.key },
    ) { current ->
        Box(Modifier.fillMaxSize()) { content(current) }
    }
}

/** Routes that can render without an authenticated Firebase session or a selected workspace. */
internal fun sessionRedirect(root: Route, signedIn: Boolean, hasBusiness: Boolean): Route? {
    if (root == Route.Login || root == Route.CreateAccount ||
        root == Route.ForgotPassword || root is Route.ResetPassword) return null
    if (!signedIn) return Route.Login
    if (!hasBusiness && root != Route.ChooseBusiness && root != Route.SetUpBusiness && root != Route.AddPhone) return Route.ChooseBusiness
    return null
}

/** Where the app opens: log in, choose a business, or straight to Home. */
fun startRoute(services: Services): Route = when {
    services.auth.session.value == null -> Route.Login
    services.auth.business.value == null -> Route.ChooseBusiness
    services.lock.pinOn -> Route.PinLock
    else -> Route.Home
}

/** Route → screen. Each screen loads its own data with `useLive` / `useQuery`. */
@Composable
fun ScreenFor(visit: Visit, homeSummary: State<Query<HomeSummary>>?) {
    val route = visit.route
    // The outgoing header belongs to its visit even after the stack has popped.
    val canGoBack = visit.depth > 0
    when (route) {
        Route.Login -> LoginScreen()
        Route.CreateAccount -> CreateAccountScreen()
        Route.AddPhone -> AddPhoneScreen()
        Route.ForgotPassword -> ForgotPasswordScreen()
        is Route.ResetPassword -> ResetPasswordScreen(route.code)
        Route.ChooseBusiness -> ChooseBusinessScreen(canGoBack)
        Route.SetUpBusiness -> SetUpBusinessScreen(canGoBack, homeSummary)
        Route.PinLock -> PinLockScreen()
        Route.Home -> HomeScreen(homeSummary)
        is Route.StockIn -> StockInScreen(route.workshopId, route.stock)
        is Route.Saved -> SavedScreen(route)
        Route.StockList -> StockListScreen()
        is Route.StockInDetail -> StockInDetailScreen(route.entryId)
        Route.SellStock -> SellStockScreen()
        is Route.SendTruck -> SendTruckScreen(route.truck, route.buyerId)
        is Route.TruckDetail -> TruckDetailScreen(route.truckId)
        Route.Warehouses -> WarehousesScreen()
        Route.Workshops -> WorkshopsScreen()
        is Route.WorkshopDetail -> WorkshopDetailScreen(route.workshopId)
        is Route.WorkshopForm -> PersonFormScreen(route.workshopId, workshop = true)
        Route.More -> MoreScreen()
        Route.People -> PeopleScreen()
        is Route.PersonForm -> PersonFormScreen(route.personId, preset = route.type)
        is Route.Ledger -> LedgerScreen(route.personId)
        is Route.Balances -> BalancesScreen(route.tab)
        is Route.Payment -> PaymentScreen(route.personId, route.moneyIn, amount = route.amount)
        is Route.GiveAdvance -> PaymentScreen(route.personId, moneyIn = false, advance = true)
        is Route.EditPayment -> EditPaymentScreen(route.entryId)
        is Route.PayWages -> PayWagesScreen(route.personId)
        Route.Expense -> ExpenseScreen()
        Route.Reports -> ReportsScreen()
        Route.DayBook -> DayBookScreen()
        Route.StockReport -> StockReportScreen()
        Route.BusinessReport -> BusinessReportScreen()
        Route.Slips -> SlipsScreen()
        Route.Search -> SearchScreen()
        Route.Reminders -> RemindersScreen()
        is Route.WarehouseDetail -> WarehouseDetailScreen(route.warehouseId)
        Route.AddWarehouse -> AddWarehouseScreen()
        is Route.EditWarehouse -> AddWarehouseScreen(route.warehouseId)
        is Route.MoveStock -> MoveStockScreen(route.fromId)
        is Route.StockCorrection -> StockCorrectionScreen(route.warehouseId)
        Route.Settings -> SettingsScreen()
        Route.Account -> AccountScreen()
        Route.BusinessDetails -> BusinessDetailsScreen()
        Route.Units -> UnitsScreen()
        Route.ExpenseTypes -> ExpenseTypesScreen()
        Route.Staff -> StaffScreen()
        Route.AddStaff -> AddStaffScreen()
        is Route.StaffPermissions -> StaffPermissionsScreen(route.staffId)
        Route.Cities -> CitiesScreen()
        Route.Backup -> BackupScreen()
        Route.ChangeLog -> ChangeLogScreen()
        Route.SyncProblem -> SyncProblemScreen()
        // Sheet routes are drawn by SheetFor over the screen below them.
        Route.NewEntry, is Route.CancelEntry -> Unit
    }
}

/** Routes drawn as a bottom sheet over the current screen. */
@Composable
fun SheetFor(route: Route) {
    when (route) {
        Route.NewEntry -> NewEntrySheet()
        is Route.CancelEntry -> CancelEntrySheet(route.entryId)
        else -> Unit // not a sheet
    }
}
