package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.PreferencesRepository
import com.example.data.repository.MarketLoadResult
import com.example.data.repository.MarketRepository
import com.example.domain.analysis.PaperTradingEngine
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class OpportunityCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val settings = prefsRepo.userSettingsFlow.first()
        if (!settings.notificationsEnabled || !settings.backgroundAlertsEnabled) {
            return Result.success()
        }

        val favorites = prefsRepo.favoriteSymbolsFlow.first()
        val marketRepo = MarketRepository()

        return when (val result = marketRepo.fetchAllWarrantStocks()) {
            is MarketLoadResult.Success -> {
                val alerts = OpportunityNotificationManager.evaluateAndNotify(
                    context = applicationContext,
                    analyses = result.stocks,
                    minScore = settings.minOpportunityScore,
                    shockAlertsEnabled = settings.shockAlertsEnabled,
                    shockThresholdPct = settings.shockThresholdPct,
                    notificationsEnabled = settings.notificationsEnabled,
                    onlyFavorites = settings.onlyFavoritesAlerts,
                    favorites = favorites
                )
                if (alerts.isNotEmpty()) {
                    prefsRepo.appendAlerts(alerts)
                }
                prefsRepo.updatePaperPortfolio { portfolio ->
                    PaperTradingEngine.evaluateAndTrade(portfolio, result.stocks)
                }
                Result.success()
            }
            is MarketLoadResult.Error -> Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "varant_radar_opportunity_scanner"

        fun scheduleOrCancel(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<OpportunityCheckWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
