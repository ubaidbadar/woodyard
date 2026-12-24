package app.woodyard.ui.components

import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.foundation.lazy.LazyListScope
import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.ui.theme.Wy

/**
 * One scrolling surface for a page with a long list: only what is on screen exists. [header] comes first, then
 * [rows], then [footer]. The frame around it is `Screen(scroll = false, contentPadding = PaddingValues(0.dp))`.
 */
@Composable
internal fun LazyPage(
    padding: PaddingValues,
    gap: Dp,
    header: @Composable ColumnScope.() -> Unit,
    footer: (@Composable () -> Unit)? = null,
    rows: LazyListScope.() -> Unit,
) {
    val room = remember { PageRoom() }
    val outside = padding.calculateTopPadding() + padding.calculateBottomPadding() + LocalPageEnd.current
    CompositionLocalProvider(LocalPageRoom provides room) { LazyColumn(Modifier.fillMaxSize().pageRoom(room, outside), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            Column(Modifier.onPlaced { room.start = it }.padding(bottom = gap), verticalArrangement = Arrangement.spacedBy(gap), content = header)
        }
        rows()
        item(key = "end", contentType = "end") {
            Column(Modifier.padding(bottom = LocalPageEnd.current)) {
                if (footer != null) Box(Modifier.padding(top = gap)) { footer() }
            }
        }
    } }
}

/** A [LazyPage] whose rows look like one white card. With no rows, [empty] has the rest of the page to itself. */
@Composable
internal fun <T> RecordList(
    rows: List<T>,
    id: (T) -> String,
    padding: PaddingValues,
    gap: Dp,
    header: @Composable ColumnScope.() -> Unit,
    empty: @Composable () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    row: @Composable (T, Boolean) -> Unit,
) = LazyPage(padding, gap, header, footer.takeIf { rows.isNotEmpty() }) {
    if (rows.isEmpty()) item(key = "empty", contentType = "empty") { empty() }
    itemsIndexed(rows, key = { _, value -> "row/" + id(value) }, contentType = { _, _ -> "record" }) { index, value ->
        val top = if (index == 0) WySize.CardRadius else 0.dp
        val bottom = if (index == rows.lastIndex) WySize.CardRadius else 0.dp
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(top, top, bottom, bottom)).background(Wy.Card)) {
            row(value, index == rows.lastIndex)
        }
    }
}
