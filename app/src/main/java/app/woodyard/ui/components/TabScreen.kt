package app.woodyard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import app.woodyard.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** The four main tabs (Reports opens from the chart button on Home), left to right, with the raised + in the middle. */
enum class MainTab(val label: String, val icon: WyIconPath, val route: Route) {
    Home("Home", WyIcons.Home, Route.Home),
    Warehouses("Warehouses", WyIcons.Warehouse, Route.Warehouses),
    Workshops("Workshops", WyIcons.Factory, Route.Workshops),
    People("People", WyIcons.People, Route.People),
}

/** Full-width solid white bottom bar. Active tab = soft light green block. */
@Composable
fun BottomNav(current: MainTab, modifier: Modifier = Modifier, labels: (MainTab) -> String = { it.label }) {
    val router = LocalRouter.current
    NavBar(modifier) {
        MainTab.entries.forEachIndexed { i, tab ->
            if (i == 2) PlusButton { router.push(Route.NewEntry) }
            NavItem(tab.icon, labels(tab), tab == current) { if (tab != current) router.reset(tab.route) }
        }
    }
}

/** The white bar itself; fill it with [NavItem]s and a [PlusButton]. */
@Composable
fun NavBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Wy.Card)
            .topBorder()
            .navigationBarsPadding()
            .height(76.dp)
            .padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun RowScope.NavItem(icon: WyIconPath, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .weight(1f)
            .height(56.dp)
            .clip(rounded(16))
            .background(if (active) Wy.Primary100 else Color.Transparent)
            .press(onClick = onClick)
            .semantics { selected = active },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        val color = if (active) Wy.Primary800 else Wy.Nav
        WyIcon(icon, 24.dp, color, if (active) 2.2f else 2f)
        Text(label, style = ts(13, if (active) 800 else 600, color).copy(letterSpacing = (-0.3).sp), softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
    }
}

/** Raised green + that opens New entry. */
@Composable
fun PlusButton(onClick: () -> Unit) {
    Box(
        Modifier
            .offset(y = (-15).dp)
            .size(60.dp)
            .boxShadow(CircleShape, 2.dp, 6.dp, Color(0x2E101828))
            .clip(CircleShape)
            .background(Wy.Primary)
            .border(4.dp, Wy.Card, CircleShape)
            .press(onClick = onClick)
            .semantics { contentDescription = "New entry" },
        contentAlignment = Alignment.Center,
    ) { WyIcon(WyIcons.Plus, 26.dp, Color.White, 2.8f) }
}

/** Header of a main tab: 22 px title (or the logo on Home) and icon buttons on the right. */
@Composable
fun TabHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(60.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = WyType.TabTitle)
        actions()
    }
}

/** Frame of a main tab: header, scrolling body (16 px sides, 12 px gaps) and the bottom bar. */
@Composable
fun TabScreen(
    tab: MainTab,
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navLabels: (MainTab) -> String = { it.label },
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxSize().background(Wy.Page).statusBarsPadding()) {
        header()
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
        BottomNav(tab, labels = navLabels)
    }
}
