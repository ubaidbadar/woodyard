package app.woodyard.data.export

import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Person
import app.woodyard.data.model.Warehouse
import app.woodyard.util.Fmt
import java.time.LocalDate

/** How a table column is coloured: plain text, green or red by a leading + or −, or green for good news. */
enum class CellTone { Plain, Sign, Good }

/** Colour of a summary tile's figure. */
enum class TileTone { Plain, Good, Bad }

/** A simple printable report: summary tiles, optional chips, then one table. Drawn to PDF on the phone. */
data class Report(
    val businessName: String,
    val title: String,
    val subtitle: String,
    val totals: List<Pair<String, String>>,
    val header: List<String>,
    val rows: List<List<String>>,
    /** Relative column widths; empty keeps the four ledger columns. */
    val weights: List<Int> = emptyList(),
    /** One per column; empty means plain text with + and − coloured from the third column on. */
    val tones: List<CellTone> = emptyList(),
    /** One per entry of [totals]; empty means plain. */
    val totalTones: List<TileTone> = emptyList(),
    val chipsTitle: String = "",
    val chips: List<Pair<String, String>> = emptyList(),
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

    /**
     * Entries between two days for the chosen warehouses (empty = all), with stock and money totals.
     * [money] off leaves out every rupee amount; [stockNowKg] adds an "In stock now" tile when given.
     */
    fun report(
        business: String, from: LocalDate, to: LocalDate, entries: List<Entry>, warehouses: List<Warehouse>, warehouseIds: Set<String>,
        money: Boolean = true, stockNowKg: Double? = null,
    ): Report {
        val chosen = if (warehouseIds.isEmpty()) entries else entries.filter { it.warehouseId in warehouseIds || it.warehouseId == null }
        val live = chosen.filter { it.status != EntryStatus.Cancelled }
        val whNames = if (warehouseIds.isEmpty()) "All warehouses" else warehouses.filter { it.id in warehouseIds }.joinToString(", ") { it.name }
        val moneyIn = live.filter { it.amount > 0 }.sumOf { it.amount }
        val moneyOut = live.filter { it.amount < 0 }.sumOf { -it.amount }
        val boughtKg = live.filter { it.kind == EntryKind.StockIn }.sumOf { it.weightKg }
        val soldKg = live.filter { it.kind == EntryKind.Truck }.sumOf { -it.weightKg }
        val tiles = buildList {
            if (money) { add(Triple("Money in", Fmt.rs(moneyIn), TileTone.Good)); add(Triple("Money out", Fmt.rs(moneyOut), TileTone.Bad)) }
            add(Triple("Bought", Fmt.munn(boughtKg), TileTone.Plain))
            add(Triple("Sold", Fmt.munn(soldKg), TileTone.Plain))
            if (stockNowKg != null) add(Triple("In stock now", Fmt.munn(stockNowKg), TileTone.Good))
            add(Triple("Entries", live.size.toString(), TileTone.Plain))
        }
        return Report(
            businessName = business,
            title = "Business report",
            subtitle = "${Fmt.date(from)} to ${Fmt.date(to)} · $whNames",
            totals = tiles.map { it.first to it.second },
            totalTones = tiles.map { it.third },
            header = buildList { add("Date"); add("Entry"); add("Weight"); if (money) add("Amount") },
            rows = chosen.sortedWith(compareBy({ it.date }, { it.time })).map {
                buildList {
                    add(Fmt.dayMonth(it.date))
                    val title = it.title + if (it.status == EntryStatus.Cancelled) " (cancelled)" else ""
                    add(if (it.detail.isNotBlank()) title + "\n" + it.detail else title)
                    add(if (it.weightKg != 0.0) Fmt.munn(kotlin.math.abs(it.weightKg)) else "")
                    if (money) add(if (it.amount != 0L) (if (it.amount > 0) "+" else "−") + Fmt.rs(it.amount) else "")
                }
            },
            weights = if (money) listOf(15, 38, 20, 27) else listOf(17, 55, 28),
            tones = if (money) listOf(CellTone.Plain, CellTone.Plain, CellTone.Plain, CellTone.Sign) else listOf(CellTone.Plain, CellTone.Plain, CellTone.Plain),
        )
    }

    /**
     * Stock report: one row per workshop, with the labourers under its name. Columns follow what was ticked,
     * so a shared PDF never carries hidden money. Labourer totals are chips under the summary tiles.
     */
    fun stockReport(business: String, r: app.woodyard.data.StockReport, period: String, o: app.woodyard.data.StockShareOptions) = Report(
        businessName = business,
        title = "Stock report",
        subtitle = period,
        totals = buildList {
            add("Collected" to Fmt.munn(r.kg))
            if (o.money) add("Charged" to Fmt.rs(r.bill))
            add("Workshops" to r.workshops.size.toString())
        },
        totalTones = buildList {
            add(TileTone.Good)
            if (o.money) add(TileTone.Plain)
            add(TileTone.Plain)
        },
        chipsTitle = if (o.who) "By labourer" else "",
        chips = if (o.who) r.labourers.map { it.name to Fmt.munn(it.kg) } else emptyList(),
        header = buildList {
            add("Workshop"); add("Munn")
            if (o.money) add("Rate · Charged")
            if (o.advance) add("Advance left")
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
            add(40); add(13)
            if (o.money) add(31)
            if (o.advance) add(27)
        },
        tones = buildList {
            add(CellTone.Plain); add(CellTone.Plain)
            if (o.money) add(CellTone.Plain)
            if (o.advance) add(CellTone.Good)
        },
    )

    /** What may be left out of a ledger PDF that goes to someone else. Amounts and dates are always there. */
    data class LedgerOptions(val details: Boolean = true, val balance: Boolean = true)

    /** One person's ledger, oldest first, with the balance after each line. [period] says which days it covers. */
    fun ledger(
        business: String, person: Person, balanceWords: String, lines: List<app.woodyard.data.model.LedgerLine>,
        period: String = "", options: LedgerOptions = LedgerOptions(),
    ) = Report(
        businessName = business,
        title = person.name,
        subtitle = listOf("${person.type.label} statement", person.city, person.phone, period).filter { it.isNotBlank() }.joinToString(" · "),
        totals = listOf("Balance now" to balanceWords, "Lines" to lines.size.toString(), "Made on" to Fmt.dayMonth(LocalDate.now())),
        totalTones = listOf(if (person.balance < 0) TileTone.Bad else TileTone.Good, TileTone.Plain, TileTone.Plain),
        header = buildList { add("Date"); add("Entry"); add("Change"); if (options.balance) add("Balance") },
        rows = lines.sortedBy { it.date }.map {
            buildList {
                add(Fmt.dayMonth(it.date))
                val title = it.title + if (it.cancelled) " (cancelled)" else ""
                add(if (options.details && it.detail.isNotBlank()) title + "\n" + it.detail else title)
                add((if (it.change >= 0) "+" else "−") + Fmt.rs(it.change))
                if (options.balance) add(Fmt.rs(it.balanceAfter) + "\n" + it.balanceLabel)
            }
        },
        weights = if (options.balance) listOf(15, 33, 26, 26) else listOf(18, 50, 32),
        tones = if (options.balance) listOf(CellTone.Plain, CellTone.Plain, CellTone.Sign, CellTone.Plain) else listOf(CellTone.Plain, CellTone.Plain, CellTone.Sign),
    )

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
