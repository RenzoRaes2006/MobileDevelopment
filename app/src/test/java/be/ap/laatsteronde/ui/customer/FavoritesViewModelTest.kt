package be.ap.laatsteronde.ui.customer

import be.ap.laatsteronde.R
import be.ap.laatsteronde.data.Coordinates
import be.ap.laatsteronde.data.FavoriteStore
import be.ap.laatsteronde.data.Shop
import be.ap.laatsteronde.data.ShopCategory
import be.ap.laatsteronde.data.ShopDetails
import be.ap.laatsteronde.data.local.FavoriteShop
import be.ap.laatsteronde.data.toFavorite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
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

/** Tests the hearts (K12) in [FavoritesViewModel] with a fake store instead of Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class FavoritesViewModelTest {

    private class FakeStore : FavoriteStore {
        val saved = MutableStateFlow<List<FavoriteShop>>(emptyList())
        var failWith: Exception? = null
        private var clock = 0L

        override fun favorites(): Flow<List<FavoriteShop>> = saved

        override suspend fun toggle(shop: Shop): Boolean {
            failWith?.let { throw it }
            return if (saved.value.any { it.shopId == shop.ownerId }) {
                saved.value = saved.value.filterNot { it.shopId == shop.ownerId }
                false
            } else {
                saved.value = listOf(shop.toFavorite("customer", ++clock)) + saved.value
                true
            }
        }

        override suspend fun remove(shopId: String) {
            failWith?.let { throw it }
            saved.value = saved.value.filterNot { it.shopId == shopId }
        }
    }

    private val bakery = shop("bakery", "Bakkerij De Korenaar")
    private val market = shop("market", "Markt Zuid")

    private fun shop(id: String, name: String) = Shop(
        ownerId = id,
        details = ShopDetails(name, ShopCategory.BAKER, "Straat", "1", "2000", "Antwerpen", Coordinates(51.2, 4.4))
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun withoutFavorites_theListIsEmpty_andNotLoading() {
        val viewModel = FavoritesViewModel(FakeStore())

        val state = viewModel.uiState.value

        assertFalse(state.isLoading)
        assertTrue(state.favorites.isEmpty())
        assertTrue(state.shopIds.isEmpty())
    }

    @Test
    fun tappingTheHeart_makesTheShopAFavorite_andTappingAgainRemovesIt() {
        val viewModel = FavoritesViewModel(FakeStore())

        viewModel.onToggle(bakery)
        assertTrue(viewModel.uiState.value.isFavorite("bakery"))
        assertEquals(setOf("bakery"), viewModel.uiState.value.shopIds)

        viewModel.onToggle(bakery)
        assertFalse(viewModel.uiState.value.isFavorite("bakery"))
        assertTrue(viewModel.uiState.value.favorites.isEmpty())
    }

    @Test
    fun theLastSavedFavoriteComesFirst_andTheCopyHasTheShopData() {
        val viewModel = FavoritesViewModel(FakeStore())

        viewModel.onToggle(bakery)
        viewModel.onToggle(market)

        val favorites = viewModel.uiState.value.favorites
        assertEquals(listOf("market", "bakery"), favorites.map { it.shopId })
        assertEquals("Bakkerij De Korenaar", favorites.last().name)
        assertEquals("bakker", favorites.last().category)
        assertEquals("2000", favorites.last().postcode)
    }

    @Test
    fun removingFromTheTab_removesOnlyThatShop() {
        val viewModel = FavoritesViewModel(FakeStore())
        viewModel.onToggle(bakery)
        viewModel.onToggle(market)

        viewModel.onRemove("bakery")

        assertEquals(listOf("market"), viewModel.uiState.value.favorites.map { it.shopId })
    }

    @Test
    fun removingAShopThatIsNoFavorite_doesNothing() {
        val viewModel = FavoritesViewModel(FakeStore())
        viewModel.onToggle(bakery)

        viewModel.onRemove("nobody")

        assertEquals(listOf("bakery"), viewModel.uiState.value.favorites.map { it.shopId })
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun whenSavingFails_theListStays_andAMessageShows() {
        val store = FakeStore()
        val viewModel = FavoritesViewModel(store)
        viewModel.onToggle(bakery)
        store.failWith = IllegalStateException("disk full")

        viewModel.onToggle(market)

        assertEquals(listOf("bakery"), viewModel.uiState.value.favorites.map { it.shopId })
        assertEquals(R.string.error_favorites_failed, viewModel.uiState.value.errorMessage)
    }

    @Test
    fun aSuccessfulChange_clearsTheMessage() {
        val store = FakeStore()
        val viewModel = FavoritesViewModel(store)
        store.failWith = IllegalStateException("disk full")
        viewModel.onToggle(bakery)
        assertEquals(R.string.error_favorites_failed, viewModel.uiState.value.errorMessage)

        store.failWith = null
        viewModel.onToggle(bakery)

        assertNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.isFavorite("bakery"))
    }

    @Test
    fun whenTheStoreCannotBeRead_itStopsLoading_andShowsAMessage() {
        val broken = object : FavoriteStore {
            override fun favorites(): Flow<List<FavoriteShop>> = flow { error("Nobody is signed in") }
            override suspend fun toggle(shop: Shop) = false
            override suspend fun remove(shopId: String) = Unit
        }

        val viewModel = FavoritesViewModel(broken)

        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(R.string.error_favorites_failed, viewModel.uiState.value.errorMessage)
    }
}
