package be.ap.laatsteronde.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The answer of Nominatim for a place, saved on the phone so we do not ask again for the
 * same place (Nominatim asks apps to cache their answers).
 *
 * [locationKey] is the coordinates rounded to 4 decimals (about 10 meters), for example "51.2302,4.4161".
 * The full address of a shop pin has "@18" (the zoom level) behind it, and fills the street, number and postcode.
 */
@Entity(tableName = "cached_address")
data class CachedAddress(
    @PrimaryKey val locationKey: String,
    val municipality: String,
    /** When we saved it, in milliseconds since 1970. Used to throw away old answers. */
    val savedAtMillis: Long,
    val street: String = "",
    val houseNumber: String = "",
    val postcode: String = ""
)
