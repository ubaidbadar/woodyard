package app.woodyard.walk

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import app.woodyard.ui.components.RecordList
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.woodyard.ui.form.Field
import app.woodyard.ui.form.Form
import app.woodyard.ui.form.FormState
import app.woodyard.ui.form.live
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

    /** "Is anything typed?" redraws its reader when the answer changes, not on every letter. */
    @Test fun aLiveAnswerIgnoresLettersThatDoNotChangeIt() {
        lateinit var state: FormState
        var drawn = 0
        rule.setContent {
            Form(mapOf("name" to ""), onSubmit = {}) {
                state = form
                val typed = live { watch<String>("name").isNotBlank() }
                SideEffect { if (typed) drawn++ }
            }
        }
        listOf("A", "Al", "Ali").forEach { text -> rule.runOnIdle { state.setValue("name", text) } }
        rule.runOnIdle { assertEquals(1, drawn) }
    }

    @Test fun longListDefersOffscreenRowsUntilScroll() {
        val rows = (1..300).toList()
        val composed = mutableSetOf<Int>()
        rule.setContent {
            RecordList(rows, { it.toString() }, PaddingValues(0.dp), 8.dp, header = {}, empty = {}) { value, _ ->
                SideEffect { composed.add(value) }
                Spacer(Modifier.height(56.dp))
            }
        }
        rule.runOnIdle { assertTrue(1 in composed && 300 !in composed) }
        // The header occupies index 0.
        rule.onNode(hasScrollToIndexAction()).performScrollToIndex(300)
        rule.runOnIdle { assertTrue(300 in composed) }
    }

    @Composable
    private fun Observe(field: Field<String>, onCommit: (String) -> Unit) {
        val text = field.value + field.error.orEmpty()
        SideEffect { onCommit(text) }
    }
}
