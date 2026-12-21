package app.woodyard.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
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

/** One scrolling surface for filters and rows, including on short screens with the keyboard open. */
@Composable
internal fun <T> RecordList(
    rows: List<T>,
    id: (T) -> String,
    padding: PaddingValues,
    gap: Dp,
    header: @Composable ColumnScope.() -> Unit,
    empty: @Composable () -> Unit,
    row: @Composable (T, Boolean) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            Column(Modifier.padding(bottom = gap), verticalArrangement = Arrangement.spacedBy(gap), content = header)
        }
        if (rows.isEmpty()) item(key = "empty", contentType = "empty") { empty() }
        itemsIndexed(rows, key = { _, value -> "row/" + id(value) }, contentType = { _, _ -> "record" }) { index, value ->
            val top = if (index == 0) WySize.CardRadius else 0.dp
            val bottom = if (index == rows.lastIndex) WySize.CardRadius else 0.dp
            val shape = RoundedCornerShape(top, top, bottom, bottom)
            Box(Modifier.fillMaxWidth().clip(shape).background(Wy.Card)) {
                row(value, index == rows.lastIndex)
            }
        }
        item(key = "bar-space", contentType = "bar-space") { Spacer(Modifier.height(LocalBottomBarSpace.current)) }
    }
}
