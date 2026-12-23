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
import app.woodyard.ui.components.DateSheet
import app.woodyard.ui.theme.WoodYardTheme
import app.woodyard.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.After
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

    @After fun reset() { AppLanguage.current = Language.English }

    /** Six weeks of August 2026, in Urdu: the longest day names fit and the last day can be chosen. */
    @Test fun sixWeekMonthInUrdu() {
        AppLanguage.current = Language.Urdu
        var picked: LocalDate? = null
        t.setContent {
            WoodYardTheme { DateSheet(LocalDate.of(2026, 8, 14), { picked = it }, {}, today = LocalDate.of(2026, 12, 23)) }
        }
        with(Ui(t, "calendar-urdu")) {
            see("اگست 2026")
            fits("پیر", "منگل", "بدھ", "جمعرات", "جمعہ", "ہفتہ", "اتوار", "اگست 2026")
            shot("six-weeks")
            tap("31")
        }
        t.runOnIdle { assertEquals(LocalDate.of(2026, 8, 31), picked) }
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
            shot("calendar")
            // Back a month, then to February of the year before by the month list.
            val before = YearMonth.from(today).minusMonths(1)
            tapIcon("Previous month")
            see(Fmt.monthYear(before))
            tap(Fmt.monthYear(before))
            tapIcon("Previous year")
            shot("months")
            tap("Feb")
            see("February ${before.year - 1}")
            tap("14")
            gone("Choose date")
            see("Saved for 14 Feb ${before.year - 1}")
            shot("far-back")
            tap("14 Feb")
            see("February ${before.year - 1}")
            tap("Yesterday")
            gone("Choose date")
            see(Fmt.dayMonth(yesterday))
            shot("yesterday")
            see("Saved for " + Fmt.date(yesterday))
            tap("Save")
            saved({ "The payment" }) { paid(yesterday).isNotEmpty() }
        }
        assertEquals(1, paid(yesterday).size)
        assertEquals(0, paid(today).size)
    }
}
