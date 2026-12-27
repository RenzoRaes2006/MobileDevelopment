package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.PackageDetails
import be.ap.laatsteronde.data.PackageRepository
import be.ap.laatsteronde.data.PackageSnapshot
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.ShopDetails
import be.ap.laatsteronde.data.ShopRepository
import be.ap.laatsteronde.data.Coordinates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests that "Ontdekken" knows when its list comes from the phone because there is no internet (G1). */
@OptIn(ExperimentalCoroutinesApi::class)
class DiscoverOfflineTest {

    private class FakePackages(first: PackageSnapshot) : PackageRepository {
        val stream = MutableStateFlow(first)

        override fun myPackagesOn(date: String): Flow<List<FoodPackage>> = emptyFlow()
        override fun visiblePackagesOn(date: String): Flow<List<FoodPackage>> = stream.map { it.packages }
        override fun visiblePackagesWithSource(date: String): Flow<PackageSnapshot> = stream
        override suspend fun createPackage(details: PackageDetails) = Unit
        override suspend fun setVisible(packageId: String, visible: Boolean) = Unit

        override suspend fun packageById(packageId: String): FoodPackage? = null

        override suspend fun updatePackage(packageId: String, details: PackageDetails, changeQuantity: Boolean) = Unit
    }

    private class FakeShops(private val shops: List<Shop>) : ShopRepository {
        override suspend fun myShop(): Shop? = null
        override fun allShops(): Flow<List<Shop>> = flowOf(shops)
        override suspend fun saveMyShop(details: ShopDetails) = Unit
    }

    private val dispatcher = UnconfinedTestDispatcher()
    private val shop = Shop(
        ownerId = "near",
        details = ShopDetails("Dichtbij", ShopCategory.BAKER, "Straat", "1", "2000", "Antwerpen", Coordinates(51.2, 4.4))
    )
    private val bag = FoodPackage(
        id = "1",
        ownerId = "near",
        details = PackageDetails("Pakket", "", 400, 1200, 3, "2026-11-25", "18:00", "19:30"),
        visible = true
    )

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(packages: FakePackages) =
        CustomerPackagesViewModel(packages, FakeShops(listOf(shop)), today = { "2026-11-25" }, currentTime = { "12:00" })

    private fun pass(millis: Long) = dispatcher.scheduler.advanceTimeBy(millis)

    @Test
    fun answerOfTheServer_isNotOffline() {
        val viewModel = viewModel(FakePackages(PackageSnapshot(listOf(bag), fromCache = false)))
        viewModel.startListening()
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS * 3)
        assertFalse(viewModel.uiState.value.isOffline)
    }

    @Test
    fun listFromThePhoneThatStays_isOffline() {
        val viewModel = viewModel(FakePackages(PackageSnapshot(listOf(bag), fromCache = true)))
        viewModel.startListening()
        assertFalse("not at once: the server may still answer", viewModel.uiState.value.isOffline)
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS + 1)
        assertTrue(viewModel.uiState.value.isOffline)
        assertEquals(1, viewModel.uiState.value.offers.size)
    }

    @Test
    fun emptyListFromThePhone_isOfflineAndEmpty() {
        val viewModel = viewModel(FakePackages(PackageSnapshot(emptyList(), fromCache = true)))
        viewModel.startListening()
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS + 1)
        assertTrue(viewModel.uiState.value.isOffline)
        assertTrue(viewModel.uiState.value.offers.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun serverAnswersQuickly_neverShowsOffline() {
        val packages = FakePackages(PackageSnapshot(listOf(bag), fromCache = true))
        val viewModel = viewModel(packages)
        viewModel.startListening()
        pass(500)
        packages.stream.value = PackageSnapshot(listOf(bag), fromCache = false)
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS * 3)
        assertFalse(viewModel.uiState.value.isOffline)
    }

    @Test
    fun internetComesBack_offlineGoesAway() {
        val packages = FakePackages(PackageSnapshot(listOf(bag), fromCache = true))
        val viewModel = viewModel(packages)
        viewModel.startListening()
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS + 1)
        assertTrue(viewModel.uiState.value.isOffline)

        packages.stream.value = PackageSnapshot(listOf(bag), fromCache = false)

        assertFalse(viewModel.uiState.value.isOffline)
    }

    @Test
    fun fromCacheAgainAfterOffline_staysOfflineWithoutRestartingTheWait() {
        val packages = FakePackages(PackageSnapshot(listOf(bag), fromCache = true))
        val viewModel = viewModel(packages)
        viewModel.startListening()
        pass(CustomerPackagesViewModel.OFFLINE_GRACE_MILLIS + 1)

        packages.stream.value = PackageSnapshot(emptyList(), fromCache = true)

        assertTrue(viewModel.uiState.value.isOffline)
    }
}
