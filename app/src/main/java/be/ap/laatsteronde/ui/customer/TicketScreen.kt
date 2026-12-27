package be.ap.laatsteronde.ui.customer

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.ui.components.DashedDivider
import be.ap.laatsteronde.ui.merchant.formatCents
import be.ap.laatsteronde.ui.merchant.timeNowAsText
import be.ap.laatsteronde.ui.merchant.todayAsText
import be.ap.laatsteronde.ui.theme.CarrotOrange
import be.ap.laatsteronde.ui.theme.ForestGreen
import be.ap.laatsteronde.ui.theme.TextDark
import be.ap.laatsteronde.ui.theme.TextSoft

/**
 * The pick-up ticket after reserving (K9, Figma "7 - Ophaalticket"). It reads the reservation saved on
 * the phone, so it still shows when the last package is gone from the list or without internet.
 */
@Composable
fun TicketScreen(
    reservationId: String,
    viewModel: OrdersViewModel,
    onShowOrders: () -> Unit,
    onKeepLooking: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // After "Reserveer" the ticket shows the whole order: also the packages that were reserved before at this shop.
    val order = state.groupWithReservation(reservationId)
        ?: state.orderWithId(reservationId)?.let { groupOrders(listOf(it)).single() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ForestGreen)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.ticket_title),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Text(
            text = stringResource(R.string.ticket_explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White
        )
        if (order == null) {
            CircularProgressIndicator(color = Color.White, modifier = Modifier.align(Alignment.CenterHorizontally))
        } else {
            TicketCard(order)
        }
        Button(
            onClick = onShowOrders,
            colors = ButtonDefaults.buttonColors(containerColor = CarrotOrange, contentColor = TextDark),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.ticket_to_orders))
        }
        OutlinedButton(
            onClick = onKeepLooking,
            border = BorderStroke(1.dp, Color.White),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text(stringResource(R.string.ticket_keep_looking))
        }
    }
}

@Composable
private fun TicketCard(order: OrderGroup) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(20.dp))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.orders_shop_line, order.storeName, order.storeAddress),
            style = MaterialTheme.typography.bodySmall,
            color = TextSoft
        )
        order.lines.forEach { line ->
            Column {
                Text(
                    text = if (order.lines.size > 1) stringResource(R.string.order_line_title, line.quantity, line.title) else line.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextDark
                )
                if (order.lines.size > 1) {
                    Text(
                        text = stringResource(R.string.customer_package_window, line.pickupFrom, line.pickupTo),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSoft
                    )
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TicketValue(R.string.ticket_pickup, "${order.pickupFrom} – ${order.pickupTo}")
            TicketValue(R.string.ticket_quantity, order.totalQuantity.toString())
            TicketValue(R.string.ticket_to_pay, formatCents(order.totalCents))
        }
        DashedDivider()
        Text(
            text = stringResource(R.string.ticket_code),
            style = MaterialTheme.typography.labelMedium,
            color = TextSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        PickupCodeOrQr(
            code = order.pickupCode,
            codeColor = TextDark,
            choiceColors = ChoiceColors(selectedBackground = ForestGreen, selectedContent = Color.White, unselectedContent = ForestGreen),
            codeFontSize = 44
        )
        Text(
            text = pickupMomentText(order),
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
            color = TextDark
        )
    }
}

@Composable
private fun TicketValue(@StringRes label: Int, value: String) {
    Column {
        Text(text = stringResource(label), style = MaterialTheme.typography.labelMedium, color = TextSoft)
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = TextDark)
    }
}

/** The code in wide letters. A screen reader spells it out, letter by letter, so it can be passed on. */
@Composable
fun PickupCodeText(code: String, color: Color, fontSize: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.ticket_code_description, code.toList().joinToString(" "))
    Text(
        text = code,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize.sp,
        letterSpacing = 4.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.clearAndSetSemantics { contentDescription = description }
    )
}

private const val MINUTES_PER_HOUR = 60

/** "Ophalen kan over 1 u 20 min", "Je kan nu ophalen" or "voorbij". */
@Composable
private fun pickupMomentText(order: OrderGroup): String {
    val now = timeNowAsText()
    val today = todayAsText()
    val over = order.pickupDate < today || (order.pickupDate == today && order.pickupTo <= now)
    if (over) return stringResource(R.string.ticket_over)
    val wait = minutesBetween(now, order.pickupFrom)
    return when {
        wait <= 0 -> stringResource(R.string.ticket_open_now, order.pickupTo)
        wait < MINUTES_PER_HOUR -> stringResource(R.string.ticket_opens_in_minutes, wait)
        else -> stringResource(R.string.ticket_opens_in_hours, wait / MINUTES_PER_HOUR, wait % MINUTES_PER_HOUR)
    }
}
