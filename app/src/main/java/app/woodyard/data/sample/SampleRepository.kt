package app.woodyard.data.sample

import app.woodyard.data.numbered
import app.woodyard.data.nextNumber
import app.woodyard.data.with
import app.woodyard.data.DropWeight
import app.woodyard.data.paidDrops
import app.woodyard.data.ownBusiness
import app.woodyard.data.sale
import app.woodyard.data.SaleDraft
import app.woodyard.data.take
import app.woodyard.data.Taken
import app.woodyard.data.Lot
import app.woodyard.data.LotDelta
import app.woodyard.data.model.settled
import app.woodyard.data.withWaiting
import app.woodyard.data.EMAIL_TAKEN
import app.woodyard.data.PHONE_TAKEN
import app.woodyard.data.homeSummary
import app.woodyard.data.Landing
import app.woodyard.data.Postings
import app.woodyard.data.Posting
import app.woodyard.data.PersonDelta
import app.woodyard.data.Measure
import app.woodyard.data.BusinessDetails
import app.woodyard.data.StockInRecord
import app.woodyard.data.NewBusiness
import app.woodyard.data.AuthRepository
import app.woodyard.data.BusinessRepository
import androidx.compose.runtime.snapshotFlow
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.data.Names
import app.woodyard.data.checkCity
import app.woodyard.data.placed
import app.woodyard.data.cityList
import app.woodyard.data.model.RateChange
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.data.model.City
import app.woodyard.data.ExpenseDraft
import app.woodyard.data.HomeSummary
import app.woodyard.data.LoginId
import app.woodyard.data.MonthReport
import app.woodyard.data.PaymentDraft
import app.woodyard.data.StockInDraft
import app.woodyard.data.SyncStatus
import app.woodyard.data.TruckDraft
import app.woodyard.data.WarehouseMonth
import app.woodyard.data.WorkshopPurchase
import app.woodyard.data.WorkshopPurchaseTotals
import app.woodyard.data.summarizeWorkshopPurchases
import app.woodyard.data.CashDay
import app.woodyard.data.UserError
import app.woodyard.data.WagesDraft
import app.woodyard.data.model.AppSettings
import app.woodyard.data.model.BackupInfo
import app.woodyard.data.model.Business
import app.woodyard.data.model.Slip
import app.woodyard.data.model.SlipKind
import app.woodyard.data.model.Permission
import app.woodyard.data.model.WaitingEntry
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.asPayment
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.PayMethod
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Reminder
import app.woodyard.data.model.ReminderKind
import app.woodyard.data.model.Role
import app.woodyard.data.model.Session
import app.woodyard.data.model.StaffMember
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.Warehouse
import app.woodyard.data.model.blendAverage
import app.woodyard.util.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID


/**
 * In-memory version of the app's data, seeded with the design's sample business.
 * It behaves like Firestore with offline persistence: writes apply at once and every
 * screen listening with `useLive` updates. Swap for a Firestore version without touching screens.
 * [latency] is how long a save or a read takes, in ms, as with a real server.
 */
class SampleRepository(private val latency: Long = 350) : AuthRepository, BusinessRepository {
    private fun id() = UUID.randomUUID().toString().take(8)
    private fun now() = Fmt.timeNow()

    // ---- Auth ------------------------------------------------------------------------------
    // Keyed by the email Firebase Auth would see (see LoginId).
    private val accounts = mutableMapOf("923001234567@${LoginId.PHONE_DOMAIN}" to "secret123")
    private val names = mutableMapOf("923001234567@${LoginId.PHONE_DOMAIN}" to "Rehan")
    /** The email account a phone number belongs to, as logins/{phone} in the real app. */
    private val phones = mutableMapOf<String, LoginId.Email>()
    private val _session = MutableStateFlow<Session?>(null)
    private val _business = MutableStateFlow<Business?>(null)
    private val _businesses = MutableStateFlow(SampleData.businesses)
    override val session: StateFlow<Session?> = _session.asStateFlow()
    override val business: StateFlow<Business?> = _business.asStateFlow()

    /** The signed-in account's key in [accounts]. */
    private val me get() = _session.value?.userId

    private fun idOf(login: String, field: String = "login") = LoginId.parse(login) ?: throw UserError(LoginId.INVALID, field)

    /** As the real app: the only business is open before anyone counts as logged in. */
    private fun enter(session: Session): Landing {
        val landing = Landing.of(_businesses.value, session)
        if (landing == Landing.Home) _business.value = _businesses.value.single()
        _session.value = session
        return landing
    }

    private fun start(id: LoginId, name: String): Landing {
        val phone = id as? LoginId.Phone ?: phones.entries.firstOrNull { it.value == id }?.let { LoginId.fromAuthEmail(it.key) }
        return enter(Session(id.authEmail, name, (phone ?: id).display, phone?.display.orEmpty(), (id as? LoginId.Email)?.address.orEmpty()))
    }

    override suspend fun login(login: String, password: String, stayLoggedIn: Boolean): Landing {
        delay(latency)
        val typed = idOf(login)
        val id = phones[typed.authEmail] ?: typed
        if (id.authEmail !in accounts) throw UserError("No account with this phone or email. Check it, or create an account.", "login")
        if (accounts[id.authEmail] != password) throw UserError("Wrong password. Try again or tap Forgot password.", "password")
        return start(id, names[id.authEmail] ?: id.display)
    }

    override suspend fun signInWithGoogle(idToken: String): Landing {
        delay(latency)
        // Tests pass "new" for a Google login that has no business yet, and "newer" for one without a phone number too.
        if (idToken.startsWith("new")) _businesses.value = emptyList()
        val phone = if (idToken == "newer") "" else "0300 7654321"
        return enter(Session("google:rehan", "Rehan", "rehan@gmail.com", phone, "rehan@gmail.com", google = true, password = false))
    }

    private fun taken(phone: LoginId.Phone) = phone.authEmail in accounts || phone.authEmail in phones

    override suspend fun createAccount(name: String, phone: LoginId.Phone, email: LoginId.Email, password: String): Landing {
        delay(latency)
        if (taken(phone)) throw UserError(PHONE_TAKEN, "phone")
        if (email.authEmail in accounts) throw UserError(EMAIL_TAKEN, "email")
        phones[phone.authEmail] = email
        accounts[email.authEmail] = password
        names[email.authEmail] = name.trim()
        _businesses.value = emptyList()
        return start(email, name.trim())
    }

    override suspend fun addPhone(phone: LoginId.Phone) {
        delay(latency)
        if (taken(phone)) throw UserError(PHONE_TAKEN, "phone")
        _session.update { it?.copy(phone = phone.display) }
    }

    override suspend fun sendResetLink(email: String) {
        delay(latency)
        if (idOf(email, "email") !is LoginId.Email) throw UserError("Type the email you signed up with.", "email")
    }

    override suspend fun checkReset(code: String) {
        delay(latency)
        if (code.isBlank()) throw UserError("This link is old or was used already. Ask for a new one.")
    }

    override suspend fun confirmReset(code: String, newPassword: String) = checkReset(code)

    override suspend fun changePassword(newPassword: String) {
        delay(latency)
        me?.let { accounts[it] = newPassword }
    }

    override suspend fun addEmail(email: String) {
        delay(latency)
        val id = LoginId.parse(email) as? LoginId.Email ?: throw UserError("Type an email like name@gmail.com.", "email")
        _session.update { it?.copy(pendingEmail = id.address) }
    }

    override suspend fun connectGoogle(idToken: String) {
        delay(latency)
        _session.update { it?.copy(google = true) }
    }

    override suspend fun deleteAccount(password: String) {
        delay(latency)
        val user = me ?: return
        if (_session.value?.password == true && accounts[user] != password) throw UserError("Wrong password.", "password")
        accounts.remove(user)
        logout()
    }

    override suspend fun logout() { _business.value = null; _session.value = null }
    override fun businesses(): Flow<List<Business>> = _businesses
    override suspend fun openBusiness(id: String) { _business.value = _businesses.value.first { it.id == id } }

    override suspend fun businessLogo(businessId: String, photoId: String): ByteArray? = null

    override suspend fun createBusiness(details: NewBusiness) {
        delay(latency)
        val city = City(cityKey(details.city), details.city.tidy())
        val b = Business(id(), details.name.trim(), Role.Owner, "", logoPhotoId = details.logoPhotoId, cityId = city.id)
        _businesses.update { it + b }
        contact.value = details.phone.trim() to details.officeAddress.trim()
        _warehouses.value = emptyList()
        _cities.value = listOf(city)
        _people.value = emptyList(); _entries.value = emptyList(); _trucks.value = emptyList()
        _purchaseWeights.value = emptyMap(); _ledgers.value = emptyMap(); _stockIns.value = emptyList()
        _reminders.value = emptyList(); _lots.value = emptyList()
        cash = 0; cashMoves.clear()
        settingUp.update { it + b.id }
        _business.value = b
    }

    // ---- Business data ---------------------------------------------------------------------
    /** Businesses made here whose setup is not finished yet. */
    private val settingUp = MutableStateFlow<Set<String>>(emptySet())
    private val _sync = MutableStateFlow(SyncStatus())
    private val _warehouses = MutableStateFlow(SampleData.warehouses)
    private val _people = MutableStateFlow(SampleData.people)
    private val _entries = MutableStateFlow(SampleData.entries)
    private val _purchaseWeights = MutableStateFlow(SampleData.workshopPickupWeights)
    private val _stockIns = MutableStateFlow(SampleData.stockIns)
    private val _trucks = MutableStateFlow(SampleData.trucks)
    private val _ledgers = MutableStateFlow(SampleData.ledgers)
    private val _rates = MutableStateFlow(emptyList<RateChange>())
    private val _reminders = MutableStateFlow(SampleData.reminders)
    private val _types = MutableStateFlow(SampleData.expenseTypes)
    private val _units = MutableStateFlow(SampleData.units)
    private val _staff = MutableStateFlow(SampleData.staff)
    private val _cities = MutableStateFlow(SampleData.cities)
    private val _settings = MutableStateFlow(AppSettings())
    private val _waiting = MutableStateFlow(emptyList<WaitingEntry>())
    private var cash = 184_500L
    /** Cash moves by day (only real cash: not pay later, not bank), for the Day book. */
    private val cashMoves = mutableListOf<Pair<LocalDate, Long>>()
    private fun moveCash(day: LocalDate, amount: Long) { cash += amount; cashMoves += day to amount }

    override fun sync(): Flow<SyncStatus> = _sync

    override fun home(): Flow<HomeSummary> = combine(_people, _entries, _warehouses, settingUp, business) { people, _, warehouses, unfinished, opened ->
        homeSummary(cash, people, warehouses, setupDone = opened?.id !in unfinished)
    }

    /** Phone and address, which the sample business list does not carry. */
    private val contact = MutableStateFlow("" to "")

    override fun businessDetails(): Flow<BusinessDetails> = combine(business, contact) { b, (phone, address) ->
        BusinessDetails(b?.name.orEmpty(), phone, address, b?.logoPhotoId)
    }

    override suspend fun saveBusiness(details: BusinessDetails) {
        val name = details.name.trim()
        if (name.isEmpty()) throw UserError("Type the business name.", "name")
        val id = business.value?.id ?: throw UserError("Open a business first.")
        contact.value = details.phone.trim() to details.officeAddress.trim()
        fun changed(b: Business) = if (b.id == id) b.copy(name = name, logoPhotoId = details.logoPhotoId) else b
        _businesses.update { list -> list.map(::changed) }
        _business.update { it?.let(::changed) }
    }

    override suspend fun finishSetup() {
        val id = business.value?.id ?: throw UserError("Open a business first.")
        settingUp.update { it - id }
    }

    /** For previews and screenshots: the offline and assistant versions of screens. */
    fun preview(offline: Boolean = false, waiting: Int = 0, role: Role? = null) {
        _sync.value = SyncStatus(online = !offline, waiting = waiting)
        _waiting.value = if (waiting > 0) SampleData.waiting.take(waiting) else emptyList()
        if (role != null) _business.update { it?.copy(role = role) }
    }

    private val language = snapshotFlow { AppLanguage.current == Language.Urdu }
    /** Sample ids are the folded name, which is also what `Person(..., city = "Lahore")` gets by itself. */
    private fun cityKey(names: Names) = Names.fold(names.en.ifBlank { names.ur })
    override fun warehouses(): Flow<List<Warehouse>> = combine(_warehouses, _cities, language) { list, cities, urdu ->
        val names = cities.associate { it.id to it.names }
        list.map { it.placed(names, urdu) }
    }
    override fun people(): Flow<List<Person>> = combine(_people, _cities, language) { list, cities, urdu ->
        val names = cities.associate { it.id to it.names }
        list.map { it.placed(names, urdu) }
    }.map { list -> list.map { it.settled() } }.withWaiting(::trucks)
    override fun person(id: String): Flow<Person?> = people().map { list -> list.firstOrNull { it.id == id } }
    override fun rateHistory(personId: String): Flow<List<RateChange>> = _rates.map { all -> all.filter { it.personId == personId } }

    private fun keepRate(personId: String, from: Long?, to: Long?, day: LocalDate = LocalDate.now(), entryId: String? = null) {
        if (from != to) _rates.update { listOf(RateChange(id(), personId, from, to, day, "You", entryId)) + it }
    }

    override fun ledger(personId: String): Flow<List<LedgerLine>> = _ledgers.map { it[personId].orEmpty() }

    override fun workshopPurchases(workshopId: String, month: YearMonth): Flow<WorkshopPurchaseTotals> =
        combine(_entries, _purchaseWeights) { entries, weights ->
            summarizeWorkshopPurchases(entries.mapNotNull { e ->
                weights[e.id]?.get(workshopId)?.let { WorkshopPurchase(e.date, it, e.status == EntryStatus.Cancelled) }
            }, month)
        }
    override fun entries(day: LocalDate?): Flow<List<Entry>> =
        _entries.map { list -> if (day == null) list else list.filter { it.date == day } }
    override fun allEntries(): Flow<List<Entry>> = _entries.map { list -> list.sortedByDescending { it.date } }
    override fun entry(id: String): Flow<Entry?> = _entries.map { list -> list.firstOrNull { it.id == id } }
    override fun movements(warehouseId: String): Flow<List<Entry>> =
        _entries.map { list -> list.filter { (it.warehouseId == warehouseId || it.toWarehouseId == warehouseId) && it.weightKg != 0.0 }.map { it.seenFrom(warehouseId) } }
    override fun warehouseMonth(warehouseId: String, month: YearMonth): Flow<WarehouseMonth> =
        _entries.map { list ->
            val mine = list.filter { it.warehouseId == warehouseId && YearMonth.from(it.date) == month }
            // Lahore shows the design's month; the others add up the sample entries.
            if (warehouseId == "lahore") WarehouseMonth(1_850 * Fmt.KG_PER_MUNN, 1_550 * Fmt.KG_PER_MUNN, 64_200)
            else WarehouseMonth(
                mine.filter { it.movedKg > 0 }.sumOf { it.movedKg },
                -mine.filter { it.movedKg < 0 }.sumOf { it.movedKg },
                mine.filter { it.kind == EntryKind.Expense }.sumOf { -it.amount },
            )
        }

    override fun trucks(): Flow<List<Truck>> = _trucks.map { it.numbered() }
    private val _insideRate = MutableStateFlow(0L)
    private val _lots = MutableStateFlow(emptyList<Lot>())
    override fun lots(): Flow<List<Lot>> = _lots
    /** The sample keeps the books of one business; what is sold to another shows there only in the real app. */
    override fun warehousesOf(businessId: String): Flow<List<Warehouse>> = warehouses()
    override fun insideRate(): Flow<Long> = _insideRate
    override fun truck(id: String): Flow<Truck?> = trucks().map { list -> list.firstOrNull { it.id == id } }
    private val _slips = MutableStateFlow(SampleData.slips)
    override fun slips(): Flow<List<Slip>> = _slips
    override suspend fun addSlip(photo: String, kind: SlipKind, title: String) {
        _slips.update { listOf(Slip(photo, kind, title, LocalDate.now(), photo)) + it }
    }
    override suspend fun addTruckPhotos(truckId: String, photos: List<String>) {
        _trucks.update { list -> list.map { if (it.id == truckId) it.copy(photos = it.photos + photos) else it } }
    }
    /** Sample photos exist only on this phone (PhotoFiles). */
    override suspend fun photo(id: String): ByteArray? = null
    override fun reminders(): Flow<List<Reminder>> = _reminders
    override fun expenseTypes(): Flow<List<ExpenseType>> = _types
    override fun units(): Flow<List<MeasureUnit>> = _units
    override fun staff(): Flow<List<StaffMember>> = _staff
    override fun cities(): Flow<List<City>> = combine(_cities, _people, _warehouses) { saved, people, warehouses -> cityList(saved, people, warehouses) }
    override fun settings(): Flow<AppSettings> = _settings
    override fun waiting(): Flow<List<WaitingEntry>> = _waiting
    override fun backupInfo(): Flow<BackupInfo> = combine(_entries, _waiting) { entries, waiting ->
        BackupInfo(entries = 1_270 + entries.size, photos = 612, waiting = waiting.size, lastBackup = "today, 8:10 PM")
    }

    override fun cashDay(day: LocalDate): Flow<CashDay> = _entries.map {
        val mine = cashMoves.filter { it.first == day }.map { it.second }
        val moneyIn = mine.filter { it > 0 }.sum()
        val moneyOut = -mine.filter { it < 0 }.sum()
        val closing = cash - cashMoves.filter { it.first > day }.sumOf { it.second }
        CashDay(closing - moneyIn + moneyOut, moneyIn, moneyOut)
    }

    override suspend fun monthReport(month: YearMonth): MonthReport {
        delay(latency)
        if (_business.value?.id != "b1") return builtReport(month)
        return MonthReport(
            month, sales = 1_787_100, profit = 374_350, costs = 153_500, boughtKg = 3_900 * Fmt.KG_PER_MUNN, soldKg = 3_450 * Fmt.KG_PER_MUNN, trucks = 11,
            weekly = listOf(62_000, 101_000, 78_000, 133_350),
            byCity = listOf("Lahore" to 1_480 * Fmt.KG_PER_MUNN, "Faisalabad" to 960 * Fmt.KG_PER_MUNN, "Kasur" to 420 * Fmt.KG_PER_MUNN, "Multan" to 260 * Fmt.KG_PER_MUNN),
            topBuyers = listOf("Al-Madina Bricks" to 593_600, "Ghazi Bricks" to 300_000, "Noor Bricks" to 226_000),
            costsByType = listOf("Truck rent" to 36_000, "Loading labour" to 14_200, "Warehouse rent" to 52_800, "Tea and food" to 4_100),
            bought = 1_380_000, expenses = 92_000, wages = 61_500, labourers = 31,
        )
    }

    /** Report worked out from what was entered (a new business has no sample numbers). */
    private fun builtReport(month: YearMonth): MonthReport {
        val trucks = _trucks.value.filter { YearMonth.from(it.date) == month && !it.cancelled }
        val entries = _entries.value.filter { YearMonth.from(it.date) == month && it.status != EntryStatus.Cancelled }
        val ins = entries.filter { it.kind == EntryKind.StockIn }
        val expenses = -entries.filter { it.kind == EntryKind.Expense }.sumOf { it.amount }
        val profitBy = { t: Truck -> t.profit }
        return MonthReport(
            month, sales = trucks.sumOf { it.sale }, profit = trucks.sumOf(profitBy) - expenses,
            costs = trucks.sumOf { it.costs } + expenses, boughtKg = ins.sumOf { it.weightKg }, soldKg = trucks.sumOf { it.kg },
            trucks = trucks.size,
            weekly = List(4) { w -> trucks.filter { ((it.date.dayOfMonth - 1) / 7).coerceAtMost(3) == w }.sumOf(profitBy) },
            byCity = emptyList(),
            topBuyers = trucks.flatMap { it.drops }.groupBy { it.buyerId }
                .map { (id, d) -> (findPerson(id)?.name ?: id) to d.sumOf { it.amount } }.sortedByDescending { it.second },
            costsByType = emptyList(),
            bought = -ins.sumOf { it.amount }, expenses = expenses, shares = trucks.sumOf { it.money.shared },
        )
    }

    override suspend fun entriesBetween(from: LocalDate, to: LocalDate): List<Entry> =
        _entries.value.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }

    override fun stockList(): Flow<List<StockInRecord>> = combine(_stockIns, _entries) { all, entries ->
        val cancelled = entries.filter { it.status == EntryStatus.Cancelled }.map { it.id }.toSet()
        all.filter { it.id !in cancelled }.sortedByDescending { it.date }
    }
    override fun stockIn(id: String): Flow<StockInRecord?> = stockList().map { list -> list.firstOrNull { it.id == id } }
    override suspend fun stockIns(from: LocalDate, to: LocalDate): List<StockInRecord> {
        val cancelled = _entries.value.filter { it.status == EntryStatus.Cancelled }.map { it.id }.toSet()
        return _stockIns.value.filter { it.id !in cancelled && !it.date.isBefore(from) && !it.date.isAfter(to) }
    }

    private fun addEntry(e: Entry) = _entries.update { listOf(e) + it }
    /** Adds [kg]; with [addCost] the average cost is blended first (same rule as the real app). */
    private fun changeStock(warehouseId: String, kg: Double, addCost: Double = 0.0) =
        _warehouses.update { list ->
            list.map {
                if (it.id != warehouseId) it
                else it.copy(stockKg = it.stockKg + kg, avgCostPerMunn = blendAverage(it.stockKg, it.avgCostPerMunn, kg, addCost))
            }
        }
    private fun applyDelta(id: String, d: PersonDelta) = changePerson(id) {
        it.copy(
            balance = it.balance + d.balance, advanceGiven = it.advanceGiven + d.advanceGiven, advanceUsed = it.advanceUsed + d.advanceUsed,
            wagesEarned = it.wagesEarned + d.wagesEarned, wagesSettled = it.wagesSettled + d.wagesSettled,
            sold = it.sold + d.sold, received = it.received + d.received,
        )
    }
    private fun changePerson(id: String, f: (Person) -> Person) = _people.update { list -> list.map { if (it.id == id) f(it) else it } }
    private fun cityNames() = _cities.value.associate { it.id to it.names }
    private fun placedPeople() = cityNames().let { names -> _people.value.map { it.placed(names, AppLanguage.urdu) } }
    private fun warehouse(id: String) = _warehouses.value.first { it.id == id }.placed(cityNames(), AppLanguage.urdu)
    private fun findPerson(id: String?) = placedPeople().firstOrNull { it.id == id }

    /** The balances, stock and cash of a posting; [sign] = -1 takes them back. Returns it with the lots it left, ready to be taken back. */
    private fun settle(p: Posting, sign: Int = 1): Posting {
        p.lots.forEach { (lid, d) -> _lots.update { all -> all.map { if (it.id == lid) it.copy(kg = it.kg + sign * d.kg, cost = it.cost + sign * d.cost) else it } } }
        val left = if (sign > 0) p.newLots.map { it.copy(id = id(), order = it.order.takeIf { o -> o > 0 } ?: System.nanoTime()) } else emptyList()
        _lots.update { it + left }
        p.people.forEach { (pid, d) -> applyDelta(pid, if (sign > 0) d else -d) }
        p.stock.forEach { (wid, kg) -> changeStock(wid, sign * kg, if (sign < 0 || kg > 0 || p.exact) sign * (p.cost[wid] ?: 0.0) else 0.0) }
        if (p.cash != 0L) moveCash(p.date, sign * p.cash)
        return p.copy(lots = p.lots + left.associate { it.id to LotDelta(it.kg, it.cost) }, newLots = emptyList())
    }

    private fun keepRates(rates: Map<String, Long>, day: LocalDate, entryId: String) = rates.forEach { (pid, rate) ->
        keepRate(pid, findPerson(pid)?.ratePerMunn, rate, day, entryId)
        changePerson(pid) { it.copy(rate = ratePerMunnText(rate.toString())) }
    }

    override suspend fun saveStockIn(draft: StockInDraft): Entry {
        delay(latency)
        val into = warehouse(draft.warehouseId)
        val old = draft.changes?.let { id -> stockList().first().firstOrNull { it.id == id } ?: throw UserError("This entry was cancelled.") }
        val lotIds = brought[old?.id]?.lots.orEmpty().keys
        old?.let { Postings.checkChange(it, warehouse(it.warehouseId), if (into.id == it.warehouseId) draft.pickups.sumOf { p -> p.kg } else 0.0, _lots.value, lotIds) }
        val (resolved, sellers) = Postings.resolveSellers(draft, _people.value, into) { id() }
        // Same rules as the real app; the sample applies the parts of the posting its screens show.
        val worked = Postings.stockIn(resolved, (_people.value + sellers).associateBy { it.id }, into, Fmt.KG_PER_MUNN, old = old)
        val first = _lots.value.firstOrNull { it.id in lotIds }?.order ?: 0
        val posting = worked.copy(newLots = worked.newLots.map { it.copy(order = first) })
        val rates = Postings.newRates(resolved, _people.value.associateBy { it.id }, old)
        _people.update { it + sellers }
        val e = recordPurchase(resolved, posting)
        if (old != null) takeBack(old)
        keepRates(rates, draft.date, e.id)
        return e
    }

    /** What each stock in did, to take it back. */
    private val brought = HashMap<String, Posting>()

    /** Undoes all that a stock in did, and marks its entry cancelled. */
    private fun takeBack(r: StockInRecord) {
        val was = StockInDraft(r.warehouseId, r.date, r.labourerIds, r.pickups, r.costs, r.photos, r.note)
        settle(brought.remove(r.id) ?: Postings.stockIn(was, _people.value.associateBy { it.id }, warehouse(r.warehouseId), Fmt.KG_PER_MUNN, old = r), sign = -1)
        _entries.update { list -> list.map { if (it.id == r.id) it.copy(status = EntryStatus.Cancelled) else it } }
        _ledgers.update { all -> all.mapValues { (_, lines) -> lines.filter { it.entryId != r.id } } }
    }

    /** What was bought: for a warehouse, or for a truck that was filled at the workshops. */
    private fun recordPurchase(draft: StockInDraft, posting: Posting): Entry {
        val before = _people.value.associateBy { it.id }
        val done = settle(posting)
        val e = Entry(
            id(), EntryKind.StockIn, posting.title, posting.detail, posting.amount, posting.weightKg, draft.date, now(), "You",
            posting.warehouseId, photos = posting.photos.size, refId = posting.refId, personIds = posting.personIds, cash = posting.cash,
        )
        brought[e.id] = done
        _purchaseWeights.update { it + (e.id to draft.pickups.filter { p -> p.workshopId.isNotBlank() }.groupBy { p -> p.workshopId }.mapValues { (_, l) -> l.sumOf { p -> p.kg } }) }
        // Mirror the sellers' ledgers so their screens update in the sample app too.
        posting.ledger.filter { it.measure != Measure.Balance || before[it.personId]?.type == PersonType.Other }.forEach { l ->
            val person = findPerson(l.personId) ?: return@forEach
            val advance = l.measure == Measure.AdvanceLeft
            val line = LedgerLine(
                id(), l.title, l.detail, l.change, if (advance) person.advanceLeft else person.balance, draft.date,
                l.hasSlip, balanceLabel = l.measure.label, paid = l.paid, entryId = e.id,
            )
            _ledgers.update { it + (l.personId to (listOf(line) + it[l.personId].orEmpty())) }
        }
        _stockIns.update { it + StockInRecord(
            e.id, draft.date, draft.labourerIds, draft.pickups, draft.warehouseId, draft.costs,
            posting.people.filterKeys { p -> p in draft.labourerIds }.mapValues { p -> p.value.wagesEarned }.filterValues { w -> w > 0 }, draft.note, posting.photos, posting.refId,
        ) }
        addEntry(e)
        return e
    }

    /** What was bought at the workshops for a truck, or nothing. */
    private fun purchaseOf(t: Truck, known: Map<String, Person>) =
        if (t.pickups.isNotEmpty()) Postings.purchaseOf(t).let { it to Postings.stockIn(it, known, null, Fmt.KG_PER_MUNN, t) } else null

    /** What each truck took from the lots, to give it back. */
    private val sent = HashMap<String, Posting>()

    /** What came back of each truck, to take it out again. */
    private val cameBack = HashMap<String, Posting>()

    /** Undoes all that a truck did, and marks its entries cancelled. */
    private fun takeBack(t: Truck, returnToo: Boolean = true) {
        val known = _people.value.associateBy { it.id }
        val from = if (t.straight) null else warehouse(t.warehouseId).copy(stockKg = Double.MAX_VALUE)
        settle(sent.remove(t.id) ?: Postings.truck(t, known, from), sign = -1)
        purchaseOf(t, known)?.let { settle(it.second, sign = -1) }
        if (returnToo) cameBack.remove(t.id)?.let { settle(it, sign = -1) }
        val gone = _entries.value.filter { it.refId == t.id && (returnToo || !it.returned) }.map { it.id }.toSet()
        _entries.update { list -> list.map { if (it.id in gone) it.copy(status = EntryStatus.Cancelled) else it } }
        _ledgers.update { all -> all.mapValues { (_, lines) -> lines.filter { it.entryId !in gone } } }
    }

    override suspend fun sendTruck(draft: TruckDraft): Truck {
        delay(latency)
        val wh = if (draft.warehouseId.isEmpty()) null else warehouse(draft.warehouseId)
        val old = draft.id?.let { id -> _trucks.value.first { it.id == id } }
        Postings.checkOpen(old); Postings.checkOut(old)
        val (pickups, sellers) = Postings.resolveSellers(draft.pickups, _people.value, wh ?: _warehouses.value.firstOrNull()) { id() }
        val filled = draft.copy(pickups = pickups)
        val from = if (wh != null && old?.warehouseId == wh.id) wh.with(old) else wh
        val had = old?.let { sent[it.id]?.lots }.orEmpty()
        val taken = from?.let { _lots.value.map { l -> had[l.id]?.let { d -> l.copy(kg = l.kg - d.kg, cost = l.cost - d.cost) } ?: l }.take(it, filled.stockKg) } ?: Taken.None
        val buyerId = filled.drops.firstOrNull()?.buyerId.orEmpty()
        val before = _trucks.value.numbered()
        val serial = before.firstOrNull { it.id == old?.id && it.drops.firstOrNull()?.buyerId == buyerId }?.serial ?: before.nextNumber(buyerId, findPerson(buyerId)?.trucks ?: 0)
        val t = (if (old == null) Postings.newTruck(id(), filled, from, taken).copy(time = now()) else Postings.changedTruck(old, filled, from, taken)).copy(serial = serial)
        val rates = Postings.newRates(t, _people.value.associateBy { it.id }, old)
        val known = (_people.value + sellers).associateBy { it.id }
        val sale = Postings.truck(t, known, from, taken)
        val bought = purchaseOf(t, known)
        if (old != null) takeBack(old)
        _people.update { it + sellers }
        _trucks.update { list -> if (old == null) listOf(t) + list else list.map { if (it.id == old.id) t else it } }
        bought?.let { (what, posting) -> recordPurchase(what, posting) }
        val e = recordSale(t, sale)
        keepRates(rates, t.date, e.id)
        changePerson(buyerId) { it.copy(trucks = maxOf(it.trucks, serial)) }
        if (t.money.sides) _insideRate.value = t.insideRate
        return t
    }

    private fun recordSale(t: Truck, sale: Posting): Entry {
        settle(sale)
        sent[t.id] = sale
        val e = Entry(id(), EntryKind.Truck, sale.title, sale.detail,
            t.sale, sale.weightKg, t.date, t.time, "You", sale.warehouseId, sale.status, t.slipPhotos, refId = t.id, personIds = sale.personIds, cash = sale.cash, stockKg = sale.payload["stockKg"] as? Double)
        addEntry(e)
        return e
    }

    override suspend fun sellStock(draft: SaleDraft): Truck {
        delay(latency)
        val from = warehouse(draft.warehouseId)
        val taken = _lots.value.take(from, draft.kg)
        val t = Postings.sale(id(), draft, from, taken, now())
        val buyer = ownBusiness(draft.toBusinessId, draft.toBusinessName, PersonType.Buyer, from.cityId, draft.ratePerMunn)
        val sale = Postings.truck(t, _people.value.associateBy { it.id } + (buyer.id to buyer), from, taken)
        _people.update { list -> if (list.any { it.id == buyer.id }) list.map { if (it.id == buyer.id) it.copy(rate = buyer.rate) else it } else list + buyer }
        _trucks.update { listOf(t) + it }
        recordSale(t, sale)
        return t
    }

    override suspend fun markDelivered(truckId: String) {
        delay(latency)
        _trucks.update { list -> list.map { if (it.id == truckId) it.copy(step = TruckStep.Delivered) else it } }
    }

    override suspend fun saveFactoryWeight(truckId: String, weights: List<DropWeight>) {
        delay(latency)
        val old = _trucks.value.first { it.id == truckId }
        saveAgain(old, Postings.reached(old, weights))
    }

    override suspend fun completeTruck(truckId: String, nets: List<Long>, method: PayMethod) {
        delay(latency)
        val old = _trucks.value.first { it.id == truckId }
        val (done, now) = Postings.completed(old, nets, _trucks.value.paidDrops(_people.value)[truckId] ?: throw UserError("This truck was cancelled."))
        val payments = old.drops.zip(now).filter { it.second > 0 }.map { (d, amount) ->
            val buyer = checkNotNull(findPerson(d.buyerId))
            recordPayment(Postings.payment(PaymentDraft(d.buyerId, true, amount, method, false, null, emptyList(), LocalDate.now()), buyer), buyer).id
        }
        saveAgain(old, done.copy(completed = done.completed?.copy(payments = payments)))
    }

    override suspend fun reopenTruck(truckId: String) {
        delay(latency)
        val old = _trucks.value.first { it.id == truckId }
        saveAgain(old, Postings.reopened(old))
    }

    override suspend fun returnTruck(truckId: String, backs: List<Double>, rent: Long, warehouseId: String) {
        delay(latency)
        val old = _trucks.value.numbered().first { it.id == truckId }
        val into = warehouse(warehouseId)
        val new = Postings.returned(old, backs, rent, into.id)
        val back = Postings.cameBack(new, _people.value.associateBy { it.id }, into)
        saveAgain(old, new)
        cameBack[old.id] = settle(back)
        addEntry(Entry(id(), back.kind, back.title, back.detail, back.amount, back.weightKg, back.date, now(), "You", back.warehouseId, refId = old.id, personIds = back.personIds, cash = back.cash, returned = true))
    }

    /** The sale of [old] posted again as [new]: it carries the same sawdust, so what was bought for it stays. */
    private fun saveAgain(old: Truck, new: Truck) {
        val known = _people.value.associateBy { it.id }
        val from = if (old.straight) null else warehouse(old.warehouseId).with(old)
        val lots = sent[old.id]?.lots.orEmpty()
        takeBack(old, returnToo = false)
        purchaseOf(new, known)?.let { (what, posting) -> recordPurchase(what, posting) }
        _trucks.update { list -> list.map { if (it.id == old.id) new else it } }
        recordSale(new, Postings.truck(new, known, from).copy(lots = lots))
    }

    override suspend fun savePayment(draft: PaymentDraft): Entry {
        delay(latency)
        if (draft.amount <= 0) throw UserError("Type the amount.", "amount")
        val p = findPerson(draft.personId) ?: throw UserError("Choose a person.", "personId")
        val posting = Postings.payment(draft, p)
        _entries.value.firstOrNull { it.id == draft.changes }?.let { old ->
            Postings.checkPayment(old.id, old.personIds, old.date, _trucks.value)
            val was = old.asPayment()
            applyDelta(was.personId, -Postings.payment(was, checkNotNull(findPerson(was.personId))).people.getValue(was.personId))
            if (was.method == PayMethod.Cash) moveCash(was.date, -old.amount)
            _entries.update { list -> list.map { if (it.id == old.id) it.copy(status = EntryStatus.Cancelled) else it } }
            _ledgers.update { all -> all.mapValues { (_, lines) -> lines.filter { it.entryId != old.id } } }
        }
        return recordPayment(posting, p)
    }

    private fun recordPayment(post: Posting, p: Person): Entry {
        applyDelta(p.id, post.people.getValue(p.id))
        if (post.cash != 0L) moveCash(post.date, post.cash)
        val line = post.ledger.first()
        val entryId = id()
        _ledgers.update { m ->
            val old = m[p.id].orEmpty()
            val bal = (old.firstOrNull()?.balanceAfter ?: 0) + line.change
            m + (p.id to listOf(LedgerLine(id(), line.title, line.detail, line.change, bal, post.date, line.hasSlip, entryId = entryId)) + old)
        }
        return Entry(entryId, post.kind, post.title, post.detail, post.amount, 0.0, post.date, now(), "You", photos = post.photos.size, refId = post.refId, personIds = post.personIds).also(::addEntry)
    }

    override suspend fun payWages(draft: WagesDraft): Entry {
        delay(latency)
        val p = findPerson(draft.personId) ?: throw UserError("Choose a labourer.", "personId")
        if (draft.fromAdvance > p.advanceLeft) throw UserError("He has only ${Fmt.rs(p.advanceLeft)} advance.", "fromAdvance")
        return recordPayment(Postings.wages(draft, p), p)
    }

    override suspend fun saveExpense(draft: ExpenseDraft) {
        delay(latency)
        if (draft.amount <= 0) throw UserError("Type the amount.", "amount")
        val type = _types.value.firstOrNull { it.id == draft.typeId }?.name ?: "Expense"
        val to = findPerson(draft.paidToId)?.name?.substringBefore(' ')
        if (draft.paidNow) moveCash(draft.date, -draft.amount)
        // Pay later: we owe them, so it goes on their balance (same rule as the real app).
        Postings.expense(draft, type, findPerson(draft.paidToId)).people.forEach { (id, d) -> applyDelta(id, d) }
        addEntry(Entry(id(), EntryKind.Expense, listOfNotNull(type, to).joinToString(" · "), if (draft.paidNow) "cash" else "pay later",
            -draft.amount, 0.0, draft.date, now(), "You", draft.warehouseId, if (draft.paidNow) EntryStatus.Paid else EntryStatus.Unpaid, cash = if (draft.paidNow) -draft.amount else 0))
    }

    override suspend fun savePerson(person: Person, types: Set<PersonType>, openingBalance: Long, initialAdvance: Long): Person {
        delay(latency)
        if (person.names.isBlank) throw UserError("Type a name.", "name")
        Postings.checkDuplicate(person, placedPeople())
        val saved = person.copy(
            id = person.id.ifBlank { id() }, type = types.firstOrNull() ?: person.type,
            extraTypes = types.drop(1).toSet(), balance = if (person.id.isBlank()) openingBalance else person.balance,
        )
        if (person.id.isNotBlank() && initialAdvance != 0L) throw UserError("Record the advance as a payment.", "advanceNow")
        val advance = Postings.initialWorkshopAdvance(saved, initialAdvance)
        keepRate(saved.id, findPerson(saved.id)?.ratePerMunn, saved.ratePerMunn)
        _people.update { list -> if (list.any { it.id == saved.id }) list.map { if (it.id == saved.id) saved else it } else list + saved }
        if (person.id.isBlank() && openingBalance != 0L) {
            val line = Postings.openingLine(saved.id, openingBalance)
            _ledgers.update { it + (saved.id to listOf(LedgerLine(id(), line.title, line.detail, line.change, openingBalance, LocalDate.now(), false))) }
        }
        if (advance != null) recordPayment(advance, saved)
        return findPerson(saved.id) ?: saved
    }

    override suspend fun shareWorkshops(partnerId: String, workshopIds: Collection<String>) = _people.update { list ->
        list.map { if (it.type != PersonType.Workshop) it else if (it.id in workshopIds) it.copy(partnerId = partnerId) else if (it.partnerId == partnerId) it.copy(partnerId = null) else it }
    }

    override suspend fun saveWarehouse(warehouse: Warehouse, openingKg: Double): Warehouse {
        delay(latency)
        if (warehouse.name.isBlank()) throw UserError("Type a name for the warehouse.", "name")
        if (warehouse.id.isBlank()) {
            val saved = warehouse.copy(id = id(), stockKg = openingKg)
            _warehouses.update { it + saved }
            return saved
        }
        // Match Firestore: edit metadata in place without changing stock or creating a duplicate.
        if (_warehouses.value.none { it.id == warehouse.id }) throw UserError("Warehouse not found")
        _warehouses.update { list -> list.map { current ->
            if (current.id == warehouse.id) warehouse.copy(
                stockKg = current.stockKg, avgCostPerMunn = current.avgCostPerMunn,
            ) else current
        } }
        return _warehouses.value.first { it.id == warehouse.id }
    }

    override suspend fun moveStock(fromId: String, toId: String, kg: Double, truck: String?, cost: Long, photos: List<String>) {
        delay(latency)
        if (fromId == toId) throw UserError("Choose two different warehouses.", "toId")
        if (kg > warehouse(fromId).stockKg) throw UserError("Only ${Fmt.munn(warehouse(fromId).stockKg)} in ${warehouse(fromId).name}.", "munn")
        settle(Postings.move(warehouse(fromId), warehouse(toId), kg, truck, cost, _lots.value.take(warehouse(fromId), kg)))
        addEntry(Entry(id(), EntryKind.Move, "Moved to ${warehouse(toId).city}", listOfNotNull(truck?.let { "truck $it" }).joinToString(),
            -cost, -kg, LocalDate.now(), now(), "You", fromId, toWarehouseId = toId, cash = -cost))
    }

    override suspend fun correctStock(warehouseId: String, countedKg: Double, reason: String, photos: List<String>) {
        delay(latency)
        val diff = countedKg - warehouse(warehouseId).stockKg
        changeStock(warehouseId, diff)
        addEntry(Entry(id(), EntryKind.Correction, "Correction: sawdust ${reason.lowercase()}", "after weighing", 0, diff, LocalDate.now(), now(), "You", warehouseId))
    }

    override suspend fun cancelEntry(entryId: String, reason: String) {
        delay(latency)
        if (reason.isBlank()) throw UserError("Choose or type a reason.", "reason")
        val e = _entries.value.firstOrNull { it.id == entryId }
        val truck = _trucks.value.firstOrNull { it.id == e?.refId }?.takeIf { e?.kind != EntryKind.Expense }
        val back = truck?.returned?.let { warehouse(it.warehouseId) }
        if (e?.returned == true && truck != null) {
            val new = Postings.notReturned(truck, back)
            cameBack.remove(truck.id)?.let { settle(it, sign = -1) }
            _entries.update { list -> list.map { if (it.id == entryId) it.copy(status = EntryStatus.Cancelled) else it } }
            saveAgain(truck, new)
        } else if (truck != null) {
            Postings.checkOpen(truck)
            Postings.checkStillThere(truck, back)
            takeBack(truck)
            _trucks.update { list -> list.map { if (it.id == truck.id) it.copy(cancelled = true) else it } }
        } else {
            if (e?.kind == EntryKind.MoneyIn) Postings.checkPayment(e.id, e.personIds, e.date, _trucks.value)
            _entries.update { list -> list.map { if (it.id == entryId) it.copy(status = EntryStatus.Cancelled) else it } }
            e?.warehouseId?.let { changeStock(it, -e.weightKg) }
        }
    }

    override suspend fun setExpenseTypeShown(id: String, shown: Boolean) =
        _types.update { list -> list.map { if (it.id == id) it.copy(shown = shown) else it } }

    override suspend fun addExpenseType(name: String, urdu: String) {
        delay(latency)
        if (name.isBlank()) throw UserError("Type a name.", "name")
        if (_types.value.any { it.name.equals(name.trim(), true) }) throw UserError("There is already a type with this name.", "name")
        _types.update { it + ExpenseType(id(), name.trim(), urdu.trim()) }
    }

    override suspend fun orderExpenseTypes(ids: List<String>) =
        _types.update { list -> ids.mapNotNull { id -> list.firstOrNull { it.id == id } } }

    override suspend fun saveUnit(id: String?, name: String, kg: Double) {
        delay(latency)
        if (_units.value.any { it.id != id && it.name.equals(name.trim(), true) }) throw UserError("You already have this unit.", "name")
        if (id == null) _units.update { it + MeasureUnit(id(), name.trim(), kg) }
        else _units.update { list -> list.map { if (it.id == id) it.copy(name = name.trim(), kg = kg) else it } }
    }

    override suspend fun addStaff(
        name: String, login: String, password: String, role: Role,
        warehouseIds: List<String>, permissions: Set<Permission>,
    ) {
        delay(latency)
        val id = idOf(login)
        val user = id.authEmail
        if (user in accounts) throw UserError("Someone already uses this phone or email.", "login")
        _staff.update { it + StaffMember(id(), name.trim(), id.display, role, warehouseIds = warehouseIds, permissions = permissions) }
        accounts[user] = password
    }

    override suspend fun setPermissions(staffId: String, permissions: Set<Permission>) =
        _staff.update { list -> list.map { if (it.id == staffId) it.copy(permissions = permissions) else it } }

    override suspend fun setStaffScope(staffId: String, warehouseIds: List<String>?, cities: List<String>?) =
        _staff.update { list ->
            list.map { m ->
                if (m.id == staffId) m.copy(warehouseIds = warehouseIds ?: m.warehouseIds, cities = cities ?: m.cities) else m
            }
        }

    override suspend fun addCity(names: Names): String {
        delay(latency)
        val same = checkCity(names, _cities.value)
        val city = same?.copy(hidden = false, names = Names(same.names.en.ifBlank { names.en }, same.names.ur.ifBlank { names.ur }))
            ?: City(cityKey(names), names.tidy())
        _cities.update { list -> list.filterNot { it.id == city.id } + city }
        return city.id
    }

    override suspend fun renameCity(city: City, names: Names) {
        delay(latency)
        checkCity(names, _cities.value, except = city.id)
        _cities.update { list -> list.map { if (it.id == city.id) it.copy(names = names.tidy()) else it } }
    }

    override suspend fun setCityHidden(city: City, hidden: Boolean) =
        _cities.update { list -> list.map { if (it.id == city.id) it.copy(hidden = hidden) else it } }

    override suspend fun setPermission(staffId: String, permission: Permission, on: Boolean) =
        _staff.update { list -> list.map { if (it.id == staffId) it.copy(permissions = if (on) it.permissions + permission else it.permissions - permission) else it } }

    override suspend fun saveSettings(settings: AppSettings) { _settings.value = settings }

    override suspend fun addReminder(personId: String, amount: Long, date: LocalDate, note: String, photos: List<String>) {
        val p = findPerson(personId)
        _reminders.update { it + Reminder(id(), note.ifBlank { "Take payment" }, p?.name.orEmpty(), amount, ReminderKind.ToTake, date, personId, photos = photos) }
    }

    override suspend fun setReminderDone(id: String, done: Boolean) =
        _reminders.update { list -> list.map { if (it.id == id) it.copy(done = done) else it } }

    override suspend fun retrySync() {
        _sync.value = _sync.value.copy(problem = null)
        delay(800)
        _sync.value = SyncStatus()
        _waiting.value = emptyList()
    }

}
