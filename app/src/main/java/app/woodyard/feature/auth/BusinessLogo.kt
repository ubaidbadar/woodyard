package app.woodyard.feature.auth

import app.woodyard.ui.theme.WySize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.woodyard.app.useAuth
import app.woodyard.data.model.Business
import app.woodyard.feature.common.PhotoImage
import app.woodyard.ui.components.Text
import app.woodyard.ui.icons.WyLogo
import app.woodyard.ui.theme.Wy
import app.woodyard.ui.theme.WyType
import app.woodyard.util.Fmt

/** A business's round logo, or WoodYard's until one is uploaded. Works for businesses other than the open one. */
@Composable
internal fun BusinessAvatar(business: Business, size: Dp = 40.dp) {
    val id = business.logoPhotoId
    if (id == null) {
        WyLogo(size, Modifier.clip(CircleShape))
        return
    }
    val auth = useAuth()
    PhotoImage(id, Modifier.size(size), CircleShape,
        cacheKey = business.id, remote = { auth.businessLogo(business.id, it) }) {
        Text(Fmt.initials(business.name), style = WyType.BodyStrong)
    }
}

/** The open business's logo and name at the top of Home, with [under] below the name. */
@Composable
internal fun BusinessTitle(modifier: Modifier = Modifier, color: Color = Wy.Text, /** After the name, such as the arrow of a menu. */ after: @Composable () -> Unit = {}, under: @Composable () -> Unit = {}) {
    val business = useAuth().business.collectAsState().value
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(WySize.LabelGap), verticalAlignment = Alignment.CenterVertically) {
        if (business != null) {
            BusinessAvatar(business, 36.dp)
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(business.name, Modifier.weight(1f, fill = false), style = WyType.TopBar.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    after()
                }
                under()
            }
        }
    }
}
