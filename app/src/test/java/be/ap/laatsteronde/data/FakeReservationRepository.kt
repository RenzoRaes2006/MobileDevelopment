package be.ap.laatsteronde.data

import be.ap.laatsteronde.data.local.CachedReservation
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** A stand-in for Firestore and Room, shared by the ViewModel tests. */
class FakeReservationRepository : ReservationRepository {
    val orders = MutableStateFlow<List<CachedReservation>>(emptyList())
    val shopReservations = MutableStateFlow<List<CachedReservation>>(emptyList())
    val offline = MutableStateFlow(false)
    val reserveCalls = mutableListOf<Pair<String, Int>>()
    var reserveResult: String? = "reservation-1"
    var reserveError: Exception? = null
    var reserveHangs = false
    var syncError: Exception? = null

    override suspend fun reserve(packageId: String, quantity: Int, storeName: String, storeAddress: String): String? {
        reserveCalls += packageId to quantity
        if (reserveHangs) awaitCancellation()
        reserveError?.let { throw it }
        return reserveResult
    }

    override fun myOrders(): Flow<List<CachedReservation>> = orders

    override fun syncMyOrders(): Flow<Boolean> =
        syncError?.let { error -> flow { throw error } } ?: offline

    override fun shopReservationsOn(date: String): Flow<List<CachedReservation>> = shopReservations.map { it }

    /** What the shop has with a code, for H6; [codeError] makes the lookup fail like Firestore without internet. */
    var withCode: List<CachedReservation> = emptyList()
    var codeError: Exception? = null
    var lookupHangs = false
    val codeLookups = mutableListOf<String>()
    var cancelError: Exception? = null
    var cancelHangs = false
    val cancelled = mutableListOf<List<CachedReservation>>()
    var collectError: Exception? = null
    var collectHangs = false
    val collected = mutableListOf<List<CachedReservation>>()

    override suspend fun reservationsWithCode(code: String): List<CachedReservation> {
        codeLookups += code
        if (lookupHangs) awaitCancellation()
        codeError?.let { throw it }
        return withCode
    }

    override suspend fun cancel(reservations: List<CachedReservation>) {
        if (cancelHangs) awaitCancellation()
        cancelError?.let { throw it }
        cancelled += reservations
        // Like Room after a cancel: the orders on the phone change at once.
        orders.value = orders.value.map { saved ->
            if (reservations.any { it.id == saved.id }) saved.copy(status = CachedReservation.CANCELLED) else saved
        }
    }

    override suspend fun markCollected(reservations: List<CachedReservation>) {
        if (collectHangs) awaitCancellation()
        collectError?.let { throw it }
        collected += reservations
    }
}

fun reservation(
    id: String,
    bagId: String = "1",
    quantity: Int = 1,
    date: String = "2026-11-25",
    to: String = "19:30",
    status: String = CachedReservation.RESERVED
) = CachedReservation(
    id, "customer", "uid", bagId, "Brood", "Bakkerij", "Straat 1", quantity, 400,
    "ABC234", date, "18:00", to, status
)
