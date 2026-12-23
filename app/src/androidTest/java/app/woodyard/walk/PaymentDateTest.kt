package app.woodyard.walk

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.Names
import app.woodyard.data.NewBusiness
import app.woodyard.data.model.Person
import app.woodyard.data.model.PersonType
import app.woodyard.data.model.Warehouse
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.util.Fmt
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Money out given on an earlier day is saved on that day, not today. */
@RunWith(AndroidJUnit4::class)
class PaymentDateTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() {
        AppLanguage.current = Language.English
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val i = InstrumentationRegistry.getInstrumentation()
            i.uiAutomation.grantRuntimePermission(i.targetContext.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    @Test fun moneyOutCanBeSavedForYesterday() {
        val repo = SampleRepository()
        runBlocking {
            repo.signInWithGoogle("new")
            repo.createBusiness(NewBusiness("Test Yard", Names("Lahore"), "12 Timber Market"))
            repo.saveWarehouse(Warehouse("", "Main warehouse", "Lahore", 0.0), 0.0)
            repo.savePerson(Person("", "Ali Workshop", PersonType.Workshop, "Lahore"), setOf(PersonType.Workshop), 0)
            repo.finishSetup()
        }
        val ali = runBlocking { repo.people().first() }.single().id
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        fun paid(day: LocalDate) = runBlocking { repo.entries(day).first() }.filter { it.amount == -5_000L }
        val router = Router(Route.Home)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        t.runOnIdle { router.push(Route.Payment(ali)) }
        with(Ui(t, "payment-date")) {
            see("Paid by")
            typeAmount("5000")
            shot("today")
            tap(Fmt.dayMonth(today))
            see("Choose date")
            tap("Yesterday")
            gone("Choose date")
            see(Fmt.dayMonth(yesterday))
            shot("yesterday")
            tap("Save")
            saved({ "The payment" }) { paid(yesterday).isNotEmpty() }
        }
        assertEquals(1, paid(yesterday).size)
        assertEquals(0, paid(today).size)
    }
}
