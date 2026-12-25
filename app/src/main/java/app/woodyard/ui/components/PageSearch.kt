package app.woodyard.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import app.woodyard.platform.SystemBackHandler
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize

/**
 * What is searched for on one page. Closed it is only an icon in the top bar, and [text] is empty.
 * The page passes it on and reads [text] where the list is made, so typing draws the list again and not the page.
 */
@Stable
class PageSearch(shown: Boolean = false, text: String = "") {
    var shown by mutableStateOf(shown)
        private set
    var text by mutableStateOf(text)

    fun show() { shown = true }
    fun hide() { shown = false; text = "" }

    companion object {
        val Saver = listSaver<PageSearch, Any>(save = { listOf(it.shown, it.text) }, restore = { PageSearch(it[0] as Boolean, it[1] as String) })
    }
}

@Composable
fun rememberPageSearch(): PageSearch = rememberSaveable(saver = PageSearch.Saver) { PageSearch() }

/**
 * The [TopBar] of a page with a list: a search icon on the right, as on Home. A tap puts the search field in place of the title; back
 * closes it. A main [tab] has no back arrow. [before] stands
 * in front of the search icon.
 */
@Composable
fun SearchTopBar(title: String, search: PageSearch, hint: String, tab: Boolean = false, before: @Composable RowScope.() -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    if (!search.shown) {
        val icons: @Composable RowScope.() -> Unit = {
            before()
            IconButton(WyIcons.Search, "Search", search::show, color = Wy.Text)
            actions()
        }
        return if (tab) TabHeader(title, actions = icons) else TopBar(title, actions = icons)
    }
    SystemBackHandler(true, search::hide)
    SearchField(search.text, { search.text = it }, hint, search::hide)
}

/** A top bar that is a search field, with the keyboard up until something is typed. */
@Composable
fun SearchField(text: String, onChange: (String) -> Unit, hint: String, onBack: () -> Unit) {
    val cursor = remember { FocusRequester() }
    // Not when coming back to what was found: the keyboard would cover it.
    LaunchedEffect(Unit) { if (text.isEmpty()) cursor.requestFocus() }
    Row(Modifier.fillMaxWidth().heightIn(min = WySize.Header).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(WyIcons.Back, "Back", onBack, color = Wy.Text)
        SearchBar(text, onChange, hint, Modifier.weight(1f).focusRequester(cursor))
    }
}
