package be.ap.laatsteronde.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * What a merchant fills in for a package (Figma "Pakket aanmaken"). Prices are in whole cents,
 * so there are no rounding errors. The pick-up window is on [pickupDate] ("yyyy-MM-dd"),
 * between [pickupFrom] and [pickupTo] ("HH:mm"). [photoBase64] is the photo as JPEG in Base64 (H4), or null
 * when the merchant did not add one.
 */
data class PackageDetails(
    val title: String,
    val description: String,
    val priceCents: Int,
    val originalPriceCents: Int,
    val quantity: Int,
    val pickupDate: String,
    val pickupFrom: String,
    val pickupTo: String,
    val photoBase64: String? = null
)

/**
 * A package of a shop. [visible] is the switch "Zichtbaar voor klanten" on Vandaag: when it is off,
 * customers do not see the package ("Offline gehaald").
 */
data class FoodPackage(
    val id: String,
    val ownerId: String,
    val details: PackageDetails,
    val visible: Boolean
)

/**
 * A list of packages and where it came from. [fromCache] is true while Firestore can only answer from the copy
 * on the phone (no connection), so the list may be out of date; false once the server answered.
 */
data class PackageSnapshot(val packages: List<FoodPackage>, val fromCache: Boolean)

/**
 * What the ViewModels need from the packages. It is an interface so a unit test can use a fake
 * instead of Firebase. Packages are stored in packages/{id}, with the uid of the merchant as ownerId.
 */
interface PackageRepository {
    /**
     * The packages of the signed-in merchant with a pick-up window on [date] ("yyyy-MM-dd"), oldest first.
     * Realtime (H5): the flow gives a new list every time one of these packages changes.
     */
    fun myPackagesOn(date: String): Flow<List<FoodPackage>>

    /**
     * The packages of all shops with a pick-up window on [date] ("yyyy-MM-dd") that the merchant
     * has switched visible: what a customer may see. Offline packages are not in it.
     * Realtime (K5): a package that is put online, taken offline or changed gives a new list at once.
     */
    fun visiblePackagesOn(date: String): Flow<List<FoodPackage>>

    /**
     * The same list as [visiblePackagesOn], with the information if it comes from the phone or from the server,
     * so "Ontdekken" can say that it is offline (G1). By default the list always counts as coming from the server.
     */
    fun visiblePackagesWithSource(date: String): Flow<PackageSnapshot> =
        visiblePackagesOn(date).map { PackageSnapshot(it, fromCache = false) }

    /** Creates a package of the signed-in merchant, visible for customers. Throws the Firebase exception when it fails. */
    suspend fun createPackage(details: PackageDetails)

    /** Shows or hides one package of the signed-in merchant for customers. Throws the Firebase exception when it fails. */
    suspend fun setVisible(packageId: String, visible: Boolean)

    /** One package of the signed-in merchant, or null when it does not exist (any more) or is not theirs (H7). */
    suspend fun packageById(packageId: String): FoodPackage?

    /**
     * Changes a package of the signed-in merchant (H7): title, description, prices, pick-up window and photo. The day
     * and who owns it stay. The number is only written when [changeQuantity] is true: then [PackageDetails.quantity] is
     * what is left, and a customer who reserved in the meantime is not overwritten when the merchant changed something else.
     * Reservations that were made already keep the price, title and window they were made with.
     * Throws the Firebase exception when it fails, also without internet (a transaction needs the server).
     */
    suspend fun updatePackage(packageId: String, details: PackageDetails, changeQuantity: Boolean)
}

/** All Firebase code for packages lives here. */
class FirebasePackageRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) : PackageRepository {

    private fun signedInUid(): String =
        auth.currentUser?.uid ?: error("Nobody is signed in")

    override fun myPackagesOn(date: String): Flow<List<FoodPackage>> {
        val uid = signedInUid()
        // snapshots() keeps listening: Firestore sends the whole list again after every change.
        return firestore.collection(PACKAGES)
            .whereEqualTo("ownerId", uid)
            .whereEqualTo("pickupDate", date)
            .snapshots()
            .map { snapshot -> snapshot.documents.toSortedPackages() }
    }

    override fun visiblePackagesOn(date: String): Flow<List<FoodPackage>> =
        visiblePackagesWithSource(date).map { it.packages }

    override fun visiblePackagesWithSource(date: String): Flow<PackageSnapshot> =
        // Two "equal to" filters need no extra index in Firestore.
        firestore.collection(PACKAGES)
            .whereEqualTo("pickupDate", date)
            .whereEqualTo("visible", true)
            // INCLUDE: also tell when only the source changes from "cache" to "server".
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot -> PackageSnapshot(snapshot.documents.toSortedPackages(), snapshot.metadata.isFromCache) }

    override suspend fun createPackage(details: PackageDetails) {
        val uid = signedInUid()
        val data = mutableMapOf<String, Any>(
            "ownerId" to uid,
            // The shop of a merchant is stored under the uid of the merchant (shops/{uid}).
            "shopId" to uid,
            "title" to details.title,
            "description" to details.description,
            "priceCents" to details.priceCents,
            "originalPriceCents" to details.originalPriceCents,
            "quantity" to details.quantity,
            "pickupDate" to details.pickupDate,
            "pickupFrom" to details.pickupFrom,
            "pickupTo" to details.pickupTo,
            "visible" to true,
            "createdAt" to FieldValue.serverTimestamp()
        )
        // Only a package with a photo gets the field: a package without one stays exactly as before.
        details.photoBase64?.let { data["photoBase64"] = it }
        // A transaction needs the server: without internet it fails at once. A normal write would stay in
        // Firestore's queue and be saved later, after the merchant was told "no internet" and tried again,
        // which gives the same package twice.
        val reference = firestore.collection(PACKAGES).document()
        firestore.runTransaction { transaction ->
            transaction.set(reference, data)
            null
        }.await()
    }

    override suspend fun setVisible(packageId: String, visible: Boolean) {
        // A transaction, so that without internet it fails at once and does not wait in the queue
        // to switch the package later, after the switch already went back.
        val reference = firestore.collection(PACKAGES).document(packageId)
        firestore.runTransaction { transaction ->
            transaction.update(reference, "visible", visible)
            null
        }.await()
    }

    override suspend fun packageById(packageId: String): FoodPackage? {
        val snapshot = firestore.collection(PACKAGES).document(packageId).get().await()
        val found = if (snapshot.exists()) snapshot.toFoodPackage() else null
        return found?.takeIf { it.ownerId == signedInUid() }
    }

    override suspend fun updatePackage(packageId: String, details: PackageDetails, changeQuantity: Boolean) {
        val reference = firestore.collection(PACKAGES).document(packageId)
        val changes = mutableMapOf<String, Any>(
            "title" to details.title,
            "description" to details.description,
            "priceCents" to details.priceCents,
            "originalPriceCents" to details.originalPriceCents,
            "pickupFrom" to details.pickupFrom,
            "pickupTo" to details.pickupTo,
            // No photo: the field goes away, like on a package that never had one.
            "photoBase64" to (details.photoBase64 ?: FieldValue.delete())
        )
        if (changeQuantity) changes["quantity"] = details.quantity
        // A transaction needs the server: without internet it fails at once and does not wait in the queue.
        firestore.runTransaction { transaction ->
            transaction.update(reference, changes)
            null
        }.await()
    }

    /**
     * Oldest first. Sorted here, not by Firestore: ordering on a second field would need an index.
     * A new package has no createdAt yet in the first snapshot (the server fills it in), so it goes last.
     */
    private fun List<DocumentSnapshot>.toSortedPackages(): List<FoodPackage> =
        sortedBy { it.getTimestamp("createdAt")?.seconds ?: Long.MAX_VALUE }
            .mapNotNull { it.toFoodPackage() }

    /** A document that is not complete counts as "no package" instead of crashing the list. */
    private fun DocumentSnapshot.toFoodPackage(): FoodPackage? {
        return FoodPackage(
            id = id,
            ownerId = getString("ownerId") ?: return null,
            details = PackageDetails(
                title = getString("title") ?: return null,
                description = getString("description").orEmpty(),
                priceCents = getLong("priceCents")?.toInt() ?: return null,
                originalPriceCents = getLong("originalPriceCents")?.toInt() ?: return null,
                quantity = getLong("quantity")?.toInt() ?: return null,
                pickupDate = getString("pickupDate") ?: return null,
                pickupFrom = getString("pickupFrom") ?: return null,
                pickupTo = getString("pickupTo") ?: return null,
                photoBase64 = getString("photoBase64")
            ),
            visible = getBoolean("visible") ?: false
        )
    }

    private companion object {
        const val PACKAGES = "packages"
    }
}
