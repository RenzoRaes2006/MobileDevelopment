package be.ap.laatsteronde.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import android.content.res.Configuration
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.ui.components.FavoriteHeart
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.components.DashedDivider
import be.ap.laatsteronde.ui.components.PackagePhoto
import be.ap.laatsteronde.ui.map.MapPin
import be.ap.laatsteronde.ui.map.MarkerMap
import be.ap.laatsteronde.ui.merchant.labelRes
import be.ap.laatsteronde.ui.theme.CardBorder
import be.ap.laatsteronde.ui.theme.CarrotLight
import be.ap.laatsteronde.ui.theme.OSMTheme

/**
 * The detail of one package (K7, Figma "6 - Pakketdetail"). It uses the same realtime list as Ontdekken
 * and the map ([CustomerPackagesViewModel]), so it needs no extra read: when the package is sold out, taken
 * offline or its pick-up window ends while the customer looks at it, the screen says it is no longer available.
 * At the bottom the customer chooses a number and reserves (K8). The heart of the shop (K12) is at the top right.
 */
@Composable
fun PackageDetailScreen(
    packageId: String,
    viewModel: CustomerPackagesViewModel,
    reserveViewModel: ReserveViewModel,
    onReserved: (String) -> Unit,
    onBack: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: (Shop) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reserveState by reserveViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(reserveState.reservedId) {
        reserveState.reservedId?.let {
            reserveViewModel.onTicketShown()
            onReserved(it)
        }
    }

    // Make sure the list is listening (for example after the app was killed in the background). This screen
    // does not stop it: Ontdekken starts and stops it, and stopping here as well could stop it for Ontdekken
    // when the customer goes back.
    LifecycleResumeEffect(viewModel) {
        viewModel.startListening()
        onPauseOrDispose { }
    }

    val offer = state.offerWithId(packageId)
    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            PackageDetailContent(
                offer = offer,
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
                onBack = onBack,
                isFavorite = isFavorite,
                onToggleFavorite = onToggleFavorite
            )
        }
        if (offer != null) {
            ReserveBar(
                offer = offer,
                state = reserveState,
                onQuantityChange = { reserveViewModel.onQuantityChange(it, offer.pack.details.quantity) },
                onReserve = { reserveViewModel.onReserve(offer) }
            )
        }
    }
}

/** The stateless part of the screen: [offer] is null while loading or when the package is no longer available. */
@Composable
private fun PackageDetailContent(
    offer: PackageOffer?,
    isLoading: Boolean,
    errorMessage: Int?,
    onBack: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: (Shop) -> Unit = {}
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            offer != null -> PackageDetailBody(offer)
            isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            else -> NotAvailable(errorMessage = errorMessage, onBack = onBack, modifier = Modifier.align(Alignment.Center))
        }

        // The heart of the shop stays at the top right, as round as the back button (K12).
        if (offer != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(12.dp)
                    .size(48.dp)
            ) {
                FavoriteHeart(
                    isFavorite = isFavorite,
                    shopName = offer.shop.details.name,
                    onToggle = { onToggleFavorite(offer.shop) }
                )
            }
        }

        // The round back button stays at the top left, also on top of the photo.
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier
                .safeDrawingPadding()
                .padding(12.dp)
                .size(48.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.package_detail_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** The photo at the top, the card with the price over it, and below it what is in it and where to pick it up. */
@Composable
private fun PackageDetailBody(offer: PackageOffer) {
    val details = offer.pack.details
    val shop = offer.shop.details
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        PackagePhoto(
            photoBase64 = details.photoBase64,
            contentDescription = stringResource(R.string.package_photo_of, details.title),
            cornerRadius = 0.dp,
            iconSize = 40.dp,
            modifier = Modifier
                .fillMaxWidth()
                // A lower photo in landscape, so the price card is in view without scrolling far.
                .height(if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 150.dp else 260.dp)
        )

        // The card lies a little over the photo, as in the Figma.
        PriceCard(offer, modifier = Modifier.offset(y = (-48).dp).padding(horizontal = 16.dp))

        Column(
            modifier = Modifier
                .offset(y = (-24).dp)
                .padding(horizontal = 16.dp)
        ) {
            SectionTitle(stringResource(R.string.package_detail_contents))
            Text(
                text = details.description.ifBlank { stringResource(R.string.package_detail_no_description) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            SectionTitle(stringResource(R.string.package_detail_where), modifier = Modifier.padding(top = 24.dp))
            Text(
                text = stringResource(
                    R.string.package_detail_address,
                    listOf(shop.street, shop.houseNumber).filter { it.isNotBlank() }.joinToString(" "),
                    shop.postcode,
                    shop.municipality,
                    formatDistance(offer.distanceMeters)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // A small map with the shop; it only shows (no tap to choose a place).
            val mapShape = RoundedCornerShape(16.dp)
            MarkerMap(
                position = null,
                centerOn = shop.location,
                markerIcon = R.drawable.marker_shop_pin,
                pins = listOf(MapPin(offer.shop.ownerId, shop.location, formatPriceShort(details.priceCents))),
                selectedPinId = offer.shop.ownerId,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(mapShape)
                    .border(1.dp, CardBorder, mapShape)
            )
        }
    }
}

/** The white card (Figma): shop and category, "Nog X over", the title, the pick-up window and the price. */
@Composable
private fun PriceCard(offer: PackageOffer, modifier: Modifier = Modifier) {
    val details = offer.pack.details
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, CardBorder, shape)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        R.string.package_detail_shop_line,
                        offer.shop.details.name,
                        stringResource(offer.shop.details.category.labelRes())
                    ),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.customer_package_left, details.quantity),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .background(CarrotLight, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Text(
                text = details.title,
                // headlineMedium has the title font (Fredoka) of the theme; smaller here, as in the Figma.
                style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                text = stringResource(R.string.customer_package_window, details.pickupFrom, details.pickupTo),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        DashedDivider(modifier = Modifier.padding(horizontal = 14.dp))
        PriceWithDiscount(
            priceCents = details.priceCents,
            originalPriceCents = details.originalPriceCents,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier.padding(bottom = 6.dp)
    )
}

/** The package is gone: sold out, taken offline or its pick-up window is over (or the list could not be read). */
@Composable
private fun NotAvailable(errorMessage: Int?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.padding(32.dp)
    ) {
        if (errorMessage != null) {
            FieldError(errorMessage)
        } else {
            Text(
                text = stringResource(R.string.package_detail_gone),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        OutlinedButton(onClick = onBack) {
            Text(stringResource(R.string.package_detail_back_to_list))
        }
    }
}

// The preview shows the "no longer available" state, so no MapView is created in the preview.
@Preview(showBackground = true, widthDp = 390, heightDp = 600)
@Composable
private fun PackageDetailGonePreview() {
    OSMTheme(darkTheme = false) {
        PackageDetailContent(offer = null, isLoading = false, errorMessage = null, onBack = {})
    }
}
