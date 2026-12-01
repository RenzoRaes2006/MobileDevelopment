package be.ap.laatsteronde.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.ui.components.PackagePhoto
import be.ap.laatsteronde.ui.merchant.formatCents
import be.ap.laatsteronde.ui.merchant.labelRes
import be.ap.laatsteronde.ui.theme.CardBorder
import be.ap.laatsteronde.ui.theme.CarrotOrange
import be.ap.laatsteronde.ui.theme.DeepGreen
import be.ap.laatsteronde.ui.theme.ForestGreen
import be.ap.laatsteronde.ui.theme.TextDark

/**
 * The filters on Ontdekken (K6, Figma "4 - Ontdekken"): "Alle", a distance (1, 5 or 10 km) and a kind of shop.
 * One distance and one kind can be chosen together; a second tap on a chosen filter turns it off again.
 * The row scrolls sideways when it does not fit.
 */
@Composable
fun FilterRow(
    maxKm: Int?,
    category: ShopCategory?,
    onMaxKmChange: (Int?) -> Unit,
    onCategoryChange: (ShopCategory?) -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.horizontalScroll(rememberScrollState())
    ) {
        FilterPill(
            text = stringResource(R.string.filter_all),
            selected = maxKm == null && category == null,
            onClick = onClearFilters
        )
        DISTANCE_FILTERS_KM.forEach { km ->
            FilterPill(
                text = stringResource(R.string.filter_max_km, km),
                selected = maxKm == km,
                onClick = { onMaxKmChange(if (maxKm == km) null else km) }
            )
        }
        ShopCategory.entries.forEach { kind ->
            FilterPill(
                text = stringResource(kind.labelRes()),
                selected = category == kind,
                onClick = { onCategoryChange(if (category == kind) null else kind) }
            )
        }
    }
}

/** One filter as a pill: dark when chosen, white with a thin border otherwise. At least 48 dp high to tap. */
@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    // This Surface marks itself as "selected" for TalkBack and is at least 48 dp high.
    Surface(
        selected = selected,
        onClick = onClick,
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, CardBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

/**
 * The row "Laatste ronde" (Figma "4 - Ontdekken"): green cards of the packages whose pick-up window closes
 * soonest, with how long they still have. A tap opens the detail. The row scrolls sideways.
 */
@Composable
fun LastRoundSection(
    offers: List<LastRoundOffer>,
    onOpenPackage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Text(text = stringResource(R.string.last_round_title), style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(R.string.last_round_sorted),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            offers.forEach { item ->
                LastRoundCard(item, onClick = { onOpenPackage(item.offer.pack.id) })
            }
        }
    }
}

/** One green card: the photo with "sluit over 25 min", and under it the shop, how many are left and the price. */
@Composable
private fun LastRoundCard(item: LastRoundOffer, onClick: () -> Unit) {
    val details = item.offer.pack.details
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .width(200.dp)
            .clip(shape)
            .background(ForestGreen)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.package_detail_open), onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(84.dp)) {
            PackagePhoto(
                photoBase64 = details.photoBase64,
                contentDescription = stringResource(R.string.package_photo_of, details.title),
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxWidth().height(84.dp)
            )
            // Dark text on the orange: white on this orange is too little contrast.
            Text(
                text = closesInText(item.minutesLeft),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextDark,
                modifier = Modifier
                    .padding(8.dp)
                    .background(CarrotOrange, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DeepGreen)
                .heightIn(min = 64.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = item.offer.shop.details.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.customer_package_left, details.quantity),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.surface
                )
                Text(
                    text = formatCents(details.priceCents),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.surface
                )
            }
        }
    }
}

private const val MINUTES_PER_HOUR = 60

/** "sluit over 25 min" under an hour, "sluit over 1 u 20 min" from an hour on. */
@Composable
private fun closesInText(minutesLeft: Int): String =
    if (minutesLeft < MINUTES_PER_HOUR) {
        stringResource(R.string.last_round_closes_minutes, minutesLeft)
    } else {
        stringResource(R.string.last_round_closes_hours, minutesLeft / MINUTES_PER_HOUR, minutesLeft % MINUTES_PER_HOUR)
    }
