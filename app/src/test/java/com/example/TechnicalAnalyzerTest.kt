package com.example

import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.BistWarrantUniverse
import com.example.domain.model.BuyabilityVerdict
import com.example.domain.model.Candle
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.WarrantDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TechnicalAnalyzerTest {

    @Test
    fun healthyUptrendWithVolumeConfirmationScoresBuyableOrStrongBuy() {
        val info = BistWarrantUniverse.stocks.first()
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

        val analysis = TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            dayHigh = candles.last().high,
            dayLow = candles.last().low,
            latestVolume = candles.last().volume
        )

        assertTrue(
            "Expected score >= 65 but got ${analysis.totalScore}",
            analysis.totalScore >= 65
        )
        assertTrue(analysis.verdict == BuyabilityVerdict.BUYABLE || analysis.verdict == BuyabilityVerdict.STRONG_BUY)
    }

    @Test
    fun sharpDowntrendScoresLowAndRecommendsPutOrNeutral() {
        val info = BistWarrantUniverse.stocks[1]
        val candles = (0 until 60).map { idx ->
            val base = 150.0 - idx * 0.9
            Candle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = base + 0.5,
                high = base + 0.7,
                low = base - 0.8,
                close = base - 0.4,
                volume = 1_000_000L
            )
        }

        val analysis = TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            dayHigh = candles.last().high,
            dayLow = candles.last().low,
            latestVolume = 600_000L
        )

        assertTrue("Expected weak score < 65 but got ${analysis.totalScore}", analysis.totalScore < 65)
        assertTrue(analysis.warrantSuitability.recommendedDirection != WarrantDirection.CALL)
    }

    @Test
    fun suddenFourPercentDropTriggersOversoldShockMeanReversion() {
        val info = BistWarrantUniverse.stocks[2]
        val candles = (0 until 59).map { idx ->
            Candle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = 100.0,
                high = 100.8,
                low = 99.2,
                close = 100.0,
                volume = 1_200_000L
            )
        } + Candle(
            timestampSec = 1_700_000_000L + 59 * 86_400L,
            open = 100.0,
            high = 100.1,
            low = 95.3,
            close = 95.5,
            volume = 3_500_000L
        )

        val analysis = TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = 95.5,
            previousClose = 100.0,
            dayHigh = 100.1,
            dayLow = 95.3,
            latestVolume = 3_500_000L
        )

        assertEquals(MeanReversionSignal.OVERSOLD_SHOCK_REBOUND, analysis.meanReversion.signal)
        assertTrue(analysis.meanReversion.reversionPotentialPct > 3.0)
        assertTrue(analysis.meanReversion.distanceFromEma21Pct < -3.0)
        assertEquals(WarrantDirection.CALL, analysis.warrantSuitability.recommendedDirection)
    }

    @Test
    fun suddenFourPercentSurgeTriggersOverboughtShockPullback() {
        val info = BistWarrantUniverse.stocks[3]
        val candles = (0 until 59).map { idx ->
            Candle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = 100.0,
                high = 100.6,
                low = 99.4,
                close = 100.0,
                volume = 1_200_000L
            )
        } + Candle(
            timestampSec = 1_700_000_000L + 59 * 86_400L,
            open = 100.0,
            high = 105.0,
            low = 99.9,
            close = 104.8,
            volume = 3_500_000L
        )

        val analysis = TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = 104.8,
            previousClose = 100.0,
            dayHigh = 105.0,
            dayLow = 99.9,
            latestVolume = 3_500_000L
        )

        assertEquals(MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK, analysis.meanReversion.signal)
        assertTrue(analysis.meanReversion.reversionPotentialPct < -3.0)
        assertEquals(WarrantDirection.PUT, analysis.warrantSuitability.recommendedDirection)
        assertTrue(analysis.isSellOpportunity)
    }

    @Test
    fun expandedUniverseCoversWarrantAndViopStocksWithoutDuplicates() {
        val stocks = BistWarrantUniverse.stocks
        assertTrue("Expected at least 40 stocks, got ${stocks.size}", stocks.size >= 40)
        assertEquals(stocks.size, stocks.map { it.symbol }.distinct().size)
        assertTrue(stocks.any { it.symbol == "ASTOR" && it.hasWarrant && it.hasViopFutures })
        assertTrue(stocks.any { it.symbol == "SKBNK" && !it.hasWarrant && it.hasViopFutures })
    }

    @Test
    fun computesFallbackWeeklyAndMonthlyChangesFromCandles() {
        val info = BistWarrantUniverse.stocks.first()
        val candles = (0 until 40).map { idx ->
            val close = 100.0 + idx * 0.5
            Candle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = close - 0.2,
                high = close + 0.5,
                low = close - 0.5,
                close = close,
                volume = 1_500_000L
            )
        }

        val analysis = TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = candles.last().close,
            previousClose = candles[candles.lastIndex - 1].close,
            dayHigh = candles.last().high,
            dayLow = candles.last().low,
            latestVolume = candles.last().volume
        )

        assertTrue((analysis.weeklyChangePct ?: 0.0) > 0.0)
        assertTrue((analysis.monthlyChangePct ?: 0.0) > (analysis.weeklyChangePct ?: 0.0))
    }
}

