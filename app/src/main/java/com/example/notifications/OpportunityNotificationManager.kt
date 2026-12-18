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
import com.example.domain.model.AlertEvent
import com.example.domain.model.AlertType
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.StockAnalysis
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

object OpportunityNotificationManager {

    const val CHANNEL_ID = "varant_opportunity_alerts"
    const val EXTRA_SYMBOL = "extra_symbol"
    private const val COOLDOWN_MILLIS = 20L * 60L * 1000L

    private val lastNotifiedMap = ConcurrentHashMap<String, Long>()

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

    fun evaluateAndNotify(
        context: Context,
        analyses: List<StockAnalysis>,
        minScore: Int,
        shockAlertsEnabled: Boolean,
        shockThresholdPct: Double,
        notificationsEnabled: Boolean,
        onlyFavorites: Boolean,
        favorites: Set<String>,
        forceTestSymbol: String? = null
    ): List<AlertEvent> {
        ensureChannel(context)
        val now = System.currentTimeMillis()
        val triggered = mutableListOf<AlertEvent>()

        val scopeList = if (forceTestSymbol != null) {
            analyses.filter { it.info.symbol == forceTestSymbol }.ifEmpty { analyses.take(1) }
        } else {
            analyses.filter { !onlyFavorites || it.info.symbol in favorites }
        }

        for (stock in scopeList) {
            val isShockDrop = shockAlertsEnabled && (
                stock.changePercent <= -shockThresholdPct ||
                    stock.meanReversion.recentBarShockPct <= -shockThresholdPct ||
                    stock.meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND
                )
            val isShockSurge = shockAlertsEnabled && (
                stock.changePercent >= shockThresholdPct ||
                    stock.meanReversion.recentBarShockPct >= shockThresholdPct ||
                    stock.meanReversion.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK
                )
            val isScoreOpp = stock.totalScore >= minScore

            if (forceTestSymbol == null && !isShockDrop && !isShockSurge && !isScoreOpp) {
                continue
            }

            val alertType = when {
                isShockDrop -> AlertType.SHOCK_DROP_REVERSION
                isShockSurge -> AlertType.SHOCK_SURGE_REVERSION
                else -> AlertType.OPPORTUNITY_SCORE
            }

            val cooldownKey = "${stock.info.symbol}_${alertType.name}"
            val lastSent = lastNotifiedMap[cooldownKey] ?: 0L
            if (forceTestSymbol == null && now - lastSent < COOLDOWN_MILLIS) {
                continue
            }

            val reason = when (alertType) {
                AlertType.SHOCK_DROP_REVERSION ->
                    "Ani Düşüş (${String.format("%.1f", stock.changePercent)}%): Ortalamaya (₺${String.format("%.2f", stock.meanReversion.targetMeanPrice)}) dönüşte +${String.format("%.1f", abs(stock.meanReversion.reversionPotentialPct))}% tepki alanı (Z=${String.format("%.2f", stock.meanReversion.zScore)}σ)"
                AlertType.SHOCK_SURGE_REVERSION ->
                    "Ani Yükseliş (+${String.format("%.1f", stock.changePercent)}%): Ortalamadan +%${String.format("%.1f", stock.meanReversion.distanceFromEma21Pct)} uzakta (Z=+${String.format("%.2f", stock.meanReversion.zScore)}σ)"
                AlertType.OPPORTUNITY_SCORE ->
                    stock.opportunityHighlights.firstOrNull()
                        ?: "RSI ${String.format("%.1f", stock.indicators.latestRsi14)} • ${stock.warrantSuitability.recommendedDirection.label}"
            }

            val alert = AlertEvent(
                id = "${stock.info.symbol}_${alertType.name}_$now",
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
                timestampMillis = now,
                isRead = false
            )
            triggered.add(alert)
            lastNotifiedMap[cooldownKey] = now

            if (notificationsEnabled && hasNotificationPermission(context)) {
                dispatchSystemNotification(context, stock, alertType, reason, isTest = forceTestSymbol != null)
            }
        }

        return triggered
    }

    private fun dispatchSystemNotification(
        context: Context,
        stock: StockAnalysis,
        alertType: AlertType,
        reason: String,
        isTest: Boolean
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
        val prefix = if (isTest) "Test Bildirimi: " else ""
        val title = when (alertType) {
            AlertType.SHOCK_DROP_REVERSION ->
                "${prefix}ANİ DÜŞÜŞ: ${stock.info.symbol} ($changeSign${String.format("%.1f", stock.changePercent)}%)"
            AlertType.SHOCK_SURGE_REVERSION ->
                "${prefix}ANİ YÜKSELİŞ: ${stock.info.symbol} ($changeSign${String.format("%.1f", stock.changePercent)}%)"
            AlertType.OPPORTUNITY_SCORE ->
                "${prefix}Fırsat Alımı: ${stock.info.symbol} • Skor ${stock.totalScore}/100"
        }

        val shortText = "₺${String.format("%.2f", stock.currentPrice)} ($changeSign${String.format("%.2f", stock.changePercent)}%) • Ort. Hedef ₺${String.format("%.2f", stock.meanReversion.targetMeanPrice)}"
        val bigText = buildString {
            append(shortText)
            append("\n")
            append(reason)
            append("\nVarant: ${stock.warrantSuitability.recommendedDirection.label}")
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
