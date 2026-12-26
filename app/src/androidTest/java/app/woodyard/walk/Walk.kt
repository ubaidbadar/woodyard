package app.woodyard.walk

import app.woodyard.data.sample.SampleRepository
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.printToString
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File

/** The sample business, answering almost at once: the walkthrough waits for what it sees, not for a clock. */
internal fun testRepository() = SampleRepository(latency = 20)

private val pictures = InstrumentationRegistry.getArguments().getString("pictures") == "true"

/**
 * Small "user" helpers for walking through the app like a person: tap a word, type under a label,
 * wait to see a word. A picture of every step is saved to the phone (CI downloads them).
 */
class Ui(val t: ComposeContentTestRule, name: String) {
    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "walk/$name").apply { deleteRecursively(); mkdirs() }
    private var n = 0

    /** Taking and saving a picture is slow, so a run makes them only when asked (`-e pictures true`), and always of a failure. */
    fun shot(name: String) {
        t.waitForIdle()
        if (!pictures && !name.startsWith("FAIL")) return
        val bmp = t.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap()
        File(dir, "%02d-%s.png".format(++n, name)).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What the screen shows, short enough to read in the CI log: texts, typed values, focus, errors. */
    private fun dump(): String = t.onAllNodes(isRoot()).onFirst().printToString(Int.MAX_VALUE).lines()
        .filter { l -> listOf("Text = ", "EditableText", "Focused = 'true'", "Selected = 'true'", "ContentDescription", "Error").any { it in l } }
        .joinToString("\n") { it.trim().trimStart('|', '-', ' ') }

    fun see(text: String, ms: Long = 8000) = try {
        t.waitUntil(ms) { t.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    } catch (e: Throwable) { shot("FAIL-see"); throw AssertionError("No '$text' on screen.\n" + dump().take(6000), e) }

    fun gone(text: String, ms: Long = 8000) = try {
        t.waitUntil(ms) { t.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isEmpty() }
    } catch (e: Throwable) { shot("FAIL-gone"); throw AssertionError("'$text' still on screen.\n" + dump().take(6000), e) }

    /** Waits until [done] is true (the data was saved); on failure says what the screen shows instead. */
    fun saved(what: () -> String, ms: Long = 8000, done: () -> Boolean) = try {
        t.waitUntil(ms) { done() }
    } catch (e: Throwable) { shot("FAIL-saved"); throw AssertionError("${what()} was not saved. Screen:\n" + dump().take(4000), e) }

    /**
     * Hides the keyboard before a tap. The hide is asked for even when no keyboard shows yet: typing asks for one,
     * and it can slide up a moment later, moving the page under the tap ("Pay later" was missed that way).
     * Insets tell when it is gone. (Espresso.closeSoftKeyboard() needs a focused root, which this test activity may lack.)
     */
    private fun hideKeyboard() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun <T> onActivity(use: (android.app.Activity) -> T): T? {
            var result: T? = null
            instrumentation.runOnMainSync {
                result = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()?.let(use)
            }
            return result
        }
        t.waitForIdle()
        onActivity { activity ->
            val view = activity.window.decorView
            activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(view.windowToken, 0)
            WindowCompat.getInsetsController(activity.window, view).hide(WindowInsetsCompat.Type.ime())
        }
        t.waitUntil(8_000) {
            onActivity { ViewCompat.getRootWindowInsets(it.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) } != true
        }
        t.waitForIdle()
    }

    /** Taps the last matching thing (sheets are drawn last, on top). */
    fun tap(text: String) {
        see(text)
        // Let the keyboard finish sliding away first: a button in the bottom bar moves with it,
        // and a tap aimed while it moves can land beside the button (PR 9: Expense Save missed).
        hideKeyboard()
        var nodes = t.onAllNodes(hasText(text) and hasClickAction())
        if (nodes.fetchSemanticsNodes().isEmpty()) nodes = t.onAllNodes(hasText(text, substring = true) and hasClickAction())
        if (nodes.fetchSemanticsNodes().isEmpty()) nodes = t.onAllNodes(hasText(text, substring = true))
        nodes.onLast().scroll().still().performClick(); t.waitForIdle()
    }

    /** Taps [text] and waits for what it [shows]. A tap that the moving keyboard swallowed is made once more, as in [choose]. */
    fun tapFor(text: String, shows: String) {
        tap(text)
        try { t.waitUntil(3000) { t.onAllNodes(hasText(shows, substring = true)).fetchSemanticsNodes().isNotEmpty() } } catch (_: Throwable) { tap(text) }
        see(shows)
    }

    /** Taps a button that shows only an icon, by the name a screen reader says. */
    fun tapIcon(name: String) {
        t.waitUntil(8000) { t.onAllNodes(hasContentDescription(name)).fetchSemanticsNodes().isNotEmpty() }
        // The keyboard may cover it, as in tap().
        hideKeyboard()
        t.onAllNodes(hasContentDescription(name)).onLast().scroll().still().performClick(); t.waitForIdle()
    }

    /** Taps a tab and waits until it is the chosen one. A tap that the moving keyboard swallowed is made once more, as a person would. */
    fun choose(tab: String) {
        fun chosen() = t.onAllNodes(hasText(tab) and isSelected()).fetchSemanticsNodes().isNotEmpty()
        // Only a tab or a chip: an empty weight box may show the same word ("Kg").
        fun tapTab() {
            see(tab)
            hideKeyboard()
            t.onAllNodes(hasText(tab) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).onLast().scroll().still().performClick()
            t.waitForIdle()
        }
        tapTab()
        try { t.waitUntil(3000) { chosen() } } catch (_: Throwable) { tapTab() }
        try {
            t.waitUntil(3000) { chosen() }
        } catch (e: Throwable) { shot("FAIL-choose"); throw AssertionError("'$tab' was tapped but is not chosen.\n" + dump().take(5000), e) }
    }

    /** Fails when any of [texts] is cut off in its box. */
    fun fits(vararg texts: String) = texts.forEach { text ->
        t.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            t.runOnUiThread { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts) }
            // The one-line width the words need, against the width they got (hasVisualOverflow is also true for rounding).
            val needs = layouts.maxOfOrNull { it.multiParagraph.intrinsics.maxIntrinsicWidth } ?: 0f
            if (needs > node.size.width + 1f) { shot("FAIL-fits"); throw AssertionError("'$text' is cut off: needs $needs px, has ${node.size.width}.") }
        }
    }

    /** City fields are pickers now: choose [name] from the list, or add it when it is not there yet. */
    fun openCities() {
        tap("Choose city")
        // A tap the moving keyboard swallowed is made once more, as in choose().
        val open = { t.onAllNodes(hasText("Find a city", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        try { t.waitUntil(5000) { open() } } catch (_: Throwable) { tap("Choose city") }
    }

    fun pickCity(name: String) { openCities(); searchCity(name) }

    /** In the open city sheet: types [words] in its search box. */
    fun findCity(words: String) {
        see("Find a city")
        // The sheet is drawn last, so its box is the last text box on screen.
        t.onAllNodes(hasSetTextAction()).onLast().performTextReplacement(words); t.waitForIdle()
        // The sheet moves with the keyboard: a tap aimed at a row meanwhile can land above the sheet, which closes it.
        hideKeyboard()
    }

    /** In the open city sheet: types [name] and taps its row, which is a saved city or a well-known one that is added now. */
    fun searchCity(name: String) {
        findCity(name)
        t.onAllNodes(hasText(name) and hasClickAction() and !hasSetTextAction()).onLast().still().performClick()
        // The sheet has closed and the box shows the city.
        gone("Choose city")
    }
    /** Types into the field under the label [label]. */
    fun type(label: String, value: String, touch: Boolean = false) {
        fun enter(field: SemanticsNodeInteraction) {
            val node = field.scroll()
            if (touch) {
                node.performTouchInput { click() }
                node.assertIsFocused()
                node.performTextInput(value)
            } else node.performTextReplacement(value)
            t.waitForIdle()
        }
        // A box in a row has no label on screen, only the name a screen reader says ("Ali Workshop, Kg").
        try {
            t.waitUntil(8000) {
                t.onAllNodes(hasSetTextAction() and hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() ||
                    t.onAllNodes(hasText(label, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (_: Throwable) { see(label, 1) }
        // Shared input semantics identify the actual editor, including inside a modal whose
        // clickable container may merge all its labels into one large semantics node.
        val named = t.onAllNodes(hasSetTextAction() and hasContentDescription(label), useUnmergedTree = true)
        if (named.fetchSemanticsNodes().isNotEmpty()) { enter(named.onLast()); return }
        val merged = t.onAllNodes(hasSetTextAction() and hasText(label, substring = true))
        if (merged.fetchSemanticsNodes().isNotEmpty()) { enter(merged.onLast()); return }
        // Bring the label on screen first: with the keyboard up, fields far below are not where they look.
        val labelNodes = t.onAllNodes(hasText(label, substring = true) and !hasSetTextAction(), useUnmergedTree = true)
        // A label below the keyboard, or on a screen still sliding in, is 0 px tall: scroll it up and wait.
        try {
            t.waitUntil(8000) {
                val n = labelNodes.fetchSemanticsNodes()
                n.any { it.boundsInRoot.height > 1f } || run { for (i in n.indices) labelNodes[i].scroll(); false }
            }
        } catch (_: Throwable) { shot("FAIL-type"); error("No visible label '$label'.\n" + dump().take(5000)) }
        val smallest = labelNodes.fetchSemanticsNodes().withIndex().filter { it.value.boundsInRoot.height > 1f }.minBy { it.value.boundsInRoot.height }.index
        labelNodes[smallest].scroll(); t.waitForIdle()
        // Real (unclipped) positions: a field just under the label may still be cut off by the keyboard.
        val ln = labelNodes[smallest].fetchSemanticsNode()
        val lbBottom = ln.positionInRoot.y + ln.size.height; val lbLeft = ln.positionInRoot.x
        val fields = t.onAllNodes(hasSetTextAction())
        val all = fields.fetchSemanticsNodes()
        // Only a field right under the label (never one far away, which once typed the price into "Name").
        val idx = all.indices.filter { val top = all[it].positionInRoot.y; top >= lbBottom - 1 && top - lbBottom < 200f }
            .minByOrNull { (all[it].positionInRoot.y - lbBottom) * 10 + kotlin.math.abs(all[it].positionInRoot.x - lbLeft) }
            ?: run { shot("FAIL-type"); error("No field under '$label'.\n" + dump().take(5000)) }
        enter(fields[idx])
    }

    /** Types into the first (or last) field on screen, for screens with one big amount box. */
    fun typeAmount(value: String, last: Boolean = false) {
        val f = t.onAllNodes(hasSetTextAction())
        (if (last) f.onLast() else f.onFirst()).performTextReplacement(value); t.waitForIdle()
    }

    /**
     * Waits until this stays in one place. Android calls the keyboard hidden as soon as it starts to leave, while the
     * page and its bottom bar are still sliding: a tap aimed then lands where the button was, and nothing happens.
     */
    private fun SemanticsNodeInteraction.still(): SemanticsNodeInteraction {
        var last = fetchSemanticsNode().boundsInRoot
        var same = 0
        repeat(50) {
            Thread.sleep(40); t.waitForIdle()
            val now = fetchSemanticsNode().boundsInRoot
            same = if (now == last) same + 1 else 0
            last = now
            if (same == 3) return this
        }
        return this
    }

    private fun SemanticsNodeInteraction.scroll(): SemanticsNodeInteraction {
        try { performScrollTo() } catch (_: Throwable) { return this }
        clearOfBar()
        return this
    }

    /** Screens scroll behind the floating bar, so "on screen" is not enough: move the row above it, as a finger would. */
    private fun SemanticsNodeInteraction.clearOfBar() {
        t.waitForIdle()
        val bar = t.onAllNodesWithTag("bottom-bar", useUnmergedTree = true).fetchSemanticsNodes().lastOrNull() ?: return
        val node = fetchSemanticsNode()
        val overlap = node.positionInRoot.y + node.size.height - bar.positionInRoot.y
        if (overlap <= 0f) return
        var list = node.parent
        while (list != null && SemanticsProperties.VerticalScrollAxisRange !in list.config) list = list.parent
        val scrollBy = list?.config?.getOrNull(SemanticsActions.ScrollBy)?.action ?: return
        t.runOnUiThread { scrollBy(0f, overlap) }
        t.waitForIdle()
    }
}
