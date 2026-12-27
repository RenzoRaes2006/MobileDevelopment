package be.ap.laatsteronde.data.local

import androidx.room.Entity

/**
 * A shop that a customer marked with the heart (K12), saved only on this phone. The name, the kind and the address are
 * a copy: the shop can change or disappear later, and the tab Favorieten must still show it (also without internet).
 * The key has the customer in it, so two accounts on the same phone keep their own favorites.
 * [category] is the value that Firestore stores ("bakker", "supermarkt", "restaurant").
 */
@Entity(tableName = "favorite_shop", primaryKeys = ["customerId", "shopId"])
data class FavoriteShop(
    val customerId: String,
    val shopId: String,
    val name: String,
    val category: String,
    val street: String,
    val houseNumber: String,
    val postcode: String,
    val municipality: String,
    val savedAt: Long
)
