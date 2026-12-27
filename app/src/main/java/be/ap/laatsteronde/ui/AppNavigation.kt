package be.ap.laatsteronde.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import be.ap.laatsteronde.ui.auth.LoginScreen
import be.ap.laatsteronde.ui.auth.RegisterScreen
import be.ap.laatsteronde.ui.customer.CustomerHomeScreen
import be.ap.laatsteronde.ui.customer.CustomerPackagesViewModel
import be.ap.laatsteronde.ui.customer.FavoritesViewModel
import be.ap.laatsteronde.ui.customer.OrdersViewModel
import be.ap.laatsteronde.ui.customer.PackageDetailScreen
import be.ap.laatsteronde.ui.customer.ReserveViewModel
import be.ap.laatsteronde.ui.customer.TicketScreen
import be.ap.laatsteronde.ui.merchant.MerchantHomeScreen
import be.ap.laatsteronde.ui.merchant.NewPackageScreen
import be.ap.laatsteronde.ui.merchant.PackageReservationsScreen
import be.ap.laatsteronde.ui.merchant.PickupScreen
import be.ap.laatsteronde.ui.merchant.PickupViewModel
import be.ap.laatsteronde.ui.merchant.TodayViewModel

/** Route names of all screens. */
object Routes {
    const val START = "start"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val CUSTOMER_HOME = "customer_home"
    const val MERCHANT_HOME = "merchant_home"
    const val NEW_PACKAGE = "new_package"
    const val EDIT_PACKAGE = "edit_package/{packageId}"
    const val PICKUP = "pickup"
    const val PACKAGE_DETAIL = "package_detail/{packageId}"

    const val TICKET = "ticket/{reservationId}"
    const val PACKAGE_RESERVATIONS = "package_reservations/{packageId}"

    fun ticket(reservationId: String) = "ticket/$reservationId"
    fun editPackage(packageId: String) = "edit_package/$packageId"
    fun packageReservations(packageId: String) = "package_reservations/$packageId"

    /** The route of the detail of one package, with its id filled in. */
    fun packageDetail(packageId: String) = "package_detail/$packageId"
}

/**
 * All screens of the app and how you move between them.
 * The app opens on [Routes.START], which checks who is signed in and
 * forwards to the login screen or to the home screen of the user's role.
 */
@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    sessionViewModel: SessionViewModel = viewModel()
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.START,
        modifier = modifier
    ) {
        composable(Routes.START) {
            val startRoute by sessionViewModel.startRoute.collectAsStateWithLifecycle()
            // Leave the start screen once we know where to go, and remove it from the back stack.
            LaunchedEffect(startRoute) {
                startRoute?.let { navController.navigateAndClear(it, from = Routes.START) }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onLoggedIn = { role ->
                    navController.navigateAndClear(homeRouteFor(role), from = Routes.LOGIN)
                },
                onRegisterClick = { navController.navigate(Routes.REGISTER) }
            )
        }
        composable(Routes.REGISTER) {
            RegisterScreen(
                onRegistered = { role ->
                    // Remove the register screen from the back stack,
                    // so the back button does not return to it.
                    navController.navigateAndClear(homeRouteFor(role), from = Routes.REGISTER)
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.CUSTOMER_HOME) { entry ->
            // The ticket screen leaves a note here when the customer wants to see the orders.
            val openOrders by entry.savedStateHandle.getStateFlow(OPEN_ORDERS, false).collectAsStateWithLifecycle()
            CustomerHomeScreen(
                openOrders = openOrders,
                onOrdersOpened = { entry.savedStateHandle[OPEN_ORDERS] = false },
                onLogout = { logout(navController, sessionViewModel) },
                onOpenPackage = { packageId -> navController.navigate(Routes.packageDetail(packageId)) }
            )
        }
        composable(
            route = Routes.PACKAGE_DETAIL,
            arguments = listOf(navArgument("packageId") { type = NavType.StringType })
        ) { entry ->
            val packageId = entry.arguments?.getString("packageId").orEmpty()
            // The detail uses the same ViewModel as the customer home (the realtime list of packages), so it
            // asks for the ViewModel of that screen instead of making a new one.
            val homeEntry = remember(entry) { navController.getBackStackEntry(Routes.CUSTOMER_HOME) }
            val packagesViewModel: CustomerPackagesViewModel = viewModel(
                viewModelStoreOwner = homeEntry,
                factory = CustomerPackagesViewModel.factory()
            )
            // The heart is the same one as on Ontdekken and in the tab Favorieten: one ViewModel for the customer home.
            val favoritesViewModel: FavoritesViewModel = viewModel(
                viewModelStoreOwner = homeEntry,
                factory = FavoritesViewModel.factory(LocalContext.current)
            )
            val favoritesState by favoritesViewModel.uiState.collectAsStateWithLifecycle()
            val shopId = packagesViewModel.uiState.collectAsStateWithLifecycle().value.offerWithId(packageId)?.shop?.ownerId
            PackageDetailScreen(
                packageId = packageId,
                viewModel = packagesViewModel,
                isFavorite = shopId != null && favoritesState.isFavorite(shopId),
                onToggleFavorite = favoritesViewModel::onToggle,
                reserveViewModel = viewModel(factory = ReserveViewModel.factory(LocalContext.current)),
                // The detail leaves the back stack: "back" on the ticket goes to the list.
                onReserved = { navController.navigateAndClear(Routes.ticket(it), from = Routes.PACKAGE_DETAIL) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.TICKET,
            arguments = listOf(navArgument("reservationId") { type = NavType.StringType })
        ) { entry ->
            val homeEntry = remember(entry) { navController.getBackStackEntry(Routes.CUSTOMER_HOME) }
            TicketScreen(
                reservationId = entry.arguments?.getString("reservationId").orEmpty(),
                viewModel = viewModel(
                    viewModelStoreOwner = homeEntry,
                    factory = OrdersViewModel.factory(LocalContext.current)
                ),
                onShowOrders = {
                    homeEntry.savedStateHandle[OPEN_ORDERS] = true
                    navController.popBackStack()
                },
                onKeepLooking = { navController.popBackStack() }
            )
        }
        composable(Routes.MERCHANT_HOME) {
            MerchantHomeScreen(
                onNewPackage = { navController.navigate(Routes.NEW_PACKAGE) },
                onOpenReservations = { navController.navigate(Routes.packageReservations(it)) },
                onPickup = { navController.navigate(Routes.PICKUP) },
                onEditPackage = { navController.navigate(Routes.editPackage(it)) },
                onLogout = { logout(navController, sessionViewModel) }
            )
        }
        composable(
            route = Routes.EDIT_PACKAGE,
            arguments = listOf(navArgument("packageId") { type = NavType.StringType })
        ) {
            // The same form as for a new package: the ViewModel reads "packageId" and fills the fields (H7).
            NewPackageScreen(onDone = { navController.popBackStack() })
        }
        composable(Routes.PICKUP) {
            PickupScreen(
                viewModel = viewModel(factory = PickupViewModel.factory(LocalContext.current)),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.PACKAGE_RESERVATIONS,
            arguments = listOf(navArgument("packageId") { type = NavType.StringType })
        ) { entry ->
            // Same ViewModel as "Vandaag": it already has the packages and the reservations.
            val homeEntry = remember(entry) { navController.getBackStackEntry(Routes.MERCHANT_HOME) }
            PackageReservationsScreen(
                packageId = entry.arguments?.getString("packageId").orEmpty(),
                viewModel = viewModel(
                    viewModelStoreOwner = homeEntry,
                    factory = TodayViewModel.factory(LocalContext.current)
                ),
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.NEW_PACKAGE) {
            // The cross and a successful save both go back to "Vandaag"; its realtime list already has the new package.
            NewPackageScreen(onDone = { navController.popBackStack() })
        }
    }
}

private const val OPEN_ORDERS = "openOrders"

private fun logout(navController: NavHostController, sessionViewModel: SessionViewModel) {
    sessionViewModel.logout()
    // Clear the whole back stack, so the back button cannot return to a screen of the old user.
    navController.navigate(Routes.LOGIN) {
        popUpTo(navController.graph.id) { inclusive = true }
    }
}

private fun NavHostController.navigateAndClear(route: String, from: String) {
    navigate(route) { popUpTo(from) { inclusive = true } }
}
