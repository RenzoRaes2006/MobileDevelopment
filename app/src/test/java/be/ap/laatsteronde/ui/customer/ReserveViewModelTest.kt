package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.Coordinates
import be.ap.laatsteronde.data.FakeReservationRepository
import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.PackageDetails
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.ShopDetails
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReserveViewModelTest {

    private val repository = FakeReservationRepository()
    private val offer = PackageOffer(
        FoodPackage("1", "uid", PackageDetails("Brood", "", 400, 1200, 3, "2026-11-25", "18:00", "19:30"), true),
        Shop("uid", ShopDetails("Bakkerij", ShopCategory.BAKER, "Straat", "1", "2000", "Antwerpen", Coordinates(51.2, 4.4))),
        100.0
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun quantity_staysBetweenOneAndWhatIsLeft() {
        val viewModel = ReserveViewModel(repository)

        viewModel.onQuantityChange(9, left = 3)
        assertEquals(3, viewModel.uiState.value.quantity)
        viewModel.onQuantityChange(0, left = 3)
        assertEquals(1, viewModel.uiState.value.quantity)
    }

    @Test
    fun reserving_givesTheIdOfTheReservation() {
        val viewModel = ReserveViewModel(repository)
        viewModel.onQuantityChange(2, left = 3)

        viewModel.onReserve(offer)

        assertEquals(listOf("1" to 2), repository.reserveCalls)
        assertEquals("reservation-1", viewModel.uiState.value.reservedId)
    }

    @Test
    fun notEnoughLeft_showsAMessage() {
        repository.reserveResult = null
        val viewModel = ReserveViewModel(repository)

        viewModel.onReserve(offer)

        assertEquals(R.string.error_reserve_not_enough, viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.reservedId)
    }

    @Test
    fun withoutInternet_showsNoInternet() {
        repository.reserveError = FirebaseNetworkException("offline")
        val viewModel = ReserveViewModel(repository)

        viewModel.onReserve(offer)

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun tappingTwiceWhileSaving_reservesOnce() {
        repository.reserveHangs = true
        val viewModel = ReserveViewModel(repository)

        viewModel.onReserve(offer)
        viewModel.onReserve(offer)

        assertEquals(1, repository.reserveCalls.size)
    }
}
