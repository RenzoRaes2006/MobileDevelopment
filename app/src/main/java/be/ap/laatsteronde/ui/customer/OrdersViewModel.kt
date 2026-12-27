package be.ap.laatsteronde.ui.customer

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FirebaseReservationRepository
import be.ap.laatsteronde.data.ReservationRepository
import be.ap.laatsteronde.data.local.AppDatabase
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.ui.merchant.shopErrorMessageFor
import be.ap.laatsteronde.ui.merchant.timeNowAsText
import be.ap.laatsteronde.ui.merchant.todayAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

/** How many older orders are shown at first, and how many more each tap on "Toon meer" adds. */
const val PAST_PAGE_SIZE = 5

/**
 * "Bestellingen" (K10): the orders that still have to be picked up and the older ones. The older ones come in pages:
 * [pastShown] of them are on the screen, so a long history is not one long list.
 */
data class OrdersUiState(
    val isLoading: Boolean = true,
    val active: List<CachedReservation> = emptyList(),
    /** The same active orders, those of one shop with one pick-up code together: this is what the customer sees. */
    val activeGroups: List<OrderGroup> = emptyList(),
    val past: List<CachedReservation> = emptyList(),
    val pastShown: Int = PAST_PAGE_SIZE,
    val isOffline: Boolean = false,
    @StringRes val errorMessage: Int? = null
) {
    fun orderWithId(id: String): CachedReservation? = (active + past).firstOrNull { it.id == id }

    /** The group that the reservation with this id belongs to, as long as it is active; else null. */
    fun groupWithReservation(id: String): OrderGroup? = activeGroups.firstOrNull { id in it.reservationIds }

    /** The older orders that are on the screen now, the newest first. */
    val visiblePast: List<CachedReservation> get() = past.take(pastShown)

    /** How many older orders are still hidden behind "Toon meer". */
    val hiddenPastCount: Int get() = (past.size - pastShown).coerceAtLeast(0)
}

/** An order is active while it is still reserved and its pick-up window is not over. */
fun isActive(order: CachedReservation, today: String, currentTime: String): Boolean =
    order.status == CachedReservation.RESERVED &&
        (order.pickupDate > today || (order.pickupDate == today && order.pickupTo > currentTime))

/** "2026-11-25" as "wo 25 nov"; text that is not a date stays as it is. */
fun formatOrderDate(date: String): String {
    val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(date) }.getOrNull() ?: return date
    // Some Android versions write a dot behind the short names ("wo 25 nov.").
    return SimpleDateFormat("EEE d MMM", Locale("nl", "BE")).format(parsed).replace(".", "")
}

/**
 * Shows the orders saved on the phone; the listener on Firestore only keeps that copy up to date.
 * So the screen also works without internet.
 */
class OrdersViewModel(
    private val repository: ReservationRepository,
    private val today: () -> String = ::todayAsText,
    private val currentTime: () -> String = ::timeNowAsText
) : ViewModel() {

    private val _uiState = MutableStateFlow(OrdersUiState())
    val uiState: StateFlow<OrdersUiState> = _uiState.asStateFlow()

    private var syncJob: Job? = null
    private var orders: List<CachedReservation> = emptyList()

    init {
        viewModelScope.launch {
            repository.myOrders().collect { saved ->
                orders = saved
                publish()
            }
        }
    }

    /** Splits the orders again with the time of now. */
    private fun publish() {
        val (active, past) = orders.partition { isActive(it, today(), currentTime()) }
        _uiState.update { it.copy(isLoading = false, active = active, activeGroups = groupOrders(active), past = past) }
    }

    /** "Toon meer": one more page of older orders. */
    fun showMorePast() = _uiState.update { it.copy(pastShown = it.pastShown + PAST_PAGE_SIZE) }

    fun startSync() {
        // Time passed since the last look: a pick-up window can be over now.
        if (!_uiState.value.isLoading) publish()
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            try {
                repository.syncMyOrders().collect { offline ->
                    _uiState.update { it.copy(isOffline = offline, errorMessage = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The saved orders stay on the screen.
                _uiState.update {
                    it.copy(errorMessage = shopErrorMessageFor(e, R.string.error_orders_load_failed))
                }
            }
        }
    }

    fun stopSync() {
        syncJob?.cancel()
        syncJob = null
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val database = AppDatabase.get(context)
            return viewModelFactory {
                initializer { OrdersViewModel(FirebaseReservationRepository(database.reservationDao())) }
            }
        }
    }
}
