package app.woodyard.walk

import kotlinx.coroutines.runBlocking
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.woodyard.app.AppLanguage
import app.woodyard.app.Language
import app.woodyard.app.Services
import app.woodyard.app.WoodYardApp
import app.woodyard.data.sample.SampleRepository
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Every page before the app, with its mistakes, in both languages. Same pages as the web portal on a phone. */
@RunWith(AndroidJUnit4::class)
class SignInScreensTest {
    @get:Rule val t = createComposeRule()

    @Before fun english() { AppLanguage.current = Language.English }
    @After fun reset() { AppLanguage.current = Language.English; AppTheme.mode = ThemeMode.System }

    private fun start(route: Route): Pair<Router, SampleRepository> {
        val repo = testRepository()
        val router = Router(route)
        t.setContent { WoodYardApp(Services(repo, repo), router = router) }
        return router to repo
    }

    @Test fun mistakesAreShownAtTheirBoxAndAnEmailAccountCanBeMade() {
        val (router, repo) = start(Route.Login)
        with(Ui(t, "sign-in")) {
            see("Welcome back"); shot("login")
            tap("Log in"); see("Type a phone number like 0300 1234567, or an email."); see("Type your password."); shot("login-mistakes")
            type("Phone number", "0301 1111111"); type("Password", "secret123"); tap("Log in")
            see("No account with this phone or email."); shot("login-unknown")
            tap("Create account"); see("Sign up with Google"); shot("create-account")
            // Log in and Create account lead to each other without piling up.
            tap("I already have an account"); see("Welcome back"); t.runOnIdle { assertEquals(Route.Login, router.current) }
            tap("Create account"); see("Sign up with Google")
            tap("Create account"); see("Type your name."); see("Type your phone number."); see("Type your email."); see("At least 6 letters or numbers."); shot("create-mistakes")
            type("Your name", "Sana Khan"); type("Phone number", "0300 1234567"); type("Email", "sana"); type("Password", "secret123")
            tap("Create account"); see("Check the email. It looks like name@gmail.com."); type("Email", "sana@example.com")
            tap("Create account"); see("This phone already has an account. Log in instead."); shot("create-phone-taken"); type("Phone number", "0301 7654321")
            tap("Create account"); see("Set up your business"); shot("your-business")
            assertEquals("sana@example.com" to "0301 7654321", repo.session.value?.let { it.email to it.phone })
            tap("Next"); see("Type the business name."); see("Choose the city"); shot("your-business-mistakes")
        }
    }

    /** Google gives the email, so only the phone is asked, also when the app was closed before it was typed. */
    @Test fun aNewGoogleAccountIsAskedForItsPhone() {
        val (router, repo) = start(Route.Login)
        runBlocking { repo.signInWithGoogle("newer") }
        t.runOnIdle { router.reset(Route.ChooseBusiness) }
        with(Ui(t, "google-phone")) {
            see("Your phone number"); see("rehan@gmail.com"); shot("phone")
            tap("Continue"); see("Type your phone number."); type("Phone number", "0301 7654321"); tap("Continue"); see("Set up your business")
            assertEquals("0301 7654321", repo.session.value?.phone)
        }
    }

    @Test fun forgottenPasswordAndResetLink() {
        val (router, _) = start(Route.Login)
        with(Ui(t, "reset")) {
            tap("Forgot password?"); see("Signed up with a phone number?"); shot("forgot")
            type("Email", "rehan@gmail.com"); tap("Send reset link"); see("Check your email"); see("Send again"); shot("sent")
            type("Email", "other@gmail.com"); see("Send reset link")
            t.onNodeWithContentDescription("Back").assertIsDisplayed().performClick(); see("Welcome back")
            t.runOnIdle { router.reset(Route.ResetPassword("")) }
            see("This link does not work"); shot("bad-link")
            tap("Send a new link"); see("Send reset link")
            t.runOnIdle { router.reset(Route.ResetPassword("good")) }
            see("Now choose a new password."); type("New password", "secret123"); type("Type it again", "secret12"); tap("Save password")
            see("The two passwords are not the same."); shot("new-password")
            type("Type it again", "secret123"); tap("Save password"); see("Password changed"); shot("changed")
            tap("Log in"); see("Welcome back")
        }
    }

    @Test fun urduAndDarkMode() {
        val (router, _) = start(Route.Login)
        with(Ui(t, "sign-in-looks")) {
            tap("\u0627\u0631\u062F\u0648"); see("\u062F\u0648\u0628\u0627\u0631\u06C1 \u062E\u0648\u0634 \u0622\u0645\u062F\u06CC\u062F"); shot("login-urdu")
            t.runOnIdle { router.push(Route.CreateAccount) }; shot("create-urdu")
            t.runOnIdle { AppLanguage.current = Language.English; AppTheme.mode = ThemeMode.Dark; router.reset(Route.Login) }
            see("Welcome back"); shot("login-dark")
        }
    }
}
