package app.woodyard.data.export

import app.woodyard.util.Fmt
import app.woodyard.data.others
import app.woodyard.data.model.PartnerRole
import app.woodyard.data.PartnerRow
import app.woodyard.data.byDate
import app.woodyard.data.isOpening
import kotlin.math.abs
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.StockShareOptions
import app.woodyard.data.StockInRecord
import app.woodyard.data.StockInShare
import app.woodyard.data.StockReport
import app.woodyard.data.sourceName
import app.woodyard.data.NOT_RECORDED
import app.woodyard.data.inLanguage
import app.woodyard.data.inWords
import app.woodyard.data.model.Entry
import app.woodyard.data.moneyIn
import app.woodyard.data.moneyOut
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import java.time.LocalDate

/** How a table column is coloured: plain, green or red by a leading + or −, green for money in, red for money out. */
enum class CellTone { Plain, Sign, Good, Bad }

/** Colour of a summary figure. */
enum class TileTone { Plain, Good, Bad }

/** The fixed words of a PDF, already in its language. */
data class ReportWords(
    /** Small heading in the top corner, such as "STATEMENT OF ACCOUNT". */
    val kind: String = "",
    /** "Printed on 22 Dec 2026". */
    val printed: String = "",
    val note: String = "This statement is made by the WoodYard app and needs no signature.",
    val madeWith: String = "Made with WoodYard",
    val page: String = "Page",
    val of: String = "of",
    val continued: String = "Continued on the next page",
    val continuedTitle: String = "continued",
    val totals: String = "Totals",
)

/**
 * A printable report: summary figures, optional chips, then one table. Drawn to PDF on the phone, either as a
 * formal statement or as one long phone-width page. The texts are already in the language of the PDF.
 */
data class Report(
    val businessName: String,
    val title: String,
    /** One plain line under the title: type, city, phone, period. */
    val subtitle: String,
    val totals: List<Pair<String, String>>,
    val header: List<String>,
    val rows: List<List<String>>,
    /** Relative column widths of the statement table. */
    val weights: List<Int> = emptyList(),
    /** One per column; empty means plain text. */
    val tones: List<CellTone> = emptyList(),
    /** One per entry of [totals]; empty means plain. */
    val totalTones: List<TileTone> = emptyList(),
    val chipsTitle: String = "",
    val chips: List<Pair<String, String>> = emptyList(),
    /** Heading of the first column of the chips table. */
    val chipsHeader: String = "",
    /** Heading of its second column when that is not munn, such as rupees; blank is munn, with bars on the phone page. */
    val chipsValue: String = "",
    /** How many leading table columns hold text (the rest are numbers). */
    val textColumns: Int = 2,
    /** True when [chips] are people with munn (a short table or bars); false for a few figures in one line. */
    val chipsList: Boolean = false,
    /** Indexes of [totals] shown as big filled tiles on the phone page. */
    val heroes: List<Int> = emptyList(),
    /** A small line under a single big tile on the phone page. */
    val heroNote: String = "",
    /** The bottom row of the statement table; empty for none. */
    val totalsRow: List<String> = emptyList(),
    /** Phone page: rows as dated lines (true) or as one card each (false). */
    val dated: Boolean = false,
    /** Phone page: heading above the cards. */
    val sectionTitle: String = "",
    val urdu: Boolean = false,
    val words: ReportWords = ReportWords(),
    /** More small tables after everything else, such as how each truck is worked out. */
    val extras: List<ExtraTable> = emptyList(),
)

/** A small table of names and amounts under its own heading. */
data class ExtraTable(val title: String, val header: Pair<String, String>, val rows: List<Pair<String, String>>)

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
        val peopleSheet = Sheet("People", listOf(listOf("Name", "Name (Urdu)", "Type", "City", "City (Urdu)", "Phone", "Balance (Rs)", "Advance given", "Advance used", "Wages earned", "Wages paid", "Sold", "Received")) +
            people.sortedBy { it.name }.map {
                listOf(it.names.en, it.names.ur, it.type.name, it.cityNames.en, it.cityNames.ur, it.phone, it.balance, it.advanceGiven, it.advanceUsed, it.wagesEarned, it.wagesSettled, it.sold, it.received)
            })
        val stockSheet = Sheet("Warehouses", listOf(listOf("Warehouse", "City", "City (Urdu)", "Stock (munn)", "Stock (kg)", "Average cost per munn (Rs)")) +
            warehouses.map { listOf(it.name, it.cityNames.en, it.cityNames.ur, round2(it.stockKg / kgPerMunn), round2(it.stockKg), round2(it.avgCostPerMunn)) })
        return Xlsx.build(listOf(entrySheet, peopleSheet, stockSheet))
    }

    private fun wordsOf(w: PdfWords, kind: String) = ReportWords(
        kind = w.t(kind),
        printed = w.t("Printed on") + " " + w.date(LocalDate.now()),
        note = w.t("This statement is made by the WoodYard app and needs no signature."),
        madeWith = w.t("Made with WoodYard") + " \u00b7 " + w.date(LocalDate.now()),
        page = w.t("Page"), of = w.t("of"),
        continued = w.t("Continued on the next page"), continuedTitle = w.t("continued"), totals = w.t("Totals"),
    )

    /**
     * Entries between two days for the chosen warehouses (empty = all), with stock and money totals.
     * [money] off leaves out every rupee amount; [stockNowKg] adds an "In stock now" figure when given.
     */
    fun report(
        business: String, from: LocalDate, to: LocalDate, entries: List<Entry>, warehouses: List<Warehouse>, warehouseIds: Set<String>,
        money: Boolean = true, stockNowKg: Double? = null, language: PdfLanguage = PdfLanguage.English,
        people: List<Person> = emptyList(),
    ): Report {
        val w = PdfWords(language)
        val byId = people.associateBy { it.id }
        val places = warehouses.associateBy { it.id }
        val worded = entries.map { it.inWords(byId, places, w.urdu) }
        // A cancelled entry is nowhere on paper, as if it was never made.
        val live = worded.filter { it.status != EntryStatus.Cancelled && (warehouseIds.isEmpty() || it.warehouseId in warehouseIds || it.warehouseId == null) }
        val whNames = if (warehouseIds.isEmpty()) w.t("All warehouses") else warehouses.filter { it.id in warehouseIds }.joinToString(", ") { it.name }
        val moneyIn = live.moneyIn()
        val moneyOut = live.moneyOut()
        val boughtKg = live.filter { it.kind == EntryKind.StockIn }.sumOf { it.weightKg }
        val soldKg = live.filter { it.kind == EntryKind.Truck }.sumOf { -it.weightKg }
        val net = moneyIn - moneyOut
        val stockFigures = buildList {
            add(w.t("Bought") to w.munn(boughtKg))
            add(w.t("Sold") to w.munn(soldKg))
            if (stockNowKg != null) add(w.t("In stock now") to w.munn(stockNowKg))
        }
        val sorted = live.sortedWith(compareBy({ it.date }, { it.time }))
        fun description(e: Entry): String {
            val title = w.t(e.title)
            // The weight, unless the words have it already.
            val said = "${Fmt.munnExact(abs(e.weightKg))} munn" in "${e.title} ${e.detail}"
            // A sale or a bill is said in words: it is not money until it is paid.
            val owed = if (money && e.money != e.amount) "${w.t(if (e.kind == EntryKind.Truck) "Sale" else "Bill")} ${w.rs(e.amount)}" else ""
            val detail = listOf(e.detail, if (e.weightKg != 0.0 && !said) w.munn(abs(e.weightKg)) else "", owed).filter { it.isNotBlank() }.joinToString(" \u00b7 ")
            return if (detail.isNotBlank()) title + "\n" + detail else title
        }
        return Report(
            businessName = business,
            title = w.t("Business report"),
            subtitle = listOf(w.period(from, to), whNames, w.count(live.size, "entry", "entries")).joinToString(" \u00b7 "),
            totals = if (money) listOf(
                w.t("Money in") to w.plusRs(moneyIn), w.t("Money out") to w.minusRs(moneyOut), w.t("Net money") to w.rsFlow(net),
            ) else stockFigures + (w.t("Entries") to live.size.toString()),
            totalTones = if (money) listOf(TileTone.Good, TileTone.Bad, if (net < 0) TileTone.Bad else TileTone.Good) else List(stockFigures.size + 1) { TileTone.Plain },
            heroes = if (money) listOf(0, 1) else emptyList(),
            chips = if (money) stockFigures else emptyList(),
            header = if (money) listOf(w.t("Date"), w.t("Description"), w.t("Money in"), w.t("Money out"))
            else listOf(w.t("Date"), w.t("Description")),
            rows = sorted.map { e ->
                buildList {
                    add(w.dayMonth(e.date))
                    add(description(e))
                    if (money) {
                        add(if (e.money > 0) w.rs(e.money) else "")
                        add(if (e.money < 0) w.rs(-e.money) else "")
                    }
                }
            },
            totalsRow = if (money) listOf(w.t("Totals"), "", w.rs(moneyIn), w.rs(moneyOut)) else emptyList(),
            weights = if (money) listOf(17, 45, 19, 19) else listOf(20, 80),
            tones = if (money) listOf(CellTone.Plain, CellTone.Plain, CellTone.Good, CellTone.Bad) else listOf(CellTone.Plain, CellTone.Plain),
            dated = true,
            urdu = w.urdu,
            words = wordsOf(w, "BUSINESS REPORT"),
        )
    }

    /**
     * Stock report: one row per workshop, with the labourers under its name. Columns follow what was ticked,
     * so a shared PDF never carries hidden money. Labourer totals are a second small table (or bars on the phone page).
     */
    fun stockReport(
        business: String, r: StockReport, period: String, o: StockShareOptions,
        language: PdfLanguage = PdfLanguage.English,
    ): Report {
        val w = PdfWords(language)
        val advanceTotal = r.workshops.mapNotNull { it.advanceLeftAfter }.sum()
        val showAdvance = o.advance && r.workshops.any { it.advanceLeftAfter != null }
        val when_ = if (w.urdu || period.isBlank()) w.period(r.from, r.to) else period
        val totals = buildList {
            add(Triple(w.t("Munn collected"), w.munn(r.kg), TileTone.Good))
            if (o.money) add(Triple(w.t("Charged"), w.rs(r.bill), TileTone.Bad))
            if (showAdvance) add(Triple(w.t("Advance left"), w.rsSigned(advanceTotal), if (advanceTotal < 0) TileTone.Bad else TileTone.Good))
        }
        val header = buildList {
            add(w.t("Workshop")); add(w.t("Munn"))
            if (o.money) { add(w.t("Rate per munn")); add(w.t("Charged")) }
            if (o.advance) add(w.t("Advance left"))
        }
        return Report(
            businessName = business,
            title = w.t("Stock report"),
            subtitle = buildList {
                add(when_)
                val cash = r.workshops.count { it.direct }
                if (r.workshops.size > cash || cash == 0) add(w.count(r.workshops.size - cash, "workshop", "workshops"))
                if (cash > 0) add(w.count(cash, "cash seller", "cash sellers"))
                // "Not recorded" stands for stock ins without labourers; it is not a person.
                val named = r.labourers.count { it.name != NOT_RECORDED }
                if (o.who && named > 0) add(w.count(named, "labourer", "labourers"))
            }.joinToString(" \u00b7 "),
            totals = totals.map { it.first to it.second },
            totalTones = totals.map { it.third },
            heroes = if (o.money) listOf(0, 1) else listOf(0),
            chipsTitle = if (o.who) w.t("Collected by labourer") else "",
            chips = if (o.who) r.labourers.map { (if (it.name == NOT_RECORDED) w.t(it.name) else it.name) to w.munn(it.kg, unit = false) } else emptyList(),
            chipsList = true,
            chipsHeader = w.t("Labourer"),
            textColumns = 1,
            sectionTitle = w.t("By workshop"),
            header = header,
            rows = r.workshops.map { ws ->
                buildList {
                    val unnamed = ws.collectors.all { it.name == NOT_RECORDED }
                    val who = if (unnamed) w.t("Labourer not recorded") else ws.collectors.joinToString(", ") { c ->
                        (if (c.name == NOT_RECORDED) w.t("Labourer not recorded") else c.name) + " " + w.munn(c.kg, unit = false)
                    }
                    add(if (o.who) ws.name + "\n" + who else ws.name)
                    add(w.munn(ws.kg, unit = false))
                    if (o.money) { add(w.rs(ws.ratePerMunn)); add(w.rs(ws.bill)) }
                    if (o.advance) add(ws.advanceLeftAfter?.let { w.rsSigned(it) } ?: "\u2014")
                }
            },
            totalsRow = buildList {
                add(w.t("Totals")); add(w.munn(r.kg, unit = false))
                if (o.money) { add(""); add(w.rs(r.bill)) }
                if (o.advance) add(if (showAdvance) w.rsSigned(advanceTotal) else "")
            },
            weights = buildList {
                add(28); add(13)
                if (o.money) { add(21); add(19) }
                if (o.advance) add(19)
            },
            tones = buildList {
                add(CellTone.Plain); add(CellTone.Plain)
                if (o.money) { add(CellTone.Plain); add(CellTone.Bad) }
                if (o.advance) add(CellTone.Good)
            },
            urdu = w.urdu,
            words = wordsOf(w, "STOCK REPORT"),
        )
    }

    /** All of one stock in: who it was collected from, the labourers, what else was paid, and the full cost when nothing is left out. */
    fun stockIn(
        business: String, r: StockInRecord, warehouse: String, named: Map<String, Person>, o: StockInShare,
        language: PdfLanguage = PdfLanguage.English,
    ): Report {
        val w = PdfWords(language)
        val people = named.mapValues { it.value.inLanguage(w.urdu) }
        val tiles = buildList {
            add(Triple(w.t("Munn collected"), w.munn(r.kg), TileTone.Good))
            if (o.all) add(Triple(w.t("Total cost"), w.rs(r.total), TileTone.Good))
            if (o.rates) add(Triple(w.t("Sawdust"), w.rs(r.sawdust), TileTone.Plain))
        }
        val more = buildList {
            if (o.labourers) r.labourerIds.forEach { id ->
                add("${people[id]?.name ?: w.t("Labourer")} \u00b7 ${w.munn(r.kgEach)}" to (r.wages[id]?.let(w::rs) ?: w.t("No wage")))
            }
            if (o.expenses) r.costs.forEach { add(w.t(it.label) to w.rs(it.amount)) }
            if (o.all) add("${w.t("Total cost")} \u00b7 ${w.rs(r.costPerMunn)} ${w.t("per munn")}" to w.rs(r.total))
        }
        return Report(
            businessName = business,
            title = w.t("Stock in"),
            subtitle = listOf(w.period(r.date, r.date), warehouse).filter(String::isNotBlank).joinToString(" \u00b7 "),
            totals = tiles.map { it.first to it.second },
            totalTones = tiles.map { it.third },
            heroes = if (o.all) listOf(0, 1) else listOf(0),
            chipsTitle = w.t(if (!o.labourers || r.labourerIds.isEmpty()) "Expenses" else if (o.expenses) "Labourers and expenses" else "Labourers"),
            chips = more,
            chipsList = true,
            chipsHeader = w.t("Description"),
            chipsValue = w.t("Amount"),
            textColumns = 1,
            sectionTitle = w.t("Collected from"),
            header = listOfNotNull(w.t("Workshop"), w.t("Munn"), w.t("Rate per munn").takeIf { o.rates }, w.t("Bill").takeIf { o.rates }),
            rows = r.pickups.map { p ->
                val name = p.sourceName(people).let { if (p.isDirect) w.t(it) else it }
                listOfNotNull(name, w.munn(p.kg, unit = false), w.rs(p.ratePerMunn).takeIf { o.rates }, w.rs(p.bill).takeIf { o.rates })
            },
            totalsRow = listOfNotNull(w.t("Totals"), w.munn(r.kg, unit = false), "".takeIf { o.rates }, w.rs(r.sawdust).takeIf { o.rates }),
            weights = if (o.rates) listOf(40, 16, 22, 22) else listOf(70, 30),
            tones = if (o.rates) List(4) { CellTone.Plain } else List(2) { CellTone.Plain },
            urdu = w.urdu,
            words = wordsOf(w, "STOCK IN"),
        )
    }

    /** The words for what adds to someone's account, what comes off it, and what is left; [below] when it went past nothing. */
    private class LedgerWords(
        val plus: String, val minus: String, val left: String, val below: String,
        val plusColumn: String = plus, val minusColumn: String = minus, val leftColumn: String = "Balance",
    )

    private val PersonType.ledgerWords get() = when (this) {
        PersonType.Workshop -> LedgerWords("Advance given", "Used in bills", "Advance left", "Left to pay", "Given", "Used", "Left")
        PersonType.Buyer -> LedgerWords("Sold", "Received", "Left to pay", "Advance left")
        PersonType.Labourer -> LedgerWords("Earned", "Paid", "Left to pay", "Advance left")
        else -> LedgerWords("Total bill", "Paid", "Left to pay", "Advance left", plusColumn = "Bill")
    }

    /** What may be left out of a ledger PDF that goes to someone else. Amounts and dates are always there. */
    data class LedgerOptions(val details: Boolean = true, val balance: Boolean = true)

    /** One person's ledger, oldest first; [lines] come newest first, with their balances. [range] is the days it covers; without it the first and last line decide. */
    fun ledger(
        business: String, whose: Person, lines: List<LedgerLine>,
        range: Pair<LocalDate, LocalDate>? = null, options: LedgerOptions = LedgerOptions(), language: PdfLanguage = PdfLanguage.English,
        kind: String = "STATEMENT OF ACCOUNT",
    ): Report {
        val w = PdfWords(language)
        val person = whose.inLanguage(w.urdu)
        // A cancelled line is nowhere on paper, as if it was never made.
        val sorted = lines.filter { !it.cancelled }.asReversed().sortedWith(compareBy({ !it.isOpening }, { it.date }))
        val added = sorted.filter { it.change > 0 }.sumOf { it.change }
        val reduced = sorted.filter { it.change < 0 }.sumOf { -it.change }
        val closing = sorted.lastOrNull()?.balanceAfter ?: person.balance
        val span = range ?: sorted.takeIf { it.isNotEmpty() }?.let { it.first().date to it.last().date }
        val says = person.type.ledgerWords
        // What was given, what was taken off it, and what is left. A figure of nothing is left out.
        val tiles = listOfNotNull(
            Triple(w.t(says.plus), w.rs(added), TileTone.Good).takeIf { added > 0 },
            Triple(w.t(says.minus), w.minusRs(reduced), TileTone.Bad).takeIf { reduced > 0 },
            Triple(w.t(if (closing < 0) says.below else says.left), w.rs(abs(closing)), if (closing < 0 && person.type == PersonType.Workshop) TileTone.Bad else TileTone.Good),
        )
        return Report(
            businessName = business,
            title = person.name,
            subtitle = listOf(w.t(person.type.label), person.city, person.phone, span?.let { w.period(it.first, it.second) }.orEmpty())
                .filter { it.isNotBlank() }.joinToString(" \u00b7 "),
            totals = tiles.map { it.first to it.second },
            totalTones = tiles.map { it.third },
            heroes = listOf(tiles.lastIndex),
            heroNote = if (w.urdu) "${person.name} \u06a9\u06d2 \u067e\u0627\u0633 \u00b7 ${w.count(sorted.size, "line", "lines")}"
            else "with ${person.name} \u00b7 ${w.count(sorted.size, "line", "lines")}",
            header = buildList {
                add(w.t("Date")); add(w.t("Description")); add(w.t(says.plusColumn)); add(w.t(says.minusColumn))
                if (options.balance) add(w.t(says.leftColumn))
            },
            rows = sorted.map {
                buildList {
                    add(w.dayMonth(it.date))
                    val title = w.t(it.title)
                    // Cash given on the spot does not move the balance, so its amount is said in words.
                    val detail = listOf(it.detail, if (it.paid > 0) w.rs(it.paid) else "").filter(String::isNotBlank).joinToString(" \u00b7 ")
                    add(if (options.details && detail.isNotBlank()) title + "\n" + detail else title)
                    add(if (it.change > 0) w.rs(it.change) else "")
                    add(if (it.change < 0) w.rs(-it.change) else "")
                    if (options.balance) add(w.rsSigned(it.balanceAfter))
                }
            },
            totalsRow = buildList {
                add(w.t("Totals")); add(""); add(w.rs(added)); add(w.rs(reduced))
                if (options.balance) add(w.rsSigned(closing))
            },
            weights = if (options.balance) listOf(15, 31, 18, 18, 18) else listOf(17, 45, 19, 19),
            tones = if (options.balance) listOf(CellTone.Plain, CellTone.Plain, CellTone.Good, CellTone.Bad, CellTone.Plain)
            else listOf(CellTone.Plain, CellTone.Plain, CellTone.Good, CellTone.Bad),
            dated = true,
            urdu = w.urdu,
            words = wordsOf(w, kind),
        )
    }

    /**
     * A partner's share of each truck and stock in, oldest first; [all] come newest first. With [details], how each one is worked out. It
     * holds only his side: who collects never sees the sale, and who sells never sees what the sawdust was bought for.
     */
    fun partner(
        business: String, whose: Person, all: List<PartnerRow>, named: Map<String, Person>, details: Boolean = true, language: PdfLanguage = PdfLanguage.English,
    ): Report {
        val w = PdfWords(language)
        val p = whose.inLanguage(w.urdu)
        val people = named.mapValues { it.value.inLanguage(w.urdu) }
        val rows = all.asReversed()
        val waiting = all.sumOf { it.waiting }
        val ready = p.balance - waiting
        fun at(word: String, rate: Long) = "${w.t(word)} ${w.t("at")} ${w.rs(rate)}"
        fun what(row: PartnerRow) = row.truck?.let { w.isolate(it.name(w.t("Truck"))) } ?: w.t("Stock in")
        fun working(row: PartnerRow) = buildList {
            val t = row.truck
            val s = row.share
            if (t == null || s.role == PartnerRole.Collect) {
                s.pickups.forEach { add("${w.t(it.sourceName(people))} \u00b7 ${w.munn(it.kg)} \u00b7 ${at("Bought", it.ratePerMunn)}" to w.rs(it.bill)) }
                if (s.back > 0) add(w.t("Came back") to "\u2212 " + w.rs(s.back))
                if (s.labour > 0) add(w.t("Labour, rickshaw") to w.rs(s.labour))
                // Out of the warehouse: what his sawdust was sold for, and what it had cost.
                if (s.pickups.isEmpty()) { add(w.t("Sold") to w.rs(s.inside)); add(w.t("Workshop and labour") to w.rs(s.inside - s.profit)) }
                else add(at("Given", s.insideRate) to w.rs(s.inside))
            } else {
                add("${w.munn(s.kg)} \u00b7 ${at("Taken", s.insideRate)}" to w.rs(s.inside))
                // With other sawdust on the same truck, only the part of the sale that is for this one.
                if (t.stockKg > 0) add(w.t("Sale, less truck costs") to w.rs(t.money.pickedTaking))
                else t.money.sendCosts.let { if (it > 0) add(w.t("Truck rent and costs") to w.rs(it)) }
                if (t.stockKg <= 0) t.drops.forEach { d -> add(at("Sold", d.ratePerMunn) + (if (d.less > 0) " \u2212 " + w.rs(d.less) else "") to w.rs(d.amount)) }
            }
            add(w.t(if (s.profit < 0) "Loss" else "Profit") to w.rs(s.profit))
            add("${w.t("Your share")}, ${s.percent}%" to w.rs(s.amount))
            add(w.t(if (t == null) "Ready" else "Ready, the buyer has paid") to w.rs(row.ready))
        }
        return Report(
            businessName = business,
            title = p.name,
            subtitle = listOf(
                w.t((p.partnerRole ?: PartnerRole.Collect).label), p.phone,
                if (rows.isEmpty()) "" else w.period(rows.first().date, rows.last().date),
            ).filter { it.isNotBlank() }.joinToString(" \u00b7 "),
            totals = listOf(
                w.t(if (ready < 0) "Paid extra" else "Ready for you") to w.rs(ready), w.t("Waiting for buyer") to w.rs(waiting),
                w.t("Your share in all") to w.rs(p.wagesEarned), w.t("Paid to you") to w.rs(p.wagesSettled),
            ),
            totalTones = listOf(if (ready < 0) TileTone.Bad else TileTone.Good, TileTone.Plain, TileTone.Plain, TileTone.Plain),
            heroes = listOf(0, 1),
            header = listOf(w.t("Date"), w.t("Description"), w.t("Your share"), w.t("Ready")),
            rows = rows.map { row ->
                listOf(w.dayMonth(row.date), "${what(row)} \u00b7 ${w.munn(row.share.kg)}\n${row.others(people).joinToString(", ") { w.t(it) }}", w.rs(row.share.amount), w.rs(row.ready))
            },
            totalsRow = listOf(w.t("Totals"), "", w.rs(rows.sumOf { it.share.amount }), w.rs(rows.sumOf { it.ready })),
            weights = listOf(16, 44, 20, 20),
            tones = listOf(CellTone.Plain, CellTone.Plain, CellTone.Good, CellTone.Plain),
            dated = true,
            urdu = w.urdu,
            words = wordsOf(w, "PARTNER STATEMENT"),
            extras = if (details) all.map { ExtraTable("${what(it)} \u00b7 ${w.dayMonth(it.date)}", w.t("Description") to w.t("Amount"), working(it)) } else emptyList(),
        )
    }

    /** One payment, advance or stock in for the person it is about: the line itself and what is true now, also when it was for an earlier day. */
    fun receipt(business: String, whose: Person, lines: List<LedgerLine>, language: PdfLanguage = PdfLanguage.English): Report =
        ledger(business, whose, lines.byDate(whose), options = LedgerOptions(details = true, balance = false), language = language, kind = "RECEIPT")

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
