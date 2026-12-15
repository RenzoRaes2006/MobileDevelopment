package be.ap.laatsteronde.ui.merchant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.ap.laatsteronde.R
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.customer.PickupCodeText
import be.ap.laatsteronde.ui.theme.CardBorder

/**
 * The reservations of one package (Figma "11b"): the pick-up codes and how many each is for, realtime.
 * No names of customers. Marking as collected (H6) and changing the package (H7) come later.
 */
@Composable
fun PackageReservationsScreen(packageId: String, viewModel: TodayViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // "Vandaag" stops listening when this screen opens, so start again here.
    LifecycleResumeEffect(viewModel) {
        viewModel.startListening()
        onPauseOrDispose { }
    }

    val item = state.packages.firstOrNull { it.id == packageId }
    val reservations = state.reservationsOf(packageId)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), contentDescription = stringResource(R.string.package_detail_back))
        }
        if (item != null) {
            val details = item.details
            val reserved = state.reservedCount(packageId)
            Text(details.title, style = MaterialTheme.typography.headlineMedium)
            Text(
                text = stringResource(
                    R.string.reservations_header,
                    stringResource(R.string.customer_package_window, details.pickupFrom, details.pickupTo),
                    stringResource(R.string.today_reserved, reserved, details.quantity + reserved)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.errorMessage?.let { FieldError(it) }
        Text(stringResource(R.string.reservations_title), style = MaterialTheme.typography.titleLarge)
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (state.showsNoReservationsYet(packageId)) {
            Text(
                text = stringResource(R.string.reservations_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val shape = RoundedCornerShape(16.dp)
        reservations.forEach { reservation ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, shape)
                    .border(1.dp, CardBorder, shape)
                    .padding(16.dp)
            ) {
                PickupCodeText(reservation.pickupCode, color = MaterialTheme.colorScheme.onSurface, fontSize = 22)
                Text(
                    text = pluralStringResource(R.plurals.package_count, reservation.quantity, reservation.quantity),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
