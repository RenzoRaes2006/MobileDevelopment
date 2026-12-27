package be.ap.laatsteronde.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextDecoration
import be.ap.laatsteronde.ui.merchant.timeNowAsText
import be.ap.laatsteronde.ui.merchant.todayAsText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.ui.auth.FieldError
import be.ap.laatsteronde.ui.components.DashedDivider
import be.ap.laatsteronde.ui.components.OfflineBanner
import be.ap.laatsteronde.ui.theme.CardBorder
import be.ap.laatsteronde.ui.theme.ForestGreen

/** "Bestellingen" (K10, Figma "8 - Bestellingen"). Cancelling (K11) comes later. */
@Composable
fun OrdersScreen(viewModel: OrdersViewModel, onLogout: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                    text = stringResource(R.string.orders_kicker),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.customer_tab_orders),
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            ProfileMenuButton(onLogout = onLogout, modifier = Modifier.align(Alignment.TopEnd))
        }

        if (state.isOffline) {
            OfflineBanner(text = stringResource(R.string.orders_offline))
        }
        state.errorMessage?.let { FieldError(it) }
        state.cancelErrorMessage?.let { FieldError(it) }
        state.cancelling?.let { line ->
            CancelDialog(line, state.isCancelling, onConfirm = viewModel::confirmCancel, onDismiss = viewModel::dismissCancel)
        }

        when {
            state.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            state.active.isEmpty() && state.past.isEmpty() -> Text(
                text = stringResource(R.string.orders_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> {
                if (state.activeGroups.isNotEmpty()) {
                    Text(stringResource(R.string.orders_active), style = MaterialTheme.typography.titleLarge)
                    state.activeGroups.forEach { ActiveOrderCard(it, onCancel = viewModel::askCancel) }
                }
                if (state.past.isNotEmpty()) {
                    Text(stringResource(R.string.orders_past), style = MaterialTheme.typography.titleLarge)
                    state.visiblePast.forEach { PastOrderCard(it) }
                    if (state.hiddenPastCount > 0) {
                        OutlinedButton(
                            onClick = viewModel::showMorePast,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.orders_show_more, state.hiddenPastCount))
                        }
                    }
                }
            }
        }
    }
}

/** "Bestelling annuleren?": the customer has to confirm; the packages become available again (K11). */
@Composable
private fun CancelDialog(line: OrderLine, isCancelling: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.order_cancel_title)) },
        text = {
            Text(stringResource(R.string.order_cancel_message, stringResource(R.string.order_line_title, line.quantity, line.title)))
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !isCancelling) {
                if (isCancelling) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.order_cancel_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCancelling) { Text(stringResource(R.string.order_cancel_keep)) }
        }
    )
}

/**
 * The green ticket of an order that still has to be picked up, with the code. Packages that were reserved at the same
 * shop while the first was not collected are one order: one ticket with all the packages and one code.
 */
@Composable
private fun ActiveOrderCard(order: OrderGroup, onCancel: (OrderLine) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ForestGreen, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(
                R.string.orders_shop_line,
                order.storeName,
                pluralStringResource(R.plurals.package_count, order.totalQuantity, order.totalQuantity)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White
        )
        order.lines.forEach { line ->
            Text(
                text = if (order.lines.size > 1 || line.quantity > 1) {
                    stringResource(R.string.order_line_title, line.quantity, line.title)
                } else {
                    line.title
                },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = stringResource(R.string.customer_package_window, line.pickupFrom, line.pickupTo),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White
            )
            // K11: cancelling is possible until the window begins; after that the merchant counts on the package.
            if (canCancel(line, todayAsText(), timeNowAsText())) {
                TextButton(
                    onClick = { onCancel(line) },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.order_cancel), textDecoration = TextDecoration.Underline)
                }
            } else {
                Text(
                    text = stringResource(R.string.order_cancel_too_late),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
        }
        DashedDivider(modifier = Modifier.padding(vertical = 6.dp))
        Text(stringResource(R.string.ticket_code), style = MaterialTheme.typography.labelMedium, color = Color.White)
        PickupCodeOrQr(
            code = order.pickupCode,
            codeColor = Color.White,
            choiceColors = ChoiceColors(selectedBackground = Color.White, selectedContent = ForestGreen, unselectedContent = Color.White),
            codeFontSize = 28,
            qrSize = 180.dp
        )
    }
}

@Composable
private fun PastOrderCard(order: CachedReservation) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, shape)
            .border(1.dp, CardBorder, shape)
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(order.bagTitle, style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.orders_shop_line, order.storeName, formatOrderDate(order.pickupDate)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = stringResource(
                when (order.status) {
                    CachedReservation.COLLECTED -> R.string.order_status_collected
                    CachedReservation.CANCELLED -> R.string.order_status_cancelled
                    else -> R.string.order_status_reserved
                }
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (order.status == CachedReservation.CANCELLED) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.primary
        )
    }
}
