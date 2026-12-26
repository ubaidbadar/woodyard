package app.woodyard.real

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.MainActivity
import app.woodyard.walk.Ui
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/**
 * The real app, its real database code and the real database rules, against an empty test database on the same machine.
 * A new owner makes two businesses by hand and sells stock from one to the other. Every number is read back from the server,
 * so a save that the rules refuse is found too.
 */
@RunWith(AndroidJUnit4::class)
class TwoRealBusinessesTest {
    @get:Rule(order = 0) val testDatabase = object : ExternalResource() {
        override fun before() {
            assertEquals("Only ever the test project", "demo-woodyard", FirebaseApp.getInstance().options.projectId)
            FirebaseAuth.getInstance().useEmulator("10.0.2.2", 9099)
            FirebaseFirestore.getInstance().useEmulator("10.0.2.2", 8080)
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                val i = InstrumentationRegistry.getInstrumentation()
                i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    @get:Rule(order = 1) val phone = createAndroidComposeRule<MainActivity>()

    /** The whole screen with the phone's own bars, as a person sees it. */
    private fun wholePhone(name: String) {
        phone.waitForIdle()
        val i = InstrumentationRegistry.getInstrumentation()
        val dir = java.io.File(i.targetContext.getExternalFilesDir(null), "walk/whole-phone").apply { mkdirs() }
        java.io.File(dir, "$name.png").outputStream().use { i.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val db get() = FirebaseFirestore.getInstance()
    private val long = 40_000L

    /** What the server has, after everything saved on the phone has arrived there. */
    private fun <T> server(read: suspend () -> T): T = runBlocking { withTimeout(60_000) { db.waitForPendingWrites().await(); read() } }
    private fun businesses(): Map<String, String> = server {
        val user = db.collection("users").document(FirebaseAuth.getInstance().currentUser!!.uid).get(Source.SERVER).await()
        @Suppress("UNCHECKED_CAST") (user.get("businesses") as Map<String, Map<String, Any?>>).entries.associate { (id, b) -> "${b["name"]}" to id }
    }
    private fun list(business: String, name: String): List<DocumentSnapshot> = businesses().getValue(business).let { id ->
        server { db.collection("businesses/$id/$name").get(Source.SERVER).await().documents }
    }
    private fun person(business: String, name: String) = list(business, "people").single { it.getString("name") == name }
    private fun balance(business: String, name: String) = person(business, name).getLong("balance")
    private fun cash(business: String) = businesses().getValue(business).let { id -> server { db.document("businesses/$id").get(Source.SERVER).await().getLong("cash") } }
    private fun stock(business: String) = list(business, "warehouses").single().getDouble("stockKg")!!
    private fun average(business: String) = list(business, "warehouses").single().getDouble("avgCostPerMunn")!!

    @Test fun anOwnerSellsFromCollectingToTrading(): Unit = with(Ui(phone, "two-real-businesses")) {
        fun home() {
            repeat(6) {
                t.waitForIdle()
                if (t.onAllNodes(hasContentDescription("New entry")).fetchSemanticsNodes().isNotEmpty()) return@repeat
                t.runOnUiThread { phone.activity.onBackPressedDispatcher.onBackPressed() }
            }
            tapIcon("Home"); see("Day book")
        }
        fun new(entry: String) { home(); tapIcon("New entry"); see("Add new"); tap(entry) }
        fun setUp(name: String, warehouse: String) {
            type("Business name", name); pickCity("Lahore"); shot("$name-details"); tap("Next")
            see("Where do you keep the sawdust?", long); type("Warehouse name", warehouse); shot("$name-warehouse"); tap("Next")
            see("Which workshops do you buy from?", long); tap("Skip"); see("Day book", long); see(name); shot("$name-home")
        }
        fun open(from: String, to: String) { home(); tap(from); see("Add business"); shot("menu-from-$from"); tap(to); gone("Add business"); see("Day book", long); see(to, long) }

        // ---- A new owner and his first business
        see("Welcome back", long); shot("login"); tap("Create account"); see("Your name")
        type("Your name", "Rehan Test"); type("Phone number", "0301 7654321"); type("Email", "rehan@example.com"); type("Password", "secret123")
        tap("Create account"); see("Set up your business", long)
        setUp("Collecting", "Yard")

        // ---- A partner who collects, one workshop shared with him and one that is only mine
        new("Add a person"); type("Name", "Usman"); choose("Partner"); see("What he does"); choose("Collects sawdust"); type("His share of the profit", "40"); pickCity("Lahore"); shot("partner"); tap("Save"); gone("What he does")
        new("Add a workshop"); type("Name (English)", "Noor Saw Mill"); pickCity("Lahore"); type("Usual rate per munn", "380"); see("Only mine"); shot("workshop-mine"); tap("Save"); gone("Usual rate per munn")
        new("Add a workshop"); type("Name (English)", "Ali Workshop"); pickCity("Lahore"); type("Usual rate per munn", "400"); choose("40% with Usman"); shot("workshop-shared"); tap("Save"); gone("Usual rate per munn")
        assertEquals("With Usman", person("Collecting", "Usman").id, list("Collecting", "workshops").single { it.getString("name") == "Ali Workshop" }.getString("partnerId"))

        // ---- 100 munn of mine first, then 100 munn shared with Usman. No selling price is asked.
        fun stockIn(workshop: String) {
            new("Stock in"); see("Picked up from"); gone("Price to my business")
            if (t.onAllNodes(hasSetTextAction() and hasContentDescription("$workshop, Kg")).fetchSemanticsNodes().isEmpty()) {
                tapIcon("Add workshop or cash purchase"); tap(workshop); tap("Add 1 workshop"); gone("Choose workshops")
            }
            type("$workshop, Kg", "4000"); shot("stock-in-$workshop"); tap("Save"); see("Saved", long); tap("Done")
        }
        stockIn("Noor Saw Mill"); stockIn("Ali Workshop")
        assertEquals(8_000.0, stock("Collecting"), 0.01)
        assertEquals(390.0, average("Collecting"), 0.01)
        assertEquals("Nothing until it is sold", 0L, balance("Collecting", "Usman"))
        assertEquals(listOf(4_000.0, 4_000.0), list("Collecting", "lots").map { it.getDouble("kg") })

        // ---- With one business there is nobody to sell to
        home(); tapIcon("New entry"); see("Move stock"); gone("Sell stock"); shot("entry-sheet-one-business"); tapIcon("Close")

        // ---- The second business, from the name on Home
        home(); tap("Collecting"); see("Add business"); shot("menu"); tap("Add business"); see("Create a new business", long)
        setUp("Trading", "Shop")
        assertEquals(setOf("Collecting", "Trading"), businesses().keys)
        assertEquals(0.0, stock("Trading"), 0.0)

        // ---- Back in Collecting: 150 munn are sold at 550 and paid
        open("Trading", "Collecting"); see("200"); shot("collecting-home")
        new("Sell stock"); see("Paid now"); see("200 munn in stock"); see("Trading"); shot("sell")
        type("Weight, Kg", "6000"); tapFor("Add rate", "Rate per munn"); typeAmount("550", last = true); shot("price"); tap("Done"); gone("Rate per munn")
        tap("Rs 82,500"); see("Mine, 100 munn"); see("With Usman, 50 munn"); see("Rs 3,000"); see("Rs 21,500"); shot("who-gets-what"); tapIcon("Close"); gone("You keep in total")
        tap("Save"); see("It is sold here, and it is in stock there.", long); shot("sold"); tap("Done")
        fun sold(paid: Boolean) {
            assertEquals(2_000.0, stock("Collecting"), 0.01); assertEquals(400.0, average("Collecting"), 0.01)
            assertEquals(6_000.0, stock("Trading"), 0.01); assertEquals(550.0, average("Trading"), 0.01)
            assertEquals(3_000L, balance("Collecting", "Usman"))
            assertEquals(if (paid) 82_500L else 0L, cash("Collecting")); assertEquals(if (paid) -82_500L else 0L, cash("Trading"))
            assertEquals(if (paid) 0L else 82_500L, balance("Collecting", "Trading")); assertEquals(if (paid) 0L else 82_500L, balance("Trading", "Collecting"))
        }
        sold(paid = true)
        home(); see("Sold to Trading"); shot("collecting-after-sale")

        // ---- Trading has it in stock, and cancels it: both are as before
        open("Collecting", "Trading"); see("Stock in · 150 munn"); shot("trading-home"); tap("Stock in · 150 munn"); see("Cancel this entry"); shot("trading-stock-in")
        tap("Cancel this entry"); see("Why are you cancelling?"); shot("cancel"); tap("Cancel entry"); gone("Why are you cancelling?")
        assertEquals(8_000.0, stock("Collecting"), 0.01); assertEquals(390.0, average("Collecting"), 0.01); assertEquals(0.0, stock("Trading"), 0.01)
        assertEquals(0L, balance("Collecting", "Usman")); assertEquals(0L, cash("Collecting")); assertEquals(0L, cash("Trading"))
        assertTrue(list("Collecting", "entries").single { it.getString("title") == "Sold to Trading" }.getString("status") == "Cancelled")

        // ---- Sold again, to be paid later: Usman waits
        open("Trading", "Collecting"); new("Sell stock"); type("Weight, Kg", "6000"); see("Rs 550 per munn"); tap("Paid now"); shot("sell-later"); tap("Save"); see("It is sold here, and it is in stock there.", long); tap("Done")
        sold(paid = false)

        // ---- Trading pays: the money is in Collecting, and Usman's share can be paid
        open("Collecting", "Trading"); new("Money out / advance"); see("Who are you paying?"); shot("pay")
        if (t.onAllNodes(hasText("You owe Rs 82,500", substring = true)).fetchSemanticsNodes().isEmpty()) tapIcon("Choose a person")
        tap("You owe Rs 82,500"); tap("All Rs 82,500"); shot("pay-all"); tap("Save"); see("Add another payment", long); tap("Done")
        sold(paid = true)
        // An advance to a workshop straight after switching goes to the right place.
        open("Trading", "Collecting"); new("Money out / advance"); choose("Advance"); see("Who gets the advance?")
        if (t.onAllNodes(hasText("Ali Workshop")).fetchSemanticsNodes().isEmpty()) tapIcon("Choose a person")
        tap("Ali Workshop"); typeAmount("5000"); shot("advance"); tap("Save"); see("Add another payment", long); tap("Done")
        assertEquals(-35_000L, list("Collecting", "workshops").single { it.getString("name") == "Ali Workshop" }.getLong("balance"))
        assertEquals(77_500L, cash("Collecting"))
        home(); tapIcon("More"); tap("People"); tap("Usman"); see("Ready to pay"); see("Rs 3,000 ready"); shot("usman")

        // ---- Closed and opened again, the app is still in the same business
        home(); wholePhone("before")
        phone.activityRule.scenario.recreate(); home(); see("Collecting"); see("50"); shot("opened-again"); wholePhone("after-1"); Thread.sleep(4000); wholePhone("after-2"); shot("opened-again-later")
        new("Stock in"); see("Picked up from"); wholePhone("after-form")
    }
}
