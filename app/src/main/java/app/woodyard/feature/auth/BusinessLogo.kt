package app.woodyard.feature.auth

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.model.Business
import app.woodyard.feature.common.PhotoImage
import app.woodyard.ui.components.Avatar
import app.woodyard.ui.components.Text
import app.woodyard.ui.theme.Tones
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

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
