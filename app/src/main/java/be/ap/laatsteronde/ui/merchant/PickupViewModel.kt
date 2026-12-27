package be.ap.laatsteronde.ui.merchant

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FirebaseReservationRepository
import be.ap.laatsteronde.data.ReservationChangedException
import be.ap.laatsteronde.data.ReservationRepository
import be.ap.laatsteronde.data.isCompletePickupCode
import be.ap.laatsteronde.data.local.AppDatabase
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.data.normalizePickupCode
import be.ap.laatsteronde.data.pickupCodeFromQr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** What the merchant sees after a pick-up code was looked up (H6). */
sealed interface PickupResult {
    /** The code is right: these reservations are waiting to be handed over. */
    data class Ready(val reservations: List<CachedReservation>) : PickupResult

    /** No reservation at this shop has this code (a typing mistake, or another shop). */
    data object NotFound : PickupResult

    /** The order was handed over before. */
    data object AlreadyCollected : PickupResult

    /** The customer cancelled. */
    data object Cancelled : PickupResult

    /** The pick-up day is still to come ([date], "yyyy-MM-dd"). */
    data class NotYet(val date: String) : PickupResult
}

/**
 * Decides what to do with the reservations that have a code. Only reservations that are still reserved can be handed
 * over, and only from their pick-up day on (a customer who comes late is still helped). [today] is "yyyy-MM-dd".
 */
fun decidePickup(found: List<CachedReservation>, today: String): PickupResult {
    if (found.isEmpty()) return PickupResult.NotFound
    val reserved = found.filter { it.status == CachedReservation.RESERVED }
    if (reserved.isEmpty()) {
        return if (found.any { it.status == CachedReservation.COLLECTED }) PickupResult.AlreadyCollected
        else PickupResult.Cancelled
    }
    val due = reserved.filter { it.pickupDate <= today }
    if (due.isEmpty()) return PickupResult.NotYet(reserved.minOf { it.pickupDate })
    return PickupResult.Ready(due.sortedBy { it.bagTitle })
}

/**
 * The screen "Bestelling afhalen" (H6): the merchant types the code of a customer or scans the QR code, sees what the
 * order is, and marks it as collected. [today] gives the date of today ("yyyy-MM-dd").
 */
data class PickupUiState(
    val code: String = "",
    val isChecking: Boolean = false,
    val result: PickupResult? = null,
    val isConfirming: Boolean = false,
    /** Set after "opgehaald": how many packages were handed over. */
    val collectedCount: Int? = null,
    @StringRes val errorMessage: Int? = null
) {
    val canCheck: Boolean get() = isCompletePickupCode(code) && !isChecking && !isConfirming
}

class PickupViewModel(
    private val repository: ReservationRepository,
    private val today: () -> String = ::todayAsText
) : ViewModel() {

    private val _uiState = MutableStateFlow(PickupUiState())
    val uiState: StateFlow<PickupUiState> = _uiState.asStateFlow()

    /** The merchant types; everything of the last lookup goes away, because it was for another code. */
    fun onCodeChange(raw: String) = _uiState.update {
        PickupUiState(code = normalizePickupCode(raw))
    }

    /** A QR code was scanned. Something else than one of our codes is refused and the field stays as it was. */
    fun onScanned(raw: String?) {
        val code = pickupCodeFromQr(raw)
        if (code == null) {
            _uiState.update { PickupUiState(code = it.code, errorMessage = R.string.pickup_error_not_a_ticket) }
            return
        }
        _uiState.update { PickupUiState(code = code) }
        check()
    }

    /** Looks up the code. */
    fun check() = lookUp(notice = null)

    /** [notice] is a message that stays next to the answer, for example "this order just changed". */
    private fun lookUp(notice: Int?) {
        val code = _uiState.value.code
        if (!_uiState.value.canCheck) return
        _uiState.update { it.copy(isChecking = true, result = null, errorMessage = null) }
        viewModelScope.launch {
            try {
                val found = withTimeout(LOOKUP_TIMEOUT_MILLIS) { repository.reservationsWithCode(code) }
                _uiState.update { it.copy(isChecking = false, result = decidePickup(found, today()), errorMessage = notice) }
            } catch (e: TimeoutCancellationException) {
                // Must come before CancellationException, which this one is a kind of.
                _uiState.update { it.copy(isChecking = false, errorMessage = R.string.error_no_internet) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isChecking = false, errorMessage = shopErrorMessageFor(e, R.string.pickup_error_check_failed))
                }
            }
        }
    }

    /** "Markeer als opgehaald". */
    fun confirm() {
        val ready = (_uiState.value.result as? PickupResult.Ready) ?: return
        if (_uiState.value.isConfirming) return
        _uiState.update { it.copy(isConfirming = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                // Without internet Firestore keeps a write in a queue for ever; so we wait a while and then say no.
                withTimeout(SAVE_TIMEOUT_MILLIS) { repository.markCollected(ready.reservations) }
                _uiState.update {
                    // The number of packages handed over, not of reservations: one order can be several reservations.
                    it.copy(isConfirming = false, result = null, collectedCount = ready.reservations.sumOf { r -> r.quantity })
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { it.copy(isConfirming = false, errorMessage = R.string.error_no_internet) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReservationChangedException) {
                // Somebody else changed it: look again, so the merchant sees how it stands now.
                _uiState.update { it.copy(isConfirming = false) }
                lookUp(notice = R.string.pickup_error_changed)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isConfirming = false, errorMessage = shopErrorMessageFor(e, R.string.pickup_error_confirm_failed))
                }
            }
        }
    }

    /** "Volgende bestelling": an empty screen for the next customer. */
    fun reset() = _uiState.update { PickupUiState() }

    companion object {
        /** A lookup that takes longer than this counts as "no internet". */
        const val LOOKUP_TIMEOUT_MILLIS = 10_000L

        fun factory(context: Context): ViewModelProvider.Factory {
            val database = AppDatabase.get(context)
            return viewModelFactory {
                initializer { PickupViewModel(FirebaseReservationRepository(database.reservationDao())) }
            }
        }
    }
}
