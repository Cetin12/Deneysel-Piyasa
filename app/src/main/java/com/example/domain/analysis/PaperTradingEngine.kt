package com.example.domain.analysis

import com.example.domain.model.AutopilotStrategy
import com.example.domain.model.ClosedPaperTrade
import com.example.domain.model.EquityPoint
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.PaperPortfolioState
import com.example.domain.model.PaperPosition
import com.example.domain.model.StockAnalysis
import com.example.domain.model.TradeCloseReason
import com.example.domain.model.TradeInstrument
import com.example.domain.model.WarrantDirection
import kotlin.math.abs

object PaperTradingEngine {

    private const val MAX_OPEN_POSITIONS = 4
    private const val REENTRY_COOLDOWN_MS = 25L * 60L * 1000L // 25 min cooldown after stop-loss
    private const val TRAILING_ACTIVATION_UNDERLYING_PCT = 1.4
    private const val TRAILING_ACTIVATION_ROE_PCT = 7.5
    private const val MAX_EQUITY_POINTS = 80
    private const val MAX_CLOSED_TRADES = 100

    private data class TradeSetupCandidate(
        val analysis: StockAnalysis,
        val instrument: TradeInstrument,
        val edgeScore: Double,
        val stopLossPrice: Double,
        val takeProfitPrice: Double,
        val trailingStopPct: Double,
        val reason: String
    )

    fun evaluateAndTrade(
        currentState: PaperPortfolioState,
        analyses: List<StockAnalysis>,
        nowMillis: Long = System.currentTimeMillis()
    ): PaperPortfolioState {
        if (analyses.isEmpty()) return currentState

        val bySymbol = analyses.associateBy { it.info.symbol }
        var cash = currentState.cashBalanceTl
        val remainingOpen = mutableListOf<PaperPosition>()
        val newlyClosed = mutableListOf<ClosedPaperTrade>()
        val actionNotes = mutableListOf<String>()

        // PHASE 1: Mark-to-Market + Evaluate Stop-Loss / Trailing Stop / Take-Profit
        for (pos in currentState.openPositions) {
            val analysis = bySymbol[pos.symbol]
            if (analysis == null || analysis.currentPrice <= 0.0) {
                remainingOpen.add(pos)
                continue
            }

            val livePrice = analysis.currentPrice
            val newBest = if (pos.instrument.isShort) {
                minOf(pos.bestUnderlyingPrice, livePrice)
            } else {
                maxOf(pos.bestUnderlyingPrice, livePrice)
            }

            val bestMovePct = if (pos.entryUnderlyingPrice > 0.0) {
                val raw = ((newBest - pos.entryUnderlyingPrice) / pos.entryUnderlyingPrice) * 100.0
                if (pos.instrument.isShort) -raw else raw
            } else 0.0

            val prelim = pos.copy(
                currentUnderlyingPrice = livePrice,
                bestUnderlyingPrice = newBest,
                lastUpdatedMillis = nowMillis
            )
            val activateTrailing = pos.trailingActivated ||
                bestMovePct >= TRAILING_ACTIVATION_UNDERLYING_PCT ||
                prelim.leveragedReturnPct >= TRAILING_ACTIVATION_ROE_PCT

            val updated = prelim.copy(trailingActivated = activateTrailing)

            val hitTakeProfit = if (updated.instrument.isShort) {
                livePrice <= updated.takeProfitUnderlyingPrice
            } else {
                livePrice >= updated.takeProfitUnderlyingPrice
            }

            val effStop = updated.effectiveStopUnderlyingPrice
            val hitTrailingOrStop = if (updated.instrument.isShort) {
                livePrice >= effStop
            } else {
                livePrice <= effStop
            }

            val hitThetaGuard = (updated.instrument == TradeInstrument.WARRANT_CALL ||
                updated.instrument == TradeInstrument.WARRANT_PUT) &&
                updated.elapsedDays >= 4.0 &&
                updated.leveragedReturnPct < 2.0

            val closeReason = when {
                hitTakeProfit -> TradeCloseReason.TAKE_PROFIT
                hitTrailingOrStop && updated.trailingActivated -> TradeCloseReason.TRAILING_STOP
                hitTrailingOrStop -> TradeCloseReason.STOP_LOSS
                hitThetaGuard -> TradeCloseReason.TIME_THETA_EXIT
                else -> null
            }

            if (closeReason != null) {
                val exitVal = updated.currentValueTl
                val pnl = updated.unrealizedPnlTl
                cash += exitVal
                newlyClosed.add(
                    ClosedPaperTrade(
                        id = updated.id,
                        symbol = updated.symbol,
                        companyName = updated.companyName,
                        instrument = updated.instrument,
                        investedTl = updated.investedTl,
                        entryUnderlyingPrice = updated.entryUnderlyingPrice,
                        exitUnderlyingPrice = livePrice,
                        realizedPnlTl = pnl,
                        returnPct = updated.leveragedReturnPct,
                        closeReason = closeReason,
                        entryReason = updated.entryReason,
                        openedAtMillis = updated.openedAtMillis,
                        closedAtMillis = nowMillis
                    )
                )
                val sign = if (pnl >= 0) "+" else ""
                actionNotes.add("${updated.symbol} ${closeReason.label} ($sign₺${String.format("%.0f", pnl)})")
            } else {
                remainingOpen.add(updated)
            }
        }

        // PHASE 2: Scan & Open New Trades when Autopilot is Enabled
        val allClosed = (newlyClosed + currentState.closedTrades).take(MAX_CLOSED_TRADES)
        val openSymbols = remainingOpen.map { it.symbol }.toMutableSet()
        val recentStopSymbols = allClosed
            .filter { it.closeReason == TradeCloseReason.STOP_LOSS && (nowMillis - it.closedAtMillis) < REENTRY_COOLDOWN_MS }
            .map { it.symbol }
            .toSet()

        if (currentState.isAutopilotEnabled && remainingOpen.size < MAX_OPEN_POSITIONS) {
            val totalEquity = cash + remainingOpen.sumOf { it.currentValueTl }
            val minReserveCash = when (currentState.strategy) {
                AutopilotStrategy.MAX_DAILY_WEEKLY -> totalEquity * 0.04
                AutopilotStrategy.BALANCED_RULES -> totalEquity * 0.18
            }

            val candidates = analyses
                .asSequence()
                .filter { it.info.symbol !in openSymbols && it.info.symbol !in recentStopSymbols }
                .filter { it.currentPrice > 0.0 }
                .mapNotNull { buildCandidate(it, currentState.strategy) }
                .sortedByDescending { it.edgeScore }
                .toList()

            val slotsAvailable = MAX_OPEN_POSITIONS - remainingOpen.size
            for (candidate in candidates.take(slotsAvailable)) {
                val deployableCash = (cash - minReserveCash).coerceAtLeast(0.0)
                if (deployableCash < 400.0) break

                val targetPositionFraction = when (currentState.strategy) {
                    AutopilotStrategy.MAX_DAILY_WEEKLY -> when (candidate.instrument) {
                        TradeInstrument.WARRANT_CALL, TradeInstrument.WARRANT_PUT -> 0.24
                        TradeInstrument.VIOP_LONG, TradeInstrument.VIOP_SHORT -> 0.26
                        TradeInstrument.SPOT_STOCK -> 0.25
                    }
                    AutopilotStrategy.BALANCED_RULES -> when (candidate.instrument) {
                        TradeInstrument.WARRANT_CALL, TradeInstrument.WARRANT_PUT -> 0.16
                        TradeInstrument.VIOP_LONG, TradeInstrument.VIOP_SHORT -> 0.22
                        TradeInstrument.SPOT_STOCK -> 0.28
                    }
                }
                val allocationTl = minOf(
                    deployableCash,
                    maxOf(500.0, totalEquity * targetPositionFraction)
                )
                if (allocationTl < 400.0) continue

                cash -= allocationTl
                openSymbols.add(candidate.analysis.info.symbol)
                remainingOpen.add(
                    PaperPosition(
                        id = "${candidate.analysis.info.symbol}_${candidate.instrument.name}_$nowMillis",
                        symbol = candidate.analysis.info.symbol,
                        companyName = candidate.analysis.info.companyName,
                        instrument = candidate.instrument,
                        investedTl = allocationTl,
                        entryUnderlyingPrice = candidate.analysis.currentPrice,
                        currentUnderlyingPrice = candidate.analysis.currentPrice,
                        stopLossUnderlyingPrice = candidate.stopLossPrice,
                        takeProfitUnderlyingPrice = candidate.takeProfitPrice,
                        trailingStopPct = candidate.trailingStopPct,
                        bestUnderlyingPrice = candidate.analysis.currentPrice,
                        trailingActivated = false,
                        entryReason = candidate.reason,
                        openedAtMillis = nowMillis,
                        lastUpdatedMillis = nowMillis
                    )
                )
                actionNotes.add("${candidate.analysis.info.symbol} ${candidate.instrument.shortBadge} açıldı (₺${String.format("%.0f", allocationTl)})")
            }
        }

        val finalEquity = cash + remainingOpen.sumOf { it.currentValueTl }
        val updatedCurve = updateEquityCurve(
            existing = currentState.equityCurve,
            totalEquity = finalEquity,
            nowMillis = nowMillis,
            forceAppend = newlyClosed.isNotEmpty() || actionNotes.isNotEmpty()
        )

        val summary = when {
            actionNotes.isNotEmpty() -> actionNotes.joinToString(" • ")
            !currentState.isAutopilotEnabled -> "Otopilot duraklatıldı • Açık pozisyonlar korunuyor"
            remainingOpen.isNotEmpty() -> "${remainingOpen.size} açık pozisyon stop/kâr çizgisinde izleniyor"
            else -> "Kriterlere uygun yüksek getirili fırsat taranıyor..."
        }

        return currentState.copy(
            cashBalanceTl = cash,
            openPositions = remainingOpen,
            closedTrades = allClosed,
            equityCurve = updatedCurve,
            lastEvaluationMillis = nowMillis,
            lastActionSummary = summary
        )
    }

    fun closePositionManually(
        currentState: PaperPortfolioState,
        positionId: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PaperPortfolioState {
        val target = currentState.openPositions.firstOrNull { it.id == positionId } ?: return currentState
        val remaining = currentState.openPositions.filterNot { it.id == positionId }
        val exitVal = target.currentValueTl
        val pnl = target.unrealizedPnlTl
        val closed = ClosedPaperTrade(
            id = target.id,
            symbol = target.symbol,
            companyName = target.companyName,
            instrument = target.instrument,
            investedTl = target.investedTl,
            entryUnderlyingPrice = target.entryUnderlyingPrice,
            exitUnderlyingPrice = target.currentUnderlyingPrice,
            realizedPnlTl = pnl,
            returnPct = target.leveragedReturnPct,
            closeReason = TradeCloseReason.MANUAL,
            entryReason = target.entryReason,
            openedAtMillis = target.openedAtMillis,
            closedAtMillis = nowMillis
        )
        val newCash = currentState.cashBalanceTl + exitVal
        val newEquity = newCash + remaining.sumOf { it.currentValueTl }
        val sign = if (pnl >= 0) "+" else ""
        return currentState.copy(
            cashBalanceTl = newCash,
            openPositions = remaining,
            closedTrades = (listOf(closed) + currentState.closedTrades).take(MAX_CLOSED_TRADES),
            equityCurve = updateEquityCurve(currentState.equityCurve, newEquity, nowMillis, forceAppend = true),
            lastEvaluationMillis = nowMillis,
            lastActionSummary = "${target.symbol} manuel kapatıldı ($sign₺${String.format("%.0f", pnl)})"
        )
    }

    private fun buildCandidate(
        stock: StockAnalysis,
        strategy: AutopilotStrategy
    ): TradeSetupCandidate? {
        val price = stock.currentPrice
        val mr = stock.meanReversion
        val ind = stock.indicators
        val wBonus = (stock.weeklyChangePct ?: 0.0).coerceIn(-8.0, 12.0) * 0.6
        val dBonus = stock.changePercent.coerceIn(-6.0, 6.0)
        val isAggressive = strategy == AutopilotStrategy.MAX_DAILY_WEEKLY

        // Setup 1: Ani Düşüş -> Ortalamaya Dönüş Tepkisi (Call Varant / VİOP Long)
        if (mr.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND ||
            (stock.changePercent <= -3.0 && mr.reversionPotentialPct >= 2.2)
        ) {
            val instrument = when {
                stock.info.hasWarrant -> TradeInstrument.WARRANT_CALL
                stock.info.hasViopFutures -> TradeInstrument.VIOP_LONG
                else -> TradeInstrument.SPOT_STOCK
            }
            val tpTarget = maxOf(
                price * 1.036,
                minOf(mr.targetMeanPrice, price * 1.06)
            )
            val slTarget = price * (1.0 - if (isAggressive) 0.022 else 0.018)
            val edge = 78.0 + abs(mr.zScore) * 5.0 + mr.reversionPotentialPct * 1.8
            return TradeSetupCandidate(
                analysis = stock,
                instrument = instrument,
                edgeScore = edge,
                stopLossPrice = slTarget,
                takeProfitPrice = tpTarget,
                trailingStopPct = 1.3,
                reason = "Ani düşüş (${String.format("%.1f", stock.changePercent)}%) sonrası EMA21'e tepki (Z=${String.format("%.1f", mr.zScore)}σ)"
            )
        }

        // Setup 2: Güçlü Günlük/Haftalık Trend Kırılımı (Call Varant / VİOP Long / Spot)
        if (stock.totalScore >= 68 &&
            ind.latestRsi14 in 40.0..68.5 &&
            stock.warrantSuitability.recommendedDirection != WarrantDirection.PUT
        ) {
            val instrument = if (isAggressive) {
                when {
                    stock.totalScore >= 76 && stock.info.hasWarrant -> TradeInstrument.WARRANT_CALL
                    stock.info.hasViopFutures -> TradeInstrument.VIOP_LONG
                    stock.info.hasWarrant -> TradeInstrument.WARRANT_CALL
                    else -> TradeInstrument.SPOT_STOCK
                }
            } else {
                when {
                    stock.totalScore >= 80 && stock.info.hasViopFutures -> TradeInstrument.VIOP_LONG
                    stock.totalScore >= 82 && stock.info.hasWarrant -> TradeInstrument.WARRANT_CALL
                    else -> TradeInstrument.SPOT_STOCK
                }
            }
            val tpPct = if (instrument == TradeInstrument.SPOT_STOCK) 0.052 else 0.038
            val slPct = if (instrument == TradeInstrument.SPOT_STOCK) 0.024 else 0.019
            val edge = stock.totalScore.toDouble() + wBonus + (dBonus * 0.8) + (ind.volumeRatio * 2.0)
            return TradeSetupCandidate(
                analysis = stock,
                instrument = instrument,
                edgeScore = edge,
                stopLossPrice = price * (1.0 - slPct),
                takeProfitPrice = price * (1.0 + tpPct),
                trailingStopPct = 1.4,
                reason = "Skor ${stock.totalScore}/100 • 1H ${String.format("%.1f", stock.weeklyChangePct ?: 0.0)}% • Hacim ${String.format("%.1f", ind.volumeRatio)}x"
            )
        }

        // Setup 3: Ani Yükseliş Aşırı Prim / Satım Fırsatı (Put Varant / VİOP Short)
        if (mr.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK ||
            (stock.totalScore <= 42 && stock.changePercent <= -0.8 && ind.latestRsi14 in 28.0..48.0)
        ) {
            val instrument = when {
                stock.info.hasWarrant -> TradeInstrument.WARRANT_PUT
                stock.info.hasViopFutures -> TradeInstrument.VIOP_SHORT
                else -> return null // Cannot short spot equity
            }
            val tpTarget = if (mr.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK) {
                minOf(price * 0.965, maxOf(mr.targetMeanPrice, price * 0.945))
            } else {
                price * 0.962
            }
            val slTarget = price * 1.021
            val edge = 72.0 + abs(mr.zScore) * 4.5 + (if (stock.totalScore < 40) 8.0 else 0.0)
            return TradeSetupCandidate(
                analysis = stock,
                instrument = instrument,
                edgeScore = edge,
                stopLossPrice = slTarget,
                takeProfitPrice = tpTarget,
                trailingStopPct = 1.3,
                reason = if (mr.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK) {
                    "Aşırı prim (+${String.format("%.1f", stock.changePercent)}%) • Ortalamaya geri çekilme"
                } else {
                    "Zayıf trend (Skor ${stock.totalScore}) • Kısa yönlü fırsat"
                }
            )
        }

        return null
    }

    private fun updateEquityCurve(
        existing: List<EquityPoint>,
        totalEquity: Double,
        nowMillis: Long,
        forceAppend: Boolean
    ): List<EquityPoint> {
        val last = existing.lastOrNull()
        val elapsedMs = if (last != null) nowMillis - last.timestampMillis else Long.MAX_VALUE
        if (!forceAppend && last != null && elapsedMs < 15_000L && abs(last.totalEquityTl - totalEquity) < 5.0) {
            return existing
        }
        return (existing + EquityPoint(nowMillis, totalEquity)).takeLast(MAX_EQUITY_POINTS)
    }
}
