package be.ap.laatsteronde.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.ap.laatsteronde.R

/**
 * The heart of a shop (K12, Figma "Pakketkaart"): filled when the shop is a favorite, an outline when it is not.
 * It is a toggle button of 48 dp, so it is easy to tap and TalkBack says what a tap does.
 */
@Composable
fun FavoriteHeart(
    isFavorite: Boolean,
    shopName: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val description = stringResource(if (isFavorite) R.string.favorite_remove else R.string.favorite_add, shopName)
    IconToggleButton(
        checked = isFavorite,
        onCheckedChange = { onToggle() },
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Icon(
            painter = painterResource(if (isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart),
            contentDescription = null,
            tint = if (isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}
