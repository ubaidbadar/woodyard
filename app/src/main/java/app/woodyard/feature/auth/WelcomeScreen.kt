package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.IconCircle
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.ui.theme.ts

/** The first page of someone new: what the app does, then Create account, Google or Log in. */
@Composable
fun WelcomeScreen() {
    val router = LocalRouter.current
    val oneTap = googleOneTap()
    AuthFrame("Welcome", "Free to use. Set up takes a few minutes.", promise = WELCOME_PROMISE) {
        Column(Modifier.padding(bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Point(WyIcons.Warehouse, "Every warehouse, every city", "See stock in munn and kg for each warehouse.")
            Point(WyIcons.Cash, "Advance and ledger for everyone", "Workshops, labourers, buyers and truck owners.")
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Create account", { router.push(Route.CreateAccount) }, Modifier.fillMaxWidth(), ButtonSize.Block)
            GoogleButton(Modifier.fillMaxWidth(), busy = oneTap)
            OutlineButton("I already have an account", { router.push(Route.Login) }, Modifier.fillMaxWidth(), color = Wy.Text, border = Wy.Border)
        }
    }
}

@Composable
private fun Point(icon: WyIconPath, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconCircle(icon, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(15, 700))
            Text(text, style = WyType.Muted)
        }
    }
}
