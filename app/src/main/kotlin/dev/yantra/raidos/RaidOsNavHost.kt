package dev.yantra.raidos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.yantra.raidos.bridge.actions.AppFeature
import dev.yantra.raidos.core.designsystem.FloatingNavBar
import dev.yantra.raidos.core.designsystem.NavTab
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.feature.garage.FuelLogScreen
import dev.yantra.raidos.feature.garage.GarageScreen
import dev.yantra.raidos.feature.garage.ServiceScheduleScreen
import dev.yantra.raidos.feature.garage.SpendingScreen
import dev.yantra.raidos.feature.history.HistoryScreen
import dev.yantra.raidos.feature.history.RideDetailScreen
import dev.yantra.raidos.feature.onboarding.OnboardingScreen
import dev.yantra.raidos.feature.onboarding.Setup
import dev.yantra.raidos.feature.parking.ParkingScreen
import dev.yantra.raidos.feature.ride.HomeScreen
import dev.yantra.raidos.feature.ride.RideScreen
import dev.yantra.raidos.feature.settings.SettingsScreen
import dev.yantra.raidos.nav.notify.liveManeuvers
import dev.yantra.raidos.service.ride.RideService
import kotlinx.coroutines.flow.first

private object Routes {
    const val HOME = "home"
    const val SETUP = "setup"
    const val SETUP_STEP = "setup/{step}"
    const val RIDE = "ride"
    const val HISTORY = "history"
    const val RIDE_DETAIL = "history/{id}"
    const val GARAGE = "garage"
    const val SETTINGS = "settings"
    const val PARKING = "parking"
    const val SCHEDULE = "garage/schedule"
    const val SPENDING = "garage/spending"
    const val FUEL = "garage/fuel"
}

private val tabs = listOf(
    NavTab(Routes.HOME, "Home", RaidIcons.Home),
    NavTab(Routes.RIDE, "Ride", RaidIcons.Ride),
    NavTab(Routes.HISTORY, "History", RaidIcons.History),
    NavTab(Routes.GARAGE, "Garage", RaidIcons.Garage),
    NavTab(Routes.SETTINGS, "Settings", RaidIcons.Settings),
)

/**
 * Top-level navigation: five tabs under the floating bar, plus full-screen destinations.
 *
 * Args:
 *     feature: A screen a voice command or shortcut asked for, opened once setup is done.
 *     onFeatureOpened: Called after [feature] is opened, so it is not opened again.
 */
@Composable
fun RaidOsNavHost(feature: AppFeature? = null, onFeatureOpened: () -> Unit = {}) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val graph = (context.applicationContext as RaidOsApplication).graph
    val data = graph.data
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.HOME
    val openRide: (String) -> Unit = { id -> nav.navigate("history/$id") }
    // Every tab change, the search's jump to Ride included, keeps one saved stack per tab; a plain
    // navigate would park Ride inside Home's saved stack, and the Home tab would restore Ride.
    val selectTab: (String) -> Unit = { key ->
        nav.navigate(key) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val navProvider by graph.nav.collectAsStateWithLifecycle()
    LaunchedEffect(feature) {
        if (feature == null || !Setup.done(context)) return@LaunchedEffect
        when (feature) {
            AppFeature.Fuel -> nav.navigate(Routes.FUEL)

            AppFeature.Parking -> nav.navigate(Routes.PARKING)

            AppFeature.Service -> nav.navigate(Routes.SCHEDULE)

            AppFeature.Ride -> selectTab(Routes.RIDE)

            AppFeature.LastRide -> {
                val last = data.finishedRides().first().firstOrNull()
                if (last == null) selectTab(Routes.HISTORY) else openRide(last.trip.meta.id)
            }

            AppFeature.Sos -> Unit
        }
        onFeatureOpened()
    }
    val content = Modifier.statusBarsPadding().padding(PaddingValues(bottom = 96.dp))

    Box(Modifier.fillMaxSize().background(RaidColors.Ground)) {
        NavHost(nav, startDestination = remember { if (Setup.done(context)) Routes.HOME else Routes.SETUP }) {
            composable(Routes.SETUP) {
                OnboardingScreen(
                    data,
                    onBikePaired = { RideService.connect(context) },
                    onDone = { nav.navigate(Routes.HOME) { popUpTo(Routes.SETUP) { inclusive = true } } },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
            composable(Routes.SETUP_STEP) { e ->
                OnboardingScreen(
                    data,
                    onBikePaired = {},
                    onDone = { nav.popBackStack() },
                    modifier = Modifier.statusBarsPadding(),
                    onlyStep = e.arguments?.getString("step")?.toIntOrNull() ?: 2,
                )
            }
            composable(Routes.HOME) {
                HomeScreen(
                    data,
                    graph.map,
                    onRide = openRide,
                    onParking = { nav.navigate(Routes.PARKING) },
                    nav = navProvider,
                    onRoute = { selectTab(Routes.RIDE) },
                    modifier = content,
                )
            }
            composable(Routes.RIDE) {
                RideScreen(
                    data,
                    graph.map,
                    liveManeuvers,
                    onParking = { nav.navigate(Routes.PARKING) },
                    onRide = openRide,
                    nav = navProvider,
                    onEndRide = { RideService.endRide(context) },
                    modifier = content,
                )
            }
            composable(Routes.HISTORY) { HistoryScreen(data, graph.map, onRide = openRide, modifier = content) }
            composable(Routes.RIDE_DETAIL) { e ->
                RideDetailScreen(
                    data,
                    graph.map,
                    e.arguments?.getString("id").orEmpty(),
                    onBack = { nav.popBackStack() },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
            composable(Routes.GARAGE) {
                GarageScreen(data, onSchedule = {
                    nav.navigate(Routes.SCHEDULE)
                }, onSpending = {
                    nav.navigate(Routes.SPENDING)
                }, onFuel = { nav.navigate(Routes.FUEL) }, modifier = content)
            }
            composable(Routes.SCHEDULE) {
                ServiceScheduleScreen(data, onBack = { nav.popBackStack() }, modifier = Modifier.statusBarsPadding())
            }
            composable(Routes.SPENDING) {
                SpendingScreen(
                    data,
                    onBack = { nav.popBackStack() },
                    onFuel = { nav.navigate(Routes.FUEL) },
                    modifier = Modifier.statusBarsPadding(),
                )
            }
            composable(Routes.FUEL) {
                FuelLogScreen(data, onBack = { nav.popBackStack() }, modifier = Modifier.statusBarsPadding())
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    data = data,
                    onBikePaired = { RideService.connect(context) },
                    onEditBike = { nav.navigate("setup/2") },
                    onPickIntercom = { nav.navigate("setup/3") },
                    navChoice = graph.navChoice.collectAsStateWithLifecycle().value,
                    navStatus = graph.navStatus.collectAsStateWithLifecycle().value,
                    onNavChoice = graph::chooseNav,
                    googleNav = graph.googleNavAvailable,
                    onKeysSaved = graph::keysChanged,
                    modifier = content,
                )
            }
            composable(Routes.PARKING) {
                ParkingScreen(data, graph.map, onBack = { nav.popBackStack() }, modifier = Modifier.statusBarsPadding())
            }
        }
        if (tabs.any { it.key == route }) {
            FloatingNavBar(
                tabs = tabs,
                selectedKey = route,
                onSelect = selectTab,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp),
            )
        }
    }
}
