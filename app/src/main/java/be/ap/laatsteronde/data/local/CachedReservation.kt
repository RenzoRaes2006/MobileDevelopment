package be.ap.laatsteronde.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A reservation as the app uses it, also saved on the phone so "Bestellingen" works offline (K10).
 * Title, shop, price and pick-up window are copies: the package itself can change or disappear later.
 * [customerId] keeps the orders of two accounts on the same phone apart.
 */
@Entity(tableName = "cached_reservation")
data class CachedReservation(
    @PrimaryKey val id: String,
    val customerId: String,
    val storeId: String,
    val bagId: String,
    val bagTitle: String,
    val storeName: String,
    val storeAddress: String,
    val quantity: Int,
    val priceCents: Int,
    val pickupCode: String,
    val pickupDate: String,
    val pickupFrom: String,
    val pickupTo: String,
    val status: String
) {
    companion object {
        const val RESERVED = "reserved"
        const val COLLECTED = "collected"
        const val CANCELLED = "cancelled"
    }
}
