package be.ap.laatsteronde.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import be.ap.laatsteronde.ui.theme.CarrotLight
import be.ap.laatsteronde.ui.theme.TextDark

/** The orange bar that says the screen is showing data from the phone because there is no internet (G1). */
@Composable
fun OfflineBanner(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = TextDark,
        modifier = modifier
            .fillMaxWidth()
            .background(CarrotLight, RoundedCornerShape(12.dp))
            .padding(12.dp)
    )
}
