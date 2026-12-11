package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.notifications.NotificationHelper
import com.example.ui.BtcRadarViewModel
import com.example.ui.UiMessage
import com.example.ui.components.BtcRadarBottomBar
import com.example.ui.components.BtcRadarNavigationRail
import com.example.ui.components.PrimaryTab
import com.example.ui.components.ROUTE_ALERTS
import com.example.ui.components.ROUTE_CHART
import com.example.ui.components.ROUTE_FULLSCREEN_CHART
import com.example.ui.components.ROUTE_HISTORY
import com.example.ui.components.ROUTE_SETTINGS
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.FullscreenChartScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.BtcRadarTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val viewModel: BtcRadarViewModel by viewModels {
        BtcRadarViewModel.Factory(
            appContext = applicationContext,
            container = (application as BtcRadarApplication).container
        )
    }

    private val deepLinkRoute = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val pendingRoute by deepLinkRoute.collectAsStateWithLifecycle()

            SideEffect {
                if (settings.amoledDarkTheme) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    )
                }
            }

            BtcRadarTheme(darkTheme = settings.amoledDarkTheme) {
                BtcRadarApp(
                    viewModel = viewModel,
                    pendingRoute = pendingRoute,
                    onConsumeDeepLink = { deepLinkRoute.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val dest = intent?.getStringExtra(NotificationHelper.EXTRA_NAV_DESTINATION)
        if (!dest.isNullOrBlank()) {
            deepLinkRoute.value = dest
        }
    }
}

@Composable
private fun BtcRadarApp(
    viewModel: BtcRadarViewModel,
    pendingRoute: String?,
    onConsumeDeepLink: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    var showSplash by rememberSaveable { mutableStateOf(true) }

    val ticker by viewModel.ticker.collectAsStateWithLifecycle()
    val tickDirection by viewModel.tickDirection.collectAsStateWithLifecycle()
    val candles by viewModel.candles.collectAsStateWithLifecycle()
    val isLoadingCandles by viewModel.isLoadingCandles.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val timeframe by viewModel.timeframe.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.connectionStatus.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allAlerts by viewModel.allAlerts.collectAsStateWithLifecycle()
    val filteredAlerts by viewModel.filteredAlerts.collectAsStateWithLifecycle()
    val activeAlertsCount by viewModel.activeAlertsCount.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val selectedSort by viewModel.selectedSort.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
    val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val historyCount by viewModel.historyCount.collectAsStateWithLifecycle()
    val testBanner by viewModel.testBanner.collectAsStateWithLifecycle()
    val simulation by viewModel.simulation.collectAsStateWithLifecycle()

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(pendingRoute) {
        val target = pendingRoute ?: return@LaunchedEffect
        when (target) {
            ROUTE_CHART, ROUTE_ALERTS, ROUTE_SETTINGS -> navigateToTab(target)
        }
        onConsumeDeepLink()
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { uiMsg ->
            when (uiMsg) {
                is UiMessage.Text -> {
                    val result = snackbarHostState.showSnackbar(
                        message = uiMsg.message,
                        actionLabel = if (uiMsg.undoAlert != null) "Deshacer" else null,
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed && uiMsg.undoAlert != null) {
                        viewModel.restoreAlert(uiMsg.undoAlert)
                    }
                }
            }
        }
    }

    val showPrimaryChrome = currentRoute in setOf(ROUTE_CHART, ROUTE_ALERTS, ROUTE_SETTINGS)

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail && showPrimaryChrome) {
                    BtcRadarNavigationRail(
                        currentRoute = currentRoute,
                        activeAlertsCount = activeAlertsCount,
                        onSelectTab = { tab: PrimaryTab -> navigateToTab(tab.route) }
                    )
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                actionColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        }
                    },
                    bottomBar = {
                        if (!useNavigationRail && showPrimaryChrome) {
                            BtcRadarBottomBar(
                                currentRoute = currentRoute,
                                activeAlertsCount = activeAlertsCount,
                                onSelectTab = { tab: PrimaryTab -> navigateToTab(tab.route) }
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_CHART,
                        enterTransition = { fadeIn(animationSpec = tween(160)) },
                        exitTransition = { fadeOut(animationSpec = tween(120)) },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        composable(ROUTE_CHART) {
                            ChartScreen(
                                ticker = ticker,
                                tickDirection = tickDirection,
                                candles = candles,
                                isLoadingCandles = isLoadingCandles,
                                errorMessage = errorMessage,
                                timeframe = timeframe,
                                chartMode = settings.chartMode,
                                marketSource = settings.marketSource,
                                connectionStatus = connectionStatus,
                                simulationEnabled = simulation.enabled,
                                allAlerts = allAlerts,
                                activeAlertsCount = activeAlertsCount,
                                onToggleChartMode = viewModel::toggleChartMode,
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onRefresh = viewModel::refreshMarket,
                                onOpenFullscreen = { navController.navigate(ROUTE_FULLSCREEN_CHART) },
                                onNavigateToAlerts = { navigateToTab(ROUTE_ALERTS) },
                                onCreateAlertAtPrice = { level ->
                                    viewModel.prefillAlertAtPrice(level)
                                    navigateToTab(ROUTE_ALERTS)
                                }
                            )
                        }

                        composable(ROUTE_FULLSCREEN_CHART) {
                            FullscreenChartScreen(
                                ticker = ticker,
                                candles = candles,
                                timeframe = timeframe,
                                chartMode = settings.chartMode,
                                marketSource = settings.marketSource,
                                allAlerts = allAlerts,
                                onToggleChartMode = viewModel::toggleChartMode,
                                onSelectTimeframe = viewModel::selectTimeframe,
                                onCreateAlertAtPrice = { level ->
                                    viewModel.prefillAlertAtPrice(level)
                                    navController.popBackStack()
                                    navigateToTab(ROUTE_ALERTS)
                                },
                                onExit = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_ALERTS) {
                            AlertsScreen(
                                ticker = ticker,
                                marketSource = settings.marketSource,
                                editor = editor,
                                alerts = filteredAlerts,
                                activeCount = activeAlertsCount,
                                selectedFilter = selectedFilter,
                                selectedSort = selectedSort,
                                onViewChart = { navigateToTab(ROUTE_CHART) },
                                onDirectionChange = viewModel::setEditorDirection,
                                onTargetInputChange = viewModel::setEditorTargetInput,
                                onLabelInputChange = viewModel::setEditorLabelInput,
                                onQuickPercent = viewModel::applyQuickPercent,
                                onRepeatingChange = viewModel::setEditorRepeating,
                                onCooldownChange = viewModel::setEditorCooldown,
                                onPushEnabledChange = viewModel::setEditorPushEnabled,
                                onSubmit = { viewModel.submitAlert() },
                                onSubmitWaitForCross = { viewModel.submitAlert(forceWaitForCross = true) },
                                onSubmitTriggerNow = { viewModel.submitAlert(triggerImmediately = true) },
                                onCancelEdit = viewModel::cancelEditing,
                                onFilterChange = viewModel::setFilter,
                                onSortChange = viewModel::setSort,
                                onToggleActive = viewModel::toggleAlertActive,
                                onEditAlert = viewModel::startEditingAlert,
                                onDeleteAlert = viewModel::deleteAlert
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                hasNotificationPermission = hasNotificationPermission,
                                isServiceRunning = isServiceRunning,
                                historyCount = historyCount,
                                testBanner = testBanner,
                                simulation = simulation,
                                onViewChart = { navigateToTab(ROUTE_CHART) },
                                onRefreshPermission = viewModel::refreshPermissionState,
                                onTestNotification = viewModel::sendTestNotification,
                                onDismissTestBanner = viewModel::dismissTestBanner,
                                onSoundChange = viewModel::setSoundEnabled,
                                onVibrationChange = viewModel::setVibrationEnabled,
                                onLockScreenChange = viewModel::setLockScreenEnabled,
                                onQuietHoursChange = viewModel::setQuietHoursEnabled,
                                onIntervalChange = viewModel::setMonitoringInterval,
                                onBackgroundServiceChange = viewModel::setBackgroundMonitoring,
                                onMarketSourceChange = viewModel::setMarketSource,
                                onAmoledThemeChange = viewModel::setAmoledDarkTheme,
                                onOpenHistory = { navController.navigate(ROUTE_HISTORY) },
                                onSimulationToggle = viewModel::setSimulationEnabled,
                                onSimulationInputChange = viewModel::setSimulationInput,
                                onRunSimulation = viewModel::runSimulationStep,
                                onToggleMuteAll = viewModel::toggleMuteAllAlerts
                            )
                        }

                        composable(ROUTE_HISTORY) {
                            HistoryScreen(
                                history = history,
                                onBack = { navController.popBackStack() },
                                onDeleteItem = viewModel::deleteHistoryItem,
                                onClearAll = viewModel::clearHistory
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(320))
        ) {
            SplashScreen(onFinished = { showSplash = false })
        }
    }
}
