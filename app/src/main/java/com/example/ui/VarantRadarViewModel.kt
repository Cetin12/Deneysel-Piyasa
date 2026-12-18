package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiCommentState
import com.example.data.ai.AiMarketRepository
import com.example.data.local.PreferencesRepository
import com.example.data.repository.MarketLoadResult
import com.example.data.repository.MarketRepository
import com.example.domain.analysis.PaperTradingEngine
import com.example.domain.model.AlertEvent
import com.example.domain.model.AutopilotStrategy
import com.example.domain.model.BistWarrantUniverse
import com.example.domain.model.EquityPoint
import com.example.domain.model.InstrumentFilter
import com.example.domain.model.PaperPortfolioState
import com.example.domain.model.RadarSection
import com.example.domain.model.RiskTolerance
import com.example.domain.model.SortOption
import com.example.domain.model.StockAnalysis
import com.example.domain.model.StockSector
import com.example.domain.model.TimeFrame
import com.example.domain.model.UserSettings
import com.example.domain.util.BistMarketHours
import com.example.notifications.OpportunityCheckWorker
import com.example.notifications.OpportunityNotificationManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

sealed interface MarketUiState {
    data object Loading : MarketUiState
    data class Ready(
        val allStocks: List<StockAnalysis>,
        val lastUpdatedMillis: Long,
        val partialFailureCount: Int = 0
    ) : MarketUiState
    data class Error(val message: String) : MarketUiState
}

data class FilterState(
    val searchQuery: String = "",
    val selectedSection: RadarSection = RadarSection.ALL,
    val selectedInstrument: InstrumentFilter = InstrumentFilter.ALL,
    val selectedSector: StockSector = StockSector.ALL,
    val onlyFavorites: Boolean = false,
    val onlyShockMoves: Boolean = false,
    val sortOption: SortOption = SortOption.SCORE_DESC
)

data class DetailChartState(
    val symbol: String = "",
    val timeFrame: TimeFrame = TimeFrame.MONTH_3,
    val analysis: StockAnalysis? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class VarantRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val marketRepository = MarketRepository()
    private val prefsRepository = PreferencesRepository(appContext)
    private val aiRepository = AiMarketRepository()

    private val _marketState = MutableStateFlow<MarketUiState>(MarketUiState.Loading)
    val marketState: StateFlow<MarketUiState> = _marketState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _filterState = MutableStateFlow(FilterState())
    val filterState: StateFlow<FilterState> = _filterState.asStateFlow()

    private val _detailChartState = MutableStateFlow(DetailChartState())
    val detailChartState: StateFlow<DetailChartState> = _detailChartState.asStateFlow()

    private val _marketAiState = MutableStateFlow<AiCommentState>(AiCommentState.Idle)
    val marketAiState: StateFlow<AiCommentState> = _marketAiState.asStateFlow()

    private val _allocationAiState = MutableStateFlow<AiCommentState>(AiCommentState.Idle)
    val allocationAiState: StateFlow<AiCommentState> = _allocationAiState.asStateFlow()

    private val _stockAiStates = MutableStateFlow<Map<String, AiCommentState>>(emptyMap())
    val stockAiStates: StateFlow<Map<String, AiCommentState>> = _stockAiStates.asStateFlow()

    val favoriteSymbols: StateFlow<Set<String>> = prefsRepository.favoriteSymbolsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val userSettings: StateFlow<UserSettings> = prefsRepository.userSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    val alertHistory: StateFlow<List<AlertEvent>> = prefsRepository.alertHistoryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val paperPortfolio: StateFlow<PaperPortfolioState> = prefsRepository.paperPortfolioFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PaperPortfolioState())

    val filteredStocks: StateFlow<List<StockAnalysis>> = combine(
        marketState,
        filterState,
        favoriteSymbols,
        userSettings
    ) { mState, filter, favs, settings ->
        val stocks = (mState as? MarketUiState.Ready)?.allStocks ?: return@combine emptyList()
        val shockThreshold = settings.shockThresholdPct
        stocks.filter { stock ->
            val matchesQuery = filter.searchQuery.isBlank() ||
                stock.info.symbol.contains(filter.searchQuery, ignoreCase = true) ||
                stock.info.companyName.contains(filter.searchQuery, ignoreCase = true)
            val matchesSection = when (filter.selectedSection) {
                RadarSection.ALL -> true
                RadarSection.BUY_OPPORTUNITIES -> stock.isBuyOpportunity
                RadarSection.SELL_OPPORTUNITIES -> stock.isSellOpportunity
            }
            val matchesInstrument = when (filter.selectedInstrument) {
                InstrumentFilter.ALL -> true
                InstrumentFilter.WARRANT_ONLY -> stock.info.hasWarrant
                InstrumentFilter.VIOP_ONLY -> stock.info.hasViopFutures
            }
            val matchesSector = filter.selectedSector == StockSector.ALL ||
                stock.info.sector == filter.selectedSector
            val matchesFavorites = !filter.onlyFavorites || stock.info.symbol in favs
            val matchesShock = !filter.onlyShockMoves || stock.isShockMove(shockThreshold)
            matchesQuery && matchesSection && matchesInstrument && matchesSector && matchesFavorites && matchesShock
        }.let { list ->
            when (filter.sortOption) {
                SortOption.SCORE_DESC -> list.sortedByDescending { it.totalScore }
                SortOption.DAILY_DESC -> list.sortedByDescending { it.changePercent }
                SortOption.DAILY_ASC -> list.sortedBy { it.changePercent }
                SortOption.WEEKLY_DESC -> list.sortedByDescending { it.weeklyChangePct ?: Double.NEGATIVE_INFINITY }
                SortOption.MONTHLY_DESC -> list.sortedByDescending { it.monthlyChangePct ?: Double.NEGATIVE_INFINITY }
                SortOption.YEARLY_DESC -> list.sortedByDescending { it.yearlyChangePct ?: Double.NEGATIVE_INFINITY }
                SortOption.ABS_CHANGE_DESC -> list.sortedByDescending { abs(it.changePercent) }
                SortOption.MEAN_DEVIATION_DESC -> list.sortedByDescending { abs(it.meanReversion.zScore) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var pollingJob: Job? = null
    private var marketAiJob: Job? = null
    private var allocationAiJob: Job? = null
    private val stockAiJobs = mutableMapOf<String, Job>()
    private var lastAlertEvalMillis: Long = 0L

    init {
        OpportunityNotificationManager.ensureChannel(appContext)
        refreshMarketData(isInitial = true)
        observePollingSettings()
    }

    private fun observePollingSettings() {
        viewModelScope.launch {
            userSettings
                .map { it.notificationsEnabled && it.backgroundAlertsEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    OpportunityCheckWorker.scheduleOrCancel(appContext, enabled)
                }
        }
        viewModelScope.launch {
            userSettings
                .map { it.autoPollSeconds }
                .distinctUntilChanged()
                .collect { intervalSec ->
                    restartPollingLoop(intervalSec)
                }
        }
    }

    private fun restartPollingLoop(intervalSec: Int) {
        pollingJob?.cancel()
        if (intervalSec <= 0) return
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(intervalSec * 1000L)
                refreshMarketData(isInitial = false)
            }
        }
    }

    fun refreshMarketData(isInitial: Boolean = false) {
        if (_isRefreshing.value && !isInitial) return
        viewModelScope.launch {
            if (isInitial && _marketState.value !is MarketUiState.Ready) {
                _marketState.value = MarketUiState.Loading
            }
            _isRefreshing.value = true
            when (val result = marketRepository.fetchAllWarrantStocks(forceHistoryRefresh = isInitial)) {
                is MarketLoadResult.Success -> {
                    _marketState.value = MarketUiState.Ready(
                        allStocks = result.stocks,
                        lastUpdatedMillis = result.fetchedAtMillis,
                        partialFailureCount = result.failedSymbols.size
                    )
                    val currentDetail = _detailChartState.value
                    if (currentDetail.symbol.isNotBlank() && currentDetail.timeFrame == TimeFrame.MONTH_3) {
                        result.stocks.firstOrNull { it.info.symbol == currentDetail.symbol }?.let { updated ->
                            _detailChartState.update { it.copy(analysis = updated, isLoading = false, errorMessage = null) }
                        }
                    }

                    val settings = userSettings.value
                    val now = System.currentTimeMillis()
                    val alertWindowOpen = !settings.onlyDuringMarketHours || BistMarketHours.isAlertWindowOpen(now)
                    // Avoid invoking AI alert filter every 10s; require fresh market tick + >=2 min interval
                    if (settings.notificationsEnabled &&
                        alertWindowOpen &&
                        result.hasFreshTick &&
                        (now - lastAlertEvalMillis >= 120_000L)
                    ) {
                        lastAlertEvalMillis = now
                        val favs = favoriteSymbols.value
                        val cooldowns = prefsRepository.getAlertCooldowns()
                        val dispatch = OpportunityNotificationManager.evaluateAndNotifyWithFilter(
                            context = appContext,
                            analyses = result.stocks,
                            settings = settings,
                            favorites = favs,
                            cooldowns = cooldowns,
                            aiRepository = if (settings.aiFilterEnabled) aiRepository else null,
                            nowMillis = now
                        )
                        if (dispatch.cooldownUpdates.isNotEmpty()) {
                            prefsRepository.recordAlertCooldowns(dispatch.cooldownUpdates)
                        }
                        if (dispatch.events.isNotEmpty()) {
                            prefsRepository.appendAlerts(dispatch.events)
                        }
                    }
                    if (BistMarketHours.isMarketOpen(now)) {
                        prefsRepository.updatePaperPortfolio { current ->
                            PaperTradingEngine.evaluateAndTrade(current, result.stocks, now)
                        }
                    }
                }
                is MarketLoadResult.Error -> {
                    if (_marketState.value !is MarketUiState.Ready) {
                        _marketState.value = MarketUiState.Error(result.message)
                    }
                }
            }
            _isRefreshing.value = false
        }
    }

    fun loadStockDetail(symbol: String, timeFrame: TimeFrame = TimeFrame.MONTH_3) {
        val info = BistWarrantUniverse.findBySymbol(symbol) ?: return
        val cached = (_marketState.value as? MarketUiState.Ready)?.allStocks
            ?.firstOrNull { it.info.symbol == symbol }

        _detailChartState.value = DetailChartState(
            symbol = symbol,
            timeFrame = timeFrame,
            analysis = if (timeFrame == TimeFrame.MONTH_3) cached else _detailChartState.value.analysis?.takeIf { it.info.symbol == symbol } ?: cached,
            isLoading = timeFrame != TimeFrame.MONTH_3 || cached == null,
            errorMessage = null
        )

        if (timeFrame == TimeFrame.MONTH_3 && cached != null) {
            return
        }

        viewModelScope.launch {
            val loaded = marketRepository.fetchSingleStock(info, timeFrame)
            if (loaded != null) {
                _detailChartState.update {
                    if (it.symbol == symbol && it.timeFrame == timeFrame) {
                        it.copy(analysis = loaded, isLoading = false, errorMessage = null)
                    } else it
                }
            } else {
                _detailChartState.update {
                    if (it.symbol == symbol && it.timeFrame == timeFrame) {
                        it.copy(isLoading = false, errorMessage = "Seçilen zaman dilimi verisi alınamadı.")
                    } else it
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.update { it.copy(searchQuery = query) }
    }

    fun selectSection(section: RadarSection) {
        _filterState.update { it.copy(selectedSection = section) }
    }

    fun selectInstrumentFilter(instrument: InstrumentFilter) {
        _filterState.update { it.copy(selectedInstrument = instrument) }
    }

    fun selectSector(sector: StockSector) {
        _filterState.update { it.copy(selectedSector = sector) }
    }

    fun toggleOnlyFavorites() {
        _filterState.update { it.copy(onlyFavorites = !it.onlyFavorites) }
    }

    fun toggleOnlyShockMoves() {
        _filterState.update { it.copy(onlyShockMoves = !it.onlyShockMoves) }
    }

    fun selectSortOption(option: SortOption) {
        _filterState.update { it.copy(sortOption = option) }
    }

    fun toggleFavorite(symbol: String) {
        viewModelScope.launch {
            prefsRepository.toggleFavorite(symbol)
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            prefsRepository.updateSettings(transform)
        }
    }

    fun markAllAlertsRead() {
        viewModelScope.launch {
            prefsRepository.markAllAlertsRead()
        }
    }

    fun clearAlerts() {
        viewModelScope.launch {
            prefsRepository.clearAlerts()
        }
    }

    fun sendTestOpportunityNotification() {
        val stocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
        if (stocks.isEmpty()) return
        val topStock = stocks.maxByOrNull { abs(it.changePercent) } ?: stocks.first()
        viewModelScope.launch {
            val dispatch = OpportunityNotificationManager.evaluateAndNotifyWithFilter(
                context = appContext,
                analyses = stocks,
                settings = userSettings.value,
                favorites = favoriteSymbols.value,
                cooldowns = emptyMap(),
                aiRepository = null,
                forceTestSymbol = topStock.info.symbol
            )
            if (dispatch.events.isNotEmpty()) {
                prefsRepository.appendAlerts(dispatch.events)
            }
        }
    }

    fun generateMarketAiCommentary(customQuestion: String? = null) {
        val stocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
        if (stocks.isEmpty()) {
            _marketAiState.value = AiCommentState.Error("Canlı hisse verileri yüklendikten sonra yapay zeka yorumu oluşturabilirsiniz.")
            return
        }
        marketAiJob?.cancel()
        marketAiJob = viewModelScope.launch {
            aiRepository.streamMarketOverview(stocks, customQuestion).collect { state ->
                _marketAiState.value = state
            }
        }
    }

    fun generateCapitalAllocation(budgetTl: Double, riskTolerance: RiskTolerance) {
        val stocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
        if (stocks.isEmpty()) {
            _allocationAiState.value = AiCommentState.Error("Canlı hisse verileri yüklendikten sonra bütçe dağıtımı yapabilirsiniz.")
            return
        }
        if (budgetTl <= 0.0) {
            _allocationAiState.value = AiCommentState.Error("Lütfen 0 TL'den büyük geçerli bir bütçe girin.")
            return
        }
        allocationAiJob?.cancel()
        allocationAiJob = viewModelScope.launch {
            aiRepository.streamCapitalAllocation(budgetTl, riskTolerance, stocks).collect { state ->
                _allocationAiState.value = state
            }
        }
    }

    fun generateStockAiCommentary(stock: StockAnalysis) {
        val symbol = stock.info.symbol
        stockAiJobs[symbol]?.cancel()
        stockAiJobs[symbol] = viewModelScope.launch {
            aiRepository.streamStockAnalysis(stock).collect { state ->
                _stockAiStates.update { it + (symbol to state) }
            }
        }
    }

    fun toggleAutopilot(enabled: Boolean) {
        viewModelScope.launch {
            val latestStocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
            prefsRepository.updatePaperPortfolio { current ->
                val toggled = current.copy(isAutopilotEnabled = enabled)
                if (enabled && latestStocks.isNotEmpty()) {
                    PaperTradingEngine.evaluateAndTrade(toggled, latestStocks)
                } else {
                    toggled.copy(
                        lastActionSummary = if (enabled) "Otopilot aktifleştirildi" else "Otopilot duraklatıldı"
                    )
                }
            }
        }
    }

    fun selectAutopilotStrategy(strategy: AutopilotStrategy) {
        viewModelScope.launch {
            val latestStocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
            prefsRepository.updatePaperPortfolio { current ->
                val updated = current.copy(strategy = strategy)
                if (updated.isAutopilotEnabled && latestStocks.isNotEmpty()) {
                    PaperTradingEngine.evaluateAndTrade(updated, latestStocks)
                } else {
                    updated
                }
            }
        }
    }

    fun runAutopilotCycleNow() {
        viewModelScope.launch {
            val latestStocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
            if (latestStocks.isEmpty()) return@launch
            prefsRepository.updatePaperPortfolio { current ->
                PaperTradingEngine.evaluateAndTrade(current, latestStocks)
            }
        }
    }

    fun closePaperPosition(positionId: String) {
        viewModelScope.launch {
            prefsRepository.updatePaperPortfolio { current ->
                PaperTradingEngine.closePositionManually(current, positionId)
            }
        }
    }

    fun resetPaperPortfolio(newCapitalTl: Double) {
        val safeCapital = newCapitalTl.coerceIn(1_000.0, 10_000_000.0)
        viewModelScope.launch {
            val latestStocks = (_marketState.value as? MarketUiState.Ready)?.allStocks.orEmpty()
            val now = System.currentTimeMillis()
            prefsRepository.updatePaperPortfolio { current ->
                val fresh = PaperPortfolioState(
                    isAutopilotEnabled = current.isAutopilotEnabled,
                    strategy = current.strategy,
                    initialCapitalTl = safeCapital,
                    cashBalanceTl = safeCapital,
                    openPositions = emptyList(),
                    closedTrades = emptyList(),
                    equityCurve = listOf(EquityPoint(now, safeCapital)),
                    lastEvaluationMillis = now,
                    lastActionSummary = "Sanal portföy ₺${String.format("%,.0f", safeCapital)} ile sıfırlandı"
                )
                if (fresh.isAutopilotEnabled && latestStocks.isNotEmpty()) {
                    PaperTradingEngine.evaluateAndTrade(fresh, latestStocks, now)
                } else {
                    fresh
                }
            }
        }
    }
}
