package be.ap.laatsteronde.data

import be.ap.laatsteronde.data.local.FavoriteDao
import be.ap.laatsteronde.data.local.FavoriteShop
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow

/**
 * The favorite shops of the signed-in customer (K12), saved only on this phone in Room. It is an interface, so a unit
 * test can use a fake. It works without internet: nothing here talks to Firestore.
 */
interface FavoriteStore {
    /** The favorites of the signed-in customer, the last saved first. */
    fun favorites(): Flow<List<FavoriteShop>>

    /** Makes the shop a favorite, or removes it when it already is one. Returns true when it is a favorite afterwards. */
    suspend fun toggle(shop: Shop): Boolean

    /** Removes the favorite with this shop id; nothing happens when it is not a favorite. */
    suspend fun remove(shopId: String)
}

/** The favorites in Room. The customer is part of the key, so two accounts on one phone do not see each other's. */
class RoomFavoriteStore(
    private val dao: FavoriteDao,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val now: () -> Long = System::currentTimeMillis
) : FavoriteStore {

    private fun signedInUid(): String = auth.currentUser?.uid ?: error("Nobody is signed in")

    override fun favorites(): Flow<List<FavoriteShop>> = dao.favoritesOf(signedInUid())

    override suspend fun toggle(shop: Shop): Boolean = dao.toggle(shop.toFavorite(signedInUid(), now()))

    override suspend fun remove(shopId: String) = dao.delete(signedInUid(), shopId)
}

/** A copy of the shop, as it is saved. */
internal fun Shop.toFavorite(customerId: String, savedAt: Long) = FavoriteShop(
    customerId = customerId,
    shopId = ownerId,
    name = details.name,
    category = details.category.firestoreValue,
    street = details.street,
    houseNumber = details.houseNumber,
    postcode = details.postcode,
    municipality = details.municipality,
    savedAt = savedAt
)
