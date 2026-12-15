package be.ap.laatsteronde.ui.customer

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.Coordinates
import be.ap.laatsteronde.data.FirebasePackageRepository
import be.ap.laatsteronde.data.FirebaseShopRepository
import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.PackageRepository
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.ShopRepository
import be.ap.laatsteronde.ui.merchant.shopErrorMessageFor
import be.ap.laatsteronde.ui.merchant.timeNowAsText
import be.ap.laatsteronde.ui.merchant.todayAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The packages a customer can see. [offers] are all packages of today with their shop, nearest first;
 * [shops] are the same offers grouped per shop (the markers on the map). On Ontdekken the customer can
 * filter on distance ([maxKm]) and kind of shop ([category]) (K6): [filteredOffers] is the list "Dichtbij jou"
 * and [lastRound] the row "Laatste ronde" with those filters. The map shows all shops.
 * [isLoading] is only true until the first answer; a new list later replaces the old one at once.
 * [isOffline] is true when the list comes from the phone because there is no connection (G1): it may be out of date.
 */
data class CustomerPackagesUiState(
    val isLoading: Boolean = true,
    val offers: List<PackageOffer> = emptyList(),
    val shops: List<ShopOffers> = emptyList(),
    val maxKm: Int? = null,
    val category: ShopCategory? = null,
    val filteredOffers: List<PackageOffer> = emptyList(),
    val lastRound: List<LastRoundOffer> = emptyList(),
    val isOffline: Boolean = false,
    @StringRes val errorMessage: Int? = null
) {
    /** True when no filter is chosen ("Alle"). */
    val showsAll: Boolean get() = maxKm == null && category == null

    /** The offer with this package id for the detail screen (K7), or null when it is no longer available. */
    fun offerWithId(packageId: String): PackageOffer? = offers.firstOrNull { it.pack.id == packageId }
}

/**
 * Reads the visible packages of today and all shops, and sorts them by the distance from the
 * customer. Packages that are sold out or whose pick-up window is over are left out (K3).
 * [today] gives the date to look for ("yyyy-MM-dd") and [currentTime] the time now ("HH:mm");
 * they are parameters so a unit test can use a fixed date and time.
 */
class CustomerPackagesViewModel(
    private val packageRepository: PackageRepository,
    private val shopRepository: ShopRepository,
    private val today: () -> String = ::todayAsText,
    private val currentTime: () -> String = ::timeNowAsText
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerPackagesUiState())
    val uiState: StateFlow<CustomerPackagesUiState> = _uiState.asStateFlow()

    private var packages: List<FoodPackage> = emptyList()
    private var shops: List<Shop> = emptyList()
    private var location: Coordinates = LocationViewModel.DEFAULT_LOCATION
    private var clockJob: Job? = null
    private var listenJob: Job? = null
    private var listeningDate: String? = null
    private var offlineJob: Job? = null

    /**
     * Starts listening to the packages of today and to the shops (K5, realtime): every change in
     * Firestore gives a new list, without reading again. Called when the customer opens the app or
     * comes back to it, and for "opnieuw proberen". Listening once is enough: a second call does
     * nothing, unless the listening stopped after an error or a new day started.
     */
    fun startListening() {
        startClock()
        val date = today()
        if (listenJob?.isActive == true && date == listeningDate) return
        listenJob?.cancel()
        listeningDate = date
        listenJob = viewModelScope.launch {
            try {
                // combine gives a new pair every time one of the two lists changes.
                combine(packageRepository.visiblePackagesWithSource(date), shopRepository.allShops()) { newPackages, newShops ->
                    newPackages to newShops
                }.collect { (newPackages, newShops) ->
                    packages = newPackages.packages
                    shops = newShops
                    onSource(newPackages.fromCache)
                    publish { it.copy(isLoading = false, errorMessage = null) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The listening stops; an old list stays visible. Only the first time it fails "empty".
                publish { it.copy(isLoading = false, errorMessage = shopErrorMessageFor(e, R.string.error_customer_packages_load_failed)) }
            }
        }
    }

    /**
     * Firestore also answers from the phone for a moment when the app starts WITH internet, before the server
     * answers. So "offline" is only said when the answer from the phone stays for [OFFLINE_GRACE_MILLIS].
     */
    private fun onSource(fromCache: Boolean) {
        if (!fromCache) {
            offlineJob?.cancel()
            _uiState.update { it.copy(isOffline = false) }
        } else if (offlineJob?.isActive != true && !_uiState.value.isOffline) {
            offlineJob = viewModelScope.launch {
                delay(OFFLINE_GRACE_MILLIS)
                _uiState.update { it.copy(isOffline = true) }
            }
        }
    }

    /** The customer moved or chose another place: sort again by the new distance, without reading again. */
    fun onLocationChanged(coordinates: Coordinates) {
        if (coordinates == location) return
        location = coordinates
        publish { it }
    }

    /** Stops listening, for example when the app goes to the background: no reads while nobody looks. */
    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
    }

    /** The customer chose a distance filter, or null for any distance. */
    fun onMaxKmChange(maxKm: Int?) = publish { it.copy(maxKm = maxKm) }

    /** The customer chose a kind of shop, or null for every kind. */
    fun onCategoryChange(category: ShopCategory?) = publish { it.copy(category = category) }

    /** "Alle": no filters. */
    fun onClearFilters() = publish { it.copy(maxKm = null, category = null) }

    /**
     * Looks at the clock once a minute, so a package whose pick-up window just ended disappears
     * while the customer keeps the list open. Started once, from the first [startListening].
     */
    private fun startClock() {
        if (clockJob != null) return
        clockJob = viewModelScope.launch {
            while (true) {
                delay(CLOCK_TICK_MILLIS)
                publish { it }
            }
        }
    }

    /** Builds the offers for the current location and puts them in the state, after [change] changed the rest. */
    private fun publish(change: (CustomerPackagesUiState) -> CustomerPackagesUiState) {
        val time = currentTime()
        val available = packages.filter { isStillAvailable(it, time) }
        val offers = buildOffers(available, shops, location)
        _uiState.update { state ->
            val changed = change(state)
            val filtered = filterOffers(offers, changed.maxKm, changed.category)
            changed.copy(
                offers = offers,
                shops = groupByShop(offers),
                filteredOffers = filtered,
                lastRound = lastRound(filtered, time)
            )
        }
    }

    companion object {
        /** How often the list looks at the clock again: once a minute, as precise as the pick-up times. */
        const val CLOCK_TICK_MILLIS = 60_000L

        /** How long the list may come from the phone before the screen says "offline". */
        const val OFFLINE_GRACE_MILLIS = 2_000L

        /** Builds the ViewModel with Firestore. */
        fun factory(): ViewModelProvider.Factory = viewModelFactory {
            initializer { CustomerPackagesViewModel(FirebasePackageRepository(), FirebaseShopRepository()) }
        }
    }
}
