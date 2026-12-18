package com.example.domain.model

import kotlin.math.abs

enum class TradeInstrument(
    val label: String,
    val shortBadge: String,
    val leverage: Double,
    val dailyThetaPct: Double,
    val isShort: Boolean
) {
    WARRANT_CALL("Alım Varantı (Call)", "CALL 5x", 5.0, 1.8, false),
    WARRANT_PUT("Satım Varantı (Put)", "PUT 5x", 5.0, 1.8, true),
    VIOP_LONG("VİOP Pay Vadeli (Long)", "VİOP 4x L", 4.0, 0.05, false),
    VIOP_SHORT("VİOP Pay Vadeli (Short)", "VİOP 4x S", 4.0, 0.05, true),
    SPOT_STOCK("Düz Hisse (Spot)", "HİSSE 1x", 1.0, 0.0, false)
}

enum class AutopilotStrategy(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    MAX_DAILY_WEEKLY(
        label = "Maksimum Günlük & Haftalık Getiri",
        shortLabel = "Max 1G/1H Getiri",
        description = "Yüksek 1G/1H momentumlu hisselerde ve ani şok tepkilerinde Varant (5x) & VİOP (4x) öncelikli agresif kâr maksimizasyonu."
    ),
    BALANCED_RULES(
        label = "Dengeli Kural Bazlı (Spot + Türev)",
        shortLabel = "Dengeli",
        description = "Düz hisse (1x), VİOP (4x) ve seçici Varantlar arasında dengeli sermaye dağılımı ve daha sıkı nakit koruma."
    )
}

enum class TradeCloseReason(val label: String, val isPositiveOutcome: Boolean) {
    TAKE_PROFIT("Kâr Al (TP) 🎯", true),
    TRAILING_STOP("İzleyen Stop 🔒", true),
    STOP_LOSS("Zarar Kes (SL) 🛑", false),
    TIME_THETA_EXIT("Teta/Zaman Koruması ⏱️", false),
    MANUAL("Manuel Kapatıldı", false)
}

data class PaperPosition(
    val id: String,
    val symbol: String,
    val companyName: String,
    val instrument: TradeInstrument,
    val investedTl: Double,
    val entryUnderlyingPrice: Double,
    val currentUnderlyingPrice: Double,
    val stopLossUnderlyingPrice: Double,
    val takeProfitUnderlyingPrice: Double,
    val trailingStopPct: Double,
    val bestUnderlyingPrice: Double,
    val trailingActivated: Boolean,
    val entryReason: String,
    val openedAtMillis: Long,
    val lastUpdatedMillis: Long
) {
    val rawUnderlyingMovePct: Double
        get() = if (entryUnderlyingPrice > 0.0) {
            ((currentUnderlyingPrice - entryUnderlyingPrice) / entryUnderlyingPrice) * 100.0
        } else 0.0

    val directionalUnderlyingMovePct: Double
        get() = if (instrument.isShort) -rawUnderlyingMovePct else rawUnderlyingMovePct

    val elapsedDays: Double
        get() = ((lastUpdatedMillis - openedAtMillis).coerceAtLeast(0L).toDouble()) / 86_400_000.0

    val thetaCostPct: Double
        get() = instrument.dailyThetaPct * elapsedDays

    val leveragedReturnPct: Double
        get() = (directionalUnderlyingMovePct * instrument.leverage - thetaCostPct).coerceAtLeast(-95.0)

    val unrealizedPnlTl: Double
        get() = investedTl * (leveragedReturnPct / 100.0)

    val currentValueTl: Double
        get() = (investedTl + unrealizedPnlTl).coerceAtLeast(0.0)

    val effectiveStopUnderlyingPrice: Double
        get() {
            if (!trailingActivated) return stopLossUnderlyingPrice
            val trailFrac = trailingStopPct / 100.0
            return if (instrument.isShort) {
                val trailPrice = bestUnderlyingPrice * (1.0 + trailFrac)
                val breakevenLock = entryUnderlyingPrice * 0.997
                minOf(stopLossUnderlyingPrice, minOf(trailPrice, breakevenLock))
            } else {
                val trailPrice = bestUnderlyingPrice * (1.0 - trailFrac)
                val breakevenLock = entryUnderlyingPrice * 1.003
                maxOf(stopLossUnderlyingPrice, maxOf(trailPrice, breakevenLock))
            }
        }

    val progressBetweenSlAndTp: Float
        get() {
            val sl = effectiveStopUnderlyingPrice
            val tp = takeProfitUnderlyingPrice
            val span = abs(tp - sl)
            if (span <= 0.0001) return 0.5f
            val dist = if (instrument.isShort) sl - currentUnderlyingPrice else currentUnderlyingPrice - sl
            return (dist / span).toFloat().coerceIn(0f, 1f)
        }
}

data class ClosedPaperTrade(
    val id: String,
    val symbol: String,
    val companyName: String,
    val instrument: TradeInstrument,
    val investedTl: Double,
    val entryUnderlyingPrice: Double,
    val exitUnderlyingPrice: Double,
    val realizedPnlTl: Double,
    val returnPct: Double,
    val closeReason: TradeCloseReason,
    val entryReason: String,
    val openedAtMillis: Long,
    val closedAtMillis: Long
)

data class EquityPoint(
    val timestampMillis: Long,
    val totalEquityTl: Double
)

data class PaperPortfolioState(
    val isAutopilotEnabled: Boolean = true,
    val strategy: AutopilotStrategy = AutopilotStrategy.MAX_DAILY_WEEKLY,
    val initialCapitalTl: Double = 15_000.0,
    val cashBalanceTl: Double = 15_000.0,
    val openPositions: List<PaperPosition> = emptyList(),
    val closedTrades: List<ClosedPaperTrade> = emptyList(),
    val equityCurve: List<EquityPoint> = emptyList(),
    val lastEvaluationMillis: Long = 0L,
    val lastActionSummary: String = "Otopilot canlı fiyatları bekliyor..."
) {
    val openInvestedTl: Double
        get() = openPositions.sumOf { it.investedTl }

    val openMarketValueTl: Double
        get() = openPositions.sumOf { it.currentValueTl }

    val totalEquityTl: Double
        get() = cashBalanceTl + openMarketValueTl

    val realizedPnlTl: Double
        get() = closedTrades.sumOf { it.realizedPnlTl }

    val unrealizedPnlTl: Double
        get() = openPositions.sumOf { it.unrealizedPnlTl }

    val totalPnlTl: Double
        get() = totalEquityTl - initialCapitalTl

    val totalPnlPct: Double
        get() = if (initialCapitalTl > 0.0) (totalPnlTl / initialCapitalTl) * 100.0 else 0.0

    val winCount: Int
        get() = closedTrades.count { it.realizedPnlTl > 0.0 }

    val lossCount: Int
        get() = closedTrades.count { it.realizedPnlTl <= 0.0 }

    val winRatePct: Double
        get() = if (closedTrades.isEmpty()) 0.0 else (winCount.toDouble() / closedTrades.size) * 100.0

    val profitFactor: Double
        get() {
            val grossProfit = closedTrades.filter { it.realizedPnlTl > 0 }.sumOf { it.realizedPnlTl }
            val grossLoss = abs(closedTrades.filter { it.realizedPnlTl < 0 }.sumOf { it.realizedPnlTl })
            return when {
                grossLoss <= 0.01 && grossProfit > 0.0 -> 9.9
                grossLoss <= 0.01 -> 0.0
                else -> (grossProfit / grossLoss).coerceAtMost(9.9)
            }
        }
}
