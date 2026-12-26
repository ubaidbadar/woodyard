package app.woodyard.data.sample

import app.woodyard.data.Names
import app.woodyard.data.StockInRecord
import app.woodyard.data.completeCity
import app.woodyard.data.model.Pickup
import app.woodyard.data.model.Business
import app.woodyard.data.model.Change
import app.woodyard.data.model.ChangeKind
import app.woodyard.data.model.City
import app.woodyard.data.model.Cost
import app.woodyard.data.model.Entry
import app.woodyard.data.model.EntryKind
import app.woodyard.data.model.EntryStatus
import app.woodyard.data.model.ExpenseType
import app.woodyard.data.model.LedgerLine
import app.woodyard.data.model.MeasureUnit
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Reminder
import app.woodyard.data.model.ReminderKind
import app.woodyard.data.model.RentBy
import app.woodyard.data.model.Role
import app.woodyard.data.model.Slip
import app.woodyard.data.model.SlipKind
import app.woodyard.data.model.StaffMember
import app.woodyard.data.model.WaitReason
import app.woodyard.data.model.WaitingEntry
import app.woodyard.data.model.Truck
import app.woodyard.data.model.TruckDrop
import app.woodyard.data.model.TruckStep
import app.woodyard.data.model.Warehouse
import java.time.LocalDate

/** The sample business shown in the design, so every screen has real-looking data before Firebase is connected. */
internal object SampleData {
    val today: LocalDate = LocalDate.now()
    private fun daysAgo(n: Long) = today.minusDays(n)
    private const val M = 40.0 // kg in one munn

    val businesses = listOf(
        Business("b1", "WoodYard Traders", Role.Owner, "Owner · 3 warehouses · Lahore"),
        Business("b2", "Rehan and Sons Wood", Role.Assistant, "Staff · Faisalabad warehouse"),
    )

    /** Their ids are the folded names, as every sample record gets by itself. */
    val cities = listOf("Lahore", "Faisalabad", "Gujranwala", "Kasur", "Multan", "Sheikhupura").map { City(Names.fold(it), completeCity(Names(it))) }

    val warehouses = listOf(
        Warehouse("lahore", "Lahore warehouse", "Lahore", 1200 * M, "Shahdara", "Imran", 25_000, avgCostPerMunn = 365.0),
        Warehouse("faisalabad", "Faisalabad warehouse", "Faisalabad", 850 * M, "", "Tariq", 22_800, avgCostPerMunn = 360.0),
        Warehouse("gujranwala", "Gujranwala warehouse", "Gujranwala", 400 * M, "", "You", 5_000, avgCostPerMunn = 370.0),
    )

    val people = listOf(
        Person("ali", "Ali Workshop", PersonType.Workshop, "Lahore", "Shahdara", "0300 1112233", balance = 37_737,
            advanceGiven = 80_000, advanceUsed = 42_263, rate = "Rs 350 per munn", names = Names("Ali Workshop", "علی ورکشاپ")),
        Person("hamid", "Hamid Furniture", PersonType.Workshop, "Faisalabad", phone = "0301 2223344", balance = 3_200,
            advanceGiven = 50_000, advanceUsed = 46_800, rate = "Rs 340 per munn", names = Names("Hamid Furniture", "حامد فرنیچر")),
        Person("rana", "Rana Furniture", PersonType.Workshop, "Faisalabad", balance = 12_000, advanceGiven = 40_000, advanceUsed = 28_000),
        Person("noor-ww", "Noor Wood Works", PersonType.Workshop, "Faisalabad"),
        Person("rahim", "Rahim Saw Mill", PersonType.Workshop, "Kasur", balance = -10_500, lastActivity = "bill, no advance left", rate = "Rs 350 per munn"),
        Person("sheikh", "Sheikh Wood Works", PersonType.Workshop, "Gujranwala", balance = 120_000, advanceGiven = 150_000, advanceUsed = 30_000),
        Person("gondal", "Gondal Saw Mill", PersonType.Workshop, "Multan", balance = 137_063, advanceGiven = 160_000, advanceUsed = 22_937),

        Person("madina", "Al-Madina Bricks", PersonType.Buyer, "Kasur", phone = "0300 4445566", balance = 303_600,
            sold = 593_600, received = 290_000, lastActivity = "paid 7 days ago", note = "Owner: Haji Rafiq"),
        Person("ghazi", "Ghazi Bricks", PersonType.Buyer, "Sheikhupura", balance = 150_000, sold = 300_000, received = 150_000, lastActivity = "paid 21 days ago"),
        Person("noor", "Noor Bricks", PersonType.Buyer, "Kasur", balance = 126_000, sold = 226_000, received = 100_000, lastActivity = "paid 3 days ago"),
        Person("sharif", "Sharif Board Factory", PersonType.Buyer, "Sheikhupura", balance = 62_400, sold = 62_400, lastActivity = "no payment yet"),

        Person("bashir", "Bashir", PersonType.Labourer, "Lahore", "Shahdara", "0300 1234567", "Muhammad Aslam", "Rs 20 per munn", -590,
            advanceGiven = 5_000, advanceUsed = 3_000, wagesEarned = 4_410, wagesSettled = 3_000, lastActivity = "2 jobs this week", note = "Works Mon to Sat"),
        Person("javed", "Javed", PersonType.Labourer, "Lahore", rate = "Rs 20 per munn", balance = -4_900,
            advanceGiven = 5_700, wagesEarned = 1_405, wagesSettled = 605, lastActivity = "1 job"),
        Person("nadeem", "Nadeem", PersonType.Labourer, "Lahore", rate = "Rs 1,200 per day", balance = -5_600,
            advanceGiven = 8_000, advanceUsed = 1_200, wagesEarned = 2_400, wagesSettled = 1_200, lastActivity = "1 day wage"),
        Person("rafiq", "Rafiq", PersonType.Labourer, "Lahore", rate = "Rs 18 per munn"),

        Person("karim", "Karim Goods Transport", PersonType.TruckOwner, "Lahore", balance = 18_000, lastActivity = "rent"),
        Person("aslam-t", "Aslam Transport", PersonType.TruckOwner, "Faisalabad"),
    )

    val trucks = listOf(
        Truck(
            "les4521", "LES-4521", "lahore", "karim", "Aslam", 300 * M,
            listOf(TruckDrop("madina", 180 * M, 520, 179.5 * M, paid = 50_000), TruckDrop("sharif", 120 * M, 520, 120 * M)),
            4_500, 18_000, RentBy.Me, listOf(Cost("Toll tax", 600)), 365, TruckStep.OnRoad, today, "1:40 PM", listOf("s2", "s5", "s3"),
        ),
    )

    val entries = listOf(
        Entry("e1", EntryKind.StockIn, "Stock in from 3 workshops", "170.75 munn to Lahore · 3 labourers", -59_563, 170.75 * M, today, "10:15 AM", "Imran", "lahore", photos = 4,
            personIds = listOf("ali", "rana", "noor-ww", "bashir", "javed", "nadeem")),
        Entry("e2", EntryKind.Truck, "Truck LES-4521", "300 munn to 2 brick kilns · on road", 156_000, -300 * M, today, "1:40 PM", "You", "lahore", EntryStatus.OnRoad, 3, refId = "les4521"),
        Entry("e3", EntryKind.MoneyIn, "Payment from Al-Madina", "cash", 50_000, 0.0, today, "3:05 PM", "You"),
        Entry("e4", EntryKind.Expense, "Truck rent · Karim", "cash", -18_000, 0.0, today, "4:20 PM", "You", "lahore", cash = -18_000),
        Entry("e5", EntryKind.Wages, "Wages paid · Bashir", "cash", -1_010, 0.0, today, "6:10 PM", "You"),
        Entry("e6", EntryKind.Move, "Moved to Faisalabad", "truck LEA-221", 0, -200 * M, daysAgo(2), "", "Tariq", "lahore"),
        Entry("e7", EntryKind.Correction, "Correction: sawdust dried", "after weighing", 0, -15 * M, daysAgo(4), "", "You", "lahore"),
        Entry("e8", EntryKind.StockIn, "Stock in · Hamid Furniture", "2 labourers", -30_600, 90 * M, daysAgo(5), "", "Imran", "lahore", personIds = listOf("hamid", "bashir", "javed")),
    )

    // Pickup attribution for the known workshop portions of the sample stock-in entries.
    /** The pick-ups and labourers behind the two sample stock ins (for the Stock report). */
    val stockIns = listOf(
        StockInRecord("e1", today, listOf("bashir", "javed", "nadeem"), listOf(
            Pickup("e1-0", "ali", 120.75 * M, 350), Pickup("e1-1", "rana", 30 * M, 340), Pickup("e1-2", "noor-ww", 20 * M, 355),
        ), "lahore", listOf(Cost("Loader rickshaw", 1_500)), mapOf("bashir" to 1_138L, "javed" to 1_138L, "nadeem" to 1_200L), "Wet sawdust"),
        StockInRecord("e8", daysAgo(5), listOf("bashir", "javed"), listOf(Pickup("e8-0", "hamid", 90 * M, 340)), "lahore", wages = mapOf("bashir" to 900L, "javed" to 900L)),
    )

    val workshopPickupWeights = mapOf("e1" to mapOf("ali" to 120.75 * M), "e8" to mapOf("hamid" to 90 * M))

    val ledgers = mapOf(
        "madina" to listOf(
            LedgerLine("l1", "Truck LES-4521", "180 munn × Rs 520", 93_600, 303_600, today),
            LedgerLine("l2", "Payment taken · cash", "Receipt photo", -140_000, 210_000, daysAgo(7), hasSlip = true),
            LedgerLine("l3", "Truck LEA-118", "200 munn × Rs 500", 100_000, 350_000, daysAgo(14)),
            LedgerLine("l4", "Opening balance", "", 0, 250_000, daysAgo(18)),
        ),
        "ali" to listOf(
            LedgerLine("a1", "Stock in · 120.75 munn", "Bill taken from advance", -42_263, 37_737, today, balanceLabel = "Advance left"),
            LedgerLine("a2", "Advance given · cash", "Receipt photo", 80_000, 80_000, daysAgo(9), hasSlip = true, balanceLabel = "Advance left"),
        ),
        "bashir" to listOf(
            LedgerLine("b1", "Wages earned · stock in", "3 pick-ups · Lahore", 1_410, 1_410, today, balanceLabel = "Wages due"),
            LedgerLine("b2", "Wages paid · cut from advance", "Advance used", -3_000, 2_000, daysAgo(7), balanceLabel = "Advance left"),
            LedgerLine("b3", "Advance given · cash", "Receipt photo", 5_000, 5_000, daysAgo(14), hasSlip = true, balanceLabel = "Advance left"),
        ),
    )

    val slips = listOf(
        Slip("s1", SlipKind.StockIn, "Ali Workshop", today),
        Slip("s2", SlipKind.Weighbridge, "LES-4521", today),
        Slip("s3", SlipKind.Receipt, "Al-Madina", daysAgo(7)),
        Slip("s4", SlipKind.StockIn, "Hamid Furn.", daysAgo(5)),
        Slip("s5", SlipKind.Weighbridge, "LEA-221", daysAgo(2)),
        Slip("s6", SlipKind.Receipt, "Karim", daysAgo(4)),
        Slip("s7", SlipKind.Person, "Bashir"),
        Slip("s8", SlipKind.Cnic, "Javed"),
        Slip("s9", SlipKind.StockIn, "Ali Workshop", daysAgo(14)),
    )

    val reminders = listOf(
        Reminder("r1", "Take payment", "Al-Madina Bricks · promised today", 153_600, ReminderKind.ToTake, today, "madina"),
        Reminder("r2", "Pay wages", "Bashir, Nadeem, Javed · wage day", 3_000, ReminderKind.Wages, today),
        Reminder("r3", "Ask for payment", "Ghazi Bricks", 150_000, ReminderKind.ToTake, today.plusDays(2), "ghazi"),
        Reminder("r4", "Warehouse rent", "Lahore warehouse", 25_000, ReminderKind.ToPay, today.plusDays(5)),
        Reminder("r5", "Payment received", "Noor Bricks", 126_000, ReminderKind.ToTake, daysAgo(2), "noor", done = true),
    )

    val expenseTypes = listOf(
        ExpenseType("truck-rent", "Truck rent", "ٹرک کرایہ", "truck"),
        ExpenseType("diesel", "Diesel", "ڈیزل", "cash"),
        ExpenseType("rent", "Warehouse rent", "گودام کرایہ", "warehouse"),
        ExpenseType("sacks", "Sacks", "بوری", "receipt"),
        ExpenseType("tea", "Tea and food", "چائے پانی", "receipt"),
        ExpenseType("repair", "Repair", "مرمت", "edit"),
        ExpenseType("electricity", "Electricity", "بجلی", "trend", shown = false),
    )

    val units = listOf(
        MeasureUnit("munn", "Munn", 40.0, main = true),
        MeasureUnit("kg", "Kg", 1.0),
        MeasureUnit("sack", "Sack", 20.0),
        MeasureUnit("ton", "Ton", 1000.0),
    )

    val staff = listOf(
        StaffMember("me", "You", "0300 1234567", Role.Owner, isYou = true),
        StaffMember("imran", "Imran", "0301 7654321", Role.Assistant, warehouseIds = listOf("lahore"), cities = listOf("lahore")),
        StaffMember("tariq", "Tariq", "0333 4455667", Role.Manager, warehouseIds = listOf("faisalabad")),
    )

    val waiting = listOf(
        WaitingEntry("w1", "Stock in · 3 workshops", "Rs 59,563 · 10:15 AM", EntryKind.StockIn, WaitReason.NoInternet),
        WaitingEntry("w2", "Payment to Ali Workshop", "Rs 20,000 · 3:05 PM · photo", EntryKind.MoneyOut, WaitReason.Retrying, retryInMinutes = 2),
        WaitingEntry("w3", "Expense · Truck rent", "Rs 18,000 · 4:20 PM", EntryKind.Expense, WaitReason.LoginAgain),
    )

    val changes = listOf(
        Change("c1", "Stock in · Ali Workshop", ChangeKind.Edited, "Imran", "today 6:10 PM", "120 munn", "120.75 munn"),
        Change("c2", "Payment · Bashir", ChangeKind.Edited, "You", "today 4:45 PM", "Rs 800", "Rs 1,000"),
        Change("c3", "Expense · Tea and food", ChangeKind.Cancelled, "You", "today 1:05 PM", reason = "entered twice"),
        Change("c4", "Truck LEA-221 · weight", ChangeKind.Edited, "Tariq", "17 Dec 9:30 AM", "300 munn", "298.5 munn"),
        Change("c5", "Person · Hamid Furniture", ChangeKind.Edited, "You", "14 Dec", "Faisalabad", "Faisalabad city"),
    )
}
