package com.example.domain.analysis

import com.example.domain.model.BuyabilityVerdict
import com.example.domain.model.Candle
import com.example.domain.model.MeanReversionMetrics
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.ScoreBreakdown
import com.example.domain.model.StockAnalysis
import com.example.domain.model.TechnicalIndicators
import com.example.domain.model.WarrantDirection
import com.example.domain.model.WarrantSensitivityRow
import com.example.domain.model.WarrantStockInfo
import com.example.domain.model.WarrantSuitability
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

object TechnicalAnalyzer {

    fun analyze(
        info: WarrantStockInfo,
        candles: List<Candle>,
        currentPrice: Double,
        previousClose: Double,
        dayHigh: Double,
        dayLow: Double,
        latestVolume: Long,
        weeklyChangePct: Double? = null,
        monthlyChangePct: Double? = null,
        yearlyChangePct: Double? = null,
        dataSourceLabel: String = "TV + Yahoo Canlı",
        updatedAtMillis: Long = System.currentTimeMillis()
    ): StockAnalysis {
        val closes = candles.map { it.close }
        val highs = candles.map { it.high }
        val lows = candles.map { it.low }
        val volumes = candles.map { it.volume.toDouble() }

        val ema9 = calculateEma(closes, 9)
        val ema21 = calculateEma(closes, 21)
        val ema50 = calculateEma(closes, 50)

        val rsi14 = calculateRsi(closes, 14)
        val (macdLine, macdSignal, macdHist) = calculateMacd(closes)
        val (bbUpper, bbMiddle, bbLower) = calculateBollinger(closes, 20, 2.0)

        val latestRsi = rsi14.lastOrNull { it != null } ?: 50.0
        val latestEma9 = ema9.lastOrNull { it != null } ?: currentPrice
        val latestEma21 = ema21.lastOrNull { it != null } ?: currentPrice
        val latestEma50 = ema50.lastOrNull { it != null } ?: currentPrice
        val latestSma20 = bbMiddle.lastOrNull { it != null } ?: closes.takeLast(20).average().takeIf { !it.isNaN() } ?: currentPrice
        val latestMacd = macdLine.lastOrNull { it != null } ?: 0.0
        val latestSignal = macdSignal.lastOrNull { it != null } ?: 0.0
        val latestHist = macdHist.lastOrNull { it != null } ?: 0.0
        val prevHist = macdHist.dropLast(1).lastOrNull { it != null } ?: latestHist

        val latestBbUpper = bbUpper.lastOrNull { it != null } ?: (currentPrice * 1.05)
        val latestBbLower = bbLower.lastOrNull { it != null } ?: (currentPrice * 0.95)
        val atr14 = calculateAtr(highs, lows, closes, 14)
        val hv20 = calculateAnnualizedVolatility(closes, 20)

        val recentVolSlice = volumes.takeLast(20)
        val avgVol20 = if (recentVolSlice.isNotEmpty()) recentVolSlice.average() else 1.0
        val effectiveVol = if (latestVolume > 0) latestVolume.toDouble() else (volumes.lastOrNull() ?: 0.0)
        val volumeRatio = if (avgVol20 > 0.0) (effectiveVol / avgVol20).coerceIn(0.1, 8.0) else 1.0

        val lookbackHigh = highs.takeLast(20).maxOrNull() ?: dayHigh
        val lookbackLow = lows.takeLast(20).minOrNull() ?: dayLow
        val pivot = (lookbackHigh + lookbackLow + currentPrice) / 3.0
        val r1 = (2 * pivot - lookbackLow).coerceAtLeast(currentPrice * 1.005)
        val s1 = (2 * pivot - lookbackHigh).coerceAtMost(currentPrice * 0.995)
        val r2 = (pivot + (lookbackHigh - lookbackLow)).coerceAtLeast(r1 * 1.01)
        val s2 = (pivot - (lookbackHigh - lookbackLow)).coerceAtMost(s1 * 0.99).coerceAtLeast(0.01)

        val changePct = if (previousClose > 0.0) ((currentPrice - previousClose) / previousClose) * 100.0 else 0.0

        val indicators = TechnicalIndicators(
            rsi14Series = rsi14,
            latestRsi14 = latestRsi,
            ema9Series = ema9,
            ema21Series = ema21,
            ema50Series = ema50,
            latestEma9 = latestEma9,
            latestEma21 = latestEma21,
            latestEma50 = latestEma50,
            latestSma20 = latestSma20,
            macdLineSeries = macdLine,
            macdSignalSeries = macdSignal,
            macdHistogramSeries = macdHist,
            latestMacd = latestMacd,
            latestMacdSignal = latestSignal,
            latestMacdHist = latestHist,
            bollingerUpperSeries = bbUpper,
            bollingerMiddleSeries = bbMiddle,
            bollingerLowerSeries = bbLower,
            latestBollingerUpper = latestBbUpper,
            latestBollingerLower = latestBbLower,
            atr14 = atr14,
            annualizedVolatilityPct = hv20,
            volumeRatio = volumeRatio,
            support1 = s1,
            support2 = s2,
            resistance1 = r1,
            resistance2 = r2
        )

        val meanReversion = computeMeanReversion(
            currentPrice = currentPrice,
            changePct = changePct,
            closes = closes,
            ema21 = latestEma21,
            sma20 = latestSma20,
            rsi14 = latestRsi,
            bbUpper = latestBbUpper,
            bbLower = latestBbLower
        )

        val breakdown = computeScoreBreakdown(
            price = currentPrice,
            changePct = changePct,
            rsi = latestRsi,
            ema9 = latestEma9,
            ema21 = latestEma21,
            ema50 = latestEma50,
            macd = latestMacd,
            macdSignal = latestSignal,
            macdHist = latestHist,
            prevMacdHist = prevHist,
            bbUpper = latestBbUpper,
            bbLower = latestBbLower,
            volumeRatio = volumeRatio,
            meanReversion = meanReversion
        )

        val total = breakdown.total
        val verdict = when {
            total >= 80 -> BuyabilityVerdict.STRONG_BUY
            total >= 65 -> BuyabilityVerdict.BUYABLE
            total >= 45 -> BuyabilityVerdict.WAIT
            else -> BuyabilityVerdict.AVOID
        }

        val highlights = buildList {
            if (meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) {
                add("Ani düşüş / aşırı sapma (${format1(changePct)}%, Z=${format2(meanReversion.zScore)}σ): Ortalamaya (₺${format2(meanReversion.targetMeanPrice)}) dönüşte +${format1(abs(meanReversion.reversionPotentialPct))}% tepki potansiyeli.")
            }
            if (latestRsi in 25.0..43.0) {
                add("RSI (${format1(latestRsi)}) aşırı satım / tepki alım bölgesinden dönüş sinyali veriyor.")
            } else if (latestRsi in 43.1..64.0 && latestEma9 >= latestEma21) {
                add("RSI (${format1(latestRsi)}) sağlıklı yükseliş momentumunu destekliyor.")
            }
            if (latestEma9 > latestEma21 && currentPrice >= latestEma21) {
                add("Fiyat EMA21 ve EMA9 kısa vadeli yükseliş trendinin üzerinde kalıcılık sağlıyor.")
            }
            if (latestHist > 0.0 && latestHist >= prevHist) {
                add("MACD histogramı pozitif bölgede güçlenerek alıcı iştahını teyit ediyor.")
            } else if (latestHist > prevHist && latestMacd > latestSignal * 0.95) {
                add("MACD sinyal çizgisine yukarı yönlü yaklaşım gösteriyor.")
            }
            if (volumeRatio >= 1.25) {
                add("İşlem hacmi 20 günlük ortalamanın ${format1(volumeRatio)}x üzerinde, kurumsal ilgi yüksek.")
            }
            if (currentPrice <= latestBbLower * 1.025) {
                add("Fiyat alt Bollinger bandı yakınında destek arayışında (tepki potansiyeli).")
            }
            if (isEmpty()) {
                add("Fiyat kısa vadeli denge bandında yatay-konsolidasyon sürecinde.")
            }
        }

        val warnings = buildList {
            if (meanReversion.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK) {
                add("Ani yükseliş (+${format1(changePct)}%, Z=+${format2(meanReversion.zScore)}σ): Ortalamadan aşırı uzaklaştı; EMA21'e geri çekilme (Put / Kâr Al) riski yüksek.")
            }
            if (latestRsi >= 72.0) {
                add("RSI (${format1(latestRsi)}) aşırı alım bölgesinde; kısa vadeli kâr realizasyonu riski.")
            }
            if (currentPrice < latestEma21 && latestEma9 < latestEma21 && meanReversion.signal != MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) {
                add("Fiyat EMA21 direncinin altında seyrediyor; alım varantında zaman erimesi (teta) riski artabilir.")
            }
            if (hv20 > 55.0) {
                add("Yıllıklandırılmış volatilite (%${format1(hv20)}) yüksek; varant primlerinde sert dalgalanma görülebilir.")
            }
            if (volumeRatio < 0.75) {
                add("Hacim ortalamanın altında (${format1(volumeRatio)}x); kırılımlar teyitsiz kalabilir.")
            }
            if (isEmpty()) {
                add("Kaldıraçlı varant ürünlerinde vade sonu zaman değer kaybı (Teta) her zaman gözetilmelidir.")
            }
        }

        val direction = when {
            meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND -> WarrantDirection.CALL
            meanReversion.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK -> WarrantDirection.PUT
            total >= 65 -> WarrantDirection.CALL
            total < 42 && latestEma9 < latestEma21 -> WarrantDirection.PUT
            else -> WarrantDirection.NEUTRAL
        }

        val suitability = WarrantSuitability(
            recommendedDirection = direction,
            idealDeltaRange = when (direction) {
                WarrantDirection.CALL -> if (total >= 80 || meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) "0.45 – 0.60 (İdeal Tepki)" else "0.38 – 0.50 (Dengeli)"
                WarrantDirection.PUT -> "0.40 – 0.55 (Ortalamaya Geri Çekilme / Put)"
                WarrantDirection.NEUTRAL -> "0.35 – 0.45 (Bekle & İzle)"
            },
            effectiveLeverageRange = when {
                hv20 > 52.0 -> "3.0x – 4.5x (Düşük-Orta Kaldıraç)"
                total >= 78 -> "4.5x – 6.5x (Etkin Kaldıraç)"
                else -> "3.5x – 5.0x (Kontrollü)"
            },
            thetaRiskLabel = when {
                hv20 > 55.0 -> "Yüksek Teta / Vega Hassasiyeti"
                total >= 70 -> "Orta (En az 30-45 gün vadeli tercih)"
                else -> "Yüksek (Yatay piyasada zaman kaybı)"
            },
            volatilityNote = "20G Gerçekleşen Volatilite: %${format1(hv20)} • ATR(14): ₺${format2(atr14)}",
            callSensitivityLevels = listOf(-4.0, -2.0, 2.0, 4.0, 6.0).map { move ->
                WarrantSensitivityRow(
                    underlyingMovePct = move,
                    estWarrantMove4xPct = move * 4.0,
                    estWarrantMove6xPct = move * 6.0
                )
            }
        )

        val fallbackWeekly = computePeriodChangePct(candles, daysAgo = 7, currentPrice = currentPrice)
        val fallbackMonthly = computePeriodChangePct(candles, daysAgo = 30, currentPrice = currentPrice)
        val fallbackYearly = computePeriodChangePct(candles, daysAgo = 360, currentPrice = currentPrice, requireMinSpanDays = 300)

        return StockAnalysis(
            info = info,
            currentPrice = currentPrice,
            previousClose = previousClose,
            dayHigh = dayHigh,
            dayLow = dayLow,
            latestVolume = latestVolume,
            candles = candles,
            indicators = indicators,
            meanReversion = meanReversion,
            scoreBreakdown = breakdown,
            verdict = verdict,
            warrantSuitability = suitability,
            opportunityHighlights = highlights,
            riskWarnings = warnings,
            weeklyChangePct = weeklyChangePct ?: fallbackWeekly,
            monthlyChangePct = monthlyChangePct ?: fallbackMonthly,
            yearlyChangePct = yearlyChangePct ?: fallbackYearly,
            dataSourceLabel = dataSourceLabel,
            lastUpdatedMillis = updatedAtMillis
        )
    }

    private fun computePeriodChangePct(
        candles: List<Candle>,
        daysAgo: Long,
        currentPrice: Double,
        requireMinSpanDays: Long = daysAgo - 3
    ): Double? {
        if (candles.size < 2 || currentPrice <= 0.0) return null
        val latestTs = candles.last().timestampSec
        val spanDays = (latestTs - candles.first().timestampSec) / 86_400L
        if (spanDays < requireMinSpanDays) return null
        val targetTs = latestTs - daysAgo * 86_400L
        val refCandle = candles.lastOrNull { it.timestampSec <= targetTs } ?: candles.first()
        if (refCandle.close <= 0.0) return null
        return ((currentPrice - refCandle.close) / refCandle.close) * 100.0
    }

    private fun computeMeanReversion(
        currentPrice: Double,
        changePct: Double,
        closes: List<Double>,
        ema21: Double,
        sma20: Double,
        rsi14: Double,
        bbUpper: Double,
        bbLower: Double
    ): MeanReversionMetrics {
        val distEma21Pct = if (ema21 > 0.0) ((currentPrice - ema21) / ema21) * 100.0 else 0.0
        val distSma20Pct = if (sma20 > 0.0) ((currentPrice - sma20) / sma20) * 100.0 else 0.0

        val window20 = closes.takeLast(20)
        val sd20 = if (window20.size >= 5) {
            val mean = window20.average()
            sqrt(window20.sumOf { (it - mean).pow(2) } / window20.size).coerceAtLeast(0.0001)
        } else {
            (abs(bbUpper - bbLower) / 4.0).coerceAtLeast(0.0001)
        }
        val zScore = ((currentPrice - sma20) / sd20).coerceIn(-4.5, 4.5)

        val recentSlice = closes.takeLast(3)
        val recentSwingPct = if (recentSlice.size >= 2 && recentSlice.first() > 0.0) {
            ((currentPrice - recentSlice.first()) / recentSlice.first()) * 100.0
        } else {
            changePct
        }

        val targetMean = ((ema21 + sma20) / 2.0).coerceAtLeast(0.01)
        val reversionPotentialPct = if (currentPrice > 0.0) ((targetMean - currentPrice) / currentPrice) * 100.0 else 0.0

        val signal = when {
            changePct <= -3.5 || recentSwingPct <= -4.0 || (zScore <= -1.75 && distEma21Pct <= -2.8) -> {
                MeanReversionSignal.OVERSOLD_SHOCK_REBOUND
            }
            changePct >= 3.5 || recentSwingPct >= 4.0 || (zScore >= 1.75 && distEma21Pct >= 2.8) -> {
                MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK
            }
            abs(zScore) >= 1.2 || abs(distEma21Pct) >= 2.2 -> {
                MeanReversionSignal.MODERATE_DEVIATION
            }
            else -> MeanReversionSignal.BALANCED
        }

        val strategyNote = when (signal) {
            MeanReversionSignal.OVERSOLD_SHOCK_REBOUND ->
                "Ani düşüşle ortalamanın %${format1(abs(distEma21Pct))} altına indi (RSI ${format1(rsi14)}). Ortalamaya dönüşte (₺${format2(targetMean)}) +${format1(abs(reversionPotentialPct))}% tepki alanı mevcut; kademeli Call varantı izlenebilir."
            MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK ->
                "Ani yükselişle ortalamanın %${format1(distEma21Pct)} üzerine taşındı (Z=+${format2(zScore)}σ). Ortalamaya (₺${format2(targetMean)}) geri çekilmede Put varantı / kâr realizasyonu düşünülebilir."
            MeanReversionSignal.MODERATE_DEVIATION ->
                "Ortalamadan %${format1(abs(distEma21Pct))} sapma görülüyor. Eşik aşımında (±%3.5) ani tepki fırsatı doğabilir."
            MeanReversionSignal.BALANCED ->
                "Fiyat EMA21 ve SMA20 ortalamasına yakın dengede hareket ediyor."
        }

        return MeanReversionMetrics(
            signal = signal,
            distanceFromEma21Pct = distEma21Pct,
            distanceFromSma20Pct = distSma20Pct,
            zScore = zScore,
            recentBarShockPct = recentSwingPct,
            targetMeanPrice = targetMean,
            reversionPotentialPct = reversionPotentialPct,
            strategyNote = strategyNote
        )
    }

    private fun computeScoreBreakdown(
        price: Double,
        changePct: Double,
        rsi: Double,
        ema9: Double,
        ema21: Double,
        ema50: Double,
        macd: Double,
        macdSignal: Double,
        macdHist: Double,
        prevMacdHist: Double,
        bbUpper: Double,
        bbLower: Double,
        volumeRatio: Double,
        meanReversion: MeanReversionMetrics
    ): ScoreBreakdown {
        val rsiPoints = when {
            rsi in 28.0..42.0 -> 24
            rsi in 42.0..58.0 -> 21
            rsi in 58.0..66.0 -> 17
            rsi < 28.0 -> if (changePct > 0 || meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) 23 else 16
            rsi in 66.0..73.0 -> 10
            else -> 4
        }

        var trendPoints = 0
        if (price > ema21) trendPoints += 8
        if (price > ema50) trendPoints += 7
        if (ema9 > ema21) trendPoints += 6
        if (ema21 > ema50) trendPoints += 4
        if (meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) {
            trendPoints = max(trendPoints, 16) // Mean-reversion rebound opportunity credit
        }
        trendPoints = trendPoints.coerceIn(0, 25)

        var macdPoints = 0
        if (macd > macdSignal) macdPoints += 9
        if (macdHist > 0.0) macdPoints += 5
        if (macdHist > prevMacdHist) macdPoints += 6
        macdPoints = macdPoints.coerceIn(0, 20)

        val bbWidth = (bbUpper - bbLower).coerceAtLeast(0.0001)
        val bbPos = ((price - bbLower) / bbWidth).coerceIn(0.0, 1.0)
        val bollingerPoints = when {
            bbPos in 0.12..0.38 -> 14
            bbPos < 0.12 -> if (meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND) 14 else 11
            bbPos in 0.38..0.68 -> 12
            bbPos in 0.68..0.88 -> 8
            else -> 4
        }

        val volumePoints = when {
            volumeRatio >= 1.8 -> 15
            volumeRatio >= 1.3 -> 13
            volumeRatio >= 1.0 -> 10
            volumeRatio >= 0.75 -> 7
            else -> 4
        }

        return ScoreBreakdown(
            rsiPoints = rsiPoints,
            trendEmaPoints = trendPoints,
            macdPoints = macdPoints,
            bollingerPoints = bollingerPoints,
            volumePoints = volumePoints
        )
    }

    fun calculateEma(values: List<Double>, period: Int): List<Double?> {
        if (values.isEmpty()) return emptyList()
        val result = MutableList<Double?>(values.size) { null }
        if (values.size < period) {
            var ema = values.first()
            val k = 2.0 / (period + 1)
            for (i in values.indices) {
                ema = values[i] * k + ema * (1.0 - k)
                result[i] = ema
            }
            return result
        }
        val initialSma = values.take(period).average()
        result[period - 1] = initialSma
        var ema = initialSma
        val k = 2.0 / (period + 1)
        for (i in period until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result[i] = ema
        }
        return result
    }

    fun calculateRsi(closes: List<Double>, period: Int = 14): List<Double?> {
        if (closes.size <= period) return List(closes.size) { 50.0 }
        val result = MutableList<Double?>(closes.size) { null }
        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff > 0) gainSum += diff else lossSum += abs(diff)
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) abs(diff) else 0.0
            avgGain = ((avgGain * (period - 1)) + gain) / period
            avgLoss = ((avgLoss * (period - 1)) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }

    private fun calculateMacd(closes: List<Double>): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val ema12 = calculateEma(closes, 12)
        val ema26 = calculateEma(closes, 26)
        val macdLine = closes.indices.map { i ->
            val e12 = ema12[i]
            val e26 = ema26[i]
            if (e12 != null && e26 != null) e12 - e26 else null
        }
        val validMacdValues = macdLine.filterNotNull()
        val signalRaw = calculateEma(validMacdValues, 9)
        val signalAligned = MutableList<Double?>(closes.size) { null }
        var validIdx = 0
        for (i in macdLine.indices) {
            if (macdLine[i] != null) {
                signalAligned[i] = signalRaw.getOrNull(validIdx)
                validIdx++
            }
        }
        val histogram = closes.indices.map { i ->
            val m = macdLine[i]
            val s = signalAligned[i]
            if (m != null && s != null) m - s else null
        }
        return Triple(macdLine, signalAligned, histogram)
    }

    private fun calculateBollinger(
        closes: List<Double>,
        period: Int = 20,
        stdDevMult: Double = 2.0
    ): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val upper = MutableList<Double?>(closes.size) { null }
        val middle = MutableList<Double?>(closes.size) { null }
        val lower = MutableList<Double?>(closes.size) { null }

        if (closes.isEmpty()) return Triple(upper, middle, lower)
        for (i in closes.indices) {
            val start = max(0, i - period + 1)
            val window = closes.subList(start, i + 1)
            if (window.size < min(5, closes.size)) continue
            val mean = window.average()
            val variance = window.sumOf { (it - mean).pow(2) } / window.size
            val sd = sqrt(variance)
            middle[i] = mean
            upper[i] = mean + stdDevMult * sd
            lower[i] = mean - stdDevMult * sd
        }
        return Triple(upper, middle, lower)
    }

    private fun calculateAtr(
        highs: List<Double>,
        lows: List<Double>,
        closes: List<Double>,
        period: Int = 14
    ): Double {
        if (closes.size < 2) return 0.0
        val trList = (1 until closes.size).map { i ->
            val hl = highs[i] - lows[i]
            val hc = abs(highs[i] - closes[i - 1])
            val lc = abs(lows[i] - closes[i - 1])
            max(hl, max(hc, lc))
        }
        return trList.takeLast(period).average()
    }

    private fun calculateAnnualizedVolatility(closes: List<Double>, period: Int = 20): Double {
        if (closes.size < 3) return 28.0
        val slice = closes.takeLast(period + 1)
        val returns = (1 until slice.size).mapNotNull { i ->
            val prev = slice[i - 1]
            val curr = slice[i]
            if (prev > 0 && curr > 0) ln(curr / prev) else null
        }
        if (returns.size < 2) return 28.0
        val mean = returns.average()
        val variance = returns.sumOf { (it - mean).pow(2) } / (returns.size - 1)
        return (sqrt(variance) * sqrt(252.0) * 100.0).coerceIn(5.0, 150.0)
    }

    private fun format1(v: Double): String = String.format("%.1f", v)
    private fun format2(v: Double): String = String.format("%.2f", v)
}
