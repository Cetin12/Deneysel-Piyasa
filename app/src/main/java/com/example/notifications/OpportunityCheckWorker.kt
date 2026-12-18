package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.ai.AiMarketRepository
import com.example.data.local.PreferencesRepository
import com.example.data.repository.MarketLoadResult
import com.example.data.repository.MarketRepository
import com.example.domain.analysis.PaperTradingEngine
import com.example.domain.util.BistMarketHours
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

        // Skip network fetches, AI calls, alerts, and autopilot trades when BIST is closed.
        val now = System.currentTimeMillis()
        if (settings.onlyDuringMarketHours && !BistMarketHours.isAlertWindowOpen(now)) {
            return Result.success()
        }

        val favorites = prefsRepo.favoriteSymbolsFlow.first()
        val cooldowns = prefsRepo.getAlertCooldowns()
        val marketRepo = MarketRepository()
        val aiRepo = if (settings.aiFilterEnabled) AiMarketRepository() else null

        return when (val result = marketRepo.fetchAllWarrantStocks()) {
            is MarketLoadResult.Success -> {
                val dispatch = OpportunityNotificationManager.evaluateAndNotifyWithFilter(
                    context = applicationContext,
                    analyses = result.stocks,
                    settings = settings,
                    favorites = favorites,
                    cooldowns = cooldowns,
                    aiRepository = aiRepo,
                    nowMillis = now
                )
                if (dispatch.cooldownUpdates.isNotEmpty()) {
                    prefsRepo.recordAlertCooldowns(dispatch.cooldownUpdates)
                }
                if (dispatch.events.isNotEmpty()) {
                    prefsRepo.appendAlerts(dispatch.events)
                }
                if (BistMarketHours.isMarketOpen(now)) {
                    prefsRepo.updatePaperPortfolio { portfolio ->
                        PaperTradingEngine.evaluateAndTrade(portfolio, result.stocks, now)
                    }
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
