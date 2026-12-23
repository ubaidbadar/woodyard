package app.woodyard.ui.components

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.compositionLocalOf
import app.woodyard.ui.theme.WyMotion
import app.woodyard.ui.theme.WySize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.woodyard.app.Access
import app.woodyard.app.LocalAccess
import app.woodyard.app.tr
import app.woodyard.data.model.Permission
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType

/** Main navigation. People, warehouses, workshops and other destinations are grouped under More. */
enum class MainTab(val label: String, val icon: WyIconPath, val route: Route) {
    Home("Home", WyIcons.Home, Route.Home),
    Reports("Reports", WyIcons.Chart, Route.Reports),
    More("More", WyIcons.Menu, Route.More),
}

/** The tabs this login gets: Reports only for someone who may see the business's money. */
fun mainTabs(access: Access): List<MainTab> = MainTab.entries.filter {
    it != MainTab.Reports || access.can(Permission.SeeProfit) || access.can(Permission.SeeMoneyTotals)
}

private val BarPadding = 8.dp

/** Room the floating bar covers at the bottom of the current screen; 0 where there is no bar. Scrolling bodies add it
 *  inside their scroll, so content passes behind the bar and the last row can still be scrolled clear of it. */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/** Height of [BottomNav], including the phone's own navigation area below it. */
@Composable
fun bottomBarSpace(): Dp =
    WySize.Navigation + BarPadding * 2 + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Shared floating capsule: selected item has icon and text, others are icons with accessible labels. */
@Composable
fun BottomNav(current: MainTab, modifier: Modifier = Modifier) {
    val router = LocalRouter.current
    Row(
        modifier
            .fillMaxWidth()
            .testTag("bottom-bar")
            .navigationBarsPadding()
            .padding(horizontal = WySize.Gutter, vertical = BarPadding),
        horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabStrip(current, Modifier.weight(1f))
        PlusButton { if (router.sheet == null) router.push(Route.NewEntry) }
    }
}

/** Read widths during measurement. The bar, its shadow and the add button stay out of the animation. */
@Composable
private fun TabStrip(current: MainTab, modifier: Modifier) {
    val router = LocalRouter.current
    val tabs = mainTabs(LocalAccess.current)
    val selectedIndex = tabs.indexOf(current).coerceAtLeast(0)
    val position = animateFloatAsState(selectedIndex.toFloat(), tween(WyMotion.Tab), label = "tab position")
    Layout(
        modifier = modifier.height(WySize.Navigation).softShadow(Pill).clip(Pill).background(Wy.Card).padding(6.dp),
        content = {
            Box(Modifier.background(Wy.Banner, Pill))
            tabs.forEachIndexed { index, tab ->
                NavItem(tab, index, tab == current, position) {
                    if (router.current != tab.route) router.reset(tab.route)
                }
            }
        },
    ) { children, constraints ->
        val height = constraints.maxHeight
        val gap = 2.dp.roundToPx()
        val available = (constraints.maxWidth - gap * tabs.lastIndex).coerceAtLeast(0)
        val minTarget = 48.dp.roundToPx().coerceAtMost(available / tabs.size)
        val preferred = (available / (tabs.size + 0.8f)).roundToInt()
        val narrow = (preferred - (fontScale - 1f).coerceAtLeast(0f) * 24.dp.toPx()).roundToInt()
            .coerceAtLeast(maxOf(minTarget, available / (tabs.size + 1)))
        val wide = available - narrow * tabs.lastIndex
        val indicator = children.first().measure(Constraints.fixed(wide, height))
        // Divide the extra width between neighbours. Rounding cumulative boundaries keeps
        // the total constant even when a second tap interrupts an unfinished transition.
        val offset = position.value
        val items = tabs.indices.map { index ->
            val start = (index - offset).coerceIn(0f, 1f)
            val end = (index + 1 - offset).coerceIn(0f, 1f)
            val width = narrow + ((wide - narrow) * end).roundToInt() - ((wide - narrow) * start).roundToInt()
            children[index + 1].measure(Constraints.fixed(width, height))
        }
        layout(constraints.maxWidth, height) {
            indicator.placeRelative(((narrow + gap) * offset).roundToInt(), 0)
            var x = 0
            items.forEach { item ->
                item.placeRelative(x, 0)
                x += item.width + gap
            }
        }
    }
}

@Composable
private fun NavItem(tab: MainTab, index: Int, active: Boolean, position: State<Float>, onClick: () -> Unit) {
    val label = tr(tab.label)
    // How far the name is out. Only the tab left and the tab chosen move, so passing over a tab shows nothing of it.
    val open = animateFloatAsState(if (active) 1f else 0f, tween(WyMotion.Tab), label = "tab label")
    Layout(
        modifier = Modifier.clip(Pill).press(onClick = onClick).semantics {
            selected = active
            role = androidx.compose.ui.semantics.Role.Tab
            contentDescription = label
        },
        content = {
            TabIcon(tab, index, position)
            Text(
                tab.label,
                Modifier.clearAndSetSemantics {}.drawWithContent {
                    // Slides out from the icon's side.
                    val shown = size.width * open.value
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width - shown else 0f
                    clipRect(left, -size.height, left + shown, size.height * 2) { this@drawWithContent.drawContent() }
                },
                style = WyType.Section.copy(color = Wy.OnBanner), maxLines = 1, softWrap = false,
            )
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val icon = children[0].measure(Constraints(maxWidth = width, maxHeight = height))
        val gap = if (fontScale > 1f) 4.dp.roundToPx() else 6.dp.roundToPx()
        val room = (width - icon.width - gap - 6.dp.roundToPx()).coerceAtLeast(0)
        // Measure once at the requested font size. Fit the complete word when space is tight,
        // including Nastaliq at larger font settings, without reducing the tab touch target.
        val labelText = children[1].measure(Constraints())
        val scale = minOf(1f, room.toFloat() / labelText.width.coerceAtLeast(1),
            height.toFloat() / labelText.height.coerceAtLeast(1))
        val visibleWidth = (labelText.width * scale).roundToInt()
        val reveal = open.value
        val iconX = ((width - icon.width - reveal * (gap + visibleWidth)) / 2f).roundToInt()
        layout(width, height) {
            icon.placeRelative(iconX, (height - icon.height) / 2)
            if (reveal > 0f) {
                val labelX = iconX + icon.width + gap + (visibleWidth - labelText.width) / 2
                labelText.placeRelativeWithLayer(labelX, (height - labelText.height) / 2) {
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, index: Int, position: State<Float>) {
    val coverage = ((0.56f - abs(position.value - index)) * 8f).coerceIn(0f, 1f)
    WyIcon(tab.icon, 24.dp, lerp(Wy.Nav, Wy.OnBanner, coverage), 2f)
}

/** Separate circular add action, aligned to the navigation capsule. */
@Composable
private fun PlusButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(WySize.Navigation)
            .softShadow(CircleShape)
            .clip(CircleShape)
            .background(Wy.Primary)
            .press(onClick = onClick)
            .semantics { contentDescription = tr("New entry"); role = androidx.compose.ui.semantics.Role.Button },
        contentAlignment = Alignment.Center,
    ) { WyIcon(WyIcons.Plus, 30.dp, Color.White, 2.8f) }
}

/** The root app owns the one persistent bar; forms and onboarding never render one. */
fun mainTabForRoute(screen: Route, root: Route, homeReady: Boolean): MainTab? = when (screen) {
    Route.Home -> MainTab.Home.takeIf { homeReady }
    Route.Reports -> MainTab.Reports
    Route.More, Route.People, Route.Warehouses, Route.Workshops, is Route.WarehouseDetail, is Route.WorkshopDetail -> MainTab.More
    Route.Settings -> MainTab.More.takeIf { root == Route.More }
    // The day book opens from More or from Home; the bar keeps showing where it came from.
    Route.DayBook -> if (root == Route.More) MainTab.More else MainTab.Home.takeIf { homeReady }
    else -> null
}

/** Header of a main tab: 22 px title (or the logo on Home) and icon buttons on the right. */
@Composable
fun TabHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(WySize.Header).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = WyType.TabTitle)
        actions()
    }
}

/** Frame of a main tab: header and scrolling body. Navigation lives outside route transitions. */
@Composable
fun TabScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Wy.Page).statusBarsPadding()) {
        header()
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp + LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(WySize.SectionGap),
            content = content,
        )
    }
}
