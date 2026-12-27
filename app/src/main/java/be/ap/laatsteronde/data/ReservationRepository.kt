package be.ap.laatsteronde.data

import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.data.local.ReservationDao
import be.ap.laatsteronde.ui.customer.isActive
import be.ap.laatsteronde.ui.customer.pickupCodeForNewReservation
import be.ap.laatsteronde.ui.merchant.timeNowAsText
import be.ap.laatsteronde.ui.merchant.todayAsText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** What the ViewModels need from the reservations. An interface, so a unit test can use a fake. */
interface ReservationRepository {
    /**
     * Reserves [quantity] of a package for the signed-in customer (K8). Returns the id of the reservation,
     * or null when the package has not that many left or is offline. Throws the Firebase exception when it fails.
     */
    suspend fun reserve(packageId: String, quantity: Int, storeName: String, storeAddress: String): String?

    /** The orders of the signed-in customer as saved on this phone (K10). Works without internet. */
    fun myOrders(): Flow<List<CachedReservation>>

    /**
     * Listens to the reservations of the signed-in customer and saves them on the phone. Gives true while
     * Firestore can only answer from its own cache (no connection), false once the server answered.
     */
    fun syncMyOrders(): Flow<Boolean>

    /** The reservations at the shop of the signed-in merchant with a pick-up on [date]. Realtime (H5). */
    fun shopReservationsOn(date: String): Flow<List<CachedReservation>>

    /**
     * The customer cancels these reservations (K11): each one becomes "cancelled" and its package gets the reserved
     * number back, in one transaction per reservation (all or nothing for that one). They go one by one: when one fails,
     * the earlier ones stay cancelled and the rest is not touched. Throws [ReservationChangedException] when a reservation
     * is no longer "reserved" (collected or cancelled meanwhile), and the Firebase exception when it fails, also
     * without internet (a transaction needs the server).
     */
    suspend fun cancel(reservations: List<CachedReservation>)

    /**
     * Every reservation at the shop of the signed-in merchant with this pick-up [code], whatever its status (H6).
     * It asks the server: from the copy on the phone "nothing found" could just mean "not here yet". Throws the
     * Firebase exception when there is no connection.
     */
    suspend fun reservationsWithCode(code: String): List<CachedReservation>

    /**
     * The merchant handed the order over (H6): marks all [reservations] as collected, in one transaction (all or nothing),
     * together with their pick-up code, which the rules check. Throws [ReservationChangedException] when one of them is no
     * longer "reserved", and the Firebase exception when it fails or there is no connection.
     */
    suspend fun markCollected(reservations: List<CachedReservation>)
}

/** A reservation was cancelled or collected by someone else while the merchant was looking at it. */
class ReservationChangedException : Exception("A reservation is no longer reserved")

/** All Firebase and Room code for reservations lives here. */
class FirebaseReservationRepository(
    private val dao: ReservationDao,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) : ReservationRepository {

    private fun signedInUid(): String =
        auth.currentUser?.uid ?: error("Nobody is signed in")

    override suspend fun reserve(packageId: String, quantity: Int, storeName: String, storeAddress: String): String? {
        val customerId = signedInUid()
        val packageReference = firestore.collection(PACKAGES).document(packageId)
        val pickupCode = codeForNewReservation(customerId, packageReference)
        // The id is made first: the package points to it, so the rules can check that both writes belong together.
        val reservationReference = firestore.collection(RESERVATIONS).document()

        // A transaction: when two customers reserve the last package at the same time, Firestore runs one of
        // them again with the new number, and that one sees that nothing is left.
        val reservation = firestore.runTransaction { transaction ->
            val pack = transaction.get(packageReference)
            val left = pack.getLong("quantity") ?: 0
            if (pack.getBoolean("visible") != true || left < quantity) return@runTransaction null

            val reservation = CachedReservation(
                id = reservationReference.id,
                customerId = customerId,
                storeId = pack.getString("shopId").orEmpty(),
                bagId = packageId,
                bagTitle = pack.getString("title").orEmpty(),
                storeName = storeName,
                storeAddress = storeAddress,
                quantity = quantity,
                priceCents = pack.getLong("priceCents")?.toInt() ?: 0,
                pickupCode = pickupCode,
                pickupDate = pack.getString("pickupDate").orEmpty(),
                pickupFrom = pack.getString("pickupFrom").orEmpty(),
                pickupTo = pack.getString("pickupTo").orEmpty(),
                status = CachedReservation.RESERVED
            )
            transaction.set(reservationReference, reservation.toFirestore())
            transaction.update(
                packageReference,
                mapOf("quantity" to left - quantity, "lastReservationId" to reservation.id)
            )
            reservation
        }.await() ?: return null

        // Save it on the phone at once, so the ticket is there before the listener answers.
        dao.save(listOf(reservation))
        return reservation.id
    }

    /**
     * Two orders at the same shop on the same day are one order (the customer shows one ticket): when an order of this
     * customer at the shop of this package is still waiting, the new reservation gets its pick-up code. Otherwise a new
     * code. Looking is done before the transaction: if the order is collected in between, the merchant finds the
     * collected one and the new one under the same code, and hands over only the new one.
     */
    private suspend fun codeForNewReservation(
        customerId: String,
        packageReference: com.google.firebase.firestore.DocumentReference
    ): String {
        val pack = packageReference.get().await()
        val shopId = pack.getString("shopId")
        val pickupDate = pack.getString("pickupDate")
        if (shopId == null || pickupDate == null) return newPickupCode()
        val waiting = firestore.collection(RESERVATIONS)
            .whereEqualTo("customerId", customerId)
            .whereEqualTo("storeId", shopId)
            .whereEqualTo("pickupDate", pickupDate)
            .whereEqualTo("status", CachedReservation.RESERVED)
            .get()
            .await()
            .documents
            .mapNotNull { it.toReservation() }
            // An order whose window is over counts as past for the customer: it does not join a new one.
            .filter { isActive(it, todayAsText(), timeNowAsText()) }
        return pickupCodeForNewReservation(waiting.map { it.pickupCode }, ::newPickupCode)
    }

    override fun myOrders(): Flow<List<CachedReservation>> = dao.ordersOf(signedInUid())

    override fun syncMyOrders(): Flow<Boolean> {
        val uid = signedInUid()
        return firestore.collection(RESERVATIONS)
            .whereEqualTo("customerId", uid)
            // INCLUDE: also tell when only the source changes from "cache" to "server".
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val fromCache = snapshot.metadata.isFromCache
                // The cache of Firestore can be empty or incomplete without internet:
                // only an answer of the server may replace what is saved on the phone.
                if (!fromCache) dao.replaceOf(uid, snapshot.documents.mapNotNull { it.toReservation() })
                fromCache
            }
    }

    override fun shopReservationsOn(date: String): Flow<List<CachedReservation>> =
        firestore.collection(RESERVATIONS)
            .whereEqualTo("storeId", signedInUid())
            .whereEqualTo("pickupDate", date)
            .snapshots()
            .map { snapshot -> snapshot.documents.mapNotNull { it.toReservation() } }

    override suspend fun cancel(reservations: List<CachedReservation>) {
        val customerId = signedInUid()
        for (reservation in reservations) {
            val reservationReference = firestore.collection(RESERVATIONS).document(reservation.id)
            val packageReference = firestore.collection(PACKAGES).document(reservation.bagId)
            firestore.runTransaction { transaction ->
                val current = transaction.get(reservationReference)
                if (current.getString("status") != CachedReservation.RESERVED || current.getString("customerId") != customerId) {
                    throw ReservationChangedException()
                }
                // Read before writing. The package can be gone (the merchant deleted it): then only the reservation changes.
                val pack = transaction.get(packageReference)
                val quantity = current.getLong("quantity") ?: 0L
                transaction.update(
                    reservationReference,
                    mapOf("status" to CachedReservation.CANCELLED, "cancelledAt" to FieldValue.serverTimestamp())
                )
                if (pack.exists()) {
                    transaction.update(
                        packageReference,
                        mapOf(
                            "quantity" to (pack.getLong("quantity") ?: 0L) + quantity,
                            "lastReservationId" to reservation.id
                        )
                    )
                }
                null
            }.await()
            // At once on the phone too, so the order is gone from the screen before the listener answers.
            dao.setStatus(listOf(reservation.id), CachedReservation.CANCELLED)
        }
    }

    override suspend fun reservationsWithCode(code: String): List<CachedReservation> {
        val snapshot = firestore.collection(RESERVATIONS)
            .whereEqualTo("storeId", signedInUid())
            .whereEqualTo("pickupCode", code)
            .get(Source.SERVER)
            .await()
        return snapshot.documents.mapNotNull { it.toReservation() }
    }

    override suspend fun markCollected(reservations: List<CachedReservation>) {
        // A transaction, so that without internet it fails at once and does not wait in the queue, and so that
        // nobody can cancel one of them between looking and writing.
        firestore.runTransaction { transaction ->
            val references = reservations.map { firestore.collection(RESERVATIONS).document(it.id) }
            val current = references.map { transaction.get(it) }
            if (current.any { it.getString("status") != CachedReservation.RESERVED }) throw ReservationChangedException()
            reservations.zip(references).forEach { (reservation, reference) ->
                transaction.update(
                    reference,
                    mapOf(
                        "status" to CachedReservation.COLLECTED,
                        "collectedAt" to FieldValue.serverTimestamp(),
                        "collectedWithCode" to reservation.pickupCode
                    )
                )
            }
            null
        }.await()
    }

    private fun CachedReservation.toFirestore(): Map<String, Any> = mapOf(
        "customerId" to customerId,
        "storeId" to storeId,
        "bagId" to bagId,
        "bagTitle" to bagTitle,
        "storeName" to storeName,
        "storeAddress" to storeAddress,
        "quantity" to quantity,
        "priceCents" to priceCents,
        "pickupCode" to pickupCode,
        "pickupDate" to pickupDate,
        "pickupFrom" to pickupFrom,
        "pickupTo" to pickupTo,
        "status" to status,
        "createdAt" to FieldValue.serverTimestamp()
    )

    /** A document that is not complete counts as "no reservation" instead of crashing the list. */
    private fun DocumentSnapshot.toReservation(): CachedReservation? {
        return CachedReservation(
            id = id,
            customerId = getString("customerId") ?: return null,
            storeId = getString("storeId") ?: return null,
            bagId = getString("bagId") ?: return null,
            bagTitle = getString("bagTitle") ?: return null,
            storeName = getString("storeName") ?: return null,
            storeAddress = getString("storeAddress").orEmpty(),
            quantity = getLong("quantity")?.toInt() ?: return null,
            priceCents = getLong("priceCents")?.toInt() ?: return null,
            pickupCode = getString("pickupCode") ?: return null,
            pickupDate = getString("pickupDate") ?: return null,
            pickupFrom = getString("pickupFrom") ?: return null,
            pickupTo = getString("pickupTo") ?: return null,
            status = getString("status") ?: return null
        )
    }

    private companion object {
        const val PACKAGES = "packages"
        const val RESERVATIONS = "reservations"
    }
}
