package app.woodyard.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import app.woodyard.feature.auth.ChooseBusinessScreen
import app.woodyard.feature.auth.CreateAccountScreen
import app.woodyard.feature.auth.PinLockScreen
import app.woodyard.feature.auth.SetUpBusinessScreen
import app.woodyard.feature.home.HomeScreen
import app.woodyard.feature.records.CancelEntrySheet
import app.woodyard.feature.records.DayBookScreen
import app.woodyard.feature.records.RemindersScreen
import app.woodyard.feature.records.ReportsScreen
import app.woodyard.feature.records.SearchScreen
import app.woodyard.feature.records.SlipsScreen
import app.woodyard.feature.money.BalancesScreen
import app.woodyard.feature.money.ExpenseScreen
import app.woodyard.feature.money.PayWagesScreen
import app.woodyard.feature.money.PaymentScreen
import app.woodyard.feature.people.PeopleScreen
import app.woodyard.feature.people.LedgerScreen
import app.woodyard.feature.people.PersonFormScreen
import app.woodyard.feature.warehouse.AddWarehouseScreen
import app.woodyard.feature.warehouse.MoveStockScreen
import app.woodyard.feature.warehouse.StockCorrectionScreen
import app.woodyard.feature.warehouse.WarehouseDetailScreen
import app.woodyard.feature.warehouse.WarehousesScreen
import app.woodyard.feature.truck.SendTruckScreen
import app.woodyard.feature.truck.TruckDetailScreen
import app.woodyard.feature.stockin.StockInScreen
import app.woodyard.feature.common.SavedScreen
import app.woodyard.feature.home.NewEntrySheet
import app.woodyard.feature.auth.ForgotPasswordScreen
import app.woodyard.feature.auth.IntroScreen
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
private fun ReminderAlarms() {
    val business by useAuth().business.collectAsState()
    val repo = useRepo()
    val reminders = if (business != null) useLive(business?.id) { repo.reminders() }.data else null
    useReminderAlarms(reminders)
}

/** The whole app: theme, services, router and the portal for sheets. */
@Composable
fun WoodYardApp(services: Services, start: Route = Route.Intro, router: Router = rememberRouter(start)) {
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
            } else PortalHost { ProvideAccess {
                val secondaryTab = router.root == Route.More || router.root == Route.DayBook
                SystemBackHandler(router.canGoBack || secondaryTab) {
                    if (router.canGoBack) router.back() else router.reset(Route.Home)
                }
                // Keep the Home snapshot for the open business across tab visits. Neither the
                // dashboard nor the bar flashes while a new owner is still loading onboarding.
                val repo = useRepo()
                val access = LocalAccess.current
                val currentBusiness = activeBusiness
                val staffHome = currentBusiness != null && currentBusiness.role != Role.Owner && !access.can(Permission.SeeMoneyTotals)
                val homeSummary = if (currentBusiness != null && !staffHome && router.root !in listOf(Route.ChooseBusiness, Route.SetUpBusiness)) {
                    useLive(session?.userId, currentBusiness.id) { repo.home() }
                } else Query<HomeSummary>()
                val homeReady = currentBusiness != null && (staffHome || homeSummary.data?.let {
                    currentBusiness.role != Role.Owner || !it.isNew
                } == true)
                val tab = mainTabForRoute(router.screen, router.root, homeReady)
                Column(Modifier.fillMaxSize().background(Wy.Page)) {
                    AnimatedContent(
                        router.screenVisit,
                        Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                        label = "screen",
                        contentKey = { it.key },
                    ) { visit -> ScreenFor(visit.route, homeSummary) }
                    // One bar, outside AnimatedContent: no duplicated/fading add button,
                    // and selected-tab animations have the previous state to animate from.
                    tab?.let { BottomNav(it) }
                }
                router.sheet?.let { SheetFor(it) }
                ReminderAlarms()
            } }
        }
    }
}

/** Routes that can render without an authenticated Firebase session or a selected workspace. */
internal fun sessionRedirect(root: Route, signedIn: Boolean, hasBusiness: Boolean): Route? {
    if (root == Route.Intro || root == Route.Login || root == Route.CreateAccount ||
        root == Route.ForgotPassword || root is Route.ResetPassword) return null
    if (!signedIn) return Route.Login
    if (!hasBusiness && root != Route.ChooseBusiness && root != Route.SetUpBusiness) return Route.ChooseBusiness
    return null
}

/** Where the app opens: welcome, choose a business, or straight to Home. */
fun startRoute(services: Services): Route = when {
    services.auth.session.value == null -> Route.Intro
    services.auth.business.value == null -> Route.ChooseBusiness
    services.lock.pinOn -> Route.PinLock
    else -> Route.Home
}

/** Route → screen. Each screen loads its own data with `useLive` / `useQuery`. */
@Composable
fun ScreenFor(route: Route, homeSummary: Query<HomeSummary>) {
    when (route) {
        Route.Intro -> IntroScreen()
        Route.Login -> LoginScreen()
        Route.CreateAccount -> CreateAccountScreen()
        Route.ForgotPassword -> ForgotPasswordScreen()
        is Route.ResetPassword -> ResetPasswordScreen(route.code)
        Route.ChooseBusiness -> ChooseBusinessScreen()
        Route.SetUpBusiness -> SetUpBusinessScreen()
        Route.PinLock -> PinLockScreen()
        Route.Home -> HomeScreen(homeSummary)
        is Route.StockIn -> StockInScreen(route.draft, route.step, route.workshopId)
        is Route.Saved -> SavedScreen(route)
        is Route.SendTruck -> SendTruckScreen(route.draft, route.step)
        is Route.TruckDetail -> TruckDetailScreen(route.truckId)
        Route.Warehouses -> WarehousesScreen()
        Route.Workshops -> app.woodyard.feature.workshop.WorkshopsScreen()
        is Route.WorkshopDetail -> app.woodyard.feature.workshop.WorkshopDetailScreen(route.workshopId)
        is Route.WorkshopForm -> PersonFormScreen(route.workshopId, workshop = true)
        Route.More -> app.woodyard.feature.home.MoreScreen()
        Route.People -> PeopleScreen()
        is Route.PersonForm -> PersonFormScreen(route.personId)
        is Route.Ledger -> LedgerScreen(route.personId)
        is Route.Balances -> BalancesScreen(route.tab)
        is Route.Payment -> PaymentScreen(route.personId, route.moneyIn)
        is Route.GiveAdvance -> PaymentScreen(route.personId, moneyIn = false, advance = true)
        is Route.PayWages -> PayWagesScreen(route.personId)
        Route.Expense -> ExpenseScreen()
        Route.Reports -> ReportsScreen()
        Route.DayBook -> DayBookScreen()
        Route.Slips -> SlipsScreen()
        Route.Search -> SearchScreen()
        Route.Reminders -> RemindersScreen()
        is Route.WarehouseDetail -> WarehouseDetailScreen(route.warehouseId)
        Route.AddWarehouse -> AddWarehouseScreen()
        is Route.MoveStock -> MoveStockScreen(route.fromId)
        is Route.StockCorrection -> StockCorrectionScreen(route.warehouseId)
        Route.Settings -> SettingsScreen()
        Route.Account -> AccountScreen()
        Route.Units -> UnitsScreen()
        Route.ExpenseTypes -> ExpenseTypesScreen()
        Route.Staff -> StaffScreen()
        Route.AddStaff -> AddStaffScreen()
        is Route.StaffPermissions -> app.woodyard.feature.settings.StaffPermissionsScreen(route.staffId)
        Route.Cities -> app.woodyard.feature.settings.CitiesScreen()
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
