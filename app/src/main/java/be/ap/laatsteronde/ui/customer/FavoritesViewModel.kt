package be.ap.laatsteronde.ui.customer

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FavoriteStore
import be.ap.laatsteronde.data.RoomFavoriteStore
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.local.AppDatabase
import be.ap.laatsteronde.data.local.FavoriteShop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The favorite shops of the customer (K12), the last saved first. [isLoading] is only true until Room answered. */
data class FavoritesUiState(
    val isLoading: Boolean = true,
    val favorites: List<FavoriteShop> = emptyList(),
    @StringRes val errorMessage: Int? = null
) {
    /** The ids of the favorite shops, for the hearts on the cards and on the detail. */
    val shopIds: Set<String> get() = favorites.mapTo(HashSet()) { it.shopId }

    fun isFavorite(shopId: String): Boolean = favorites.any { it.shopId == shopId }
}

/**
 * Shows the favorite shops saved on the phone and switches the heart of a shop on or off. One ViewModel for the
 * customer home: the detail of a package asks for the same one, so a heart is the same everywhere. It works without
 * internet, because the favorites live in Room only.
 */
class FavoritesViewModel(private val store: FavoriteStore) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                store.favorites().collect { saved ->
                    _uiState.update { it.copy(isLoading = false, favorites = saved) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = R.string.error_favorites_failed) }
            }
        }
    }

    /** The heart of [shop] was tapped. The list changes by itself when Room has saved it. */
    fun onToggle(shop: Shop) = launchChange { store.toggle(shop) }

    /** The heart of a saved shop was tapped on the tab Favorieten: remove it. */
    fun onRemove(shopId: String) = launchChange { store.remove(shopId) }

    private fun launchChange(change: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                change()
                _uiState.update { it.copy(errorMessage = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = R.string.error_favorites_failed) }
            }
        }
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory {
            val database = AppDatabase.get(context)
            return viewModelFactory {
                initializer { FavoritesViewModel(RoomFavoriteStore(database.favoriteDao())) }
            }
        }
    }
}
