package be.ap.laatsteronde.ui.merchant

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.customer.PickupCodeText
import be.ap.laatsteronde.ui.customer.orderLines
import be.ap.laatsteronde.ui.customer.formatOrderDate
import be.ap.laatsteronde.ui.theme.CardBorder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

/**
 * "Bestelling afhalen" (H6): the merchant types the pick-up code of a customer, or scans the QR code of the ticket,
 * sees what the order is and marks it as collected. All logic is in [PickupViewModel].
 */
@Composable
fun PickupScreen(viewModel: PickupViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // The scanner of ZXing asks for the permission of the camera itself and gives the text of the QR code, or null.
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(viewModel::onScanned)
    }
    val scanPrompt = stringResource(R.string.pickup_scan_prompt)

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
        Text(stringResource(R.string.pickup_kicker), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.pickup_title), style = MaterialTheme.typography.headlineMedium)

        val collected = state.collectedCount
        if (collected != null) {
            DoneCard(collected)
            Button(onClick = viewModel::reset, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.pickup_next))
            }
            return@Column
        }

        Text(stringResource(R.string.pickup_label_code), style = MaterialTheme.typography.labelLarge)
        FormTextField(
            value = state.code,
            onValueChange = viewModel::onCodeChange,
            label = stringResource(R.string.pickup_label_code),
            isError = state.errorMessage != null,
            enabled = !state.isChecking && !state.isConfirming,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { viewModel.check() })
        )
        Text(
            stringResource(R.string.pickup_hint_code),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.errorMessage?.let { FieldError(it) }

        Button(
            onClick = viewModel::check,
            enabled = state.canCheck,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            if (state.isChecking) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.pickup_check))
        }
        OutlinedButton(
            onClick = {
                scanLauncher.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt(scanPrompt)
                        .setBeepEnabled(false)
                        .setOrientationLocked(false) // the screen may turn, also in the scanner
                )
            },
            enabled = !state.isChecking && !state.isConfirming,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            Text(stringResource(R.string.pickup_scan))
        }

        when (val result = state.result) {
            null -> Unit
            is PickupResult.Ready -> ReadyCard(result.reservations, state.isConfirming, viewModel::confirm)
            PickupResult.NotFound -> Notice(R.string.pickup_not_found)
            PickupResult.AlreadyCollected -> Notice(R.string.pickup_already_collected)
            PickupResult.Cancelled -> Notice(R.string.pickup_cancelled)
            is PickupResult.NotYet -> Notice(R.string.pickup_not_yet, formatOrderDate(result.date))
        }
    }
}

/** The order as the merchant must hand it over, with the button to mark it as collected. */
@Composable
private fun ReadyCard(reservations: List<CachedReservation>, isConfirming: Boolean, onConfirm: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.pickup_ready_title), style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary)
        PickupCodeText(reservations.first().pickupCode, color = MaterialTheme.colorScheme.onSurface, fontSize = 24)
        // Packages of one order that were reserved one by one come as one line each (the same package: added up).
        orderLines(reservations).forEach { line ->
            Column {
                Text(line.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(
                        R.string.pickup_line,
                        pluralStringResource(R.plurals.package_count, line.quantity, line.quantity),
                        stringResource(R.string.customer_package_window, line.pickupFrom, line.pickupTo)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Button(
            onClick = onConfirm,
            enabled = !isConfirming,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        ) {
            if (isConfirming) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.pickup_confirm))
        }
    }
}

@Composable
private fun DoneCard(count: Int) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text = pluralStringResource(R.plurals.pickup_done, count, count),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, shape)
            .padding(16.dp)
    )
}

/** A message about the code that was looked up: not found, collected before, cancelled or not for today. */
@Composable
private fun Notice(message: Int, vararg args: Any) {
    val shape = RoundedCornerShape(16.dp)
    Text(
        text = stringResource(message, *args),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, CardBorder, shape)
            .padding(16.dp)
    )
}
