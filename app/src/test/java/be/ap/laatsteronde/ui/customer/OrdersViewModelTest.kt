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
import be.ap.laatsteronde.ui.merchant.SAVE_TIMEOUT_MILLIS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OrdersViewModelTest {

    private val repository = FakeReservationRepository()

    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OrdersViewModel(repository, today = { "2026-11-25" }, currentTime = { "19:00" })

    @Test
    fun orderDate_isShortAndInDutch() {
        assertEquals("wo 25 nov", formatOrderDate("2026-11-25"))
        assertEquals("geen datum", formatOrderDate("geen datum"))
    }

    /** [count] finished orders, with ids "p01".."pNN": "p01" is the newest. */
    private fun pastOrders(count: Int) = (1..count).map {
        reservation("p%02d".format(it), date = "2026-11-%02d".format(25 - it), status = CachedReservation.COLLECTED)
    }

    @Test
    fun aLongHistory_showsOnlyTheFirstPage() {
        repository.orders.value = pastOrders(12)
        val viewModel = viewModel()
        viewModel.startSync()

        val state = viewModel.uiState.value
        assertEquals(12, state.past.size)
        assertEquals(PAST_PAGE_SIZE, state.visiblePast.size)
        assertEquals((1..PAST_PAGE_SIZE).map { "p%02d".format(it) }, state.visiblePast.map { it.id })
        assertEquals(12 - PAST_PAGE_SIZE, state.hiddenPastCount)
    }

    @Test
    fun showMore_addsOnePageEachTime_untilEverythingIsShown() {
        repository.orders.value = pastOrders(12)
        val viewModel = viewModel()
        viewModel.startSync()

        viewModel.showMorePast()
        assertEquals(2 * PAST_PAGE_SIZE, viewModel.uiState.value.visiblePast.size)
        assertEquals(2, viewModel.uiState.value.hiddenPastCount)

        viewModel.showMorePast()
        assertEquals(12, viewModel.uiState.value.visiblePast.size)
        assertEquals(0, viewModel.uiState.value.hiddenPastCount)

        viewModel.showMorePast()
        assertEquals("nothing more to show", 12, viewModel.uiState.value.visiblePast.size)
        assertEquals(0, viewModel.uiState.value.hiddenPastCount)
    }

    @Test
    fun aShortHistory_hasNothingHidden() {
        repository.orders.value = pastOrders(PAST_PAGE_SIZE)
        val viewModel = viewModel()
        viewModel.startSync()

        assertEquals(PAST_PAGE_SIZE, viewModel.uiState.value.visiblePast.size)
        assertEquals(0, viewModel.uiState.value.hiddenPastCount)
    }

    @Test
    fun theShownPages_stayWhenTheOrdersAreSyncedAgain() {
        repository.orders.value = pastOrders(12)
        val viewModel = viewModel()
        viewModel.startSync()
        viewModel.showMorePast()

        repository.orders.value = pastOrders(13)

        assertEquals(2 * PAST_PAGE_SIZE, viewModel.uiState.value.visiblePast.size)
        assertEquals(3, viewModel.uiState.value.hiddenPastCount)
    }

    @Test
    fun activeOrders_areNeverHiddenByThePages() {
        repository.orders.value = pastOrders(8) + reservation("open")
        val viewModel = viewModel()
        viewModel.startSync()

        assertEquals(listOf("open"), viewModel.uiState.value.active.map { it.id })
        assertEquals(PAST_PAGE_SIZE, viewModel.uiState.value.visiblePast.size)
    }

    @Test
    fun twoActiveOrdersWithTheSameCode_areOneGroupOnTheScreen() {
        repository.orders.value = listOf(reservation("a", bagId = "1"), reservation("b", bagId = "2"))
        val viewModel = viewModel()
        viewModel.startSync()

        val state = viewModel.uiState.value
        assertEquals("both are still active orders", 2, state.active.size)
        assertEquals(1, state.activeGroups.size)
        assertEquals(listOf("a", "b"), state.activeGroups.single().reservationIds)
        assertEquals(2, state.activeGroups.single().lines.size)
    }

    @Test
    fun theTicket_findsTheWholeGroup_fromTheNewestReservation() {
        repository.orders.value = listOf(reservation("a", bagId = "1"), reservation("b", bagId = "2"))
        val viewModel = viewModel()
        viewModel.startSync()

        assertEquals(listOf("a", "b"), viewModel.uiState.value.groupWithReservation("b")?.reservationIds)
        assertEquals(null, viewModel.uiState.value.groupWithReservation("unknown"))
    }

    @Test
    fun aCollectedOrder_isNotPartOfTheActiveGroup() {
        repository.orders.value = listOf(
            reservation("a", bagId = "1", status = CachedReservation.COLLECTED),
            reservation("b", bagId = "2")
        )
        val viewModel = viewModel()
        viewModel.startSync()

        assertEquals(listOf("b"), viewModel.uiState.value.activeGroups.single().reservationIds)
        assertEquals(null, viewModel.uiState.value.groupWithReservation("a"))
    }

    // --- cancelling (K11) ---

    private fun cancelFixture(): OrdersViewModel {
        repository.orders.value = listOf(reservation("a", bagId = "1"), reservation("b", bagId = "2"))
        return viewModel().also { it.startSync() }
    }

    private fun OrdersViewModel.lineOf(bagId: String) =
        uiState.value.activeGroups.single().lines.first { it.bagId == bagId }

    @Test
    fun askingToCancel_opensTheQuestion_andDoesNotCancelYet() {
        val viewModel = cancelFixture()

        viewModel.askCancel(viewModel.lineOf("1"))

        assertEquals("1", viewModel.uiState.value.cancelling?.bagId)
        assertTrue(repository.cancelled.isEmpty())
    }

    @Test
    fun keeping_closesTheQuestion_withoutCancelling() {
        val viewModel = cancelFixture()
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.dismissCancel()

        assertNull(viewModel.uiState.value.cancelling)
        assertTrue(repository.cancelled.isEmpty())
    }

    @Test
    fun confirming_cancelsOnlyTheReservationsOfThatLine() {
        val viewModel = cancelFixture()
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.confirmCancel()

        assertEquals(listOf(listOf("a")), repository.cancelled.map { list -> list.map { it.id } })
        assertNull(viewModel.uiState.value.cancelling)
        assertFalse(viewModel.uiState.value.isCancelling)
        assertNull(viewModel.uiState.value.cancelErrorMessage)
        // The other package stays in the order; the cancelled one is gone from the active ones.
        assertEquals(listOf("b"), viewModel.uiState.value.activeGroups.single().reservationIds)
    }

    @Test
    fun cancellingTheOnlyLine_movesTheOrderToThePast() {
        repository.orders.value = listOf(reservation("a"))
        val viewModel = viewModel()
        viewModel.startSync()
        viewModel.askCancel(viewModel.uiState.value.activeGroups.single().lines.single())

        viewModel.confirmCancel()

        assertTrue(viewModel.uiState.value.activeGroups.isEmpty())
        assertEquals(listOf("a"), viewModel.uiState.value.past.map { it.id })
        assertEquals(CachedReservation.CANCELLED, viewModel.uiState.value.past.single().status)
    }

    @Test
    fun aLineOfTwoReservations_cancelsBoth() {
        repository.orders.value = listOf(reservation("a", bagId = "1"), reservation("b", bagId = "1"))
        val viewModel = viewModel()
        viewModel.startSync()
        viewModel.askCancel(viewModel.uiState.value.activeGroups.single().lines.single())

        viewModel.confirmCancel()

        assertEquals(listOf("a", "b"), repository.cancelled.single().map { it.id })
    }

    @Test
    fun confirmingWithoutAQuestion_doesNothing() {
        val viewModel = cancelFixture()

        viewModel.confirmCancel()

        assertTrue(repository.cancelled.isEmpty())
    }

    @Test
    fun withoutInternet_theOrderStays_andItSaysNoInternet() {
        val viewModel = cancelFixture()
        repository.cancelError = FirebaseNetworkException("offline")
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.confirmCancel()

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.cancelErrorMessage)
        assertEquals(2, viewModel.uiState.value.active.size)
        assertNull(viewModel.uiState.value.cancelling)
        assertFalse(viewModel.uiState.value.isCancelling)
    }

    @Test
    fun aCancelThatNeverFinishes_endsWithNoInternet() {
        val viewModel = cancelFixture()
        repository.cancelHangs = true
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.confirmCancel()
        assertTrue(viewModel.uiState.value.isCancelling)
        dispatcher.scheduler.advanceTimeBy(SAVE_TIMEOUT_MILLIS + 1)

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.cancelErrorMessage)
        assertFalse(viewModel.uiState.value.isCancelling)
    }

    @Test
    fun whenTheOrderWasCollectedMeanwhile_itSaysSo() {
        val viewModel = cancelFixture()
        repository.cancelError = be.ap.laatsteronde.data.ReservationChangedException()
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.confirmCancel()

        assertEquals(R.string.error_cancel_changed, viewModel.uiState.value.cancelErrorMessage)
        assertNull(viewModel.uiState.value.cancelling)
    }

    @Test
    fun anotherError_showsTheCancelFailedMessage() {
        val viewModel = cancelFixture()
        repository.cancelError = IllegalStateException("boom")
        viewModel.askCancel(viewModel.lineOf("1"))

        viewModel.confirmCancel()

        assertEquals(R.string.error_cancel_failed, viewModel.uiState.value.cancelErrorMessage)
    }

    @Test
    fun askingAgain_clearsTheOldMessage() {
        val viewModel = cancelFixture()
        repository.cancelError = IllegalStateException("boom")
        viewModel.askCancel(viewModel.lineOf("1"))
        viewModel.confirmCancel()

        viewModel.askCancel(viewModel.lineOf("1"))

        assertNull(viewModel.uiState.value.cancelErrorMessage)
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
