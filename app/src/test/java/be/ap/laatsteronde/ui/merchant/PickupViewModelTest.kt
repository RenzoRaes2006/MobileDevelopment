package be.ap.laatsteronde.ui.merchant

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FakeReservationRepository
import be.ap.laatsteronde.data.ReservationChangedException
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests "Bestelling afhalen" (H6) with a fake repository instead of Firestore. */
@OptIn(ExperimentalCoroutinesApi::class)
class PickupViewModelTest {

    private val repository = FakeReservationRepository()
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = PickupViewModel(repository, today = { "2026-11-25" })

    private fun PickupViewModel.typeCode(code: String = "ABC234") = onCodeChange(code)

    // --- decidePickup ---

    @Test
    fun decide_nothingFound_isNotFound() {
        assertEquals(PickupResult.NotFound, decidePickup(emptyList(), "2026-11-25"))
    }

    @Test
    fun decide_aReservedOrderOfToday_isReady() {
        val order = reservation("a")
        assertEquals(PickupResult.Ready(listOf(order)), decidePickup(listOf(order), "2026-11-25"))
    }

    @Test
    fun decide_aCustomerWhoComesLate_isStillHelped() {
        val order = reservation("a", date = "2026-11-24")
        assertEquals(PickupResult.Ready(listOf(order)), decidePickup(listOf(order), "2026-11-25"))
    }

    @Test
    fun decide_aFutureOrder_isNotYet() {
        val order = reservation("a", date = "2026-11-27")
        assertEquals(PickupResult.NotYet("2026-11-27"), decidePickup(listOf(order), "2026-11-25"))
    }

    @Test
    fun decide_collectedBefore_isAlreadyCollected() {
        val order = reservation("a", status = CachedReservation.COLLECTED)
        assertEquals(PickupResult.AlreadyCollected, decidePickup(listOf(order), "2026-11-25"))
    }

    @Test
    fun decide_cancelled_isCancelled() {
        val order = reservation("a", status = CachedReservation.CANCELLED)
        assertEquals(PickupResult.Cancelled, decidePickup(listOf(order), "2026-11-25"))
    }

    @Test
    fun decide_onlyTheReservedOnesAreHandedOver_whenOthersWereCollectedBefore() {
        val open = reservation("open")
        val done = reservation("done", status = CachedReservation.COLLECTED)
        assertEquals(PickupResult.Ready(listOf(open)), decidePickup(listOf(done, open), "2026-11-25"))
    }

    @Test
    fun decide_aGroupWithOneDueAndOneFuture_handsOverTheDueOnly() {
        val due = reservation("due")
        val future = reservation("future", date = "2026-11-27")
        assertEquals(PickupResult.Ready(listOf(due)), decidePickup(listOf(future, due), "2026-11-25"))
    }

    // --- the screen ---

    @Test
    fun typing_makesACleanCode_andClearsTheLastAnswer() {
        val viewModel = viewModel()
        viewModel.typeCode("abc-234")
        assertEquals("ABC234", viewModel.uiState.value.code)
        assertTrue(viewModel.uiState.value.canCheck)

        viewModel.onCodeChange("abc2")
        assertFalse(viewModel.uiState.value.canCheck)
        assertNull(viewModel.uiState.value.result)
    }

    @Test
    fun checkingAnIncompleteCode_doesNotAskFirestore() {
        val viewModel = viewModel()
        viewModel.onCodeChange("ABC")

        viewModel.check()

        assertTrue(repository.codeLookups.isEmpty())
    }

    @Test
    fun aRightCode_givesTheOrderToHandOver() {
        val order = reservation("a")
        repository.withCode = listOf(order)
        val viewModel = viewModel()
        viewModel.typeCode()

        viewModel.check()

        assertEquals(listOf("ABC234"), repository.codeLookups)
        assertEquals(PickupResult.Ready(listOf(order)), viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.isChecking)
    }

    @Test
    fun aWrongCode_isNotFound() {
        val viewModel = viewModel()
        viewModel.typeCode("ZZZZZZ")

        viewModel.check()

        assertEquals(PickupResult.NotFound, viewModel.uiState.value.result)
    }

    @Test
    fun withoutInternet_itSaysSo_andFindsNothing() {
        repository.codeError = FirebaseNetworkException("offline")
        val viewModel = viewModel()
        viewModel.typeCode()

        viewModel.check()

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.isChecking)
    }

    @Test
    fun aLookupThatNeverFinishes_endsWithNoInternet() {
        repository.lookupHangs = true
        val viewModel = viewModel()
        viewModel.typeCode()

        viewModel.check()
        assertTrue(viewModel.uiState.value.isChecking)
        dispatcher.scheduler.advanceTimeBy(PickupViewModel.LOOKUP_TIMEOUT_MILLIS + 1)

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isChecking)
    }

    @Test
    fun anotherError_showsTheCheckFailedMessage() {
        repository.codeError = IllegalStateException("boom")
        val viewModel = viewModel()
        viewModel.typeCode()

        viewModel.check()

        assertEquals(R.string.pickup_error_check_failed, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun scanningOurQr_fillsTheCode_andLooksItUpAtOnce() {
        repository.withCode = listOf(reservation("a"))
        val viewModel = viewModel()

        viewModel.onScanned("LR:ABC234")

        assertEquals("ABC234", viewModel.uiState.value.code)
        assertEquals(listOf("ABC234"), repository.codeLookups)
        assertTrue(viewModel.uiState.value.result is PickupResult.Ready)
    }

    @Test
    fun scanningSomethingElse_isRefused_andNothingIsLookedUp() {
        val viewModel = viewModel()
        viewModel.typeCode("K7M3Q")

        viewModel.onScanned("https://example.com")

        assertEquals(R.string.pickup_error_not_a_ticket, viewModel.uiState.value.errorMessage)
        assertEquals("what was typed stays", "K7M3Q", viewModel.uiState.value.code)
        assertTrue(repository.codeLookups.isEmpty())
    }

    @Test
    fun confirming_marksTheOrderAsCollected_andShowsHowMany() {
        val one = reservation("a")
        val two = reservation("b", bagId = "2")
        repository.withCode = listOf(one, two)
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()

        viewModel.confirm()

        assertEquals(listOf(listOf(one, two)), repository.collected)
        assertEquals("one package each", 2, viewModel.uiState.value.collectedCount)
        assertNull(viewModel.uiState.value.result)
        assertFalse(viewModel.uiState.value.isConfirming)
    }

    @Test
    fun theNumberHandedOver_countsPackages_notReservations() {
        repository.withCode = listOf(reservation("a", quantity = 3), reservation("b", bagId = "2", quantity = 2))
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()

        viewModel.confirm()

        assertEquals(5, viewModel.uiState.value.collectedCount)
    }

    @Test
    fun confirmingTwice_marksOnce() {
        repository.withCode = listOf(reservation("a"))
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()

        viewModel.confirm()
        viewModel.confirm() // nothing to confirm any more

        assertEquals(1, repository.collected.size)
    }

    @Test
    fun confirmingWithoutALookup_doesNothing() {
        val viewModel = viewModel()
        viewModel.typeCode()

        viewModel.confirm()

        assertTrue(repository.collected.isEmpty())
    }

    @Test
    fun confirmingWithoutInternet_keepsTheOrderOnTheScreen_andSaysNoInternet() {
        repository.withCode = listOf(reservation("a"))
        repository.collectError = FirebaseNetworkException("offline")
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()

        viewModel.confirm()

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.result is PickupResult.Ready)
        assertNull(viewModel.uiState.value.collectedCount)
        assertFalse(viewModel.uiState.value.isConfirming)
    }

    @Test
    fun aConfirmThatNeverFinishes_endsWithNoInternet() {
        repository.withCode = listOf(reservation("a"))
        repository.collectHangs = true
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()

        viewModel.confirm()
        assertTrue(viewModel.uiState.value.isConfirming)
        dispatcher.scheduler.advanceTimeBy(SAVE_TIMEOUT_MILLIS + 1)

        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isConfirming)
    }

    @Test
    fun whenTheOrderChangedMeanwhile_itLooksAgain() {
        repository.withCode = listOf(reservation("a"))
        repository.collectError = ReservationChangedException()
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()
        // Meanwhile the customer cancelled.
        repository.withCode = listOf(reservation("a", status = CachedReservation.CANCELLED))

        viewModel.confirm()

        assertEquals(R.string.pickup_error_changed, viewModel.uiState.value.errorMessage)
        assertEquals("it looked again", 2, repository.codeLookups.size)
        assertEquals("and sees how it stands now", PickupResult.Cancelled, viewModel.uiState.value.result)
    }

    @Test
    fun reset_makesAnEmptyScreen_forTheNextCustomer() {
        repository.withCode = listOf(reservation("a"))
        val viewModel = viewModel()
        viewModel.typeCode()
        viewModel.check()
        viewModel.confirm()

        viewModel.reset()

        assertEquals(PickupUiState(), viewModel.uiState.value)
    }
}
