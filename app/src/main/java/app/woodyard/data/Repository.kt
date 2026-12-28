package app.woodyard.data

import app.woodyard.data.model.HALF
import java.time.YearMonth
import app.woodyard.data.model.AppSettings
import app.woodyard.data.model.BackupInfo
import app.woodyard.data.model.Business
import app.woodyard.data.model.City
import app.woodyard.data.model.Permission
import app.woodyard.data.model.WaitingEntry
import app.woodyard.data.model.Entry
import app.woodyard.data.model.RateChange
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Reminder
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Role
import app.woodyard.data.model.Session
import app.woodyard.data.model.Slip
import app.woodyard.data.model.SlipKind
import app.woodyard.data.model.StaffMember
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.restOf
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.owedByMe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/**
 * Sign in and businesses. Log in with phone or email + password, or Google. No username and
 * no confirmation step: nothing is sent by SMS (see [LoginId]). A new account has both, so it can always get a
 * free reset link; an older one with only a phone can add an email or connect Google in Account for the same.
 */
interface AuthRepository {
    /** Stays null through a login until its businesses are loaded too, so no screen ever shows a half-finished login. */
    val session: StateFlow<Session?>
    val business: StateFlow<Business?>
    suspend fun login(login: String, password: String, stayLoggedIn: Boolean): Landing
    /** [idToken] comes from the phone's Google account picker. Someone new gets an account. */
    suspend fun signInWithGoogle(idToken: String): Landing
    /** Both are needed, and either one logs in afterwards. Nothing is sent and nothing has to be confirmed. */
    suspend fun createAccount(name: String, phone: LoginId.Phone, email: LoginId.Email, password: String): Landing
    /** The phone number of a new Google account, which has only its email. */
    suspend fun addPhone(phone: LoginId.Phone)
    /** Firebase emails a free link to choose a new password. */
    suspend fun sendResetLink(email: String)
    /** Throws when the reset link is old, used or wrong, so nobody types a new password for nothing. */
    suspend fun checkReset(code: String)
    /** [code] is the one-time code from the reset link (oobCode). */
    suspend fun confirmReset(code: String, newPassword: String)
    suspend fun changePassword(newPassword: String)
    /** Phone accounts: adds an email that reset links can be sent to. */
    suspend fun addEmail(email: String)
    /** Lets a phone or email account also sign in with Google. */
    suspend fun connectGoogle(idToken: String)
    /** Asks for the password again first. Business records stay with the business. */
    suspend fun deleteAccount(password: String)
    suspend fun logout()
    fun businesses(): Flow<List<Business>>
    suspend fun openBusiness(id: String)
    /** The first warehouse is its own step after this. Refused when this login already owns a business. */
    suspend fun createBusiness(details: NewBusiness)
    /** A logo may be read before the workspace is selected. Membership rules still apply. */
    suspend fun businessLogo(businessId: String, photoId: String): ByteArray?
}

/** What the owner types to set up the business. */
data class NewBusiness(
    val name: String,
    val city: Names,
    val officeAddress: String,
    val phone: String = "",
    val logoPhotoId: String? = null,
)

/** What the owner can change later; also what shows on every PDF. */
data class BusinessDetails(val name: String, val phone: String, val officeAddress: String, val logoPhotoId: String?)

/** Sync state shown at the top of Home ("All saved", "Sending 3 entries", "Offline, 3 waiting"). */
data class SyncStatus(val online: Boolean = true, val waiting: Int = 0, val problem: String? = null)

/** What one stock in (collection run) saves. */
data class StockInDraft(
    val warehouseId: String,
    val date: LocalDate,
    val labourerIds: List<String>,
    val pickups: List<Pickup>,
    val costs: List<Cost>,
    val slipPhotos: List<String>,
    val note: String,
    /** The saved stock in this one takes the place of; null for a new one. */
    val changes: String? = null,
)

data class TruckDraft(
    val warehouseId: String,
    val number: String,
    val driver: String,
    val ownerId: String?,
    val kg: Double,
    val drops: List<TruckDrop>,
    val loadingLabour: Long,
    val rent: Long,
    val rentBy: RentBy,
    val otherCosts: List<Cost>,
    val slipPhotos: List<String>,
    val date: LocalDate,
    /** The truck being changed; null sends a new one. */
    val id: String? = null,
    /** Bought at these workshops for this truck; the rest comes out of [warehouseId], which is "" when nothing does. */
    val pickups: List<Pickup> = emptyList(),
    val collectCost: Long = 0,
    val insideRate: Long = 0,
    val supplyPartnerId: String? = null,
    val supplyShare: Long = HALF,
) {
    /** What comes out of the warehouse. */
    val stockKg: Double get() = if (warehouseId.isEmpty()) 0.0 else restOf(kg, pickups.sumOf { it.kg })
}

data class PaymentDraft(
    val personId: String,
    val moneyIn: Boolean,
    val amount: Long,
    val method: PayMethod,
    val isAdvance: Boolean,
    val linkTo: String?,
    val photos: List<String>,
    val date: LocalDate,
    /** The saved entry this one takes the place of; null for a new payment. */
    val changes: String? = null,
)

data class WagesDraft(val personId: String, val fromAdvance: Long, val cash: Long)

data class ExpenseDraft(
    val typeId: String,
    val amount: Long,
    val warehouseId: String?,
    val truckId: String?,
    val paidToId: String?,
    val paidNow: Boolean,
    val photos: List<String>,
    val date: LocalDate,
)

/** Totals on Home. All worked out from entries. */
data class HomeSummary(
    val cashInHand: Long,
    val advanceGiven: Long,
    val toTake: Long,
    val toGive: Long,
    val hasWarehouse: Boolean = true,
    val hasWorkshop: Boolean = true,
    /** False until a new owner finishes or skips the last setup step. Home opens after that. */
    val setupDone: Boolean = true,
)

/** The same sums for the real app and the sample. */
internal fun homeSummary(cash: Long, people: List<Person>, warehouses: List<Warehouse>, setupDone: Boolean) = HomeSummary(
    cashInHand = cash,
    advanceGiven = people.sumOf { it.advanceLeft.coerceAtLeast(0) },
    toTake = people.filter { it.type == PersonType.Buyer }.sumOf { it.balance.coerceAtLeast(0) },
    toGive = people.sumOf { it.owedByMe },
    hasWarehouse = warehouses.isNotEmpty(),
    hasWorkshop = people.any { it.type == PersonType.Workshop },
    setupDone = setupDone,
)

/** One warehouse in one month: kept as a small counter document, so the screen reads 1 doc. */
data class WarehouseMonth(val inKg: Double = 0.0, val outKg: Double = 0.0, val costs: Long = 0)

data class MonthReport(
    val month: YearMonth,
    val sales: Long,
    val profit: Long,
    val costs: Long,
    val boughtKg: Double,
    val soldKg: Double,
    val trucks: Int,
    val weekly: List<Long>,
    val byCity: List<Pair<String, Double>>,
    val topBuyers: List<Pair<String, Long>>,
    val costsByType: List<Pair<String, Long>>,
    val bought: Long = 0,
    val expenses: Long = 0,
    val wages: Long = 0,
    val labourers: Int = 0,
    /** What partners got of the trucks; [profit] is after it. */
    val shares: Long = 0,
)

/** Cash for one day: opening, in, out. Closing = opening + in − out. One counter document per day. */
data class CashDay(val opening: Long, val moneyIn: Long, val moneyOut: Long) {
    val closing get() = opening + moneyIn - moneyOut
}

/** Everything inside one business. A Firestore version listens to `businesses/{id}/...`. */
interface BusinessRepository {
    fun sync(): Flow<SyncStatus>
    fun home(): Flow<HomeSummary>
    /** The owner is past the last setup step. */
    suspend fun finishSetup()
    fun businessDetails(): Flow<BusinessDetails>
    suspend fun saveBusiness(details: BusinessDetails)
    fun warehouses(): Flow<List<Warehouse>>
    fun people(): Flow<List<Person>>
    fun person(id: String): Flow<Person?>
    fun ledger(personId: String): Flow<List<LedgerLine>>
    /** Every rate this person has had, newest first. */
    fun rateHistory(personId: String): Flow<List<RateChange>>
    fun workshopPurchases(workshopId: String, month: YearMonth): Flow<WorkshopPurchaseTotals>
    fun entries(day: LocalDate? = null): Flow<List<Entry>>
    /** Every entry there is, newest day first, for the search boxes. */
    fun allEntries(): Flow<List<Entry>>
    fun entry(id: String): Flow<Entry?>
    fun movements(warehouseId: String): Flow<List<Entry>>
    fun warehouseMonth(warehouseId: String, month: YearMonth): Flow<WarehouseMonth>
    /** Newest saved first. */
    fun trucks(): Flow<List<Truck>>
    /** The usual price per munn to your own business; 0 until it is typed on a truck. */
    fun insideRate(): Flow<Long>
    fun truck(id: String): Flow<Truck?>
    /** What is left of every stock in, for whose sawdust goes out next. */
    fun lots(): Flow<List<Lot>>
    /** The warehouses of another business of yours, to sell into. */
    fun warehousesOf(businessId: String): Flow<List<Warehouse>>
    fun slips(): Flow<List<Slip>>
    fun reminders(): Flow<List<Reminder>>
    fun expenseTypes(): Flow<List<ExpenseType>>
    fun units(): Flow<List<MeasureUnit>>
    fun staff(): Flow<List<StaffMember>>
    /** Settings › Cities, A to Z, with how many use each. */
    fun cities(): Flow<List<City>>
    fun settings(): Flow<AppSettings>
    fun backupInfo(): Flow<BackupInfo>
    /** Entries saved on this phone that the server has not received yet. */
    fun waiting(): Flow<List<WaitingEntry>>
    fun cashDay(day: LocalDate): Flow<CashDay>
    suspend fun monthReport(month: YearMonth): MonthReport
    /** Every entry between two days (for downloads). One query; works from the phone's copy offline. */
    suspend fun entriesBetween(from: LocalDate, to: LocalDate): List<Entry>
    /** The saved stock ins of those days (not cancelled) with their pick-ups and labourers, for the Stock report. */
    suspend fun stockIns(from: LocalDate, to: LocalDate): List<StockInRecord>
    /** Every stock in that was not cancelled, newest first. */
    fun stockList(): Flow<List<StockInRecord>>
    /** One of them; null when it was cancelled. */
    fun stockIn(id: String): Flow<StockInRecord?>

    /**
     * Saves a stock in, or changes one: its old entry is cancelled and a new one takes its place. A workshop whose rate was changed here
     * keeps it as its usual rate, and the change goes into [rateHistory].
     */
    suspend fun saveStockIn(draft: StockInDraft): Entry
    /** Sends a truck, or changes one: its old entry is cancelled and a new one takes its place. A new rate becomes the buyer's usual rate. */
    suspend fun sendTruck(draft: TruckDraft): Truck
    /** Sells stock to another business of yours: sold here and bought there, in one save. */
    suspend fun sellStock(draft: SaleDraft): Truck
    suspend fun markDelivered(truckId: String)
    /** The truck reached the factory: what each buyer weighed changes his bill, and with it the profit and the shares. */
    suspend fun saveFactoryWeight(truckId: String, weights: List<DropWeight>)
    /** Finishes the order: each buyer pays [nets], what is still missing of it is taken now by [method], and the rest is let go. */
    suspend fun completeTruck(truckId: String, nets: List<Long>, method: PayMethod)
    /** The truck came back with [backs] kg of each drop, which go into this warehouse as your own stock. */
    suspend fun returnTruck(truckId: String, backs: List<Double>, rent: Long, warehouseId: String)
    /** Only the owner may open a completed order again. */
    suspend fun reopenTruck(truckId: String)
    /** Saves a payment or advance, or changes one: its old entry is cancelled and a new one takes its place. */
    suspend fun savePayment(draft: PaymentDraft): Entry
    suspend fun payWages(draft: WagesDraft): Entry
    suspend fun saveExpense(draft: ExpenseDraft)
    suspend fun savePerson(person: Person, types: Set<PersonType>, openingBalance: Long, initialAdvance: Long = 0): Person
    /** This partner shares the profit of these workshops; the ones taken off his list are all yours again. Trucks already saved keep what was agreed then. */
    suspend fun shareWorkshops(partnerId: String, workshopIds: Collection<String>)
    suspend fun saveWarehouse(warehouse: Warehouse, openingKg: Double): Warehouse
    suspend fun moveStock(fromId: String, toId: String, kg: Double, truck: String?, cost: Long, photos: List<String> = emptyList())
    suspend fun correctStock(warehouseId: String, countedKg: Double, reason: String, photos: List<String> = emptyList())
    /** Adds photos to a truck that is already saved (weighbridge slip at the buyer). */
    suspend fun addTruckPhotos(truckId: String, photos: List<String>)
    /** A photo that is not part of an entry, taken from Slips and photos. */
    suspend fun addSlip(photo: String, kind: SlipKind, title: String)
    /** The photo's JPEG bytes from the database, for a phone that does not have it yet. */
    suspend fun photo(id: String): ByteArray?
    suspend fun cancelEntry(entryId: String, reason: String)
    suspend fun setExpenseTypeShown(id: String, shown: Boolean)
    suspend fun addExpenseType(name: String, urdu: String)
    suspend fun orderExpenseTypes(ids: List<String>)
    /** Adds a unit, or changes one when [id] is given. Weights are saved in kg, so old records never change. */
    suspend fun saveUnit(id: String?, name: String, kg: Double)
    suspend fun addStaff(
        name: String, login: String, password: String, role: Role,
        warehouseIds: List<String>, permissions: Set<Permission>,
    )
    suspend fun setPermission(staffId: String, permission: Permission, on: Boolean)
    /** A preset (Assistant / Manager) sets all switches at once. */
    suspend fun setPermissions(staffId: String, permissions: Set<Permission>)
    /** Where a staff member works: warehouses, and the ids of the cities whose people they see (empty = all). Null = unchanged. */
    suspend fun setStaffScope(staffId: String, warehouseIds: List<String>? = null, cities: List<String>? = null)
    /** Adds a city to Settings › Cities (a hidden one with the same name comes back). Returns its id. */
    suspend fun addCity(names: Names): String
    /** People, workshops and warehouses keep the city's id, so the new names show everywhere at once. */
    suspend fun renameCity(city: City, names: Names)
    suspend fun setCityHidden(city: City, hidden: Boolean)
    suspend fun saveSettings(settings: AppSettings)
    suspend fun addReminder(personId: String, amount: Long, date: LocalDate, note: String, photos: List<String> = emptyList())
    suspend fun setReminderDone(id: String, done: Boolean)
    suspend fun retrySync()
}
