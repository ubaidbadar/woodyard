package app.woodyard.walk

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import app.woodyard.app.LocalServices
import app.woodyard.app.Services
import app.woodyard.data.AuthRepository
import app.woodyard.data.Landing
import app.woodyard.data.LoginId
import app.woodyard.data.UserError
import app.woodyard.data.sample.SampleRepository
import app.woodyard.feature.auth.CreateAccountScreen
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.navigation.Router
import app.woodyard.ui.components.Diag
import app.woodyard.ui.overlay.PortalHost
import app.woodyard.ui.theme.WoodYardTheme
import org.junit.Rule
import org.junit.Test

class MissedTapDiag {
    @get:Rule val t = createComposeRule()

    private fun ime(): String {
        var r = ""
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val a = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
            val i = a?.let { ViewCompat.getRootWindowInsets(it.window.decorView) }
            r = "ime=${i?.isVisible(WindowInsetsCompat.Type.ime())}/${i?.getInsets(WindowInsetsCompat.Type.ime())?.bottom} focusWin=${a?.hasWindowFocus()}"
        }
        return r
    }

    @Test fun measure() {
        val repo = SampleRepository()
        var calls = 0
        val auth = object : AuthRepository by repo {
            override suspend fun createAccount(name: String, login: LoginId, password: String): Landing { calls++; throw UserError("No.") }
        }
        var round by mutableStateOf(0)
        val trace = mutableListOf<String>()
        t.setContent {
            CompositionLocalProvider(LocalServices provides Services(auth, repo), LocalRouter provides Router(Route.CreateAccount)) {
                WoodYardTheme { PortalHost {
                    Box(Modifier.pointerInput(Unit) {
                        awaitPointerEventScope { while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Final)
                            trace += "${e.type}@${e.changes.first().position} t=${e.changes.first().uptimeMillis} used=${e.changes.first().isConsumed}"
                        } }
                    }) { key(round) { CreateAccountScreen() } }
                } }
            }
        }
        val ui = Ui(t, "diag")
        val out = StringBuilder()
        for (variant in listOf("new+new", "oldPress", "oldText", "old+old")) {
            Diag.oldPress = variant == "oldPress" || variant == "old+old"
            Diag.oldText = variant == "oldText" || variant == "old+old"
            var missed = 0; var second = 0
            repeat(40) { i ->
                t.runOnIdle { round++ }
                t.waitForIdle()
                ui.type("Your name", "Rehan $i"); ui.type("Phone number", "0301 7654321"); ui.type("Password", "secret123")
                val button = { t.onAllNodes(hasText("Create account") and hasClickAction()).onLast().fetchSemanticsNode().let { "${it.boundsInRoot} scr=${it.positionOnScreen}" } }
                val before = calls
                trace.clear()
                val b0 = button()
                ui.tap("Create account")
                val done = try { t.waitUntil(2500) { calls > before }; true } catch (_: Throwable) { false }
                if (!done) {
                    missed++
                    if (missed <= 5) out.append("\n  [$variant #$i] ${ime()} before=$b0 after=${button()} trace=$trace")
                    ui.tap("Create account")
                    if (try { t.waitUntil(2500) { calls > before }; true } catch (_: Throwable) { false }) second++
                }
            }
            out.append("\nRESULT $variant missed=$missed/40 secondTapWorked=$second")
        }
        throw AssertionError("DIAG$out")
    }
}
