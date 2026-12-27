package be.ap.laatsteronde.ui.customer

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import be.ap.laatsteronde.R
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.merchant.formatCents

/** The bottom of the package detail (Figma "6 - Pakketdetail"): the number, the total and "Reserveer". */
@Composable
fun ReserveBar(
    offer: PackageOffer,
    state: ReserveUiState,
    onQuantityChange: (Int) -> Unit,
    onReserve: () -> Unit
) {
    val left = offer.pack.details.quantity
    // Somebody else can reserve while this screen is open: never show more than is left.
    val quantity = state.quantity.coerceAtMost(left)
    // On a low screen (landscape) the bar would take almost half of it: total, number and button then share one row.
    val compact = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Surface(shadowElevation = 8.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (compact) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.errorMessage?.let { FieldError(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reserve_total_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatCents(offer.pack.details.priceCents * quantity),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                StepButton("−", R.string.reserve_less, enabled = quantity > 1) { onQuantityChange(quantity - 1) }
                val quantityText = stringResource(R.string.reserve_quantity_description, quantity)
                Text(
                    text = quantity.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .semantics { contentDescription = quantityText }
                )
                StepButton("+", R.string.reserve_more, enabled = quantity < left) { onQuantityChange(quantity + 1) }
                if (compact) {
                    ReserveButton(state.isSaving, onReserve, Modifier.padding(start = 16.dp).weight(1.5f))
                }
            }
            if (!compact) ReserveButton(state.isSaving, onReserve, Modifier.fillMaxWidth())
        }
    }
}

/** The button "Reserveer", with a spinner while the reservation is made. */
@Composable
private fun ReserveButton(isSaving: Boolean, onReserve: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onReserve,
        enabled = !isSaving,
        modifier = modifier.heightIn(min = 56.dp)
    ) {
        if (isSaving) CircularProgressIndicator(modifier = Modifier.size(24.dp))
        else Text(stringResource(R.string.reserve_button))
    }
}

/** A round - or + button of 48 dp; a screen reader reads what it does instead of the sign. */
@Composable
private fun StepButton(sign: String, @StringRes description: Int, enabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(description)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.size(48.dp).semantics { contentDescription = text }
    ) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}
