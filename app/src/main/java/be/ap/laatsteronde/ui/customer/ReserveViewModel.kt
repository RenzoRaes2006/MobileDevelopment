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
import be.ap.laatsteronde.ui.merchant.SAVE_TIMEOUT_MILLIS
import be.ap.laatsteronde.ui.merchant.shopErrorMessageFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Choosing a number and reserving on the package detail (K8). [reservedId] is set after success,
 * so the screen can go to the ticket.
 */
data class ReserveUiState(
    val quantity: Int = 1,
    val isSaving: Boolean = false,
    @StringRes val errorMessage: Int? = null,
    val reservedId: String? = null
)

/** Kept in a ViewModel, so the chosen number and a running reservation survive rotation (G2). */
class ReserveViewModel(private val repository: ReservationRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(ReserveUiState())
    val uiState: StateFlow<ReserveUiState> = _uiState.asStateFlow()

    /** The customer tapped - or +. [left] is how many there are now (the list is realtime). */
    fun onQuantityChange(quantity: Int, left: Int) = _uiState.update {
        it.copy(quantity = quantity.coerceIn(1, left.coerceAtLeast(1)), errorMessage = null)
    }

    fun onReserve(offer: PackageOffer) {
        if (_uiState.value.isSaving) return // a second tap while saving must not reserve twice
        val quantity = _uiState.value.quantity.coerceAtMost(offer.pack.details.quantity)
        val shop = offer.shop.details
        val address = listOf(shop.street, shop.houseNumber).filter { it.isNotBlank() }.joinToString(" ")
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                val id = withTimeout(SAVE_TIMEOUT_MILLIS) {
                    repository.reserve(offer.pack.id, quantity, shop.name, address)
                }
                _uiState.update {
                    if (id == null) it.copy(isSaving = false, errorMessage = R.string.error_reserve_not_enough)
                    else it.copy(isSaving = false, reservedId = id)
                }
            } catch (e: TimeoutCancellationException) {
                // Must come before CancellationException, which this one is a kind of.
                _uiState.update { it.copy(isSaving = false, errorMessage = R.string.error_no_internet) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = shopErrorMessageFor(e, R.string.error_reserve_failed))
                }
            }
        }
    }

    /** The screen went to the ticket; do not go there again after rotation or "back". */
    fun onTicketShown() = _uiState.update { ReserveUiState() }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val database = AppDatabase.get(context)
            return viewModelFactory {
                initializer { ReserveViewModel(FirebaseReservationRepository(database.reservationDao())) }
            }
        }
    }
}
