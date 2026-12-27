package be.ap.laatsteronde.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.local.FavoriteShop
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.components.FavoriteHeart
import be.ap.laatsteronde.ui.merchant.labelRes
import be.ap.laatsteronde.ui.theme.CardBorder

/**
 * The tab Favorieten (K12): the shops the customer marked with the heart. The shops come from Room, so the tab works
 * without internet. When a favorite shop has packages now ([liveShops], the realtime list), the card says how many
 * and a tap opens the nearest one; otherwise it says that there are none today. A tap on the heart removes the favorite.
 */
@Composable
fun FavoritesScreen(
    state: FavoritesUiState,
    liveShops: List<ShopOffers>,
    onOpenPackage: (String) -> Unit,
    onRemove: (String) -> Unit,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(end = 60.dp)) {
                Text(
                    text = stringResource(R.string.customer_favorites_kicker),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.customer_tab_favorites),
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            ProfileMenuButton(onLogout = onLogout, modifier = Modifier.align(Alignment.TopEnd))
        }

        state.errorMessage?.let { FieldError(it) }

        when {
            state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            state.favorites.isEmpty() -> Text(
                text = stringResource(R.string.customer_favorites_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> state.favorites.forEach { favorite ->
                FavoriteCard(
                    favorite = favorite,
                    live = liveShops.firstOrNull { it.shop.ownerId == favorite.shopId },
                    onOpenPackage = onOpenPackage,
                    onRemove = { onRemove(favorite.shopId) }
                )
            }
        }
    }
}

/** One favorite shop: the live data of the shop when we have it, the saved copy when we do not. */
@Composable
private fun FavoriteCard(
    favorite: FavoriteShop,
    live: ShopOffers?,
    onOpenPackage: (String) -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val details = live?.shop?.details
    val name = details?.name ?: favorite.name
    val category = details?.category ?: ShopCategory.entries.firstOrNull { it.firestoreValue == favorite.category }
    val street = listOf(details?.street ?: favorite.street, details?.houseNumber ?: favorite.houseNumber)
        .filter { it.isNotBlank() }.joinToString(" ")
    val place = listOf(details?.postcode ?: favorite.postcode, details?.municipality ?: favorite.municipality)
        .filter { it.isNotBlank() }.joinToString(" ")
    val nearest = live?.offers?.firstOrNull()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, CardBorder, shape)
            .then(
                if (nearest != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.package_detail_open),
                        onClick = { onOpenPackage(nearest.pack.id) }
                    )
                } else {
                    Modifier
                }
            )
            .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = listOfNotNull(category?.let { stringResource(it.labelRes()) }, street, place)
                .filter { it.isNotBlank() }.joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Text(
                text = if (live != null) {
                    pluralStringResource(R.plurals.customer_favorites_available, live.offers.size, live.offers.size)
                } else {
                    stringResource(R.string.customer_favorites_none_today)
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (live != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        FavoriteHeart(isFavorite = true, shopName = name, onToggle = onRemove)
    }
}
