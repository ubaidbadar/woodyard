package app.woodyard.walk

import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import app.woodyard.ui.components.BigAmountCard
import app.woodyard.ui.components.MoneyInput
import app.woodyard.ui.components.PasswordInput
import app.woodyard.ui.components.TextInput
import app.woodyard.ui.components.WeightInput
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormScope
import app.woodyard.ui.form.FormState
import app.woodyard.ui.theme.WoodYardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Typing in every kind of box: what is kept, what is shown, and where the keyboard's Next goes. */
class TextBoxTest {
    @get:Rule val t = createComposeRule()
    private lateinit var form: FormState
    private var saved = 0

    private fun show(vararg names: String, content: @Composable FormScope.() -> Unit) = t.setContent {
        WoodYardTheme {
            Form(names.associateWith { "" }, onSubmit = { saved++ }) {
                this@TextBoxTest.form = form
                Column { content() }
            }
        }
    }

    private fun value(name: String) = t.runOnIdle { form.watch<String>(name) }
    private fun box(label: String) = t.onNode(hasSetTextAction() and hasContentDescription(label))

    @Test fun moneyKeepsDigitsAndShowsCommas() {
        show("money") { MoneyInput(register("money"), "Money") }
        "18a000".forEach { box("Money").performTextInput(it.toString()) }
        assertEquals("18000", value("money"))
        t.onNode(hasText("18,000")).assertExists()
        box("Money").performTextReplacement("1234567890123456")
        assertEquals("123456789012", value("money"))
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun typingInTheMiddleStaysInTheMiddle() {
        show("name") { TextInput(register("name"), "Name") }
        box("Name").performTextInput("Al Yard")
        box("Name").performTextInputSelection(TextRange(2))
        box("Name").performTextInput("i")
        box("Name").performTextInput("!")
        assertEquals("Ali! Yard", value("name"))
    }

    @Test fun aValueSetByTheScreenIsShownAndCanBeTypedOn() {
        show("rate", "weight", "amount") {
            MoneyInput(register("rate"), "Rate")
            WeightInput(register("weight"), "Weight")
            BigAmountCard(register("amount"), remember { FocusRequester() }) {}
        }
        t.runOnIdle { form.setValue("rate", "381"); form.setValue("amount", "100000") }
        t.onNode(hasText("381")).assertExists()
        t.onNode(hasText("100,000")).assertExists()
        box("Rate").performTextInput("0")
        assertEquals("3810", value("rate"))
        box("Weight").performTextInput("120.55 kg")
        assertEquals("120.55", value("weight"))
        t.runOnIdle { form.reset() }
        assertEquals("", value("rate"))
        t.onNode(hasText("3,810")).assertDoesNotExist()
        // The big figure is never cut off, however long it gets.
        t.onAllNodes(hasSetTextAction()).onLast().performTextReplacement("123456789")
        val width = t.onAllNodes(hasSetTextAction()).onLast().fetchSemanticsNode().size.width
        assertTrue("only $width px wide", width > with(t.density) { 36 * density * 4 })
    }

    @Test fun passwordCanBeShownAndKeepsItsText() {
        show("password") { PasswordInput(register("password"), "Password") }
        box("Password").performTextInput("secret")
        t.onNode(hasContentDescription("Show password")).performClick()
        box("Password").performTextInput("12")
        t.onNode(hasContentDescription("Hide password")).performClick()
        assertEquals("secret12", value("password"))
    }

    @Test fun nextGoesToTheNextBoxThenSaves() {
        show("a", "b") { TextInput(register("a"), "First"); TextInput(register("b"), "Second") }
        box("First").performTextInput("1")
        box("First").performImeAction()
        assertEquals(0, t.runOnIdle { saved })
        box("Second").performTextInput("2")
        box("Second").performImeAction()
        assertEquals("2", value("b"))
        assertEquals(1, t.runOnIdle { saved })
    }
}
