package app.woodyard.ui.components

import app.woodyard.ui.theme.WySize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** The frame of a page whose content scrolls by itself, up to its edges: a [LazyPage]. */
@Composable
internal fun ListScreen(top: @Composable () -> Unit, bottom: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Screen(top = top, bottom = bottom, contentPadding = PaddingValues(), scroll = false, content = content)

/**
 * One scrolling surface for a page with a long list: only what is on screen exists. [header] comes first, then
 * [rows], then [footer]. The frame around it is a [ListScreen].
 */
@Composable
internal fun LazyPage(
    header: @Composable ColumnScope.() -> Unit,
    footer: (@Composable () -> Unit)? = null,
    rows: LazyListScope.() -> Unit,
) {
    val room = remember { PageRoom() }
    val padding = WySize.ScreenPadding
    val gap = WySize.CardGap
    val outside = padding.calculateTopPadding() + padding.calculateBottomPadding() + LocalPageEnd.current
    CompositionLocalProvider(LocalPageRoom provides room) { LazyColumn(Modifier.fillMaxSize().pageRoom(room, outside), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            Column(Modifier.onPlaced { room.start = it }.gapBelow(gap), verticalArrangement = Arrangement.spacedBy(gap), content = header)
        }
        rows()
        item(key = "end", contentType = "end") {
            Column(Modifier.padding(top = if (footer != null) gap else 0.dp, bottom = LocalPageEnd.current)) { footer?.invoke() }
        }
    } }
}

/**
 * A [LazyPage] whose rows look like one white card. With [tabs] they are the top of that card, like [TabsCard], and [empty]
 * stands under them in it; without, [empty] has the rest of the page to itself.
 */
@Composable
internal fun <T> RecordList(
    rows: List<T>,
    id: (T) -> String,
    header: @Composable ColumnScope.() -> Unit,
    empty: @Composable () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    tabs: (@Composable () -> Unit)? = null,
    /** Gets the item, whether it is the last one, and the piece of the card it has to be. */
    row: @Composable (T, Boolean, Modifier) -> Unit,
) = LazyPage(header, footer.takeIf { rows.isNotEmpty() || tabs != null }) {
    if (tabs != null) item(key = "tabs", contentType = "tabs") { CardPart(first = true, last = false, tabs) }
    if (rows.isEmpty()) item(key = "empty", contentType = "empty") { if (tabs == null) empty() else CardPart(first = false, last = true, empty) }
    itemsIndexed(rows, key = { _, value -> "row/" + id(value) }, contentType = { _, _ -> "record" }) { index, value ->
        val last = index == rows.lastIndex
        row(value, last, Modifier.fillMaxWidth().cardPart(first = index == 0 && tabs == null, last = last))
    }
}

/** One piece of a white card that is drawn in pieces: round only at its two ends. */
@Composable
private fun CardPart(first: Boolean, last: Boolean, content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth().cardPart(first, last)) { content() }

/** [gap] under this part, and nothing at all when the part is empty. */
private fun Modifier.gapBelow(gap: Dp) = layout { measurable, constraints ->
    val part = measurable.measure(constraints)
    layout(part.width, if (part.height == 0) 0 else part.height + gap.roundToPx()) { part.place(0, 0) }
}
