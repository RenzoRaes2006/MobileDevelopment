package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FakeReservationRepository
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.data.reservation
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModelTest {

    private val repository = FakeReservationRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OrdersViewModel(repository, today = { "2026-11-25" }, currentTime = { "19:00" })

    @Test
    fun orderDate_isShortAndInDutch() {
        assertEquals("wo 25 nov", formatOrderDate("2026-11-25"))
        assertEquals("geen datum", formatOrderDate("geen datum"))
    }

    @Test
    fun orders_areSplitInActiveAndPast() {
        val open = reservation("open")
        val over = reservation("over", to = "18:30")
        val yesterday = reservation("yesterday", date = "2026-11-24")
        val collected = reservation("collected", status = CachedReservation.COLLECTED)
        repository.orders.value = listOf(open, over, yesterday, collected)

        val state = viewModel().uiState.value

        assertEquals(listOf(open), state.active)
        assertEquals(listOf(over, yesterday, collected), state.past)
    }

    @Test
    fun openingTheScreenLater_movesAFinishedOrderToThePast() {
        var now = "19:00"
        repository.orders.value = listOf(reservation("open"))
        val viewModel = OrdersViewModel(repository, today = { "2026-11-25" }, currentTime = { now })

        now = "19:45"
        viewModel.startSync()

        assertTrue(viewModel.uiState.value.active.isEmpty())
        assertEquals(1, viewModel.uiState.value.past.size)
    }

    @Test
    fun withoutConnection_theSavedOrdersStay_andItSaysOffline() {
        repository.orders.value = listOf(reservation("open"))
        repository.offline.value = true
        val viewModel = viewModel()

        viewModel.startSync()

        assertTrue(viewModel.uiState.value.isOffline)
        assertEquals(1, viewModel.uiState.value.active.size)
    }

    @Test
    fun aFailingListener_keepsTheOrders_andShowsWhy() {
        repository.orders.value = listOf(reservation("open"))
        repository.syncError = FirebaseNetworkException("offline")
        val viewModel = viewModel()

        viewModel.startSync()

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertEquals(1, viewModel.uiState.value.active.size)
    }
}
