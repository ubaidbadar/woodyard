package app.woodyard.data.firebase

import app.woodyard.data.model.Returned
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import app.woodyard.data.StockPart
import app.woodyard.data.model.Completed
import app.woodyard.data.LotDelta
import app.woodyard.data.Lot
import app.woodyard.data.model.HALF
import app.woodyard.data.model.settled
import app.woodyard.data.asMap
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.StockInRecord
import app.woodyard.data.Names
import app.woodyard.data.model.City
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.model.Permission
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Reminder
import app.woodyard.data.model.ReminderKind
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Role
import app.woodyard.data.model.StaffMember
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.Warehouse
import com.google.firebase.firestore.DocumentSnapshot
import java.time.LocalDate
import java.util.Date

/*
 * Hand-written document ↔ model mapping: no reflection, safe with R8, and a missing field
 * never crashes a screen (it just uses the default).
 */

private fun DocumentSnapshot.str(k: String) = getString(k).orEmpty()
private fun DocumentSnapshot.long(k: String) = getLong(k) ?: 0L
private fun DocumentSnapshot.dbl(k: String) = getDouble(k) ?: 0.0
internal fun DocumentSnapshot.strings(k: String) = (get(k) as? List<*>).orEmpty().filterIsInstance<String>()
internal fun DocumentSnapshot.day(k: String) = getString(k)?.let(LocalDate::parse) ?: LocalDate.now()
private inline fun <reified E : Enum<E>> DocumentSnapshot.enum(k: String, default: E): E =
    getString(k)?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

@Suppress("UNCHECKED_CAST")
private fun DocumentSnapshot.maps(k: String) = (get(k) as? List<Map<String, Any?>>).orEmpty()
private fun Map<String, Any?>.num(k: String) = (this[k] as? Number)

/** A partner's percentage; what was saved before there was one is half. */
private fun percent(saved: Long?) = saved?.takeIf { it > 0 } ?: HALF

internal fun DocumentSnapshot.toPerson() = Person(
    id = id, name = str("name"), type = enum("type", PersonType.Other), city = "", area = str("area"),
    phone = str("phone"), fatherName = str("fatherName"), rate = getString("rate"),
    balance = long("balance"), advanceGiven = long("advanceGiven"), advanceUsed = long("advanceUsed"),
    wagesEarned = long("wagesEarned"), wagesSettled = long("wagesSettled"), sold = long("sold"), received = long("received"),
    note = str("note"),
    extraTypes = (get("extraTypes") as? List<*>).orEmpty().mapNotNull { t -> PersonType.entries.firstOrNull { it.name == t } }.toSet(),
    cnic = str("cnic"), phone2 = str("phone2"), whatsapp = getBoolean("whatsapp") ?: true, photo = getString("photo"),
    cnicPhoto = getString("cnicPhoto"), names = names(), cityId = cityId(), cityNames = oldCity(),
    partnerRole = if (getString("type") == PersonType.Partner.name) enum("partnerRole", PartnerRole.Collect) else null, sharePercent = percent(getLong("sharePercent")), partnerId = getString("partnerId"), trucks = long("trucks").toInt(),
).settled()

/** Until the owner's phone has changed the old records (CityConversion.kt), a city's name stands in for its id, also in a staff member's cities. */
private fun DocumentSnapshot.cityId() = str("cityId").ifBlank { str("city") }
private fun DocumentSnapshot.oldCity() = if (str("cityId").isBlank()) Names.of(str("city")) else Names()

private fun DocumentSnapshot.names() = Names(str("name"), str("urdu"))

/** How a name is saved. Lists are read in the order of `nameLower`, so it is never missing. */
internal fun Names.fields(): Map<String, Any?> =
    mapOf("name" to en.trim(), "urdu" to ur.trim(), "nameLower" to en.ifBlank { ur }.trim().lowercase())

/** Only what the person form owns; running totals are changed by entries, never here. */
internal fun Person.formFields(): Map<String, Any?> = mapOf(
    "type" to type.name, "extraTypes" to extraTypes.map { it.name }, "cityId" to cityId,
    "area" to area.trim(), "phone" to phone.trim(), "fatherName" to fatherName.trim(), "rate" to rate, "note" to note,
    "cnic" to cnic, "phone2" to phone2, "whatsapp" to whatsapp, "photo" to photo, "cnicPhoto" to cnicPhoto,
) + names.fields() + when (type) {
    PersonType.Partner -> mapOf("partnerRole" to (partnerRole ?: PartnerRole.Collect).name, "sharePercent" to sharePercent)
    PersonType.Workshop -> mapOf("partnerId" to partnerId)
    else -> emptyMap()
}

internal fun DocumentSnapshot.toWarehouse() = Warehouse(
    id = id, name = str("name"), city = "", stockKg = dbl("stockKg"), address = str("address"),
    inCharge = getString("inCharge"), rent = long("rent"), capacityKg = dbl("capacityKg"),
    avgCostPerMunn = dbl("avgCostPerMunn"),
    active = getBoolean("active") ?: true,
    photo = getString("photo"), cityId = cityId(), cityNames = oldCity(),
)

internal fun DocumentSnapshot.toEntry() = Entry(
    id = id, kind = enum("kind", EntryKind.Expense), title = str("title"), detail = str("detail"),
    amount = long("amount"), weightKg = dbl("weightKg"), date = day("day"), time = str("time"), by = str("by"),
    warehouseId = getString("warehouseId"), status = enum("status", EntryStatus.Done),
    photos = strings("photos").size, refId = getString("refId"), toWarehouseId = getString("toWarehouseId"),
    personIds = strings("personIds"), cash = (get("effects.cash") as? Number)?.toLong() ?: 0,
    stockKg = getDouble("stockKg"), returned = getBoolean("returned") ?: false,
)

private fun DocumentSnapshot.toPickups(): List<Pickup> = maps("pickups").mapIndexedNotNull { i, m ->
    val seller = m["seller"] as? String
    val workshop = m["workshopId"] as? String ?: if (seller != null) "" else return@mapIndexedNotNull null
    Pickup(
        "$id-$i", workshop, m.num("kg")?.toDouble() ?: 0.0, m.num("rate")?.toLong() ?: 0,
        seller = seller, sellerPhone = m["sellerPhone"] as? String ?: "", paidCash = m["paidCash"] == true, paidPart = m.num("paidPart")?.toLong(),
        partnerId = m["partnerId"] as? String, partnerShare = percent(m.num("partnerShare")?.toLong()),
    )
}

/** A saved, not cancelled stock in with its pick-ups and labourers; null for any other entry. */
@Suppress("UNCHECKED_CAST")
internal fun DocumentSnapshot.toStockInRecord(): StockInRecord? {
    if (getString("kind") != EntryKind.StockIn.name || getString("status") == EntryStatus.Cancelled.name) return null
    val pickups = toPickups()
    if (pickups.isEmpty()) return null
    val labourerIds = strings("labourerIds")
    val effects = (get("effects") as? Map<String, Any?>)?.get("people") as? Map<String, Map<String, Any?>>
    return StockInRecord(
        id, day("day"), labourerIds, pickups, str("warehouseId"),
        costs = maps("costs").map { Cost(it["label"] as? String ?: "", it.num("amount")?.toLong() ?: 0) },
        // A partner's share is saved the same way, and is no wage.
        wages = effects.orEmpty().filterKeys { it in labourerIds }.mapValues { it.value.num("wagesEarned")?.toLong() ?: 0 }.filterValues { it > 0 },
        note = str("note"), photos = strings("photos"), truckId = getString("refId"), insideRate = long("insideRate"),
    )
}

internal fun DocumentSnapshot.toTruck() = Truck(
    id = id, number = str("number"), warehouseId = str("warehouseId"), ownerId = getString("ownerId"), driver = str("driver"),
    kg = dbl("kg"),
    drops = maps("drops").map {
        TruckDrop(it["buyerId"] as? String ?: "", it.num("kg")?.toDouble() ?: 0.0, it.num("rate")?.toLong() ?: 0,
            it.num("receivedKg")?.toDouble(), it.num("paid")?.toLong() ?: 0, it.num("less")?.toLong() ?: 0, it["byFactory"] == true, it.num("backKg")?.toDouble() ?: 0.0)
    },
    loadingLabour = long("loadingLabour"), rent = long("rent"), rentBy = enum("rentBy", RentBy.Me),
    otherCosts = maps("otherCosts").map { Cost(it["label"] as? String ?: "", it.num("amount")?.toLong() ?: 0) },
    avgCostPerMunn = long("avgCostPerMunn"), step = enum("step", TruckStep.OnRoad), date = day("day"),
    time = str("time"), photos = strings("photos"),
    pickups = toPickups(), collectCost = long("collectCost"), insideRate = long("insideRate"), supplyPartnerId = getString("supplyPartnerId"), supplyShare = percent(getLong("supplyShare")), cancelled = getBoolean("cancelled") ?: false,
    parts = maps("parts").map { StockPart(it["partnerId"] as? String, percent(it.num("percent")?.toLong()), it.num("kg")?.toDouble() ?: 0.0, it.num("cost")?.toLong() ?: 0) },
    soldTo = getString("soldTo"), paidNow = getBoolean("paidNow") ?: false,
    completed = (get("completed") as? Map<*, *>)?.let { c ->
        Completed(
            LocalDate.parse(c["day"] as String), (c["payments"] as? List<*>).orEmpty().filterIsInstance<String>(),
            (c["lessBefore"] as? List<*>).orEmpty().map { (it as? Number)?.toLong() ?: 0 },
        )
    },
    returned = (get("returned") as? Map<*, *>)?.let { Returned(LocalDate.parse(it["day"] as String), (it["rent"] as? Number)?.toLong() ?: 0, it["warehouseId"] as? String ?: "") },
    serial = long("serial").toInt(),
)

/** When a stock in was first saved: one that was changed keeps its place among the lots of its day. */
internal fun DocumentSnapshot.firstSaved(): Long =
    getLong("firstSaved") ?: getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0

/** `lots/{entry}_{n}`: one owner's part of a stock in, with what is left of it. */
internal fun DocumentSnapshot.toLot() = Lot(
    id, str("warehouseId"), day("day"), getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: 0,
    getString("partnerId"), percent(getLong("percent")), dbl("kg"), long("cost"),
)

internal fun Lot.toMap(): Map<String, Any?> = mapOf(
    "warehouseId" to warehouseId, "day" to date.toString(), "partnerId" to partnerId, "percent" to percent, "kg" to kg, "cost" to cost,
    "createdAt" to if (order > 0) Timestamp(Date(order)) else FieldValue.serverTimestamp(),
)

internal fun LotDelta.asMap(): Map<String, Any> = mapOf("kg" to kg, "cost" to cost)

/** What an entry changed of the lots, as it was saved. */
internal fun DocumentSnapshot.lotDeltas(): Map<String, LotDelta> = ((get("effects") as? Map<*, *>)?.get("lots") as? Map<*, *>).orEmpty().entries.associate { (id, d) ->
    val delta = d as? Map<*, *>
    id as String to LotDelta((delta?.get("kg") as? Number)?.toDouble() ?: 0.0, (delta?.get("cost") as? Number)?.toLong() ?: 0)
}

internal fun Truck.toMap(photos: List<String>): Map<String, Any?> = mapOf(
    "number" to number, "warehouseId" to warehouseId, "ownerId" to ownerId, "driver" to driver, "kg" to kg,
    "drops" to drops.map { mapOf("buyerId" to it.buyerId, "kg" to it.kg, "rate" to it.ratePerMunn, "receivedKg" to it.receivedKg, "paid" to it.paid, "less" to it.less, "byFactory" to it.byFactory, "backKg" to it.backKg) },
    "loadingLabour" to loadingLabour, "rent" to rent, "rentBy" to rentBy.name,
    "otherCosts" to otherCosts.map { mapOf("label" to it.label, "amount" to it.amount) },
    "avgCostPerMunn" to avgCostPerMunn, "step" to step.name, "day" to date.toString(), "time" to time, "photos" to photos,
    "pickups" to pickups.map { it.asMap() }, "collectCost" to collectCost, "insideRate" to insideRate, "supplyPartnerId" to supplyPartnerId, "supplyShare" to supplyShare, "cancelled" to cancelled,
    "parts" to parts.map { mapOf("partnerId" to it.partnerId, "percent" to it.percent, "kg" to it.kg, "cost" to it.cost) }, "soldTo" to soldTo, "paidNow" to paidNow,
    "completed" to completed?.let { mapOf("day" to it.date.toString(), "payments" to it.payments, "lessBefore" to it.lessBefore) },
    "returned" to returned?.let { mapOf("day" to it.date.toString(), "rent" to it.rent, "warehouseId" to it.warehouseId) }, "serial" to serial,
)

internal fun DocumentSnapshot.toReminder() = Reminder(
    id, str("title"), str("detail"), long("amount"), enum("kind", ReminderKind.ToTake), day("day"),
    getString("personId"), getBoolean("done") ?: false, strings("photos"),
)

internal fun DocumentSnapshot.toExpenseType() =
    ExpenseType(id, str("name"), str("urdu"), getString("icon") ?: "receipt", getBoolean("shown") ?: true)

internal fun DocumentSnapshot.toUnit() = MeasureUnit(id, str("name"), dbl("kg"), getBoolean("main") ?: false)

internal fun DocumentSnapshot.toStaff(myUid: String?) = enum("role", Role.Assistant).let { role ->
    StaffMember(
        id = id, name = str("name"), login = str("login"), role = role,
        isYou = id == myUid,
        warehouseIds = strings("warehouseIds"),
        permissions = (get("permissions") as? List<*>)?.mapNotNull { p -> Permission.entries.firstOrNull { it.name == p } }?.toSet()
            ?: Permission.defaultsFor(role),
        cities = strings("cities"),
    )
}

internal fun DocumentSnapshot.toCity() = City(id, names(), getBoolean("hidden") ?: false)
