package app.woodyard.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.woodyard.app.tr
import app.woodyard.ui.components.FieldSize
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.LocalFieldSize
import app.woodyard.ui.components.Pill
import app.woodyard.ui.components.Text
import app.woodyard.ui.components.boxShadow
import app.woodyard.ui.components.press
import app.woodyard.ui.components.rounded
import app.woodyard.ui.components.stepMotion
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.AppTheme
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** The words on the green top of a first page. */
internal const val STOCK_PROMISE = "Your sawdust stock and money, in one place."
internal const val WELCOME_PROMISE = "Your sawdust business in one clear book"

/** How far the white sheet lies over the green top. */
private val Overlap = 24.dp

/**
 * One frame for everything before the app, the same as the web portal on a phone: a green top with the mark and
 * the language, and a white sheet with the title and the form. The whole page scrolls, so the button is
 * never behind the keyboard. With [onBack] the title gets a round arrow and the green top stays short.
 */
@Composable
fun AuthFrame(
    title: String,
    hint: String? = null,
    onBack: (() -> Unit)? = null,
    promise: String? = STOCK_PROMISE,
    /** Beside the language: WoodYard's mark, or the business's own once it has one. */
    mark: @Composable RowScope.() -> Unit = { Brand(Modifier.weight(1f)) },
    /** At the end of the title line, such as "Log out". */
    action: (@Composable RowScope.() -> Unit)? = null,
    /** Steps of one page slide, and each starts at the top. */
    step: Int = 0,
    fields: FieldSize = FieldSize.Large,
    content: @Composable ColumnScope.() -> Unit,
) {
    LightStatusIcons()
    Column(
        Modifier
            .fillMaxSize()
            .background(Wy.Card)
            .imePadding()
            .then(key(step) { Modifier.verticalScroll(rememberScrollState()) }),
    ) {
        GreenTop(promise.takeIf { onBack == null }, mark)
        Column(
            Modifier
                .pullUp(Overlap)
                .fillMaxWidth()
                .background(Wy.Card, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .then(stepMotion(step))
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TitleLine(title, hint, onBack, action)
            CompositionLocalProvider(LocalFieldSize provides fields) { content() }
        }
    }
}

@Composable
private fun TitleLine(title: String, hint: String?, onBack: (() -> Unit)?, action: (@Composable RowScope.() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onBack != null) BackCircle(onBack)
        Column(Modifier.weight(1f).padding(top = if (onBack != null) 6.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = ts(26, 800, letterSpacing = (-0.02).em, lineHeight = 1.25.em))
            if (hint != null) Text(hint, style = ts(15, 400, Wy.Muted, lineHeight = 1.5.em))
        }
        if (action != null) Row(verticalAlignment = Alignment.CenterVertically, content = action)
    }
}

@Composable
private fun BackCircle(onBack: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Wy.Card)
            .border(1.dp, Wy.Border, CircleShape)
            .press(onClick = onBack)
            .semantics { role = Role.Button; contentDescription = tr("Back") },
        contentAlignment = Alignment.Center,
    ) { WyIcon(WyIcons.Back, 20.dp, Wy.Text, 2.2f) }
}

@Composable
private fun GreenTop(promise: String?, mark: @Composable RowScope.() -> Unit) {
    val statusBar = WindowInsets.statusBars.getTop(LocalDensity.current)
    Column(
        Modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(Wy.Banner)
            .logRings(statusBar)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp + Overlap),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            mark()
            LanguageTabs(Modifier.width(150.dp), height = 40.dp, fontSize = 13)
        }
        if (promise != null) {
            Text(promise, Modifier.widthIn(max = 300.dp), style = ts(24, 800, Color.White, lineHeight = 1.25.em))
            StockSample()
        }
    }
}

/** The WoodYard mark and name on green. */
@Composable
internal fun Brand(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        WyLogo(40.dp)
        Text("WoodYard", style = ts(20, 800, Color.White), maxLines = 1)
    }
}

/** What Home looks like with a few records in it. */
@Composable
private fun StockSample() {
    val shape = rounded(20)
    Row(
        Modifier
            .fillMaxWidth()
            .boxShadow(shape, 12.dp, 32.dp, Wy.PanelShadow)
            .background(Wy.Card, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconCircle(WyIcons.Warehouse, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text("Total sawdust in stock", style = ts(12, 400, Wy.Muted), maxLines = 1)
            Text("2,450 ${tr("munn")}", style = ts(20, 700), maxLines = 1)
        }
        Text(
            "3 ${tr("warehouses")}",
            Modifier.background(Wy.Primary100, Pill).padding(horizontal = 10.dp, vertical = 4.dp),
            style = ts(12, 700, Wy.Primary700), maxLines = 1,
        )
    }
}

/** Rings of a cut log, half outside the corner. */
private fun Modifier.logRings(statusBar: Int) = drawBehind {
    val x = if (layoutDirection == LayoutDirection.Rtl) 60.dp.toPx() else size.width - 60.dp.toPx()
    val center = Offset(x, statusBar + 60.dp.toPx())
    listOf(51, 99, 147, 194).forEach { drawCircle(Color.White.copy(alpha = .08f), it.dp.toPx(), center, style = Stroke(16.dp.toPx())) }
    drawCircle(Color.White.copy(alpha = .1f), 16.dp.toPx(), center)
}

/** Moves the content up over what is above it, and takes that much less room. */
private fun Modifier.pullUp(by: Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val up = by.roundToPx()
    layout(placeable.width, placeable.height - up) { placeable.place(0, -up) }
}

/** The clock and battery are white over the green top, also in light mode. */
@Composable
private fun LightStatusIcons() {
    DisposableEffect(Unit) {
        AppTheme.greenTops++
        onDispose { AppTheme.greenTops-- }
    }
}
