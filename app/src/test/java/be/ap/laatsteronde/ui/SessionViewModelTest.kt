package be.ap.laatsteronde.ui

import be.ap.laatsteronde.data.UserRepository
import be.ap.laatsteronde.data.UserRole
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Tests the choice of the first screen in [SessionViewModel], also without internet (G1). */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {

    private class FakeRepository(
        private val loggedIn: Boolean = true,
        private val role: UserRole? = null,
        private val error: Exception? = null
    ) : UserRepository {
        var loggedOut = false

        override suspend fun currentRole(): UserRole? {
            error?.let { throw it }
            return role
        }

        override fun isLoggedIn() = loggedIn && !loggedOut
        override fun logout() { loggedOut = true }
        override suspend fun register(name: String, email: String, password: String, role: UserRole) = Unit
        override suspend fun login(email: String, password: String) = Unit
        override suspend fun sendPasswordReset(email: String) = Unit
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun firestoreError(code: Code) = FirebaseFirestoreException("test", code)

    @Test
    fun notSignedIn_opensLogin() {
        val viewModel = SessionViewModel(FakeRepository(loggedIn = false))
        assertEquals(Routes.LOGIN, viewModel.startRoute.value)
    }

    @Test
    fun customer_opensCustomerHome() {
        val viewModel = SessionViewModel(FakeRepository(role = UserRole.CUSTOMER))
        assertEquals(Routes.CUSTOMER_HOME, viewModel.startRoute.value)
    }

    @Test
    fun merchant_opensMerchantHome() {
        val viewModel = SessionViewModel(FakeRepository(role = UserRole.MERCHANT))
        assertEquals(Routes.MERCHANT_HOME, viewModel.startRoute.value)
    }

    @Test
    fun noInternet_opensLoginButStaysSignedIn() {
        val repository = FakeRepository(error = firestoreError(Code.UNAVAILABLE))
        val viewModel = SessionViewModel(repository)
        assertEquals(Routes.LOGIN, viewModel.startRoute.value)
        assertFalse(repository.loggedOut)
    }

    @Test
    fun unknownError_staysSignedIn() {
        val repository = FakeRepository(error = IOException("boom"))
        val viewModel = SessionViewModel(repository)
        assertEquals(Routes.LOGIN, viewModel.startRoute.value)
        assertFalse(repository.loggedOut)
    }

    @Test
    fun profileMissing_signsOut() {
        val repository = FakeRepository(role = null)
        val viewModel = SessionViewModel(repository)
        assertEquals(Routes.LOGIN, viewModel.startRoute.value)
        assertTrue(repository.loggedOut)
    }

    @Test
    fun profileNotAllowed_signsOut() {
        val repository = FakeRepository(error = firestoreError(Code.PERMISSION_DENIED))
        val viewModel = SessionViewModel(repository)
        assertEquals(Routes.LOGIN, viewModel.startRoute.value)
        assertTrue(repository.loggedOut)
    }
}
