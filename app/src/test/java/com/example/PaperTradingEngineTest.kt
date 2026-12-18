package com.example

import com.example.domain.analysis.PaperTradingEngine
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.AutopilotStrategy
import com.example.domain.model.BistWarrantUniverse
import com.example.domain.model.Candle
import com.example.domain.model.PaperPortfolioState
import com.example.domain.model.TradeCloseReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class PaperTradingEngineTest {

    private fun buildOversoldShockAnalysis(symbol: String = "THYAO") =
        run {
            val info = BistWarrantUniverse.findBySymbol(symbol)!!
            val candles = (0 until 59).map { idx ->
                Candle(
                    timestampSec = 1_700_000_000L + idx * 86_400L,
                    open = 100.0,
                    high = 100.8,
                    low = 99.2,
                    close = 100.0,
                    volume = 1_500_000L
                )
            } + Candle(
                timestampSec = 1_700_000_000L + 59 * 86_400L,
                open = 100.0,
                high = 100.1,
                low = 95.3,
                close = 95.5,
                volume = 3_500_000L
            )
            TechnicalAnalyzer.analyze(
                info = info,
                candles = candles,
                currentPrice = 95.5,
                previousClose = 100.0,
                dayHigh = 100.1,
                dayLow = 95.3,
                latestVolume = 3_500_000L
            )
        }

    private fun buildStrongTrendAnalysis(symbol: String = "GARAN") =
        run {
            val info = BistWarrantUniverse.findBySymbol(symbol)!!
            val candles = (0 until 60).map { idx ->
                val wave = if (idx < 56) sin(idx * 0.7) * 1.6 else (idx - 56) * 0.85
                val base = 100.0 + idx * 0.25 + wave
                val vol = if (idx == 59) 4_000_000L else 1_500_000L
                Candle(
                    timestampSec = 1_700_000_000L + idx * 86_400L,
                    open = base - 0.3,
                    high = base + 0.9,
                    low = base - 0.6,
                    close = base + 0.4,
                    volume = vol
                )
            }
            TechnicalAnalyzer.analyze(
                info = info,
                candles = candles,
                currentPrice = candles.last().close,
                previousClose = candles[candles.lastIndex - 1].close,
                dayHigh = candles.last().high,
                dayLow = candles.last().low,
                latestVolume = candles.last().volume,
                weeklyChangePct = 4.2
            )
        }

    @Test
    fun opensAutonomousPositionsAndHitsTakeProfitLine() {
        val initial = PaperPortfolioState(
            isAutopilotEnabled = true,
            strategy = AutopilotStrategy.MAX_DAILY_WEEKLY,
            initialCapitalTl = 15_000.0,
            cashBalanceTl = 15_000.0
        )
        val shockStock = buildOversoldShockAnalysis("THYAO")
        val trendStock = buildStrongTrendAnalysis("GARAN")

        val t0 = 1_700_100_000_000L
        val afterEntry = PaperTradingEngine.evaluateAndTrade(
            currentState = initial,
            analyses = listOf(shockStock, trendStock),
            nowMillis = t0
        )

        assertTrue("Expected open positions > 0", afterEntry.openPositions.isNotEmpty())
        assertTrue("Cash should decrease after investing", afterEntry.cashBalanceTl < 15_000.0)

        // Simulate price hitting THYAO's take profit line
        val thyaoPos = afterEntry.openPositions.first { it.symbol == "THYAO" }
        val tpPrice = thyaoPos.takeProfitUnderlyingPrice + 0.2
        val bumpedThyao = shockStock.copy(currentPrice = tpPrice)

        val afterTp = PaperTradingEngine.evaluateAndTrade(
            currentState = afterEntry.copy(isAutopilotEnabled = false), // disable re-entry to inspect exit cleanly
            analyses = listOf(bumpedThyao, trendStock),
            nowMillis = t0 + 60_000L
        )

        val closedThyao = afterTp.closedTrades.firstOrNull { it.symbol == "THYAO" }
        assertTrue("THYAO trade should have closed", closedThyao != null)
        assertEquals(TradeCloseReason.TAKE_PROFIT, closedThyao!!.closeReason)
        assertTrue("Realized PnL should be positive", closedThyao.realizedPnlTl > 0.0)
    }

    @Test
    fun activatesTrailingStopInProfitAndLocksGainOnPullback() {
        val initial = PaperPortfolioState(
            isAutopilotEnabled = true,
            strategy = AutopilotStrategy.MAX_DAILY_WEEKLY,
            initialCapitalTl = 15_000.0,
            cashBalanceTl = 15_000.0
        )
        val shockStock = buildOversoldShockAnalysis("THYAO")
        val t0 = 1_700_100_000_000L
        val afterEntry = PaperTradingEngine.evaluateAndTrade(initial, listOf(shockStock), t0)
        val pos = afterEntry.openPositions.first()

        // Rally +2.2% (enough to activate trailing stop without hitting full TP yet)
        val midPrice = pos.entryUnderlyingPrice * 1.022
        val rallied = PaperTradingEngine.evaluateAndTrade(
            afterEntry.copy(isAutopilotEnabled = false),
            listOf(shockStock.copy(currentPrice = midPrice)),
            t0 + 60_000L
        )
        val updatedPos = rallied.openPositions.first()
        assertTrue("Trailing stop should be activated", updatedPos.trailingActivated)

        // Pull back to effective trailing stop line
        val pullbackPrice = updatedPos.effectiveStopUnderlyingPrice - 0.05
        val stopped = PaperTradingEngine.evaluateAndTrade(
            rallied,
            listOf(shockStock.copy(currentPrice = pullbackPrice)),
            t0 + 120_000L
        )
        val closed = stopped.closedTrades.first()
        assertEquals(TradeCloseReason.TRAILING_STOP, closed.closeReason)
        assertTrue("Trailing stop should lock positive PnL", closed.realizedPnlTl > 0.0)
    }

    @Test
    fun enforcesStopLossAndCooldown() {
        val initial = PaperPortfolioState(
            isAutopilotEnabled = true,
            strategy = AutopilotStrategy.MAX_DAILY_WEEKLY,
            initialCapitalTl = 15_000.0,
            cashBalanceTl = 15_000.0
        )
        val shockStock = buildOversoldShockAnalysis("THYAO")
        val t0 = 1_700_100_000_000L
        val afterEntry = PaperTradingEngine.evaluateAndTrade(initial, listOf(shockStock), t0)
        val pos = afterEntry.openPositions.first()

        // Drop below stop-loss line
        val slPrice = pos.stopLossUnderlyingPrice - 0.2
        val afterSl = PaperTradingEngine.evaluateAndTrade(
            afterEntry,
            listOf(shockStock.copy(currentPrice = slPrice)),
            t0 + 60_000L
        )

        val closed = afterSl.closedTrades.first()
        assertEquals(TradeCloseReason.STOP_LOSS, closed.closeReason)
        assertTrue("Stop-loss PnL should be negative", closed.realizedPnlTl < 0.0)
        assertTrue(
            "Should NOT immediately re-enter stopped symbol within cooldown",
            afterSl.openPositions.none { it.symbol == "THYAO" }
        )
    }
}
