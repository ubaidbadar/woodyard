package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.woodyard.navigation.LocalRouter
import app.woodyard.navigation.Route
import app.woodyard.ui.components.ButtonSize
import app.woodyard.ui.components.Card
import app.woodyard.ui.components.Notice
import app.woodyard.ui.components.NoticeKind
import app.woodyard.ui.components.OutlineButton
import app.woodyard.ui.components.PrimaryButton
import app.woodyard.ui.components.SaveBar
import app.woodyard.ui.components.Screen
import app.woodyard.ui.components.StepHeader
import app.woodyard.ui.components.Switch
import app.woodyard.ui.components.TopBar
import app.woodyard.ui.components.card
import app.woodyard.ui.components.rounded
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.ts
import androidx.compose.foundation.layout.padding

/** Step 2 of 2: show the recovery code once. Continue only after "I saved my recovery code". */
@Composable
fun RecoveryCodeScreen(code: String, afterSignUp: Boolean = true) {
    val router = LocalRouter.current
    var saved by remember { mutableStateOf(false) }
    Screen(
        top = {
            TopBar("Save your code")
            if (afterSignUp) StepHeader(2, 2, "Recovery code", barHeight = 6.dp)
        },
        spacing = 16.dp,
        bottom = {
            SaveBar(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp)) {
                PrimaryButton(
                    if (afterSignUp) "Continue" else "Done",
                    { if (afterSignUp) router.reset(Route.SetUpBusiness) else router.back() },
                    Modifier.weight(1f), ButtonSize.Block, enabled = saved,
                )
            }
        },
    ) {
        Lead("If you forget your password, this code lets you make a new one. We do not send SMS or email, so keep it safe.")
        CodeCard(code)
        Notice(
            "Keep it where only you can see it.",
            "Take a screenshot or write it in a notebook. If you lose it, make a new one in Account.",
            NoticeKind.Warning,
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).card(rounded(14)).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Switch(saved, { saved = it })
            Text("I saved my recovery code", style = ts(15, 600))
        }
    }
}

/** The code in a big monospace line with Copy and Share buttons. Used again on Account. */
@Composable
fun CodeCard(code: String, label: String = "Your recovery code") {
    val clipboard = LocalClipboardManager.current
    Card(padding = PaddingValues(18.dp), spacing = 12.dp) {
        Text(label, Modifier.align(Alignment.CenterHorizontally), style = ts(13, 600, Wy.Muted))
        Text(
            code,
            Modifier.align(Alignment.CenterHorizontally),
            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.06.em, color = Wy.Text),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Copy", { clipboard.setText(AnnotatedString(code)) }, Modifier.weight(1f), height = 44.dp, padding = 8.dp, fontSize = 14)
            OutlineButton("Share on WhatsApp", { clipboard.setText(AnnotatedString(code)) }, Modifier.weight(1f), height = 44.dp, padding = 8.dp, fontSize = 14)
        }
    }
}
