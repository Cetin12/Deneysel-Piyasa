package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ai.AiAlertFilterResult
import com.example.data.ai.AiMarketRepository
import com.example.domain.model.AlertCooldownEntry
import com.example.domain.model.AlertEvent
import com.example.domain.model.AlertType
import com.example.domain.model.StockAnalysis
import com.example.domain.model.UserSettings
import com.example.domain.util.BistMarketHours
import kotlin.math.abs

data class AlertCandidate(
    val stock: StockAnalysis,
    val alertType: AlertType,
    val cooldownKey: String,
    val severity: Double
)

data class AlertDispatchResult(
    val events: List<AlertEvent>,
    val cooldownUpdates: Map<String, AlertCooldownEntry>
)

object OpportunityNotificationManager {

    const val CHANNEL_ID = "varant_opportunity_alerts"
    const val EXTRA_SYMBOL = "extra_symbol"

    const val COOLDOWN_MILLIS = 2L * 60L * 60L * 1000L // 2 hours persistent cooldown
    const val ESCALATION_MOVE_PCT = 2.0               // Re-alert early only if move escalates >= 2%
    private const val MAX_AI_CANDIDATES = 6

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notification_channel_desc)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Pure, deterministic pre-filter suitable for unit testing.
     * - Enforces BIST trading hours when [onlyDuringMarketHours] is enabled.
     * - Ignores stale multi-day swings (only today's real move can trigger shock alerts).
     * - Enforces persistent 2-hour cooldown unless the move escalates by >= 2.0%.
     */
    fun selectAlertCandidates(
        analyses: List<StockAnalysis>,
        minScore: Int,
        shockAlertsEnabled: Boolean,
        shockThresholdPct: Double,
        onlyFavorites: Boolean,
        favorites: Set<String>,
        onlyDuringMarketHours: Boolean,
        cooldowns: Map<String, AlertCooldownEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AlertCandidate> {
        if (analyses.isEmpty()) return emptyList()
        if (onlyDuringMarketHours && !BistMarketHours.isAlertWindowOpen(nowMillis)) {
            return emptyList()
        }

        val scopeList = analyses.filter { !onlyFavorites || it.info.symbol in favorites }
        val candidates = mutableListOf<AlertCandidate>()

        for (stock in scopeList) {
            val changePct = stock.changePercent
            val volRatio = stock.indicators.volumeRatio
            val zScore = stock.meanReversion.zScore

            // Require TODAY's actual move (never stale 3-day candle swing) + volume/deviation confirmation
            val isShockDrop = shockAlertsEnabled &&
                changePct <= -shockThresholdPct &&
                (volRatio >= 0.85 || abs(changePct) >= shockThresholdPct + 1.0 || zScore <= -1.4)

            val isShockSurge = shockAlertsEnabled &&
                changePct >= shockThresholdPct &&
                (volRatio >= 0.85 || abs(changePct) >= shockThresholdPct + 1.0 || zScore >= 1.4)

            // Opportunity score alerts require either meaningful volume or active intraday movement
            val isScoreOpp = stock.totalScore >= minScore &&
                (volRatio >= 1.2 || abs(changePct) >= 1.5)

            if (!isShockDrop && !isShockSurge && !isScoreOpp) continue

            val alertType = when {
                isShockDrop -> AlertType.SHOCK_DROP_REVERSION
                isShockSurge -> AlertType.SHOCK_SURGE_REVERSION
                else -> AlertType.OPPORTUNITY_SCORE
            }

            val cooldownKey = "${stock.info.symbol}_${alertType.name}"
            val prev = cooldowns[cooldownKey]
            if (prev != null && !shouldBypassCooldown(prev, stock.currentPrice, changePct, nowMillis)) {
                continue
            }

            val severity = when (alertType) {
                AlertType.SHOCK_DROP_REVERSION, AlertType.SHOCK_SURGE_REVERSION ->
                    100.0 + abs(changePct) * 8.0 + volRatio * 10.0 + abs(zScore) * 6.0
                AlertType.OPPORTUNITY_SCORE ->
                    stock.totalScore.toDouble() + volRatio * 12.0 + abs(changePct) * 3.0
            }

            candidates.add(
                AlertCandidate(
                    stock = stock,
                    alertType = alertType,
                    cooldownKey = cooldownKey,
                    severity = severity
                )
            )
        }

        return candidates
            .sortedByDescending { it.severity }
            .distinctBy { it.stock.info.symbol }
            .take(MAX_AI_CANDIDATES)
    }

    private fun shouldBypassCooldown(
        prev: AlertCooldownEntry,
        currentPrice: Double,
        currentChangePct: Double,
        nowMillis: Long
    ): Boolean {
        if (nowMillis - prev.lastSentMillis >= COOLDOWN_MILLIS) return true
        val deltaChangePct = abs(currentChangePct - prev.lastChangePct)
        val deltaPricePct = if (prev.lastPrice > 0.0) {
            abs((currentPrice - prev.lastPrice) / prev.lastPrice) * 100.0
        } else 0.0
        return deltaChangePct >= ESCALATION_MOVE_PCT || deltaPricePct >= ESCALATION_MOVE_PCT
    }

    suspend fun evaluateAndNotifyWithFilter(
        context: Context,
        analyses: List<StockAnalysis>,
        settings: UserSettings,
        favorites: Set<String>,
        cooldowns: Map<String, AlertCooldownEntry>,
        aiRepository: AiMarketRepository? = null,
        nowMillis: Long = System.currentTimeMillis(),
        forceTestSymbol: String? = null
    ): AlertDispatchResult {
        ensureChannel(context)
        if (analyses.isEmpty()) return AlertDispatchResult(emptyList(), emptyMap())

        // Manual test notification bypasses market hours, cooldown, and AI gatekeeper
        if (forceTestSymbol != null) {
            val target = analyses.firstOrNull { it.info.symbol == forceTestSymbol } ?: analyses.first()
            val alertType = when {
                target.changePercent <= -settings.shockThresholdPct -> AlertType.SHOCK_DROP_REVERSION
                target.changePercent >= settings.shockThresholdPct -> AlertType.SHOCK_SURGE_REVERSION
                else -> AlertType.OPPORTUNITY_SCORE
            }
            val reason = buildDefaultReason(target, alertType)
            val event = buildAlertEvent(target, alertType, reason, nowMillis, isAiVerified = false)
            if (hasNotificationPermission(context)) {
                dispatchSystemNotification(context, target, alertType, reason, isTest = true, isAiVerified = false)
            }
            return AlertDispatchResult(listOf(event), emptyMap())
        }

        if (!settings.notificationsEnabled) {
            return AlertDispatchResult(emptyList(), emptyMap())
        }

        val candidates = selectAlertCandidates(
            analyses = analyses,
            minScore = settings.minOpportunityScore,
            shockAlertsEnabled = settings.shockAlertsEnabled,
            shockThresholdPct = settings.shockThresholdPct,
            onlyFavorites = settings.onlyFavoritesAlerts,
            favorites = favorites,
            onlyDuringMarketHours = settings.onlyDuringMarketHours,
            cooldowns = cooldowns,
            nowMillis = nowMillis
        )

        if (candidates.isEmpty()) {
            return AlertDispatchResult(emptyList(), emptyMap())
        }

        val maxAlerts = settings.maxAlertsPerCycle.coerceIn(1, 3)

        val approvedPairs: List<Triple<AlertCandidate, String, Boolean>> =
            if (settings.aiFilterEnabled && aiRepository != null) {
                when (
                    val aiResult = aiRepository.filterImportantAlertsWithAi(
                        candidates = candidates.map { it.stock },
                        maxAlerts = maxAlerts,
                        nowIstanbulLabel = BistMarketHours.formatIstanbulTime(nowMillis)
                    )
                ) {
                    is AiAlertFilterResult.Filtered -> {
                        val candidateBySymbol = candidates.associateBy { it.stock.info.symbol }
                        aiResult.decisions.mapNotNull { decision ->
                            val c = candidateBySymbol[decision.symbol] ?: return@mapNotNull null
                            Triple(c, "AI (${decision.importance}/10): ${decision.reason}", true)
                        }
                    }
                    is AiAlertFilterResult.Unavailable -> {
                        // Offline/timeout fallback: send AT MOST 1 genuinely severe today's shock or extreme score
                        candidates
                            .firstOrNull {
                                abs(it.stock.changePercent) >= settings.shockThresholdPct + 0.5 ||
                                    it.stock.totalScore >= (settings.minOpportunityScore + 5).coerceAtMost(90)
                            }
                            ?.let { listOf(Triple(it, buildDefaultReason(it.stock, it.alertType), false)) }
                            .orEmpty()
                    }
                }
            } else {
                candidates
                    .take(maxAlerts)
                    .map { Triple(it, buildDefaultReason(it.stock, it.alertType), false) }
            }

        if (approvedPairs.isEmpty()) {
            return AlertDispatchResult(emptyList(), emptyMap())
        }

        val triggered = mutableListOf<AlertEvent>()
        val cooldownUpdates = mutableMapOf<String, AlertCooldownEntry>()

        for ((candidate, reason, aiVerified) in approvedPairs) {
            val event = buildAlertEvent(
                stock = candidate.stock,
                alertType = candidate.alertType,
                reason = reason,
                nowMillis = nowMillis,
                isAiVerified = aiVerified
            )
            triggered.add(event)
            cooldownUpdates[candidate.cooldownKey] = AlertCooldownEntry(
                lastSentMillis = nowMillis,
                lastPrice = candidate.stock.currentPrice,
                lastChangePct = candidate.stock.changePercent
            )
            if (hasNotificationPermission(context)) {
                dispatchSystemNotification(
                    context = context,
                    stock = candidate.stock,
                    alertType = candidate.alertType,
                    reason = reason,
                    isTest = false,
                    isAiVerified = aiVerified
                )
            }
        }

        return AlertDispatchResult(triggered, cooldownUpdates)
    }

    private fun buildDefaultReason(stock: StockAnalysis, alertType: AlertType): String = when (alertType) {
        AlertType.SHOCK_DROP_REVERSION ->
            "Ani Düşüş (${String.format("%.1f", stock.changePercent)}%): Ortalamaya (₺${String.format("%.2f", stock.meanReversion.targetMeanPrice)}) dönüşte +${String.format("%.1f", abs(stock.meanReversion.reversionPotentialPct))}% tepki alanı (Z=${String.format("%.2f", stock.meanReversion.zScore)}σ)"
        AlertType.SHOCK_SURGE_REVERSION ->
            "Ani Yükseliş (+${String.format("%.1f", stock.changePercent)}%): Ortalamadan +%${String.format("%.1f", stock.meanReversion.distanceFromEma21Pct)} uzakta (Z=+${String.format("%.2f", stock.meanReversion.zScore)}σ)"
        AlertType.OPPORTUNITY_SCORE ->
            stock.opportunityHighlights.firstOrNull()
                ?: "Skor ${stock.totalScore}/100 • RSI ${String.format("%.1f", stock.indicators.latestRsi14)} • Hacim ${String.format("%.1f", stock.indicators.volumeRatio)}x"
    }

    private fun buildAlertEvent(
        stock: StockAnalysis,
        alertType: AlertType,
        reason: String,
        nowMillis: Long,
        isAiVerified: Boolean
    ): AlertEvent {
        return AlertEvent(
            id = "${stock.info.symbol}_${alertType.name}_$nowMillis",
            symbol = stock.info.symbol,
            companyName = stock.info.companyName,
            price = stock.currentPrice,
            changePercent = stock.changePercent,
            score = stock.totalScore,
            verdictLabel = when (alertType) {
                AlertType.SHOCK_DROP_REVERSION -> "Ani Düşüş • Ort. Tepki"
                AlertType.SHOCK_SURGE_REVERSION -> "Ani Yükseliş • Ort. Sapma"
                AlertType.OPPORTUNITY_SCORE -> stock.verdict.shortLabel
            },
            triggerReason = reason,
            alertType = alertType,
            timestampMillis = nowMillis,
            isRead = false,
            isAiVerified = isAiVerified
        )
    }

    private fun dispatchSystemNotification(
        context: Context,
        stock: StockAnalysis,
        alertType: AlertType,
        reason: String,
        isTest: Boolean,
        isAiVerified: Boolean
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SYMBOL, stock.info.symbol)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            (stock.info.symbol + alertType.name).hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val changeSign = if (stock.changePercent >= 0) "+" else ""
        val prefix = when {
            isTest -> "Test: "
            isAiVerified -> "AI Seçti • "
            else -> ""
        }
        val title = when (alertType) {
            AlertType.SHOCK_DROP_REVERSION ->
                "${prefix}ANİ DÜŞÜŞ: ${stock.info.symbol} ($changeSign${String.format("%.1f", stock.changePercent)}%)"
            AlertType.SHOCK_SURGE_REVERSION ->
                "${prefix}ANİ YÜKSELİŞ: ${stock.info.symbol} ($changeSign${String.format("%.1f", stock.changePercent)}%)"
            AlertType.OPPORTUNITY_SCORE ->
                "${prefix}Önemli Fırsat: ${stock.info.symbol} • Skor ${stock.totalScore}"
        }

        val shortText = "₺${String.format("%.2f", stock.currentPrice)} ($changeSign${String.format("%.2f", stock.changePercent)}%) • Hacim ${String.format("%.1f", stock.indicators.volumeRatio)}x"
        val bigText = buildString {
            append(shortText)
            append("\n")
            append(reason)
            append("\nYön: ${stock.warrantSuitability.recommendedDirection.label} • ${stock.dataSourceLabel}")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(
                (stock.info.symbol + alertType.name).hashCode(),
                notification
            )
        } catch (_: SecurityException) {
            // Permission revoked
        }
    }
}
