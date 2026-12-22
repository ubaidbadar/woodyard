package app.woodyard.navigation

import app.woodyard.data.model.PersonType
/** A route drawn as a bottom sheet over the screen below it (New entry, Cancel entry). */
interface SheetRoute

/** Every screen in the app. Screens with data take the id they show. */
sealed interface Route {
    // Start and sign in
    data object Intro : Route
    data object Login : Route
    data object CreateAccount : Route
    data object ForgotPassword : Route
    /** From the reset link; [code] is its one-time oobCode. */
    data class ResetPassword(val code: String) : Route
    data object ChooseBusiness : Route
    data object SetUpBusiness : Route
    data object PinLock : Route

    // Main tabs
    data object Home : Route
    data object Warehouses : Route
    /** Workshops: their own list, next to Warehouses (stored in their own collection). */
    data object Workshops : Route
    data class WorkshopForm(val workshopId: String? = null) : Route
    data class WorkshopDetail(val workshopId: String) : Route
    data object More : Route
    data object People : Route
    data object Reports : Route

    // Home and stock in
    data object NewEntry : Route, SheetRoute
    /** Stock in can start pre-filled (copy of the last run, or a draft) and on any step. */
    data class StockIn(val draft: app.woodyard.data.StockInDraft? = null, val workshopId: String? = null) : Route

    /** Green tick screen after saving, with a short summary and what to do next. */
    data class Saved(
        val body: String,
        val rows: List<Pair<String, String>> = emptyList(),
        val entryId: String? = null,
        val again: Pair<String, Route>? = null,
    ) : Route
    data class SendTruck(val draft: app.woodyard.data.TruckDraft? = null, val step: Int = 1) : Route
    data class TruckDetail(val truckId: String) : Route

    // Warehouses
    data class WarehouseDetail(val warehouseId: String) : Route
    data object AddWarehouse : Route
    /** Setup step 2: the same warehouse form, with the step bar. */
    data object SetUpWarehouse : Route
    data class EditWarehouse(val warehouseId: String) : Route
    data class MoveStock(val fromId: String? = null) : Route
    data class StockCorrection(val warehouseId: String? = null) : Route

    // People and money
    data class Ledger(val personId: String) : Route
    data class PersonForm(val personId: String? = null, val type: PersonType? = null) : Route
    data class Balances(val tab: BalanceTab = BalanceTab.ToTake) : Route
    data class Payment(val personId: String? = null, val moneyIn: Boolean = false) : Route
    data class PayWages(val personId: String) : Route
    data class GiveAdvance(val personId: String) : Route
    data object Expense : Route

    // Records
    data object DayBook : Route
    data object StockReport : Route
    data object BusinessReport : Route
    data object Slips : Route
    data object Search : Route
    data object Reminders : Route
    data class CancelEntry(val entryId: String) : Route, SheetRoute

    // Settings and team
    data object Settings : Route
    data object Account : Route
    data object Units : Route
    data object ExpenseTypes : Route
    data object Staff : Route
    data object AddStaff : Route
    data class StaffPermissions(val staffId: String) : Route
    data object Cities : Route
    data object Backup : Route
    data object ChangeLog : Route
    data object SyncProblem : Route
}

enum class BalanceTab { ToTake, Advance, ToGive }
