package app.woodyard.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.press
import app.woodyard.ui.components.softShadow
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIconPath
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts

/** Locks only this phone. The typed digits never leave this screen. */
@Composable
fun PinLockScreen(onUnlock: () -> Unit = {}) {
    val router = LocalRouter.current
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(pin) { if (pin.length == 4) { onUnlock(); router.reset(Route.Home) } }

    Column(
        Modifier.fillMaxSize().background(Wy.Page).statusBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
    ) {
        WyLogo(72.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("WoodYard", style = ts(24, 800))
            Text("Enter your 4 digit PIN", Modifier.padding(top = 4.dp), style = ts(14, 400, Wy.Muted))
        }
        PinDots(pin.length)
        Keypad(onDigit = { if (pin.length < 4) pin += it }, onDelete = { pin = pin.dropLast(1) }, onFingerprint = { pin = "0000" })
        LinkText("Forgot PIN?", { router.reset(Route.Login) }, weight = 600)
    }
}

@Composable
private fun PinDots(filled: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(4) { i ->
            Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < filled) Wy.Primary else Color.Transparent).border(2.dp, Wy.Primary, CircleShape))
        }
    }
}

@Composable
private fun Keypad(onDigit: (String) -> Unit, onDelete: () -> Unit, onFingerprint: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { row.forEach { d -> DigitKey(d.toString(), onDigit) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconKey(WyIcons.Fingerprint, "Fingerprint", Wy.Primary700, 34, onFingerprint)
            DigitKey("0", onDigit)
            IconKey(WyIcons.Backspace, "Delete", Wy.Label, 28, onDelete)
        }
    }
}

@Composable
private fun DigitKey(d: String, onDigit: (String) -> Unit) {
    Box(
        Modifier.size(76.dp).softShadow(CircleShape).clip(CircleShape).background(Color.White).press { onDigit(d) },
        contentAlignment = Alignment.Center,
    ) { Text(d, style = ts(28, 700)) }
}

@Composable
private fun IconKey(icon: WyIconPath, label: String, color: Color, size: Int, onClick: () -> Unit) {
    Box(
        Modifier.size(76.dp).clip(CircleShape).press(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { WyIcon(icon, size.dp, color) }
}
