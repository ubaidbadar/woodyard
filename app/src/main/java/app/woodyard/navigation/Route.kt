package app.woodyard.navigation

/** Every screen in the app. Screens with data take the id they show. */
sealed interface Route {
    // Start and sign in
    data object Intro : Route
    data object Login : Route
    data object CreateAccount : Route
    data class RecoveryCode(val code: String) : Route
    data object ForgotPassword : Route
    data class ResetPassword(val username: String, val code: String) : Route
    data object ChooseBusiness : Route
    data object SetUpBusiness : Route
    data object PinLock : Route

    // Main tabs
    data object Home : Route
    data object Warehouses : Route
    data object People : Route
    data object Reports : Route

    // Home and stock in
    data object NewEntry : Route
    data object StockIn : Route
    data class Saved(val title: String, val body: String) : Route
    data object SendTruck : Route
    data class TruckDetail(val truckId: String) : Route

    // Warehouses
    data class WarehouseDetail(val warehouseId: String) : Route
    data object AddWarehouse : Route
    data class MoveStock(val fromId: String? = null) : Route
    data class StockCorrection(val warehouseId: String? = null) : Route

    // People and money
    data class Ledger(val personId: String) : Route
    data class PersonForm(val personId: String? = null) : Route
    data class Balances(val tab: BalanceTab = BalanceTab.ToTake) : Route
    data class Payment(val personId: String? = null, val moneyIn: Boolean = false) : Route
    data class PayWages(val personId: String) : Route
    data class GiveAdvance(val personId: String) : Route
    data object Expense : Route

    // Records
    data object DayBook : Route
    data object Slips : Route
    data object Search : Route
    data object Reminders : Route
    data class CancelEntry(val entryId: String) : Route

    // Settings and team
    data object Settings : Route
    data object Account : Route
    data object Units : Route
    data object ExpenseTypes : Route
    data object Staff : Route
    data object AddStaff : Route
    data object Backup : Route
    data object ChangeLog : Route
    data object SyncProblem : Route
}

enum class BalanceTab { ToTake, Advance, ToGive }
