package app.woodyard.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.model.Business
import app.woodyard.feature.common.PhotoImage
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.FieldError
import app.woodyard.ui.components.FieldLabel
import app.woodyard.ui.components.LinkText
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyIcon
import app.woodyard.ui.icons.WyIcons
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WySize
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** A logo is optional; replacement and removal stay available until the form is submitted. */
@Composable
internal fun BusinessLogoField(
    id: String?,
    busy: Boolean,
    enabled: Boolean,
    error: String?,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel("Business logo (optional)")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(WySize.SectionGap),
            verticalAlignment = Alignment.CenterVertically) {
            PhotoImage(id, Modifier.size(64.dp).testTag("business-logo-preview"),
                contentScale = ContentScale.Fit) {
                WyIcon(WyIcons.Factory, 28.dp, Wy.Icon)
            }
            Column(Modifier.weight(1f)) {
                if (busy) Text("Preparing logo…", style = WyType.BodyMuted)
                else {
                    LinkText(if (id == null) "Upload logo" else "Change logo", onPick,
                        modifier = Modifier.align(Alignment.Start), enabled = enabled)
                    if (id != null) LinkText("Remove logo", onRemove, modifier = Modifier.align(Alignment.Start),
                        color = Wy.MoneyOut, enabled = enabled)
                }
            }
        }
        error?.let { FieldError(it) }
    }
}

/** The business chooser can load a logo for a workspace other than the one currently open. */
@Composable
internal fun BusinessAvatar(business: Business) {
    val id = business.logoPhotoId
    if (id == null) {
        Avatar(Fmt.initials(business.name), Tones.Green, 48.dp)
        return
    }
    val auth = useAuth()
    PhotoImage(id, Modifier.size(48.dp), contentScale = ContentScale.Fit,
        cacheKey = business.id, remote = { auth.businessLogo(business.id, it) }) {
        Text(Fmt.initials(business.name), style = WyType.BodyStrong)
    }
}
