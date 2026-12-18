package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.CandlestickChart
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.ai.AiCommentState
import com.example.firebase.configureAppCheck
import com.example.notifications.OpportunityNotificationManager
import com.example.ui.VarantRadarViewModel
import com.example.ui.screens.AiMarketScreen
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.OtopilotScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.screens.StockDetailScreen
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.VarantRadarTheme

private object Routes {
    const val RADAR = "radar"
    const val OTOPILOT = "otopilot"
    const val AI_MARKET = "ai_market"
    const val ALERTS = "alerts"
    const val DETAIL = "detail/{symbol}"
    fun detail(symbol: String) = "detail/$symbol"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {

    private var deepLinkSymbol by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)

        deepLinkSymbol = intent?.getStringExtra(OpportunityNotificationManager.EXTRA_SYMBOL)

        enableEdgeToEdge()
        setContent {
            VarantRadarTheme(darkTheme = true) {
                VarantRadarApp(
                    deepLinkSymbol = deepLinkSymbol,
                    onConsumeDeepLink = { deepLinkSymbol = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkSymbol = intent.getStringExtra(OpportunityNotificationManager.EXTRA_SYMBOL)
    }
}

@Composable
private fun VarantRadarApp(
    deepLinkSymbol: String?,
    onConsumeDeepLink: () -> Unit,
    viewModel: VarantRadarViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val marketState by viewModel.marketState.collectAsStateWithLifecycle()
    val filteredStocks by viewModel.filteredStocks.collectAsStateWithLifecycle()
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteSymbols.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val detailState by viewModel.detailChartState.collectAsStateWithLifecycle()
    val marketAiState by viewModel.marketAiState.collectAsStateWithLifecycle()
    val allocationAiState by viewModel.allocationAiState.collectAsStateWithLifecycle()
    val stockAiStates by viewModel.stockAiStates.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val alertHistory by viewModel.alertHistory.collectAsStateWithLifecycle()
    val paperPortfolio by viewModel.paperPortfolio.collectAsStateWithLifecycle()

    val unreadAlertsCount = alertHistory.count { !it.isRead }
    val openPositionsCount = paperPortfolio.openPositions.size
    val fc = LocalFinanceColors.current

    LaunchedEffect(deepLinkSymbol) {
        if (!deepLinkSymbol.isNullOrBlank()) {
            viewModel.loadStockDetail(deepLinkSymbol)
            navController.navigate(Routes.detail(deepLinkSymbol)) {
                launchSingleTop = true
            }
            onConsumeDeepLink()
        }
    }

    val tabs = listOf(
        NavTabItem(
            route = Routes.RADAR,
            labelRes = R.string.nav_radar,
            selectedIcon = Icons.Rounded.CandlestickChart,
            unselectedIcon = Icons.Outlined.CandlestickChart
        ),
        NavTabItem(
            route = Routes.OTOPILOT,
            labelRes = R.string.nav_otopilot,
            selectedIcon = Icons.Rounded.AutoGraph,
            unselectedIcon = Icons.Outlined.AutoGraph
        ),
        NavTabItem(
            route = Routes.AI_MARKET,
            labelRes = R.string.nav_ai_market,
            selectedIcon = Icons.Rounded.AutoAwesome,
            unselectedIcon = Icons.Outlined.AutoAwesome
        ),
        NavTabItem(
            route = Routes.ALERTS,
            labelRes = R.string.nav_alerts,
            selectedIcon = Icons.Rounded.Notifications,
            unselectedIcon = Icons.Outlined.Notifications
        )
    )

    val showTopLevelNav = currentRoute in setOf(Routes.RADAR, Routes.OTOPILOT, Routes.AI_MARKET, Routes.ALERTS)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.RADAR) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    val iconVec = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    val badgeNum = when (tab.route) {
                                        Routes.ALERTS -> unreadAlertsCount
                                        Routes.OTOPILOT -> openPositionsCount
                                        else -> 0
                                    }
                                    if (badgeNum > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text("$badgeNum") } }
                                        ) {
                                            Icon(iconVec, contentDescription = null)
                                        }
                                    } else {
                                        Icon(iconVec, contentDescription = null)
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = fc.bullish,
                                    selectedTextColor = fc.bullish,
                                    indicatorColor = fc.bullishContainer
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.RADAR) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    val iconVec = if (selected) tab.selectedIcon else tab.unselectedIcon
                                    val badgeNum = when (tab.route) {
                                        Routes.ALERTS -> unreadAlertsCount
                                        Routes.OTOPILOT -> openPositionsCount
                                        else -> 0
                                    }
                                    if (badgeNum > 0) {
                                        BadgedBox(badge = { Badge { Text("$badgeNum") } }) {
                                            Icon(iconVec, contentDescription = null)
                                        }
                                    } else {
                                        Icon(iconVec, contentDescription = null)
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.RADAR,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable(Routes.RADAR) {
                        RadarScreen(
                            marketState = marketState,
                            filteredStocks = filteredStocks,
                            filterState = filterState,
                            favorites = favorites,
                            shockThresholdPct = userSettings.shockThresholdPct,
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refreshMarketData(isInitial = false) },
                            onSearchChange = viewModel::updateSearchQuery,
                            onSectionSelect = viewModel::selectSection,
                            onInstrumentSelect = viewModel::selectInstrumentFilter,
                            onSectorSelect = viewModel::selectSector,
                            onToggleOnlyFavorites = viewModel::toggleOnlyFavorites,
                            onToggleOnlyShockMoves = viewModel::toggleOnlyShockMoves,
                            onSortSelect = viewModel::selectSortOption,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onStockClick = { symbol ->
                                viewModel.loadStockDetail(symbol)
                                navController.navigate(Routes.detail(symbol))
                            }
                        )
                    }

                    composable(Routes.OTOPILOT) {
                        OtopilotScreen(
                            portfolio = paperPortfolio,
                            onToggleAutopilot = viewModel::toggleAutopilot,
                            onSelectStrategy = viewModel::selectAutopilotStrategy,
                            onRunCycleNow = viewModel::runAutopilotCycleNow,
                            onClosePosition = viewModel::closePaperPosition,
                            onResetPortfolio = viewModel::resetPaperPortfolio,
                            onStockClick = { symbol ->
                                viewModel.loadStockDetail(symbol)
                                navController.navigate(Routes.detail(symbol))
                            }
                        )
                    }

                    composable(Routes.AI_MARKET) {
                        AiMarketScreen(
                            marketState = marketState,
                            aiState = marketAiState,
                            allocationAiState = allocationAiState,
                            onGenerateOverview = viewModel::generateMarketAiCommentary,
                            onGenerateAllocation = viewModel::generateCapitalAllocation,
                            onStockClick = { symbol ->
                                viewModel.loadStockDetail(symbol)
                                navController.navigate(Routes.detail(symbol))
                            }
                        )
                    }

                    composable(Routes.ALERTS) {
                        AlertsScreen(
                            settings = userSettings,
                            alertHistory = alertHistory,
                            onUpdateSettings = viewModel::updateSettings,
                            onSendTestAlert = viewModel::sendTestOpportunityNotification,
                            onMarkAllRead = viewModel::markAllAlertsRead,
                            onClearAlerts = viewModel::clearAlerts,
                            onAlertStockClick = { symbol ->
                                viewModel.loadStockDetail(symbol)
                                navController.navigate(Routes.detail(symbol))
                            }
                        )
                    }

                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("symbol") { type = NavType.StringType })
                    ) { entry ->
                        val sym = entry.arguments?.getString("symbol").orEmpty()
                        StockDetailScreen(
                            symbol = sym,
                            detailState = detailState,
                            isFavorite = sym in favorites,
                            aiState = stockAiStates[sym] ?: AiCommentState.Idle,
                            onBack = { navController.popBackStack() },
                            onTimeFrameChange = { tf -> viewModel.loadStockDetail(sym, tf) },
                            onToggleFavorite = { viewModel.toggleFavorite(sym) },
                            onGenerateAi = viewModel::generateStockAiCommentary
                        )
                    }
                }
            }
        }
    }
}
