package app.woodyard.data.export

import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Person
import app.woodyard.data.model.Warehouse
import app.woodyard.util.Fmt
import java.time.LocalDate

/** A simple printable report: a few totals, then one table. Drawn to PDF on the phone. */
data class Report(
    val businessName: String,
    val title: String,
    val subtitle: String,
    val totals: List<Pair<String, String>>,
    val header: List<String>,
    val rows: List<List<String>>,
    /** Relative column widths; empty keeps the four ledger columns. */
    val weights: List<Int> = emptyList(),
)

/** Builds what Backup downloads. Pure Kotlin, so it is tested without a phone. */
object Exports {
    const val XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val PDF = "application/pdf"

    /** Excel with three tabs: Entries, People, Warehouses. Weights in munn and kg, money in rupees. */
    fun workbook(entries: List<Entry>, people: List<Person>, warehouses: List<Warehouse>, kgPerMunn: Double): ByteArray {
        val whName = warehouses.associate { it.id to it.name }
        val entrySheet = Sheet("Entries", listOf(listOf("Date", "Time", "Type", "Title", "Detail", "Warehouse", "Munn", "Kg", "Amount (Rs)", "Status", "By")) +
            entries.sortedWith(compareBy({ it.date }, { it.time })).map {
                listOf(it.date.toString(), it.time, it.kind.name, it.title, it.detail, it.warehouseId?.let(whName::get).orEmpty(),
                    round2(it.weightKg / kgPerMunn), round2(it.weightKg), it.amount, it.status.label, it.by)
            })
        val peopleSheet = Sheet("People", listOf(listOf("Name", "Type", "City", "Phone", "Balance (Rs)", "Advance given", "Advance used", "Wages earned", "Wages paid", "Sold", "Received")) +
            people.sortedBy { it.name }.map {
                listOf(it.name, it.type.name, it.city, it.phone, it.balance, it.advanceGiven, it.advanceUsed, it.wagesEarned, it.wagesSettled, it.sold, it.received)
            })
        val stockSheet = Sheet("Warehouses", listOf(listOf("Warehouse", "City", "Stock (munn)", "Stock (kg)", "Average cost per munn (Rs)")) +
            warehouses.map { listOf(it.name, it.city, round2(it.stockKg / kgPerMunn), round2(it.stockKg), it.avgCostPerMunn) })
        return Xlsx.build(listOf(entrySheet, peopleSheet, stockSheet))
    }

    /** Entries between two days for the chosen warehouses (empty = all), with money and stock totals. */
    fun report(
        business: String, from: LocalDate, to: LocalDate, entries: List<Entry>, warehouses: List<Warehouse>, warehouseIds: Set<String>,
    ): Report {
        val chosen = if (warehouseIds.isEmpty()) entries else entries.filter { it.warehouseId in warehouseIds || it.warehouseId == null }
        val live = chosen.filter { it.status != EntryStatus.Cancelled }
        val whNames = if (warehouseIds.isEmpty()) "All warehouses" else warehouses.filter { it.id in warehouseIds }.joinToString(", ") { it.name }
        val moneyIn = live.filter { it.amount > 0 }.sumOf { it.amount }
        val moneyOut = live.filter { it.amount < 0 }.sumOf { -it.amount }
        val boughtKg = live.filter { it.kind == EntryKind.StockIn }.sumOf { it.weightKg }
        val soldKg = live.filter { it.kind == EntryKind.Truck }.sumOf { -it.weightKg }
        return Report(
            businessName = business,
            title = "Business report",
            subtitle = "${Fmt.date(from)} to ${Fmt.date(to)} · $whNames",
            totals = listOf(
                "Money in" to Fmt.rs(moneyIn), "Money out" to Fmt.rs(moneyOut), "Bought" to Fmt.munn(boughtKg),
                "Sold" to Fmt.munn(soldKg), "Entries" to live.size.toString(),
            ),
            header = listOf("Date", "Entry", "Weight", "Amount"),
            rows = chosen.sortedWith(compareBy({ it.date }, { it.time })).map {
                listOf(
                    Fmt.dayMonth(it.date),
                    it.title + (if (it.status == EntryStatus.Cancelled) " (cancelled)" else "") + if (it.detail.isNotBlank()) " · ${it.detail}" else "",
                    if (it.weightKg != 0.0) Fmt.munn(kotlin.math.abs(it.weightKg)) else "",
                    if (it.amount != 0L) (if (it.amount > 0) "+" else "−") + Fmt.rs(it.amount) else "",
                )
            },
        )
    }

    /**
     * Stock report: one row per workshop, with the labourers under its name. Columns follow what was ticked,
     * so a shared PDF never carries hidden money. Labourer totals come after the grand totals.
     */
    fun stockReport(business: String, r: app.woodyard.data.StockReport, period: String, o: app.woodyard.data.StockShareOptions) = Report(
        businessName = business,
        title = "Stock report",
        subtitle = period,
        totals = buildList {
            add("Collected" to Fmt.munn(r.kg))
            if (o.money) add("Charged" to Fmt.rs(r.bill))
            add("Workshops" to r.workshops.size.toString())
            if (o.who) r.labourers.forEach { add(it.name to Fmt.munn(it.kg)) }
        },
        header = buildList {
            add("Workshop"); add("Munn")
            if (o.money) add("Rate · Charged")
            if (o.advance) add("Advance left after")
        },
        rows = r.workshops.map { w ->
            buildList {
                add(if (o.who) w.name + "\n" + w.collectors.joinToString(", ") { it.name + " " + Fmt.munn(it.kg, unit = false) } else w.name)
                add(Fmt.munn(w.kg, unit = false))
                if (o.money) add(Fmt.rs(w.ratePerMunn) + "/munn\n" + Fmt.rs(w.bill))
                if (o.advance) add(w.advanceLeftAfter?.let { Fmt.rsMinus(it) } ?: app.woodyard.data.NOT_RECORDED)
            }
        },
        weights = buildList {
            add(150); add(44)
            if (o.money) add(92)
            if (o.advance) add(84)
        },
    )

    /** One person's ledger, oldest first, with the balance after each line. */
    fun ledger(business: String, person: Person, balanceWords: String, lines: List<app.woodyard.data.model.LedgerLine>) = Report(
        businessName = business,
        title = "${person.name} · ledger",
        subtitle = listOf(person.city, person.phone).filter { it.isNotBlank() }.joinToString(" · "),
        totals = listOf("Now" to balanceWords, "Lines" to lines.size.toString(), "Made on" to Fmt.date(LocalDate.now())),
        header = listOf("Date", "Entry", "Change", "Balance"),
        rows = lines.sortedBy { it.date }.map {
            listOf(
                Fmt.dayMonth(it.date),
                it.title + (if (it.cancelled) " (cancelled)" else "") + if (it.detail.isNotBlank()) " · ${it.detail}" else "",
                (if (it.change >= 0) "+" else "−") + Fmt.rs(it.change),
                "${it.balanceLabel} ${Fmt.rs(it.balanceAfter)}",
            )
        },
    )

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
