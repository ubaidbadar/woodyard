package app.woodyard.data.firebase

import app.woodyard.data.byId
import app.woodyard.data.numbered
import app.woodyard.data.missingNumbers
import app.woodyard.data.nextNumber
import app.woodyard.data.withNumber
import app.woodyard.data.with
import app.woodyard.data.DropWeight
import app.woodyard.data.paidDrops
import app.woodyard.data.model.PayMethod
import app.woodyard.data.mirrored
import app.woodyard.data.ownBusinessId
import app.woodyard.data.ownBusiness
import app.woodyard.data.asStockIn
import app.woodyard.data.sale
import app.woodyard.data.SaleDraft
import app.woodyard.data.take
import app.woodyard.data.Taken
import app.woodyard.data.LotDelta
import app.woodyard.data.Lot
import java.util.WeakHashMap
import app.woodyard.data.model.blendAverage
import app.woodyard.data.withWaiting
import app.woodyard.data.byDate
import app.woodyard.data.homeSummary
import kotlin.math.abs
import app.woodyard.data.BusinessDetails
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.core.content.edit
import android.content.Context
import app.woodyard.data.StockInRecord
import app.woodyard.data.BusinessRepository
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.data.Names
import app.woodyard.data.checkCity
import app.woodyard.data.inWords
import app.woodyard.data.placed
import app.woodyard.data.cityList
import androidx.compose.runtime.snapshotFlow
import app.woodyard.data.model.RateChange
import app.woodyard.data.model.ratePerMunnText
import app.woodyard.data.model.City
import app.woodyard.data.CashDay
import app.woodyard.data.ExpenseDraft
import app.woodyard.data.HomeSummary
import app.woodyard.data.LoginId
import app.woodyard.data.Measure
import app.woodyard.data.MonthReport
import app.woodyard.data.PaymentDraft
import app.woodyard.data.PersonDelta
import app.woodyard.data.Posting
import app.woodyard.data.Postings
import app.woodyard.data.StockInDraft
import app.woodyard.data.SyncStatus
import app.woodyard.data.TruckDraft
import app.woodyard.data.UserError
import app.woodyard.data.WagesDraft
import app.woodyard.data.WarehouseMonth
import app.woodyard.data.WorkshopPurchase
import app.woodyard.data.WorkshopPurchaseTotals
import app.woodyard.data.summarizeWorkshopPurchases
import app.woodyard.data.model.AppSettings
import app.woodyard.data.model.BackupInfo
import app.woodyard.data.model.ChangeKind
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Reminder
import app.woodyard.data.model.ReminderKind
import app.woodyard.data.model.Role
import app.woodyard.data.model.Slip
import app.woodyard.data.model.SlipKind
import app.woodyard.data.model.StaffMember
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.WaitReason
import app.woodyard.data.model.WaitingEntry
import app.woodyard.data.model.Warehouse
import app.woodyard.util.Fmt
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import app.woodyard.platform.PhotoFiles
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.ConcurrentHashMap

/**
 * Firestore version of [BusinessRepository] for the open business.
 *
 * Rules it follows to keep reads low and work offline:
 * - Every list is ONE snapshot listener, shared by all components that use it ([shared]).
 *   Ten widgets showing people = one listener, not ten.
 * - Totals live in counter documents updated with `FieldValue.increment` in the same batch
 *   as the entry, so Home, Reports and the Day book read 1-2 small documents.
 * - Writes use batches, never transactions: batches work offline and are sent later;
 *   transactions need the server.
 * - Saves do not wait for the server (`commit()` is not awaited) so the app never hangs
 *   in a warehouse with no signal. The listeners show the change at once from the cache.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreBusinessRepository(
    private val context: Context,
    private val auth: FirebaseAuthRepository,
) : BusinessRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val device = context.getSharedPreferences("woodyard-device", Context.MODE_PRIVATE)
    private val cache = ConcurrentHashMap<String, Flow<*>>()

    private val bid get() = auth.business.value?.id ?: throw UserError("Open a business first.")
    private val biz get() = Paths.business(bid)
    private fun col(name: String): CollectionReference = biz.collection(name)
    private val me get() = auth.session.value
    private val myName get() = if (me == null) "" else "You"

    /** One listener per business + key, kept 5 s after the last screen leaves (no re-read on quick back/forward). */
    @Suppress("UNCHECKED_CAST")
    private fun <T> shared(key: String, make: () -> Flow<T>): Flow<T> {
        // shareIn runs in a separate coroutine: downstream catch cannot catch its exceptions.
        // Deliver failures as values instead, so all live hooks can show an error and retry.
        val uid = auth.session.value?.userId ?: throw UserError("Log in again first.")
        val shared = cache.getOrPut("$uid/$bid/$key") {
            make().map { Result.success(it) }.retryWhen { error, _ ->
                if (error is CancellationException) throw error
                auth.validateSession()
                emit(Result.failure(error))
                delay(3_000)
                auth.session.value?.userId == uid
            }.catch { error ->
                if (error is CancellationException) throw error
                emit(Result.failure(error))
            }.shareIn(scope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)
        } as Flow<Result<T>>
        return shared.map { it.getOrThrow() }
    }

    private fun now() = Fmt.timeNow()

    // ---- Reading -----------------------------------------------------------------------------

    private val businessDoc get() = shared("doc") { biz.live(metadata = true) }

    /** Online = the phone has internet (not "the first read came from the cache", which flashed "No internet" on every start). */
    private val online by lazy { context.internet().shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1) }

    override fun sync(): Flow<SyncStatus> = combine(online, waiting()) { online, waiting ->
        SyncStatus(online = online, waiting = waiting.size)
    }

    /**
     * Workshops live in their own collection (`workshops`, like `warehouses`); everyone else in `people`.
     * Both are read as [Person] so entries, ledgers and balances work the same. Ids are unique across both.
     */
    override fun people(): Flow<List<Person>> = shared("people") {
        val mine = seen
        val id = bid
        // Asked for now, not when a partner is found: by then another business may be open.
        val trucks = trucks()
        combine(
            col("people").orderBy("nameLower").live().map { s -> converted(s, id).map { it.toPerson() }.filter { it.type != PersonType.Workshop } },
            col("workshops").orderBy("nameLower").live().map { s -> converted(s, id).map { it.toPerson().copy(type = PersonType.Workshop, extraTypes = emptySet()) } },
            savedCities(), language,
        ) { people, workshops, cities, language ->
            mine.workshops = workshops.mapTo(HashSet()) { it.id }
            val names = cities.byId()
            (people + workshops).map { it.placed(names, language == Language.Urdu) }.sortedBy { it.name.lowercase() }
        }.withWaiting { trucks }
    }

    /** Names follow the chosen language on every screen at once. */
    private val language = snapshotFlow { AppLanguage.current }

    private fun savedCities(): Flow<List<City>> = shared("cities") { col("cities").live().map { s -> s.documents.map { it.toCity() } } }

    /** Records from before December 2026 hold a city's name instead of its id; the owner's phone changes them once (CityConversion.kt). */
    private val convertedBusinesses = ConcurrentHashMap.newKeySet<String>()
    private fun converted(snapshot: QuerySnapshot, businessId: String): List<DocumentSnapshot> {
        val open = auth.business.value?.takeIf { it.id == businessId }
        // Warehouses from before 26 December 2026: their cost is counted again once, with the labour in it (CostConversion.kt).
        if (open?.role == Role.Owner && snapshot.documents.any { it.contains("stockKg") && it.getBoolean("fullCost") != true } && !snapshot.metadata.isFromCache && convertedBusinesses.add(open.id + "/costs")) scope.launch {
            runCatching { convertCosts(open.id) }.onFailure { convertedBusinesses.remove(open.id + "/costs") }
        }
        if (open?.role == Role.Owner && snapshot.documents.any { it.contains("city") } && convertedBusinesses.add(open.id)) scope.launch {
            // Without internet nothing changes now, and the next start does it.
            runCatching { convertCities(open.id, auth.session.value?.userId.orEmpty()) }.onFailure { convertedBusinesses.remove(open.id) }
        }
        return snapshot.documents
    }

    /** The saved words of entries, with everyone's name as it is now. */
    private fun worded(entries: Flow<List<Entry>>): Flow<List<Entry>> = combine(entries, people(), warehouses(), language) { list, people, warehouses, language ->
        val byId = people.associateBy { it.id }
        val places = warehouses.associateBy { it.id }
        list.map { it.inWords(byId, places, language == Language.Urdu) }
    }.flowOn(Dispatchers.Default)

    /**
     * What [people] and [warehouses] said last; every write path reads them first, so it is up to date when a posting is written.
     * Each business has its own: the one that was just left can still answer for some seconds.
     */
    private class Seen { @Volatile var workshops: Set<String> = emptySet(); @Volatile var stores: List<Warehouse> = emptyList() }
    private val seenIn = ConcurrentHashMap<String, Seen>()
    private val seen get() = seenIn.getOrPut(bid) { Seen() }
    private val workshopIds get() = seen.workshops
    private fun personDoc(id: String) = col(if (id in workshopIds) "workshops" else "people").document(id)
    override fun person(id: String): Flow<Person?> = people().map { list -> list.firstOrNull { it.id == id } }
    override fun warehouses(): Flow<List<Warehouse>> = shared("warehouses") {
        val mine = seen
        val id = bid
        combine(col("warehouses").live().map { s -> converted(s, id).map { it.toWarehouse() } }, savedCities(), language) { warehouses, cities, language ->
            val names = cities.byId()
            warehouses.map { it.placed(names, language == Language.Urdu) }.sortedBy { it.name }.also { mine.stores = it }
        }
    }
    /** The business, and the numbers its trucks do not have saved yet; [keepNumbers] saves them. */
    @Volatile private var missing: Pair<String, Map<String, Int>>? = null
    override fun trucks(): Flow<List<Truck>> = shared("trucks") { val id = bid; col("trucks").orderBy("createdAt", Query.Direction.DESCENDING).live().map { s -> s.documents.map { it.toTruck() }.also { missing = id to it.missingNumbers() }.numbered() } }
    /** Only what is not used up yet: whose sawdust is still in the warehouses. */
    override fun lots(): Flow<List<Lot>> = shared("lots") { col("lots").whereGreaterThan("kg", 0).live().map { s -> s.documents.map { it.toLot() } } }

    override fun warehousesOf(businessId: String): Flow<List<Warehouse>> = shared("of/$businessId") {
        val other = Paths.business(businessId)
        combine(other.collection("warehouses").live(), other.collection("cities").live(), language) { warehouses, cities, language ->
            val names = cities.documents.map { it.toCity() }.byId()
            warehouses.documents.map { it.toWarehouse().placed(names, language == Language.Urdu) }.sortedBy { it.name }
        }
    }
    override fun insideRate(): Flow<Long> = businessDoc.map { it.getLong("insideRate") ?: 0 }
    override fun truck(id: String): Flow<Truck?> = shared("truck/$id") { combine(col("trucks").document(id).live(), trucks()) { doc, all -> if (doc.exists()) doc.toTruck().withNumber(all) else null } }
    override fun reminders(): Flow<List<Reminder>> = shared("reminders") { col("reminders").orderBy("day").live().map { s -> s.documents.map { it.toReminder() } } }
    override fun expenseTypes(): Flow<List<ExpenseType>> = shared("types") { col("expenseTypes").orderBy("order").live().map { s -> s.documents.map { it.toExpenseType() } } }
    override fun units(): Flow<List<MeasureUnit>> = shared("units") { col("units").live().map { s -> s.documents.map { it.toUnit() }.sortedWith(compareByDescending<MeasureUnit> { it.main }.thenBy { it.kg }) } }
    override fun staff(): Flow<List<StaffMember>> = shared("staff") { col("staff").live().map { s -> s.documents.map { it.toStaff(me?.userId) }.sortedByDescending { it.role == Role.Owner } } }

    /** Keep conversion scoped to this exact snapshot. Sync can inspect metadata without decoding every row. */
    private class RecentRow(val document: DocumentSnapshot) {
        val entry by lazy { document.toEntry() }
    }

    private fun recent(): Flow<List<RecentRow>> = shared("entries") {
        col("entries").orderBy("createdAt", Query.Direction.DESCENDING).limit(RECENT).live(metadata = true)
            .map { snapshot -> snapshot.documents.map(::RecentRow) }
    }

    override fun entries(day: LocalDate?): Flow<List<Entry>> = worded(savedEntries(day))

    private fun savedEntries(day: LocalDate?): Flow<List<Entry>> =
        if (day == null || day >= LocalDate.now().minusDays(7)) {
            recent().map { rows ->
                rows.mapNotNull { row -> row.entry.takeIf { day == null || it.date == day } }
            }.flowOn(Dispatchers.Default)
        } else shared("entries/$day") { col("entries").whereEqualTo("day", day.toString()).live().map { s -> s.documents.map { it.toEntry() }.sortedByDescending { it.time } } }

    /** Firestore has no text search, so the search boxes look through the entries themselves; after the first time they come from the phone. */
    override fun allEntries(): Flow<List<Entry>> = worded(shared("allEntries") {
        col("entries").orderBy("day", Query.Direction.DESCENDING).live().map { s ->
            s.documents.sortedWith(newestFirst).map { it.toEntry() }
        }.flowOn(Dispatchers.Default)
    })

    override fun entry(id: String): Flow<Entry?> = worded(
        shared("entry/$id") { col("entries").document(id).live().map { if (it.exists()) listOf(it.toEntry()) else emptyList() } },
    ).map { it.firstOrNull() }

    /** Entries of this warehouse plus moves that came in from another one (toWarehouseId, same as the portal). */
    override fun movements(warehouseId: String): Flow<List<Entry>> = worded(shared("moves/$warehouseId") {
        val own = col("entries").whereEqualTo("warehouseId", warehouseId).orderBy("createdAt", Query.Direction.DESCENDING).limit(100).live()
        // If the toWarehouseId index is not deployed yet, this query fails: show the warehouse's own list anyway.
        val movedIn = col("entries").whereEqualTo("toWarehouseId", warehouseId).orderBy("createdAt", Query.Direction.DESCENDING).limit(50).live()
            .map { it.documents }.catch { emit(emptyList()) }
        combine(own, movedIn) { a, b ->
            (a.documents + b).distinctBy { it.id }
                .sortedByDescending { it.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .map { it.toEntry() }.filter { it.weightKg != 0.0 }
        }
    }).map { list -> list.map { it.seenFrom(warehouseId) } }

    override fun rateHistory(personId: String): Flow<List<RateChange>> = shared("rates/$personId") {
        val here = here
        people().map { here.isWorkshop(personId) }.distinctUntilChanged().flatMapLatest { workshop ->
            here.col(if (workshop) "workshops" else "people").document(personId).collection("rates")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(100).live()
        }.map { s ->
            s.documents.map { d ->
                RateChange(d.id, personId, d.getLong("from"), d.getLong("to"), d.getString("day")?.let(LocalDate::parse) ?: LocalDate.now(), d.getString("by").orEmpty(), d.getString("entryId"))
            }
        }
    }

    override fun ledger(personId: String): Flow<List<LedgerLine>> = shared("ledger/$personId") {
        // Which collection holds the lines is only known once people (and so the workshop ids) are read.
        val here = here
        val lines = people().map { here.isWorkshop(personId) }.distinctUntilChanged().flatMapLatest { workshop ->
            here.col(if (workshop) "workshops" else "people").document(personId).collection("lines")
                .orderBy("createdAt", Query.Direction.DESCENDING).live()
        }
        combine(person(personId), lines) { p, s ->
            s.documents.filter { it.getBoolean("replaced") != true }.map { d ->
                val measure = Measure.entries.firstOrNull { it.name == d.getString("measure") } ?: Measure.Balance
                LedgerLine(d.id, d.getString("title").orEmpty(), d.getString("detail").orEmpty(), d.getLong("change") ?: 0, 0,
                    d.getString("day")?.let(LocalDate::parse) ?: LocalDate.now(), d.getBoolean("hasSlip") ?: false, d.getBoolean("cancelled") ?: false,
                    measure.label, d.getLong("paid") ?: 0, d.getString("entryId").orEmpty())
            }.byDate(p)
        }
    }

    // One workshop-scoped query. Use the individual pickup weights, not the weight of
    // the entire stock-in entry (which can include multiple workshops). No recent-history limit.
    override fun workshopPurchases(workshopId: String, month: YearMonth): Flow<WorkshopPurchaseTotals> =
        col("entries").whereArrayContains("personIds", workshopId).live(metadata = true).map { snap ->
            val purchases = snap.documents.mapNotNull { doc ->
                if (doc.getString("kind") != EntryKind.StockIn.name) return@mapNotNull null
                val date = doc.getString("day")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    ?: return@mapNotNull null
                val kg = (doc.get("pickups") as? List<*>).orEmpty().sumOf { pickup ->
                    val fields = pickup as? Map<*, *>
                    if (fields?.get("workshopId") == workshopId) (fields["kg"] as? Number)?.toDouble() ?: 0.0 else 0.0
                }
                WorkshopPurchase(date, kg, doc.getString("status") == EntryStatus.Cancelled.name)
            }
            summarizeWorkshopPurchases(purchases, month).copy(fromCache = snap.metadata.isFromCache)
        }

    override fun home(): Flow<HomeSummary> = combine(businessDoc, people(), warehouses()) { doc, people, warehouses ->
        homeSummary(
            doc.getLong("cash") ?: 0, people, warehouses,
            // Businesses made before this field was always written count as set up once they have entries.
            setupDone = doc.getBoolean("onboardingSkipped") ?: ((doc.getLong("entryCount") ?: 0) > 0),
        )
    }

    override suspend fun finishSetup() {
        biz.update("onboardingSkipped", true)
    }

    override fun businessDetails(): Flow<BusinessDetails> = businessDoc.map { doc ->
        BusinessDetails(
            doc.getString("name").orEmpty(), doc.getString("phone").orEmpty(),
            doc.getString("officeAddress").orEmpty(), doc.getString("logoPhotoId"),
        )
    }

    override suspend fun saveBusiness(details: BusinessDetails) {
        val name = details.name.trim()
        if (name.isEmpty()) throw UserError("Type a name", "name")
        val uid = me?.userId ?: throw UserError("Log in again first.")
        val batch = Fire.db.batch()
        batch.putPhotos(listOfNotNull(details.logoPhotoId))
        batch.update(biz, mapOf(
            "name" to name, "phone" to details.phone.trim(),
            "officeAddress" to details.officeAddress.trim(), "logoPhotoId" to details.logoPhotoId,
        ))
        // The business list of the owner's own login shows the name and logo too.
        batch.set(Paths.user(uid), mapOf("businesses" to mapOf(bid to mapOf(
            "name" to name, "logoPhotoId" to details.logoPhotoId,
        ))), SetOptions.merge())
        batch.commit()
        auth.business.value?.let { auth.remember(it.copy(name = name, logoPhotoId = details.logoPhotoId), uid) }
    }

    override fun warehouseMonth(warehouseId: String, month: YearMonth): Flow<WarehouseMonth> =
        shared("wm/$warehouseId/$month") { col("warehouseMonths").document("${warehouseId}_$month").live() }.map {
            WarehouseMonth(it.getDouble("inKg") ?: 0.0, it.getDouble("outKg") ?: 0.0, it.getLong("costs") ?: 0)
        }

    /** Opening = cash now − what came in and went out from that day until today (a handful of day documents). */
    override fun cashDay(day: LocalDate): Flow<CashDay> =
        combine(businessDoc, shared("days/$day") { col("days").whereGreaterThanOrEqualTo(FieldPath.documentId(), day.toString()).live() }) { doc, days ->
            val net = days.documents.sumOf { (it.getLong("moneyIn") ?: 0) - (it.getLong("moneyOut") ?: 0) }
            val that = days.documents.firstOrNull { it.id == day.toString() }
            val moneyIn = that?.getLong("moneyIn") ?: 0
            val moneyOut = that?.getLong("moneyOut") ?: 0
            val closing = (doc.getLong("cash") ?: 0) - net + (moneyIn - moneyOut)
            CashDay(closing - moneyIn + moneyOut, moneyIn, moneyOut)
        }

    @Suppress("UNCHECKED_CAST")
    override suspend fun monthReport(month: YearMonth): MonthReport {
        val d = col("months").document(month.toString()).get().await()
        fun n(k: String) = (d.get(k) as? Number)?.toDouble() ?: 0.0
        val cities = savedCities().first().associate { it.id to it.names.shown() }
        fun pairs(k: String) = (d.get(k) as? Map<String, Number>).orEmpty().map { it.key to it.value.toDouble() }.sortedByDescending { it.second }
        return MonthReport(
            month, sales = n("sales").toLong(), profit = n("profit").toLong(), costs = n("costs").toLong(),
            boughtKg = n("boughtKg"), soldKg = n("soldKg"), trucks = n("trucks").toInt(),
            weekly = (0..3).map { (pairs("weekly").firstOrNull { p -> p.first == "$it" }?.second ?: 0.0).toLong() },
            byCity = pairs("byCity").map { (cities[it.first] ?: it.first) to it.second }, topBuyers = pairs("topBuyers").map { it.first to it.second.toLong() },
            costsByType = pairs("costsByType").map { it.first to it.second.toLong() },
            bought = n("bought").toLong(), expenses = n("expenses").toLong(), wages = n("wages").toLong(), shares = n("shares").toLong(),
        )
    }

    /**
     * Photos of recent entries, people and loose slips. Only the small entry/slip documents are
     * listened to; the picture itself is read once per phone (see [photo]).
     */
    override suspend fun entriesBetween(from: LocalDate, to: LocalDate): List<Entry> =
        savedBetween(from, to).map { it.toEntry() }.let { found -> worded(flowOf(found)).first() }

    override suspend fun stockIns(from: LocalDate, to: LocalDate): List<StockInRecord> =
        savedBetween(from, to).mapNotNull { it.toStockInRecord() }

    private suspend fun savedBetween(from: LocalDate, to: LocalDate) =
        col("entries").whereGreaterThanOrEqualTo("day", from.toString()).whereLessThanOrEqualTo("day", to.toString()).get().await().documents

    override fun stockList(): Flow<List<StockInRecord>> = shared("stockList") {
        col("entries").whereEqualTo("kind", EntryKind.StockIn.name).live().map { s ->
            s.documents.sortedWith(newestFirst).mapNotNull { it.toStockInRecord() }
        }.flowOn(Dispatchers.Default)
    }

    override fun stockIn(id: String): Flow<StockInRecord?> = shared("stockIn/$id") {
        col("entries").document(id).live().map { if (it.exists()) it.toStockInRecord() else null }
    }

    override fun slips(): Flow<List<Slip>> = combine(recent(), entries(null), people(), looseSlips()) { docs, worded, people, loose ->
        val titles = worded.associate { it.id to it.title }
        val fromEntries = docs.flatMap { row ->
            val d = row.document
            val e = row.entry
            val kind = when (e.kind) {
                EntryKind.Truck -> SlipKind.Weighbridge
                EntryKind.StockIn -> SlipKind.StockIn
                else -> SlipKind.Receipt
            }
            d.strings("photos").map { Slip(it, kind, titles[e.id] ?: e.title, e.date, it) }
        }
        val fromPeople = people.flatMap { p ->
            listOfNotNull(p.photo?.let { Slip(it, SlipKind.Person, p.name, null, it) }, p.cnicPhoto?.let { Slip(it, SlipKind.Cnic, p.name, null, it) })
        }
        (loose + fromEntries).sortedByDescending { it.date } + fromPeople
    }

    private fun looseSlips(): Flow<List<Slip>> = shared("slips") {
        col("slips").orderBy("createdAt", Query.Direction.DESCENDING).limit(200).live().map { snap ->
            snap.documents.map { d ->
                val photo = d.getString("photo").orEmpty()
                Slip(photo, SlipKind.entries.firstOrNull { it.name == d.getString("kind") } ?: SlipKind.Receipt, d.getString("title").orEmpty(),
                    d.getString("day")?.let(LocalDate::parse), photo)
            }
        }
    }

    override suspend fun addSlip(photo: String, kind: SlipKind, title: String) {
        val batch = Fire.db.batch()
        batch.set(col("slips").document(), mapOf(
            "photo" to photo, "kind" to kind.name, "title" to title, "day" to LocalDate.now().toString(), "createdAt" to FieldValue.serverTimestamp(),
        ))
        batch.addPhotos(listOf(photo))
        batch.commit()
    }

    override suspend fun addTruckPhotos(truckId: String, photos: List<String>) {
        if (photos.isEmpty()) return
        val batch = Fire.db.batch()
        batch.update(col("trucks").document(truckId), "photos", FieldValue.arrayUnion(*photos.toTypedArray()))
        batch.addPhotos(photos)
        batch.commit()
    }

    /** One read, then kept on the phone as a file, so each photo is downloaded once. */
    override suspend fun photo(id: String): ByteArray? =
        readBusinessPhoto(biz, id)

    /**
     * Copies photos saved on this phone into photos/{id} (Firestore keeps them offline and sends
     * them later). Free: no Cloud Storage needed; each photo is shrunk to about 150 KB first.
     */
    private fun WriteBatch.putPhotos(ids: List<String>) = ids.forEach { id ->
        val bytes = PhotoFiles.read(id) ?: return@forEach
        putBusinessPhoto(biz, id, bytes)
    }

    /** [putPhotos] for new slips and photos, which the business also counts. */
    private fun WriteBatch.addPhotos(ids: List<String>) {
        if (ids.isEmpty()) return
        putPhotos(ids)
        update(biz, "photoCount", FieldValue.increment(ids.size.toLong()))
    }

    /** Entries written on this phone that the server has not confirmed yet. */
    override fun waiting(): Flow<List<WaitingEntry>> = combine(recent(), shared("doc") { biz.live(metadata = true) }) { docs, doc ->
        val offline = doc.metadata.isFromCache
        val loggedOut = Fire.auth.currentUser == null
        docs.filter { it.document.metadata.hasPendingWrites() }.map {
            val e = it.entry
            WaitingEntry(e.id, e.title, "${Fmt.rs(e.amount)} · ${e.time}", e.kind,
                when { loggedOut -> WaitReason.LoginAgain; offline -> WaitReason.NoInternet; else -> WaitReason.Retrying }, 1)
        }
    }

    override fun backupInfo(): Flow<BackupInfo> = combine(businessDoc, waiting()) { doc, waiting ->
        if (!doc.metadata.isFromCache && waiting.isEmpty()) device.edit { putLong(KEY_LAST_SYNC, System.currentTimeMillis()) }
        BackupInfo((doc.getLong("entryCount") ?: 0).toInt(), (doc.getLong("photoCount") ?: 0).toInt(), waiting.size,
            device.getLong(KEY_LAST_SYNC, 0).takeIf { it > 0 }?.let { Fmt.stamp(it) } ?: "not yet")
    }

    override fun settings(): Flow<AppSettings> = businessDoc.map { doc ->
        @Suppress("UNCHECKED_CAST") val s = (doc.get("settings") as? Map<String, Any?>).orEmpty()
        fun b(k: String, d: Boolean) = s[k] as? Boolean ?: d
        fun l(k: String, d: Long) = (s[k] as? Number)?.toLong() ?: d
        AppSettings(
            allowDecimals = b("allowDecimals", true), allowMixedUnits = b("allowMixedUnits", true), autoBackup = b("autoBackup", true),
            photosOnWifiOnly = device.getBoolean("photosOnWifiOnly", true), pinOn = device.getBoolean("pinOn", false),
            buyRate = l("buyRate", 300), sellRate = l("sellRate", 380), wageRate = l("wageRate", 15),
        )
    }

    override suspend fun saveSettings(settings: AppSettings) {
        device.edit { putBoolean("photosOnWifiOnly", settings.photosOnWifiOnly).putBoolean("pinOn", settings.pinOn) }
        biz.update(mapOf(
            "settings.allowDecimals" to settings.allowDecimals, "settings.allowMixedUnits" to settings.allowMixedUnits,
            "settings.autoBackup" to settings.autoBackup, "settings.buyRate" to settings.buyRate,
            "settings.sellRate" to settings.sellRate, "settings.wageRate" to settings.wageRate,
        ))
    }

    // ---- Writing -----------------------------------------------------------------------------

    /** Where a posting is written: the open business, or another one of the same owner. */
    private class Space(val biz: DocumentReference, val isWorkshop: (String) -> Boolean, val stores: () -> List<Warehouse>) {
        fun col(name: String): CollectionReference = biz.collection(name)
        fun personDoc(id: String) = col(if (isWorkshop(id)) "workshops" else "people").document(id)
    }
    private val here get() = seen.let { mine -> Space(biz, { it in mine.workshops }) { mine.stores } }

    /** Another business of this owner, with what its warehouses hold. Only the owner of both may write in both. */
    private suspend fun ownSpace(businessId: String): Space {
        if (auth.businesses().first().none { it.id == businessId && it.role == Role.Owner }) throw UserError("Only the owner of both businesses can do this.")
        val warehouses = warehousesOf(businessId).first()
        return Space(Paths.business(businessId), { false }) { warehouses }
    }

    private suspend fun peopleById() = people().first().associateBy { it.id }
    private suspend fun warehouse(id: String) = warehouses().first().firstOrNull { it.id == id } ?: throw UserError("Choose a warehouse", "warehouseId")
    private suspend fun findPerson(id: String?) = id?.let { peopleById()[it] }

    /** Saves one [Posting] by itself, with whatever [extra] adds to its batch. */
    private fun post(
        p: Posting,
        batch: WriteBatch = Fire.db.batch(),
        personRefs: Map<String, DocumentReference> = emptyMap(),
        /** More writes in the same batch; it gets the new entry's document. */
        extra: WriteBatch.(entry: DocumentReference) -> Unit = {},
    ): Entry {
        val entry = write(p, batch, personRefs)
        batch.extra(col("entries").document(entry.id))
        batch.commit()
        return entry
    }

    /**
     * Puts a [Posting] in the batch, to be sent with whatever else is in it: the entry (with its effects, for cancelling),
     * running totals of people and warehouses, ledger lines, cash, and the day/month counters.
     */
    private fun write(p: Posting, batch: WriteBatch, personRefs: Map<String, DocumentReference>, at: Space = here, entryRef: DocumentReference = at.col("entries").document()): Entry {
        val month = YearMonth.from(p.date).toString()
        val time = now()
        val linePaths = mutableListOf<String>()
        p.ledger.forEachIndexed { i, l ->
            val ref = (personRefs[l.personId] ?: at.personDoc(l.personId)).collection("lines").document("${entryRef.id}_$i")
            linePaths += ref.path
            batch.set(ref, mapOf(
                "entryId" to entryRef.id, "title" to l.title, "detail" to l.detail, "change" to l.change, "measure" to l.measure.name,
                "hasSlip" to l.hasSlip, "day" to p.date.toString(), "createdAt" to FieldValue.serverTimestamp(),
            ) + if (l.paid > 0) mapOf("paid" to l.paid) else emptyMap())
        }
        val newLots = p.newLots.mapIndexed { i, lot -> lot.copy(id = "${entryRef.id}_$i") }
        newLots.forEach { batch.set(at.col("lots").document(it.id), it.toMap()) }
        batch.set(entryRef, mapOf(
            "kind" to p.kind.name, "title" to p.title, "detail" to p.detail, "amount" to p.amount, "weightKg" to p.weightKg,
            "day" to p.date.toString(), "month" to month, "time" to time, "by" to (me?.name ?: ""), "byUid" to me?.userId,
            "warehouseId" to p.warehouseId, "status" to p.status.name, "photos" to p.photos, "refId" to p.refId,
            "personIds" to p.personIds, "createdAt" to FieldValue.serverTimestamp(),
            "effects" to mapOf(
                "people" to p.people.mapValues { it.value.asMap() }, "stock" to p.stock, "cash" to p.cash, "cost" to p.cost,
                "month" to p.month, "lines" to linePaths,
                "lots" to p.lots.mapValues { it.value.asMap() } + newLots.associate { it.id to LotDelta(it.kg, it.cost).asMap() },
            ),
        ) + p.payload)
        apply(batch, p.people, p.stock, p.cost, p.cash, p.month, p.date, sign = 1, personRefs = personRefs, lots = p.lots, exact = p.exact, at = at)
        batch.update(at.biz, mapOf("entryCount" to FieldValue.increment(1), "photoCount" to FieldValue.increment(p.photos.size.toLong())))
        batch.putPhotos(p.photos)
        return Entry(entryRef.id, p.kind, p.title, p.detail, p.amount, p.weightKg, p.date, time, myName, p.warehouseId, p.status, p.photos.size, p.refId)
    }

    /** New people for whoever sold and is not saved yet, in the same batch as what they sold. */
    private fun WriteBatch.addSellers(sellers: List<Person>) = sellers.associate { p ->
        p.id to col("people").document(p.id).also { set(it, p.formFields() + mapOf("balance" to 0L, "createdAt" to FieldValue.serverTimestamp())) }
    }

    /** Stock and average cost of each warehouse as the writes of one batch leave them: a changed truck comes back and goes out again in one. */
    private class Held(val kg: Double, val average: Double)
    private val inBatch = WeakHashMap<WriteBatch, MutableMap<String, Held>>()
    private fun held(batch: WriteBatch, at: Space) = synchronized(inBatch) {
        inBatch.getOrPut(batch) { HashMap() }.also { all -> at.stores().forEach { all.getOrPut(it.id) { Held(it.stockKg, it.avgCostPerMunn) } } }
    }

    /** Adds ([sign] = 1) or removes (−1, on cancel) the running-total part of a posting. */
    private fun apply(
        batch: WriteBatch, people: Map<String, PersonDelta>, stock: Map<String, Double>, cost: Map<String, Double>, cash: Long,
        month: Map<String, Double>, date: LocalDate, sign: Int,
        personRefs: Map<String, DocumentReference> = emptyMap(), lots: Map<String, LotDelta> = emptyMap(), exact: Boolean = false, at: Space = here,
    ) {
        lots.forEach { (id, d) -> batch.update(at.col("lots").document(id), mapOf("kg" to FieldValue.increment(sign * d.kg), "cost" to FieldValue.increment(sign * d.cost))) }
        people.forEach { (id, d) ->
            val m = (if (sign > 0) d else -d).asMap()
            if (m.isNotEmpty()) batch.update(personRefs[id] ?: at.personDoc(id), m.mapValues { FieldValue.increment(it.value) })
        }
        val ym = YearMonth.from(date)
        stock.forEach { (wid, kg) ->
            val stored = at.col("warehouses").document(wid)
            batch.update(stored, "stockKg", FieldValue.increment(sign * kg))
            val held = held(batch, at)
            held[wid]?.let { now ->
                // What leaves goes at the average; what arrives, is taken back, or was shared and has its own cost, changes it.
                val average = if (sign < 0 || kg > 0 || exact) blendAverage(now.kg, now.average, sign * kg, sign * (cost[wid] ?: 0.0)) else now.average
                if (average != now.average) batch.update(stored, "avgCostPerMunn", average)
                held[wid] = Held(now.kg + sign * kg, average)
            }
            batch.set(at.col("warehouseMonths").document("${wid}_$ym"),
                mapOf((if (kg > 0) "inKg" else "outKg") to FieldValue.increment(sign * abs(kg))), SetOptions.merge())
        }
        if (cash != 0L) {
            batch.update(at.biz, "cash", FieldValue.increment(sign * cash))
            batch.set(at.col("days").document(date.toString()),
                mapOf((if (cash > 0) "moneyIn" else "moneyOut") to FieldValue.increment(sign * abs(cash))), SetOptions.merge())
        }
        if (month.isNotEmpty()) batch.set(at.col("months").document(ym.toString()), nested(month.mapValues { FieldValue.increment(sign * it.value) }), SetOptions.merge())
    }

    /** {"byCity.Lahore": x} → {"byCity": {"Lahore": x}}, so a merge-set adds to nested counters. */
    private fun nested(flat: Map<String, Any>): Map<String, Any> {
        val out = mutableMapOf<String, Any>()
        flat.forEach { (k, v) ->
            val parts = k.split('.', limit = 2)
            if (parts.size == 1) {
                out[k] = v
            } else {
                @Suppress("UNCHECKED_CAST")
                val group = out.getOrPut(parts[0]) { mutableMapOf<String, Any>() } as MutableMap<String, Any>
                group[parts[1]] = v
            }
        }
        return out
    }

    override suspend fun saveStockIn(draft: StockInDraft): Entry {
        val kgPerMunn = auth.business.value?.kgPerMunn ?: Fmt.KG_PER_MUNN
        val known = peopleById()
        val into = warehouse(draft.warehouseId)
        val before = draft.changes?.let { col("entries").document(it).get().await() }
        val old = before?.let { it.toStockInRecord() ?: throw UserError("This entry was cancelled.") }
        old?.let { r -> Postings.checkChange(r, warehouses().first().firstOrNull { it.id == r.warehouseId }, if (into.id == r.warehouseId) draft.pickups.sumOf { it.kg } else 0.0, lots().first(), before.lotDeltas().keys) }
        val (resolved, sellers) = Postings.resolveSellers(draft, known.values, into) { col("people").document().id }
        // Worked out before anything is written, so a refused stock in saves no seller either.
        val worked = Postings.stockIn(resolved, known + sellers.associateBy { it.id }, into, kgPerMunn, old = old)
        val posting = if (old == null) worked else before.firstSaved().let { first ->
            // Only the photos it did not have yet are counted and sent.
            worked.copy(
                newLots = worked.newLots.map { it.copy(order = first) }, photos = worked.photos - old.photos.toSet(),
                payload = worked.payload + mapOf("photos" to worked.photos, "firstSaved" to first),
            )
        }
        // A new seller is saved in the same batch, so the two arrive together even offline.
        val batch = Fire.db.batch()
        val refs = batch.addSellers(sellers)
        return post(posting, batch, refs) { entry ->
            keepRates(Postings.newRates(resolved, known, old), known, draft.date, entry.id)
            // Both in one batch, so stock and balances never count both. The new one first: then the average is worked out over all that is there.
            if (before != null) takeBack(this, before, "Stock in changed", replaced = true)
        }
    }

    /** The price to your own business is kept for the next truck. */
    private fun WriteBatch.keepInsideRate(rate: Long, before: Long) { if (rate != before) update(biz, "insideRate", rate) }

    /** The rates changed on this entry become the usual ones, each with its line in the history. */
    private fun WriteBatch.keepRates(rates: Map<String, Long>, known: Map<String, Person>, day: LocalDate, entryId: String) = rates.forEach { (id, rate) ->
        val ref = personDoc(id)
        update(ref, "rate", ratePerMunnText(rate.toString()))
        keepRate(ref, known[id]?.ratePerMunn, rate, day, entryId)
    }

    /** One line in the person's rate history, in the same batch as the change itself. */
    private fun WriteBatch.keepRate(person: DocumentReference, from: Long?, to: Long?, day: LocalDate = LocalDate.now(), entryId: String? = null) {
        if (from == to) return
        set(person.collection("rates").document(), mapOf(
            "from" to from, "to" to to, "day" to day.toString(), "by" to (me?.name ?: ""), "entryId" to entryId,
            "createdAt" to FieldValue.serverTimestamp(),
        ))
    }

    override suspend fun sendTruck(draft: TruckDraft): Truck {
        val wh = if (draft.warehouseId.isEmpty()) null else warehouse(draft.warehouseId)
        val known = peopleById()
        val (pickups, sellers) = Postings.resolveSellers(draft.pickups, known.values, wh ?: warehouses().first().firstOrNull()) { col("people").document().id }
        val all = known + sellers.associateBy { it.id }
        val filled = draft.copy(pickups = pickups)
        val ref = if (draft.id == null) col("trucks").document() else col("trucks").document(draft.id)
        val old = draft.id?.let { ref.get().await().toTruck() }
        if (old?.soldTo != null) throw UserError("Cancel this sale and save it again.")
        Postings.checkOpen(old); Postings.checkOut(old)
        val sentBefore = trucks().first()
        val entries = draft.id?.let { id -> entriesOf(id).ifEmpty { throw UserError("This truck was cancelled.") } }.orEmpty()
        // What the old entry took out of this warehouse is back before the new one leaves.
        val from = if (wh != null && old?.warehouseId == wh.id) wh.with(old) else wh
        val taken = from?.let { lotsWithout(entries).take(it, filled.stockKg) } ?: Taken.None
        val buyerId = filled.drops.firstOrNull()?.buyerId.orEmpty()
        // Sent to someone else after all: then it is one of his.
        val serial = old?.takeIf { it.drops.firstOrNull()?.buyerId == buyerId }?.withNumber(sentBefore)?.serial?.takeIf { it > 0 } ?: sentBefore.nextNumber(buyerId, all[buyerId]?.trucks ?: 0)
        val truck = (if (old == null) Postings.newTruck(ref.id, filled, from, taken).copy(time = now()) else Postings.changedTruck(old, filled, from, taken)).copy(serial = serial)
        val sale = Postings.truck(truck, all, from, taken).let { if (from == wh) it else it.copy(exact = true) }
        val bought = if (truck.pickups.isNotEmpty()) Postings.stockIn(Postings.purchaseOf(truck), all, null, auth.business.value?.kgPerMunn ?: Fmt.KG_PER_MUNN, truck) else null
        // Everything in one batch, so stock and balances never count both, and it all arrives together.
        val batch = Fire.db.batch()
        entries.forEach { takeBack(batch, it, "Truck changed", replaced = true) }
        val refs = batch.addSellers(sellers)
        if (bought != null) write(bought, batch, refs)
        val entry = write(sale.copy(photos = draft.slipPhotos, payload = sale.payload + ("photos" to truck.photos)), batch, refs)
        if (old == null) batch.set(ref, truck.toMap(truck.photos) + ("createdAt" to FieldValue.serverTimestamp())) else batch.update(ref, truck.toMap(truck.photos))
        if (serial > (all[buyerId]?.trucks ?: 0)) batch.update(personDoc(buyerId), "trucks", serial)
        batch.keepRates(Postings.newRates(truck, known, old), known, truck.date, entry.id)
        if (truck.money.sides) batch.keepInsideRate(truck.insideRate, insideRate().first())
        batch.commit()
        keepNumbers()
        return truck
    }

    /** Saves the numbers that trucks from before did not have yet, or that two phones gave twice. Every phone works out the same ones, so until then nothing looks different. */
    private fun keepNumbers() {
        val (business, numbers) = missing ?: return
        if (business != bid) return
        numbers.entries.chunked(PER_BATCH).forEach { some ->
            val batch = Fire.db.batch()
            some.forEach { (id, serial) -> batch.update(col("trucks").document(id), "serial", serial) }
            batch.commit()
        }
    }

    /** The lots as they were before these entries, also the ones that are used up. */
    private suspend fun lotsWithout(entries: List<DocumentSnapshot>): List<Lot> {
        val left = lots().first()
        val back = entries.flatMap { it.lotDeltas().toList() }
        if (back.isEmpty()) return left
        val used = back.map { it.first }.filter { id -> left.none { it.id == id } }.map { col("lots").document(it).get().await() }.filter { it.exists() }.map { it.toLot() }
        return (left + used).map { lot -> back.filter { it.first == lot.id }.fold(lot) { l, (_, d) -> l.copy(kg = l.kg - d.kg, cost = l.cost - d.cost) } }
    }

    override suspend fun sellStock(draft: SaleDraft): Truck {
        val mine = auth.business.value ?: throw UserError("Open a business first.")
        val from = warehouse(draft.warehouseId)
        val known = peopleById()
        val there = ownSpace(draft.toBusinessId)
        val into = there.stores().firstOrNull { it.id == draft.toWarehouseId } ?: throw UserError("Choose a warehouse", "toWarehouseId")
        val taken = lots().first().take(from, draft.kg)
        val ref = col("trucks").document()
        val sale = Postings.sale(ref.id, draft, from, taken, now())
        val buyer = ownBusiness(draft.toBusinessId, draft.toBusinessName, PersonType.Buyer, from.cityId, draft.ratePerMunn)
        val seller = ownBusiness(mine.id, mine.name, PersonType.Other, into.cityId, draft.ratePerMunn)
        // Worked out before anything is written; then both businesses are saved in one batch.
        val sold = Postings.truck(sale, known + (buyer.id to buyer), from, taken)
        val bought = Postings.stockIn(draft.asStockIn(mine.id, mine.name), mapOf(seller.id to seller), into, mine.kgPerMunn)
        val batch = Fire.db.batch()
        batch.keepOwnBusiness(here, buyer)
        batch.keepOwnBusiness(there, seller)
        writeBoth(batch, sold, bought, there)
        batch.set(ref, sale.toMap(emptyList()) + ("createdAt" to FieldValue.serverTimestamp()))
        batch.commit()
        return sale
    }

    /** The person who stands for the other business is there from the first sale on. The balance only moves with the entries. */
    private fun WriteBatch.keepOwnBusiness(at: Space, p: Person) {
        set(at.personDoc(p.id), p.names.fields() + mapOf(
            "type" to p.type.name, "cityId" to p.cityId, "rate" to p.rate, "balance" to FieldValue.increment(0), "createdAt" to FieldValue.serverTimestamp(),
        ), SetOptions.merge())
    }

    /** The same event in two businesses: each entry knows the other, so cancelling or changing one does both. */
    private fun writeBoth(batch: WriteBatch, own: Posting, theirs: Posting, there: Space): Entry {
        val ref = col("entries").document()
        val other = there.col("entries").document()
        write(theirs.copy(payload = theirs.payload + ("mirror" to mapOf("businessId" to bid, "entryId" to ref.id))), batch, emptyMap(), there, other)
        return write(own.copy(payload = own.payload + ("mirror" to mapOf("businessId" to there.biz.id, "entryId" to other.id))), batch, emptyMap(), entryRef = ref)
    }

    /** Takes back the other business's half of these entries. */
    private suspend fun takeBackMirrors(batch: WriteBatch, entries: List<DocumentSnapshot>, reason: String, replaced: Boolean = false) = entries.forEach { doc ->
        val mirror = doc.get("mirror") as? Map<*, *> ?: return@forEach
        val there = ownSpace(mirror["businessId"] as String)
        val other = there.col("entries").document(mirror["entryId"] as String).get().await()
        if (!other.exists() || other.getString("status") == EntryStatus.Cancelled.name) return@forEach
        takeBack(batch, other, reason, replaced, there)
        if (other.getString("kind") == EntryKind.Truck.name) other.getString("refId")?.let { batch.update(there.col("trucks").document(it), "cancelled", true) }
    }

    override suspend fun markDelivered(truckId: String) {
        col("trucks").document(truckId).update("step", TruckStep.Delivered.name)
        val entries = col("entries").whereEqualTo("refId", truckId).get(Source.CACHE).await()
        // Not the ones of a truck that was changed since: those are cancelled.
        entries.documents.filter { it.getString("status") == EntryStatus.OnRoad.name }.forEach { it.reference.update("status", EntryStatus.Done.name, "detail", (it.getString("detail") ?: "").replace("on road", "delivered")) }
    }

    override suspend fun saveFactoryWeight(truckId: String, weights: List<DropWeight>) {
        val old = savedTruck(truckId)
        val batch = Fire.db.batch()
        saveAgain(batch, old, Postings.reached(old, weights))
        batch.commit()
    }

    override suspend fun completeTruck(truckId: String, nets: List<Long>, method: PayMethod) {
        val old = savedTruck(truckId)
        val known = peopleById()
        val paid = trucks().first().paidDrops(known.values.toList())[truckId] ?: throw UserError("This truck was cancelled.")
        val (done, now) = Postings.completed(old, nets, paid)
        val batch = Fire.db.batch()
        // What he gives now is money of today, so it is an entry of its own and not a part of the sale.
        val payments = old.drops.zip(now).filter { it.second > 0 }.map { (d, amount) ->
            val buyer = known[d.buyerId] ?: throw UserError("Choose a person")
            val draft = PaymentDraft(d.buyerId, true, amount, method, false, null, emptyList(), LocalDate.now())
            payInto(batch, Postings.payment(draft, buyer), draft, buyer).id
        }
        saveAgain(batch, old, done.copy(completed = done.completed?.copy(payments = payments)))
        batch.commit()
    }

    override suspend fun reopenTruck(truckId: String) {
        if (auth.business.value?.role != Role.Owner) throw UserError("Only the owner can reopen an order.")
        val old = savedTruck(truckId)
        val batch = Fire.db.batch()
        saveAgain(batch, old, Postings.reopened(old))
        batch.commit()
    }

    private suspend fun savedTruck(id: String) = col("trucks").document(id).get().await().toTruck().withNumber(trucks().first())

    override suspend fun returnTruck(truckId: String, backs: List<Double>, rent: Long, warehouseId: String) {
        val old = savedTruck(truckId)
        val into = warehouse(warehouseId)
        val new = Postings.returned(old, backs, rent, into.id)
        val back = Postings.cameBack(new, peopleById(), into)
        val batch = Fire.db.batch()
        saveAgain(batch, old, new)
        write(back, batch, emptyMap())
        batch.commit()
    }

    /** The truck is out again: what came back goes out of the stock, and the buyer has his whole bill. */
    private suspend fun undoReturn(entry: DocumentSnapshot, reason: String) {
        val old = savedTruck(entry.getString("refId").orEmpty())
        val new = Postings.notReturned(old, warehouses().first().firstOrNull { it.id == old.returned?.warehouseId })
        val batch = Fire.db.batch()
        takeBack(batch, entry, reason)
        saveAgain(batch, old, new)
        batch.commit()
    }

    /** Takes back the sale of a truck and posts it again as [new]. It carries the same sawdust, so the stock and what was bought for it stay. */
    private suspend fun saveAgain(batch: WriteBatch, old: Truck, new: Truck) {
        val sales = entriesOf(old.id).filter { it.getString("kind") == EntryKind.Truck.name }.ifEmpty { throw UserError("This truck was cancelled.") }
        val from = if (old.straight) null else warehouse(old.warehouseId).with(old)
        // At what it cost when it left, or each time this is done the average of what stayed would move a little.
        val sale = Postings.truck(new, peopleById(), from).copy(exact = true, lots = sales.fold(emptyMap()) { all, it -> all + it.lotDeltas() })
        sales.forEach { takeBack(batch, it, "Truck changed", replaced = true) }
        // The photos were sent with the first one.
        write(sale.copy(photos = emptyList(), payload = sale.payload + ("photos" to new.photos)), batch, emptyMap())
        batch.update(col("trucks").document(old.id), new.toMap(new.photos))
    }

    override suspend fun savePayment(draft: PaymentDraft): Entry {
        val p = findPerson(draft.personId) ?: throw UserError("Choose a person", "personId")
        return if (draft.changes != null) changePayment(draft, draft.changes, p) else pay(Postings.payment(draft, p), draft, p, Fire.db.batch())
    }

    /** A payment to or from another business of yours is saved in both. */
    private suspend fun pay(posting: Posting, draft: PaymentDraft, p: Person, batch: WriteBatch): Entry =
        payInto(batch, posting, draft, p).also { batch.commit() }

    private suspend fun payInto(batch: WriteBatch, posting: Posting, draft: PaymentDraft, p: Person): Entry {
        val other = p.ownBusinessId ?: return write(posting, batch, emptyMap())
        val mine = auth.business.value ?: throw UserError("Open a business first.")
        val me = ownBusiness(mine.id, mine.name, if (p.type == PersonType.Buyer) PersonType.Other else PersonType.Buyer, "", 0)
        return writeBoth(batch, posting, Postings.payment(draft.mirrored(mine.id), me), ownSpace(other))
    }

    /** Takes back the old entry and posts the new one in one batch, so balances and cash never count both. */
    private suspend fun changePayment(draft: PaymentDraft, id: String, p: Person): Entry {
        val old = col("entries").document(id).get().await()
        if (!old.exists() || old.getString("status") == EntryStatus.Cancelled.name) throw UserError("This entry was cancelled.")
        checkPayment(old)
        val photos = (old.get("photos") as? List<*>).orEmpty().filterIsInstance<String>() + draft.photos
        val posting = Postings.payment(draft.copy(photos = photos), p)
        val batch = Fire.db.batch()
        takeBack(batch, old, "Payment changed", replaced = true)
        takeBackMirrors(batch, listOf(old), "Payment changed", replaced = true)
        return pay(posting.copy(photos = draft.photos, payload = posting.payload + ("photos" to photos)), draft, p, batch)
    }

    private suspend fun checkPayment(entry: DocumentSnapshot) {
        if (entry.getString("kind") != EntryKind.MoneyIn.name) return
        Postings.checkPayment(entry.id, entry.strings("personIds"), entry.day("day"), trucks().first())
    }

    override suspend fun payWages(draft: WagesDraft): Entry {
        val p = findPerson(draft.personId) ?: throw UserError("Choose a labourer", "personId")
        return post(Postings.wages(draft, p))
    }

    override suspend fun saveExpense(draft: ExpenseDraft) {
        val type = expenseTypes().first().firstOrNull { it.id == draft.typeId }?.name ?: "Expense"
        post(Postings.expense(draft, type, findPerson(draft.paidToId)))
    }

    override suspend fun savePerson(person: Person, types: Set<PersonType>, openingBalance: Long, initialAdvance: Long): Person {
        if (person.names.isBlank) throw UserError("Type a name", "name")
        val saved = person.copy(type = types.firstOrNull() ?: person.type, extraTypes = types.drop(1).toSet())
        val known = peopleById()
        Postings.checkDuplicate(saved, known.values)
        if (person.id.isNotBlank() && initialAdvance != 0L) throw UserError("Record the advance as a payment.", "advanceNow")
        val batch = Fire.db.batch()
        batch.putPhotos(listOfNotNull(person.photo, person.cnicPhoto))
        if (person.id.isBlank()) {
            val ref = col(if (saved.type == PersonType.Workshop) "workshops" else "people").document()
            val created = saved.copy(id = ref.id, balance = openingBalance)
            val advance = Postings.initialWorkshopAdvance(created, initialAdvance)
            batch.set(ref, saved.formFields() + mapOf("balance" to openingBalance, "createdAt" to FieldValue.serverTimestamp()))
            batch.keepRate(ref, null, saved.ratePerMunn)
            if (openingBalance != 0L) {
                // So the ledger explains the balance from day one.
                val l = Postings.openingLine(ref.id, openingBalance)
                batch.set(ref.collection("lines").document("opening"), mapOf(
                    "entryId" to "", "title" to l.title, "detail" to l.detail, "change" to l.change, "measure" to l.measure.name,
                    "hasSlip" to false, "day" to LocalDate.now().toString(), "createdAt" to FieldValue.serverTimestamp(),
                ))
            }
            if (advance == null) {
                batch.commit()
                return created
            }
            // One offline-capable batch creates the workshop, advance, ledger line and counters.
            // Use the new reference directly: the shared people listener may still have the old list.
            post(advance, batch, mapOf(ref.id to ref))
            val delta = advance.people.getValue(ref.id)
            return created.copy(balance = openingBalance + delta.balance, advanceGiven = delta.advanceGiven)
        }
        batch.update(personDoc(person.id), saved.formFields())
        known[person.id]?.let { batch.keepRate(personDoc(person.id), it.ratePerMunn, saved.ratePerMunn) }
        batch.commit()
        return saved
    }

    override suspend fun shareWorkshops(partnerId: String, workshopIds: Collection<String>) {
        val batch = Fire.db.batch()
        peopleById().values.filter { it.type == PersonType.Workshop }.forEach { w ->
            val shared = w.id in workshopIds
            if (shared != (w.partnerId == partnerId)) batch.update(personDoc(w.id), "partnerId", if (shared) partnerId else null)
        }
        batch.commit()
    }

    override suspend fun saveWarehouse(warehouse: Warehouse, openingKg: Double): Warehouse {
        if (warehouse.name.isBlank()) throw UserError("Type a name for the warehouse", "name")
        val ref = if (warehouse.id.isBlank()) col("warehouses").document() else col("warehouses").document(warehouse.id)
        val batch = Fire.db.batch()
        batch.putPhotos(listOfNotNull(warehouse.photo))
        batch.set(ref, mapOf(
            "photo" to warehouse.photo,
            "name" to warehouse.name.trim(), "cityId" to warehouse.cityId, "address" to warehouse.address,
            "inCharge" to warehouse.inCharge, "rent" to warehouse.rent, "capacityKg" to warehouse.capacityKg, "active" to warehouse.active,
        ) + if (warehouse.id.isBlank()) mapOf("stockKg" to openingKg, "avgCostPerMunn" to 0L, "fullCost" to true) else emptyMap(), SetOptions.merge())
        batch.commit()
        return warehouse.copy(id = ref.id, stockKg = if (warehouse.id.isBlank()) openingKg else warehouse.stockKg)
    }

    override suspend fun moveStock(fromId: String, toId: String, kg: Double, truck: String?, cost: Long, photos: List<String>) {
        val from = warehouse(fromId)
        post(Postings.move(from, warehouse(toId), kg, truck, cost, lots().first().take(from, kg)).copy(photos = photos))
    }

    override suspend fun correctStock(warehouseId: String, countedKg: Double, reason: String, photos: List<String>) {
        val w = warehouse(warehouseId)
        post(Postings.correction(w, countedKg, reason).copy(photos = photos)) {
            logChange(this, "Stock · ${w.name}", ChangeKind.Edited, Fmt.munn(w.stockKg), Fmt.munn(countedKg))
        }
    }

    /** Entries are never deleted: the effects stored on the entry are taken back and the entry is marked Cancelled. */
    @Suppress("UNCHECKED_CAST")
    override suspend fun cancelEntry(entryId: String, reason: String) {
        if (reason.isBlank()) throw UserError("Choose or type a reason", "reason")
        val ref = col("entries").document(entryId)
        val doc = ref.get().await()
        if (doc.getString("status") == EntryStatus.Cancelled.name) return
        peopleById() // so personDoc knows which ids are workshops
        warehouses().first() // and what each has in stock
        if (doc.getBoolean("returned") == true) return undoReturn(doc, reason)
        val batch = Fire.db.batch()
        // A truck, what was bought for it and what came back of it are cancelled together.
        val truckId = doc.getString("refId").takeIf { doc.getString("kind") in truckKinds }
        if (truckId == null) checkPayment(doc) else savedTruck(truckId).let { t ->
            Postings.checkOpen(t)
            Postings.checkStillThere(t, warehouses().first().firstOrNull { it.id == t.returned?.warehouseId })
        }
        val together = truckId?.let { entriesOf(it) }.orEmpty()
        if (together.isEmpty()) takeBack(batch, doc, reason)
        else {
            together.forEach { takeBack(batch, it, reason) }
            batch.update(col("trucks").document(truckId!!), "cancelled", true)
        }
        takeBackMirrors(batch, together.ifEmpty { listOf(doc) }, reason)
        batch.commit()
    }

    /** The live entries of a truck: its sale, what was bought at the workshops for it, and what came back. Expenses that name the truck stand on their own. */
    private suspend fun entriesOf(truckId: String) = col("entries").whereEqualTo("refId", truckId).get().await().documents
        .filter { it.getString("kind") in truckKinds && it.getString("status") != EntryStatus.Cancelled.name }

    /** Marks an entry cancelled and puts back everything it changed. When another one [replaced] it, ledgers show only that one. */
    private fun takeBack(batch: WriteBatch, doc: DocumentSnapshot, reason: String, replaced: Boolean = false, at: Space = here) {
        val fx = doc.get("effects") as? Map<String, Any?> ?: emptyMap()
        apply(
            batch,
            (fx["people"] as? Map<String, Map<String, Any?>>).orEmpty().mapValues { PersonDelta.from(it.value) },
            (fx["stock"] as? Map<String, Number>).orEmpty().mapValues { it.value.toDouble() },
            (fx["cost"] as? Map<String, Number>).orEmpty().mapValues { it.value.toDouble() },
            (fx["cash"] as? Number)?.toLong() ?: 0,
            (fx["month"] as? Map<String, Number>).orEmpty().mapValues { it.value.toDouble() },
            doc.getString("day")?.let(LocalDate::parse) ?: LocalDate.now(), sign = -1, lots = doc.lotDeltas(), at = at,
        )
        (fx["lines"] as? List<String>).orEmpty().forEach { batch.update(Fire.db.document(it), mapOf("cancelled" to true, "replaced" to replaced)) }
        batch.update(doc.reference, mapOf("status" to EntryStatus.Cancelled.name, "cancelReason" to reason, "cancelledBy" to me?.name))
        logChange(batch, doc.getString("title").orEmpty(), ChangeKind.Cancelled, reason = reason, at = at)
    }

    private fun logChange(batch: WriteBatch, what: String, kind: ChangeKind, from: String? = null, to: String? = null, reason: String? = null, at: Space = here) {
        batch.set(at.col("changes").document(), mapOf(
            "what" to what, "kind" to kind.name, "who" to (me?.name ?: ""), "time" to "${Fmt.date(LocalDate.now())}, ${now()}",
            "from" to from, "to" to to, "reason" to reason, "createdAt" to FieldValue.serverTimestamp(),
        ))
    }

    override suspend fun setExpenseTypeShown(id: String, shown: Boolean) {
        col("expenseTypes").document(id).update("shown", shown)
    }

    override suspend fun addExpenseType(name: String, urdu: String) {
        val all = expenseTypes().first()
        if (all.any { it.name.trim().equals(name.trim(), true) }) throw UserError("There is already a type with this name.", "name")
        val count = all.size
        col("expenseTypes").document().set(mapOf("name" to name.trim(), "urdu" to urdu.trim(), "icon" to "receipt", "shown" to true, "order" to count))
    }

    override suspend fun orderExpenseTypes(ids: List<String>) {
        val batch = Fire.db.batch()
        ids.forEachIndexed { i, id -> batch.update(col("expenseTypes").document(id), "order", i) }
        batch.commit()
    }

    override suspend fun saveUnit(id: String?, name: String, kg: Double) {
        if (units().first().any { it.id != id && it.name.equals(name.trim(), true) }) throw UserError("You already have this unit.", "name")
        val ref = if (id == null) col("units").document() else col("units").document(id)
        ref.set(mapOf("name" to name.trim(), "kg" to kg), SetOptions.merge())
    }

    override suspend fun addStaff(
        name: String, login: String, password: String, role: Role,
        warehouseIds: List<String>, permissions: Set<Permission>,
    ) {
        val id = LoginId.parse(login) ?: throw UserError(LoginId.INVALID, "login")
        val business = auth.business.value ?: throw UserError("Open a business first.")
        val uid = auth.createStaffLogin(id, password, name.trim(), business.id, business.name, role)
        col("staff").document(uid).set(mapOf(
            "name" to name.trim(), "login" to id.display, "role" to role.name, "warehouseIds" to warehouseIds,
            "permissions" to permissions.map { it.name },
        ))
    }

    override fun cities(): Flow<List<City>> = combine(savedCities(), people(), warehouses()) { saved, people, warehouses -> cityList(saved, people, warehouses) }

    override suspend fun addCity(names: Names): String {
        val same = checkCity(names, savedCities().first())
        val ref = if (same != null) col("cities").document(same.id) else col("cities").document()
        if (same != null) ref.update(Names(same.names.en.ifBlank { names.en }, same.names.ur.ifBlank { names.ur }).fields() + ("hidden" to false))
        else ref.set(names.fields() + mapOf("hidden" to false, "createdAt" to FieldValue.serverTimestamp()))
        return ref.id
    }

    override suspend fun renameCity(city: City, names: Names) {
        checkCity(names, savedCities().first(), except = city.id)
        col("cities").document(city.id).update(names.fields())
    }

    override suspend fun setCityHidden(city: City, hidden: Boolean) {
        col("cities").document(city.id).update("hidden", hidden)
    }

    override suspend fun setPermissions(staffId: String, permissions: Set<Permission>) {
        col("staff").document(staffId).update("permissions", permissions.map { it.name })
    }

    override suspend fun setStaffScope(staffId: String, warehouseIds: List<String>?, cities: List<String>?) {
        val changes = buildMap<String, Any> {
            if (warehouseIds != null) put("warehouseIds", warehouseIds)
            if (cities != null) put("cities", cities)
        }
        if (changes.isNotEmpty()) col("staff").document(staffId).update(changes)
    }

    override suspend fun setPermission(staffId: String, permission: Permission, on: Boolean) {
        col("staff").document(staffId).update("permissions", if (on) FieldValue.arrayUnion(permission.name) else FieldValue.arrayRemove(permission.name))
    }

    override suspend fun addReminder(personId: String, amount: Long, date: LocalDate, note: String, photos: List<String>) {
        val p = findPerson(personId)
        val kind = when (p?.type) { PersonType.Buyer -> ReminderKind.ToTake; PersonType.Labourer -> ReminderKind.Wages; else -> ReminderKind.ToPay }
        val batch = Fire.db.batch()
        batch.set(col("reminders").document(), mapOf(
            "title" to note.ifBlank { if (kind == ReminderKind.ToTake) "Take payment" else "Pay" }, "detail" to p?.name.orEmpty(),
            "amount" to amount, "kind" to kind.name, "day" to date.toString(), "personId" to personId, "done" to false, "photos" to photos,
        ))
        batch.addPhotos(photos)
        batch.commit()
    }

    override suspend fun setReminderDone(id: String, done: Boolean) {
        col("reminders").document(id).update("done", done)
    }

    /** Firestore retries by itself; this just waits until everything written so far reaches the server. */
    override suspend fun retrySync() {
        Fire.db.enableNetwork().await()
        Fire.db.waitForPendingWrites().await()
    }

    private companion object {
        const val RECENT = 300L
        val truckKinds = listOf(EntryKind.Truck.name, EntryKind.StockIn.name, EntryKind.Move.name)
        /** By the day it was for; entries of one day by when they were saved. */
        val newestFirst = compareByDescending<DocumentSnapshot> { it.getString("day") }
            .thenByDescending { it.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        const val KEY_LAST_SYNC = "lastSyncAt"
    }
}
