package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Money in, money out and advance: tap who, type how much, save. */
@RunWith(AndroidJUnit4::class)
class PaymentFormTest {
    @get:Rule val t = createComposeRule()
    private val repo = SampleRepository()
    private val router = Router(Route.Home)

    @Before fun open() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { repo.login("0300 1234567", "secret123", true); repo.openBusiness(repo.businesses().first().first().id) }
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
    }

    private fun person(id: String) = runBlocking { repo.person(id).first() }!!

    @Test fun moneyInFromABuyer() {
        t.runOnIdle { router.push(Route.Payment(moneyIn = true)) }
        with(Ui(t, "money-in")) {
            // The ones who owe the most wait on the page.
            see("Who gave you money?"); see("Owes you Rs 303,600"); see("Choose a person"); shot("open")
            fits("Money in", "Money out", "Advance", "Who gave you money?", "Choose a person")
            tap("Al-Madina Bricks"); gone("Ghazi Bricks"); see("Type the amount")
            typeAmount("100000"); see("Will still owe you"); see("Rs 203,600"); shot("typed")
            tap("All Rs 303,600"); see("Nothing due"); shot("all")
            tap("Cash"); see("Paid by"); tap("JazzCash"); gone("Easypaisa"); see("JazzCash")
            tap("Save"); see("Add another payment"); shot("saved")
        }
        assertEquals(0L, person("madina").balance)
    }

    @Test fun advanceIsItsOwnTab() {
        t.runOnIdle { router.push(Route.Payment()) }
        with(Ui(t, "money-out")) {
            see("Who are you paying?"); see("You owe Rs 18,000"); shot("open")
            tap("Karim Goods Transport"); gone("Rahim Saw Mill"); typeAmount("5000"); see("You will owe"); see("Rs 13,000")
            // Another tab is about someone else.
            choose("Advance"); see("Who gets the advance?"); gone("Karim Goods Transport"); see("Gondal Saw Mill"); shot("advance")
            tapIcon("Choose a person"); see("New person"); shot("everyone")
            tap("Bashir"); gone("New person"); see("Advance after this"); see("Rs 7,000"); shot("typed")
            tap("Save"); see("Add another payment")
        }
        assertEquals(7_000L, person("bashir").advanceLeft)
        assertEquals(18_000L, person("karim").balance)
    }

    /** A form opened from a workshop's page: Done goes back to that page, not Home. */
    @Test fun doneGoesBackToTheWorkshop() {
        val page = Route.WorkshopDetail("ali")
        t.runOnIdle { router.push(page) }
        with(Ui(t, "back-to-workshop")) {
            tap("Give advance"); see("Type the amount"); typeAmount("5000"); see("Advance after this"); tap("Save"); see("Add another payment"); tap("Done")
            gone("Saved on this phone"); see("Give advance"); shot("after-advance")
            assertEquals(page, t.runOnIdle { router.current })

            tap("Stock in"); see("Picked up from"); type("Ali Workshop, Kg", "400"); tap("Save"); see("Saved on this phone"); tap("Done")
            gone("Saved on this phone"); see("Give advance"); shot("after-stock-in")
            assertEquals(page, t.runOnIdle { router.current })
        }
        // Opened from Home, Done is still Home.
        t.runOnIdle { router.back(); router.push(Route.GiveAdvance("ali")) }
        with(Ui(t, "back-to-home")) { see("Type the amount"); typeAmount("1000"); tap("Save"); see("Add another payment"); tap("Done"); gone("Saved on this phone") }
        assertEquals(Route.Home, t.runOnIdle { router.current })
    }
}
