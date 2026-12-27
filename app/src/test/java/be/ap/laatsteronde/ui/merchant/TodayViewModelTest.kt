package be.ap.laatsteronde.ui.merchant

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.FakeReservationRepository
import be.ap.laatsteronde.data.local.CachedReservation
import be.ap.laatsteronde.data.reservation
import be.ap.laatsteronde.data.FoodPackage
import be.ap.laatsteronde.data.PackageDetails
import be.ap.laatsteronde.data.PackageRepository
import com.google.firebase.FirebaseNetworkException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestCoroutineScheduler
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

/** Tests [TodayViewModel] with a fake instead of Firebase. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {

    private class FakePackageRepository : PackageRepository {
        /** What Firestore sends to the listener: a list, or an error that stops the listening. */
        private val stream = MutableStateFlow<Result<List<FoodPackage>>>(Result.success(emptyList()))

        /** Setting it is like a change in Firestore: the listener gets the new list. */
        var packages: List<FoodPackage>
            get() = stream.value.getOrDefault(emptyList())
            set(value) { stream.value = Result.success(value) }

        fun fail(error: Exception) { stream.value = Result.failure(error) }

        var visibleError: Exception? = null

        /** Like Firestore without internet: the change never finishes. */
        var visibleHangs = false
        val askedDates = mutableListOf<String>()
        val visibleCalls = mutableListOf<Pair<String, Boolean>>()

        override fun myPackagesOn(date: String): Flow<List<FoodPackage>> {
            askedDates += date
            return stream.map { it.getOrThrow() }
        }

        override fun visiblePackagesOn(date: String): Flow<List<FoodPackage>> = emptyFlow()

        override suspend fun createPackage(details: PackageDetails) = Unit

        override suspend fun packageById(packageId: String): FoodPackage? = null

        override suspend fun updatePackage(packageId: String, details: PackageDetails, changeQuantity: Boolean) = Unit

        override suspend fun setVisible(packageId: String, visible: Boolean) {
            if (visibleHangs) awaitCancellation()
            visibleError?.let { throw it }
            visibleCalls += packageId to visible
        }
    }

    private fun pack(id: String, title: String, to: String, visible: Boolean = true) = FoodPackage(
        id = id,
        ownerId = "uid",
        details = PackageDetails(title, "", 400, 1200, 10, "2026-11-25", "18:00", to),
        visible = visible
    )

    private val bread = pack("1", "Brood en koffiekoeken", to = "19:30")
    private val cake = pack("2", "Taart van de dag", to = "19:00", visible = false)

    private lateinit var packages: FakePackageRepository
    private val scheduler = TestCoroutineScheduler() // lets a test move the clock forward

    @Before
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main, which does not exist in a plain JVM test.
        Dispatchers.setMain(UnconfinedTestDispatcher(scheduler))
        packages = FakePackageRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val reservations = FakeReservationRepository()

    private fun viewModel() = TodayViewModel(packages, reservations, today = { "2026-11-25" })

    @Test
    fun reservedCount_addsTheQuantities_ofThisPackageOnly() {
        packages.packages = listOf(bread, cake)
        reservations.shopReservations.value = listOf(
            reservation("a", bagId = "1", quantity = 2),
            reservation("b", bagId = "1", quantity = 1),
            reservation("c", bagId = "1", status = CachedReservation.CANCELLED),
            reservation("d", bagId = "2")
        )
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(3, viewModel.uiState.value.reservedCount("1"))
        assertEquals(1, viewModel.uiState.value.reservedCount("2"))
    }

    @Test
    fun aNewReservation_showsUpWithoutReadingAgain() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        reservations.shopReservations.value = listOf(reservation("a", bagId = "1"))

        assertEquals(1, viewModel.uiState.value.reservedCount("1"))
        assertEquals(1, packages.askedDates.size)
    }

    @Test
    fun noReservationsYet_isNotSaidWhileLoading() {
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.showsNoReservationsYet("1"))
    }

    @Test
    fun noReservationsYet_isSaidAfterTheListWasReadAndIsEmpty() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()

        viewModel.startListening()

        assertTrue(viewModel.uiState.value.showsNoReservationsYet("1"))
    }

    @Test
    fun noReservationsYet_isNotSaidWhenThePackageHasReservations() {
        packages.packages = listOf(bread)
        reservations.shopReservations.value = listOf(reservation("a", bagId = "1"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertFalse(viewModel.uiState.value.showsNoReservationsYet("1"))
        assertTrue("another package has none", viewModel.uiState.value.showsNoReservationsYet("2"))
    }

    @Test
    fun noReservationsYet_isNotSaidAfterAReadError_becauseNobodyKnowsThen() {
        packages.fail(FirebaseNetworkException("offline"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.showsNoReservationsYet("1"))
    }

    @Test
    fun beforeTheFirstList_itIsLoading() {
        val viewModel = viewModel()

        assertTrue(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.packages.isEmpty())
    }

    @Test
    fun listening_showsThePackagesOfToday() {
        packages.packages = listOf(bread, cake)
        val viewModel = viewModel()

        viewModel.startListening()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf(bread, cake), state.packages)
        assertNull(state.errorMessage)
        assertEquals(listOf("2026-11-25"), packages.askedDates) // only today
    }

    @Test
    fun listening_withoutPackages_givesAnEmptyList() {
        val viewModel = viewModel()

        viewModel.startListening()

        assertFalse(viewModel.uiState.value.isLoading)
        assertTrue(viewModel.uiState.value.packages.isEmpty())
        assertNull(viewModel.uiState.value.closingTime)
    }

    @Test
    fun closingTime_isTheLatestEndOfAPickUpWindow() {
        packages.packages = listOf(cake, bread) // 19:00 and 19:30
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals("19:30", viewModel.uiState.value.closingTime)
    }

    @Test
    fun listeningFailsWithoutInternet_showsNoInternet_andTryingAgainWorks() {
        packages.fail(FirebaseNetworkException("offline"))
        val viewModel = viewModel()

        viewModel.startListening()
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isLoading)

        packages.packages = listOf(bread)
        viewModel.startListening() // "opnieuw proberen"

        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(listOf(bread), viewModel.uiState.value.packages)
    }

    @Test
    fun listeningFailsForAnotherReason_showsTheLoadError() {
        packages.fail(IllegalStateException("boom"))
        val viewModel = viewModel()

        viewModel.startListening()

        assertEquals(R.string.error_package_load_failed, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun anErrorLater_keepsTheList() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        packages.fail(FirebaseNetworkException("offline"))

        assertEquals(listOf(bread), viewModel.uiState.value.packages) // the old list is not thrown away
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun aNewPackageInFirestore_showsUpWithoutReadingAgain() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        packages.packages = listOf(bread, cake) // made on "Nieuw pakket"

        assertEquals(listOf(bread, cake), viewModel.uiState.value.packages)
        assertEquals(1, packages.askedDates.size)
    }

    @Test
    fun startingTwice_listensOnce() {
        val viewModel = viewModel()

        viewModel.startListening()
        viewModel.startListening() // for example: the merchant comes back to the app

        assertEquals(1, packages.askedDates.size)
    }

    @Test
    fun afterStopping_startingListensAgain_andTheListStays() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.stopListening() // the app went to the background
        assertEquals(listOf(bread), viewModel.uiState.value.packages)
        viewModel.startListening()

        assertEquals(2, packages.askedDates.size)
        assertEquals(listOf(bread), viewModel.uiState.value.packages)
    }

    @Test
    fun switchingOff_savesAndShowsTheNewState() {
        packages.packages = listOf(bread, cake)
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.onVisibleChange("1", false)

        assertEquals(listOf("1" to false), packages.visibleCalls)
        assertFalse(viewModel.uiState.value.packages.first { it.id == "1" }.visible)
        assertFalse(viewModel.uiState.value.packages.first { it.id == "2" }.visible) // the other stays
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun switchingOn_savesAndShowsTheNewState() {
        packages.packages = listOf(bread, cake)
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.onVisibleChange("2", true)

        assertEquals(listOf("2" to true), packages.visibleCalls)
        assertTrue(viewModel.uiState.value.packages.first { it.id == "2" }.visible)
    }

    @Test
    fun switchingToTheSameState_doesNothing() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.onVisibleChange("1", true) // is visible already

        assertTrue(packages.visibleCalls.isEmpty())
    }

    @Test
    fun switchingAnUnknownPackage_doesNothing() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()

        viewModel.onVisibleChange("nope", false)

        assertTrue(packages.visibleCalls.isEmpty())
        assertEquals(listOf(bread), viewModel.uiState.value.packages)
    }

    @Test
    fun switchWithoutInternet_goesBack_andShowsNoInternet() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()
        packages.visibleError = FirebaseNetworkException("offline")

        viewModel.onVisibleChange("1", false)

        assertTrue(viewModel.uiState.value.packages.single().visible) // back to how it was
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun switchThatNeverFinishes_goesBackAfterTheTimeLimit() {
        packages.packages = listOf(bread)
        val viewModel = viewModel()
        viewModel.startListening()
        packages.visibleHangs = true

        viewModel.onVisibleChange("1", false)
        assertFalse(viewModel.uiState.value.packages.single().visible) // changes at once

        scheduler.advanceTimeBy(SAVE_TIMEOUT_MILLIS + 1)
        scheduler.runCurrent()

        assertTrue(viewModel.uiState.value.packages.single().visible)
        assertEquals(R.string.error_no_internet, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun switchFailsForAnotherReason_goesBack_andShowsTheVisibilityError() {
        packages.packages = listOf(cake)
        val viewModel = viewModel()
        viewModel.startListening()
        packages.visibleError = IllegalStateException("permission denied")

        viewModel.onVisibleChange("2", true)

        assertFalse(viewModel.uiState.value.packages.single().visible)
        assertEquals(R.string.error_package_visibility_failed, viewModel.uiState.value.errorMessage)
    }
}
