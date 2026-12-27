package be.ap.laatsteronde.ui.customer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.pickupQrText
import be.ap.laatsteronde.data.qrMatrix

/** The colors of the choice "Code" / "QR-code": the ticket is a white card, an active order a green one. */
data class ChoiceColors(val selectedBackground: Color, val selectedContent: Color, val unselectedContent: Color)

/**
 * How the customer shows the order to the merchant (the choice of the customer): the pick-up code in wide letters,
 * as before, or a QR code that the merchant scans. The choice is kept over a rotation. With the QR code the code
 * stays underneath in smaller letters, so the merchant can always type it.
 */
@Composable
fun PickupCodeOrQr(
    code: String,
    codeColor: Color,
    choiceColors: ChoiceColors,
    codeFontSize: Int,
    modifier: Modifier = Modifier,
    qrSize: Dp = 200.dp
) {
    var showQr by rememberSaveable(code) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoicePill(stringResource(R.string.ticket_show_code), selected = !showQr, colors = choiceColors) { showQr = false }
            ChoicePill(stringResource(R.string.ticket_show_qr), selected = showQr, colors = choiceColors) { showQr = true }
        }
        if (showQr) {
            QrCodeImage(text = pickupQrText(code), size = qrSize)
            PickupCodeText(code, color = codeColor, fontSize = (codeFontSize * 0.5).toInt().coerceAtLeast(16))
        } else {
            PickupCodeText(code, color = codeColor, fontSize = codeFontSize, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, colors: ChoiceColors, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) colors.selectedContent else colors.unselectedContent,
        modifier = Modifier
            .heightIn(min = 48.dp) // a tap target of 48 dp, also with big fonts
            .then(
                if (selected) Modifier.background(colors.selectedBackground, shape)
                else Modifier.border(1.dp, colors.unselectedContent, shape)
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp)
    )
}

/**
 * A QR code drawn square by square. It always has a white background with a border, also on a dark screen, because
 * a scanner needs dark squares on a light background and an empty border around them.
 */
@Composable
fun QrCodeImage(text: String, size: Dp, modifier: Modifier = Modifier) {
    val matrix = remember(text) { qrMatrix(text) }
    val description = stringResource(R.string.ticket_qr_description)
    Canvas(
        modifier = modifier
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(14.dp)
            .size(size)
            .semantics { contentDescription = description }
    ) {
        val cell = this.size.width / matrix.width
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix[x, y]) {
                    // A little more than a cell, so no thin white lines show between two squares.
                    drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.75f, cell + 0.75f))
                }
            }
        }
    }
}
