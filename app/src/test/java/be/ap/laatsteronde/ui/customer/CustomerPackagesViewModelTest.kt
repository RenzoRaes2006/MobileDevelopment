package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.Coordinates
import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.PackageDetails
import be.ap.laatsteronde.data.PackageRepository
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.ShopDetails
import be.ap.laatsteronde.data.ShopRepository
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests [CustomerPackagesViewModel] with fakes instead of Firebase. */
@OptIn(ExperimentalCoroutinesApi::class)
class CustomerPackagesViewModelTest {

    /** What Firestore sends to a listener: a list, or an error that stops the listening. */
    private class FakeStream<T>(first: List<T>) {
        private val stream = MutableStateFlow<Result<List<T>>>(Result.success(first))

        /** Setting it is like a change in Firestore: the listener gets the new list. */
        var items: List<T>
            get() = stream.value.getOrDefault(emptyList())
            set(value) { stream.value = Result.success(value) }

        fun fail(error: Exception) { stream.value = Result.failure(error) }

        fun asFlow(): Flow<List<T>> = stream.map { it.getOrThrow() }
    }

    private class FakePackageRepository(packages: List<FoodPackage>) : PackageRepository {
        val stream = FakeStream(packages)
        val askedDates = mutableListOf<String>()

        var packages: List<FoodPackage>
            get() = stream.items
            set(value) { stream.items = value }

        override fun myPackagesOn(date: String): Flow<List<FoodPackage>> = emptyFlow()

        override fun visiblePackagesOn(date: String): Flow<List<FoodPackage>> {
            askedDates += date
            return stream.asFlow()
        }

        override suspend fun createPackage(details: PackageDetails) = Unit

        override suspend fun setVisible(packageId: String, visible: Boolean) = Unit

        override suspend fun packageById(packageId: String): FoodPackage? = null

        override suspend fun updatePackage(packageId: String, details: PackageDetails, changeQuantity: Boolean) = Unit
    }

    private class FakeShopRepository(shops: List<Shop>) : ShopRepository {
        val stream = FakeStream(shops)

        override suspend fun myShop(): Shop? = null

        override fun allShops(): Flow<List<Shop>> = stream.asFlow()

        override suspend fun saveMyShop(details: ShopDetails) = Unit
    }

    private val campus = LocationViewModel.DEFAULT_LOCATION // where the customer is until we know better
    private val willebroek = Coordinates(latitude = 51.057, longitude = 4.373)

    private fun shop(owner: String, name: String, at: Coordinates) = Shop(
        ownerId = owner,
        details = ShopDetails(name, ShopCategory.BAKER, "Straat", "1", "2000", "Antwerpen", at)
    )

    private fun pack(id: String, owner: String, priceCents: Int = 400, quantity: Int = 3, to: String = "19:30") = FoodPackage(
        id = id,
        ownerId = owner,
        details = PackageDetails("Pakket $id", "", priceCents, 1200, quantity, "2026-11-25", "18:00", to),
        visible = true
    )

    private val nearShop = shop("near", "Dichtbij", Coordinates(campus.latitude + 0.002, campus.longitude))
    private val farShop = shop("far", "Veraf", willebroek)

    private lateinit var packages: FakePackageRepository
    private lateinit var shops: FakeShopRepository
    private val dispatcher = UnconfinedTestDispatcher()
    private var now = "12:00"

    @Before
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main, which does not exist in a plain JVM test.
        Dispatchers.setMain(dispatcher)
        packages = FakePackageRepository(listOf(pack("1", "far"), pack("2", "near")))
        shops = FakeShopRepository(listOf(farShop, nearShop))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = CustomerPackagesViewModel(packages, shops, today = { "2026-11-25" }, currentTime = { now })

    @Test
    fun beforeTheFirstList_itIsLoading() {
        val state = viewModel().uiState.value

        assertTrue(state.isLoading)
        assertTrue(state.offers.isEmpty())
    }

    @Test
    fun listening_showsThePackagesWithTheirShop_nearestFirst() {
        val viewModel = viewModel()

        viewModel.startListening()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(listOf("2", "1"), state.offers.map { it.pack.id })
        assertEquals(listOf("Dichtbij", "Veraf"), state.offers.map { it.shop.details.name })
        assertEquals(listOf("Dichtbij", "Veraf"), state.shops.map { it.shop.details.name })
    }

    @Test
    fun listening_asksOnlyForTheDateOfToday() {
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(listOf("2026-11-25"), packages.askedDates)
    }

    @Test
    fun listening_withoutPackages_givesAnEmptyList() {
        packages.packages = emptyList()
        val viewModel = viewModel()

        viewModel.startListening()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.offers.isEmpty())
        assertTrue(viewModel.uiState.value.shops.isEmpty())
    }

    @Test
    fun aPackageOfAShopWeDoNotKnow_isNotShown() {
        packages.packages = listOf(pack("1", "near"), pack("2", "nobody"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(listOf("1"), viewModel.uiState.value.offers.map { it.pack.id })
    }

    @Test
    fun movingToAnotherPlace_sortsAgainWithoutReading() {
        val viewModel = viewModel()
        viewModel.startListening()
        assertEquals("Dichtbij", viewModel.uiState.value.offers.first().shop.details.name)

        viewModel.onLocationChanged(willebroek)

        assertEquals("Veraf", viewModel.uiState.value.offers.first().shop.details.name)
        assertEquals(0.0, viewModel.uiState.value.offers.first().distanceMeters, 0.001)
        assertEquals(1, packages.askedDates.size) // no second read
    }

    @Test
    fun aLocationBeforeTheFirstList_isUsedForTheFirstList() {
        val viewModel = viewModel()
        viewModel.onLocationChanged(willebroek)

        viewModel.startListening()

        assertEquals("Veraf", viewModel.uiState.value.offers.first().shop.details.name)
    }

    @Test
    fun sameLocationAgain_changesNothing() {
        val viewModel = viewModel()
        viewModel.startListening()
        val before = viewModel.uiState.value

        viewModel.onLocationChanged(campus)

        assertEquals(before, viewModel.uiState.value)
    }

    @Test
    fun listeningFailsWithoutInternet_showsNoInternet_andTryingAgainWorks() {
        packages.stream.fail(FirebaseNetworkException("offline"))
        val viewModel = viewModel()

        viewModel.startListening()
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isLoading)

        packages.packages = listOf(pack("1", "far"), pack("2", "near"))
        viewModel.startListening() // "opnieuw proberen"

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(2, viewModel.uiState.value.offers.size)
    }

    @Test
    fun listeningFailsInTheShops_showsTheLoadError() {
        shops.stream.fail(IllegalStateException("boom"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(R.string.error_customer_packages_load_failed, viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.offers.isEmpty())
    }

    @Test
    fun anErrorLater_keepsTheList() {
        val viewModel = viewModel()
        viewModel.startListening()

        packages.stream.fail(FirebaseNetworkException("offline"))

        assertEquals(2, viewModel.uiState.value.offers.size) // the old list is not thrown away
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun aNewPackageInFirestore_showsUpWithoutReadingAgain() {
        val viewModel = viewModel()
        viewModel.startListening()

        packages.packages = packages.packages + pack("3", "near", priceCents = 300)

        assertEquals(3, viewModel.uiState.value.offers.size)
        assertEquals(300, viewModel.uiState.value.shops.first().fromPriceCents) // "Vanaf €3"
        assertEquals(1, packages.askedDates.size)
    }

    @Test
    fun aPackageThatIsSoldOutOrTakenOffline_disappearsAtOnce() {
        val viewModel = viewModel()
        viewModel.startListening()

        // Someone reserved the last one of package 1 (K5); package 2 was taken offline, so Firestore leaves it out.
        packages.packages = listOf(pack("1", "far", quantity = 0))

        assertTrue(viewModel.uiState.value.offers.isEmpty())
        assertTrue(viewModel.uiState.value.shops.isEmpty())
    }

    @Test
    fun aNewShop_makesItsPackagesVisible() {
        packages.packages = listOf(pack("1", "new"))
        val viewModel = viewModel()
        viewModel.startListening()
        assertTrue(viewModel.uiState.value.offers.isEmpty()) // shop not known yet

        shops.stream.items = listOf(farShop, nearShop, shop("new", "Nieuw", campus))

        assertEquals(listOf("1"), viewModel.uiState.value.offers.map { it.pack.id })
    }

    @Test
    fun startingTwice_listensOnce() {
        val viewModel = viewModel()

        viewModel.startListening()
        viewModel.startListening() // for example: the customer comes back to the app

        assertEquals(1, packages.askedDates.size)
    }

    @Test
    fun afterStopping_startingListensAgain_andTheListStays() {
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.stopListening() // the app went to the background
        assertEquals(2, viewModel.uiState.value.offers.size)
        viewModel.startListening()

        assertEquals(2, packages.askedDates.size)
        assertEquals(2, viewModel.uiState.value.offers.size)
    }

    @Test
    fun aPackageWhoseWindowIsOver_orThatIsSoldOut_isNotShown() {
        packages.packages = listOf(pack("1", "near", to = "11:00"), pack("2", "near", quantity = 0), pack("3", "near"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(listOf("3"), viewModel.uiState.value.offers.map { it.pack.id })
        assertEquals(listOf("3"), viewModel.uiState.value.shops.single().offers.map { it.pack.id })
    }

    @Test
    fun aPackageDisappears_whenItsWindowEndsWhileTheListIsOpen() {
        packages.packages = listOf(pack("1", "near", to = "12:30"), pack("2", "far"))
        val viewModel = viewModel()
        viewModel.startListening()
        assertEquals(2, viewModel.uiState.value.offers.size)

        now = "12:30"
        dispatcher.scheduler.advanceTimeBy(CustomerPackagesViewModel.CLOCK_TICK_MILLIS + 1)

        assertEquals(listOf("2"), viewModel.uiState.value.offers.map { it.pack.id })
        assertEquals(1, packages.askedDates.size) // the clock does not read Firestore again
    }

    @Test
    fun theDetailFindsItsPackage_andLosesItWhenItIsSoldOut() {
        val viewModel = viewModel()
        viewModel.startListening()
        assertEquals("Dichtbij", viewModel.uiState.value.offerWithId("2")?.shop?.details?.name)

        packages.packages = listOf(pack("1", "far"), pack("2", "near", quantity = 0)) // the last one was reserved

        assertNull(viewModel.uiState.value.offerWithId("2"))
        assertNull(viewModel.uiState.value.offerWithId("does-not-exist"))
    }

    @Test
    fun aDistanceFilter_shortensTheList_butNotTheMap() {
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.onMaxKmChange(1)

        val state = viewModel.uiState.value
        assertEquals(listOf("2"), state.filteredOffers.map { it.pack.id })
        assertEquals(2, state.shops.size) // the map still shows every shop
        assertFalse(state.showsAll)
    }

    @Test
    fun clearingTheFilters_showsEverythingAgain() {
        val viewModel = viewModel()
        viewModel.startListening()
        viewModel.onMaxKmChange(1)
        viewModel.onCategoryChange(ShopCategory.RESTAURANT)
        assertTrue(viewModel.uiState.value.filteredOffers.isEmpty())

        viewModel.onClearFilters()

        assertEquals(2, viewModel.uiState.value.filteredOffers.size)
        assertTrue(viewModel.uiState.value.showsAll)
    }

    @Test
    fun theFilterStays_whenANewListArrives() {
        val viewModel = viewModel()
        viewModel.startListening()
        viewModel.onMaxKmChange(1)

        packages.packages = packages.packages + pack("3", "far")

        assertEquals(listOf("2"), viewModel.uiState.value.filteredOffers.map { it.pack.id })
    }

    @Test
    fun lastRound_showsWhatClosesWithinTwoHours() {
        packages.packages = listOf(pack("1", "near", to = "12:40"), pack("2", "far", to = "19:30"))
        val viewModel = viewModel() // it is 12:00

        viewModel.startListening()

        assertEquals(listOf("1"), viewModel.uiState.value.lastRound.map { it.offer.pack.id })
        assertEquals(40, viewModel.uiState.value.lastRound.single().minutesLeft)
    }
}
