package app.woodyard.walk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.FormState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FormIsolationTest {
    @get:Rule val rule = createComposeRule()

    @Test fun editingAmountDoesNotRecomposeNote() {
        val form = FormState(mapOf("amount" to "", "note" to ""))
        var amounts = 0
        var notes = 0
        rule.setContent {
            Observe(form.register("amount")) { amounts++ }
            Observe(form.register("note")) { notes++ }
        }
        val before = rule.runOnIdle { amounts to notes }
        rule.runOnIdle { form.setValue("amount", "40") }
        rule.runOnIdle {
            assertTrue(amounts > before.first)
            assertEquals(before.second, notes)
        }
    }

    @Composable
    private fun Observe(field: Field<String>, onCommit: (String) -> Unit) {
        val text = field.value + field.error.orEmpty()
        SideEffect { onCommit(text) }
    }
}
