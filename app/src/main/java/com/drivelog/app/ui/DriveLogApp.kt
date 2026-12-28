package com.drivelog.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.drivelog.app.AppContainer
import com.drivelog.app.ui.glass.GlassBackground
import com.drivelog.app.ui.glass.GlassScene
import com.drivelog.app.ui.glass.GlassTabs
import com.drivelog.app.ui.glass.LimitedFontScale
import com.drivelog.app.ui.history.HistoryScreen
import com.drivelog.app.ui.history.HistoryViewModel
import com.drivelog.app.ui.navigation.ABOUT_ROUTE
import com.drivelog.app.ui.navigation.LICENSES_ROUTE
import com.drivelog.app.ui.navigation.TRIP_ID
import com.drivelog.app.ui.navigation.TRIP_ROUTE
import com.drivelog.app.ui.navigation.Tab
import com.drivelog.app.ui.navigation.tripRoute
import com.drivelog.app.ui.record.RecordScreen
import com.drivelog.app.ui.record.RecordViewModel
import com.drivelog.app.ui.settings.AboutScreen
import com.drivelog.app.ui.settings.LicensesScreen
import com.drivelog.app.ui.settings.SettingsScreen
import com.drivelog.app.ui.settings.SettingsState
import com.drivelog.app.ui.settings.SettingsViewModel
import com.drivelog.app.ui.settings.text
import com.drivelog.app.ui.stats.StatsScreen
import com.drivelog.app.ui.stats.StatsViewModel
import com.drivelog.app.ui.trip.TripScreen
import com.drivelog.app.ui.trip.TripViewModel

@Composable
fun DriveLogApp(
    container: AppContainer,
    settingsViewModel: SettingsViewModel,
    settings: SettingsState,
) {
    // Here and not on the settings page, which may be closed before a backup is finished.
    val context = LocalContext.current
    val resources by rememberUpdatedState(LocalResources.current)
    LaunchedEffect(settingsViewModel) {
        settingsViewModel.messages.collect { message ->
            Toast.makeText(context, message.text(resources), Toast.LENGTH_LONG).show()
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()

    // On a phone in landscape the height is needed for other things.
    val window = LocalWindowInfo.current.containerDpSize
    val isCompact = window.height < 480.dp && window.width >= 480.dp
    val barHeight = if (isCompact) 48.dp else 64.dp
    // Without the keyboard: only dialogs have text fields, and those move by themselves.
    val screenEdges = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    val direction = LocalLayoutDirection.current
    val barMargin = screenEdges.calculateBottomPadding().coerceAtLeast(if (isCompact) 8.dp else 12.dp)

    GlassScene(
        content = {
            GlassScene(content = { GlassBackground() }) {
                Pages(
                    container = container,
                    settingsViewModel = settingsViewModel,
                    settings = settings,
                    navController = navController,
                    contentPadding = screenEdges.withBottom(barMargin + barHeight + 8.dp),
                )
            }
        },
    ) {
        LimitedFontScale(1.15f) {
            NavigationBar(
                // Just after a rotation the entry is not known yet, but the destination is.
                selected = Tab.of(
                    (backStackEntry?.destination ?: navController.currentDestination)?.route,
                ),
                onSelect = navController::openTab,
                height = barHeight,
                isCompact = isCompact,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = screenEdges.calculateStartPadding(direction) + 16.dp,
                        end = screenEdges.calculateEndPadding(direction) + 16.dp,
                        bottom = barMargin,
                    ),
            )
        }
    }
}

@Composable
private fun Pages(
    container: AppContainer,
    settingsViewModel: SettingsViewModel,
    settings: SettingsState,
    navController: NavHostController,
    contentPadding: PaddingValues,
) {
    val currentSettings by rememberUpdatedState(settings)
    val padding by rememberUpdatedState(contentPadding)

    NavHost(navController, startDestination = Tab.RECORD.route) {
        composable(Tab.RECORD.route) {
            RecordScreen(
                viewModel = viewModel(
                    factory = RecordViewModel.factory(
                        container.tripTracker,
                        container.settingsRepository,
                    ),
                ),
                unitSystem = currentSettings.unitSystem,
                contentPadding = padding,
            )
        }
        composable(Tab.HISTORY.route) {
            HistoryScreen(
                viewModel = viewModel(factory = HistoryViewModel.factory(container.tripRepository)),
                unitSystem = currentSettings.unitSystem,
                contentPadding = padding,
                onOpenTrip = { tripId ->
                    navController.navigate(tripRoute(tripId)) { launchSingleTop = true }
                },
            )
        }
        composable(
            route = TRIP_ROUTE,
            arguments = listOf(navArgument(TRIP_ID) { type = NavType.LongType }),
        ) { entry ->
            val tripId = checkNotNull(entry.arguments).getLong(TRIP_ID)
            TripScreen(
                viewModel = viewModel(
                    factory = TripViewModel.factory(
                        tripId,
                        container.tripRepository,
                        container.fileTransfer,
                    ),
                ),
                unitSystem = currentSettings.unitSystem,
                fuelRates = currentSettings.fuelRates,
                contentPadding = padding,
                // Popping by route makes a double tap harmless.
                onBack = { navController.popBackStack(TRIP_ROUTE, inclusive = true) },
            )
        }
        composable(Tab.STATS.route) {
            StatsScreen(
                viewModel = viewModel(factory = StatsViewModel.factory(container.tripRepository)),
                unitSystem = currentSettings.unitSystem,
                contentPadding = padding,
            )
        }
        composable(Tab.SETTINGS.route) {
            SettingsScreen(
                viewModel = settingsViewModel,
                settings = currentSettings,
                contentPadding = padding,
                onOpenAbout = {
                    navController.navigate(ABOUT_ROUTE) { launchSingleTop = true }
                },
                onOpenLicenses = {
                    navController.navigate(LICENSES_ROUTE) { launchSingleTop = true }
                },
            )
        }
        composable(ABOUT_ROUTE) {
            AboutScreen(
                contentPadding = padding,
                onBack = { navController.popBackStack(ABOUT_ROUTE, inclusive = true) },
            )
        }
        composable(LICENSES_ROUTE) {
            LicensesScreen(
                contentPadding = padding,
                onBack = { navController.popBackStack(LICENSES_ROUTE, inclusive = true) },
            )
        }
    }
}

@Composable
private fun NavigationBar(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    height: Dp,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    GlassTabs(
        count = Tab.entries.size,
        selected = selected.ordinal,
        onSelect = { onSelect(Tab.entries[it]) },
        height = height,
        modifier = modifier
            .widthIn(max = 560.dp)
            .fillMaxWidth(),
    ) { index ->
        val tab = Tab.entries[index]
        val color = if (tab == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        val icon = @Composable {
            Icon(painterResource(tab.icon), contentDescription = null, Modifier.size(24.dp), color)
        }
        val label = @Composable {
            val style = MaterialTheme.typography.labelMedium
            Text(
                text = stringResource(tab.label),
                color = color,
                style = style,
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = style.fontSize),
            )
        }
        if (isCompact) {
            Row(
                Modifier.padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                icon()
                label()
            }
        } else {
            Column(
                Modifier.padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                icon()
                label()
            }
        }
    }
}

/** Switches pages without stacking them, keeping the state of each. */
private fun NavHostController.openTab(tab: Tab) {
    if (tab == Tab.of(currentDestination?.route)) {
        // Back from a trip to the list, for example.
        popBackStack(tab.route, inclusive = false)
        return
    }
    navigate(tab.route) {
        popUpTo(Tab.RECORD.route) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun PaddingValues.withBottom(bottom: Dp): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = calculateStartPadding(direction),
        top = calculateTopPadding(),
        end = calculateEndPadding(direction),
        bottom = bottom,
    )
}
