package com.example.data.repository

import android.util.Log
import com.example.data.network.BigparaApi
import com.example.data.network.BigparaLiveQuote
import com.example.data.network.TradingViewScannerApi
import com.example.data.network.TvLiveQuote
import com.example.data.network.TvScanRequest
import com.example.data.network.TvSymbols
import com.example.data.network.YahooFinanceApi
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.BistWarrantUniverse
import com.example.domain.model.Candle
import com.example.domain.model.StockAnalysis
import com.example.domain.model.TimeFrame
import com.example.domain.model.WarrantStockInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "MarketRepository"

sealed interface MarketLoadResult {
    data class Success(
        val stocks: List<StockAnalysis>,
        val failedSymbols: List<String>,
        val fetchedAtMillis: Long,
        val hasFreshTick: Boolean = true
    ) : MarketLoadResult

    data class Error(val message: String) : MarketLoadResult
}

class MarketRepository(
    private val yahooApi: YahooFinanceApi = YahooFinanceApi.create(),
    private val tvApi: TradingViewScannerApi = TradingViewScannerApi.create(),
    private val bigparaApi: BigparaApi = BigparaApi.create()
) {
    private val requestSemaphore = Semaphore(8)
    private val bigparaSemaphore = Semaphore(6)
    private val candleHistoryCache = ConcurrentHashMap<String, List<Candle>>()
    private val bigparaQuoteCache = ConcurrentHashMap<String, Pair<BigparaLiveQuote, Long>>()
    private val previousQuoteSignatures = ConcurrentHashMap<String, Pair<Double, Long>>()
    private var lastHistoryFetchMillis = 0L

    suspend fun fetchAllWarrantStocks(
        universe: List<WarrantStockInfo> = BistWarrantUniverse.stocks,
        forceHistoryRefresh: Boolean = false
    ): MarketLoadResult = withContext(Dispatchers.IO) {
        try {
            val tvQuotesDeferred = async { fetchTradingViewBatch(universe) }
            val needHistory = forceHistoryRefresh ||
                candleHistoryCache.size < universe.size / 2 ||
                (System.currentTimeMillis() - lastHistoryFetchMillis > 120_000L)

            if (needHistory) {
                coroutineScope {
                    universe.map { info ->
                        async {
                            requestSemaphore.withPermit {
                                val candles = fetchYahooCandles(info, TimeFrame.MONTH_3)
                                if (candles.isNotEmpty()) {
                                    candleHistoryCache[info.symbol] = candles
                                }
                            }
                        }
                    }.awaitAll()
                }
                lastHistoryFetchMillis = System.currentTimeMillis()
            }

            val tvQuotes = tvQuotesDeferred.await()

            // Secondary free Turkish feed: fetch Bigpara for symbols missing from TradingView
            // (or all symbols when TradingView fails/is rate-limited).
            val missingSymbols = universe.filter { it.symbol !in tvQuotes }
            val bigparaQuotes = if (missingSymbols.isNotEmpty()) {
                fetchBigparaBatch(missingSymbols)
            } else {
                emptyMap()
            }

            val failed = mutableListOf<String>()
            val valid = mutableListOf<StockAnalysis>()

            universe.forEach { info ->
                val tvQuote = tvQuotes[info.symbol]
                val bpQuote = bigparaQuotes[info.symbol]
                val cachedCandles = candleHistoryCache[info.symbol].orEmpty()

                val analysis = when {
                    tvQuote != null && cachedCandles.isNotEmpty() -> {
                        buildMergedAnalysis(
                            info = info,
                            historyCandles = cachedCandles,
                            tvQuote = tvQuote,
                            bigparaQuote = bpQuote
                        )
                    }
                    bpQuote != null && cachedCandles.isNotEmpty() -> {
                        buildBigparaMergedAnalysis(info, cachedCandles, bpQuote)
                    }
                    tvQuote != null -> {
                        val synthetic = listOf(
                            Candle(
                                timestampSec = System.currentTimeMillis() / 1000L,
                                open = tvQuote.open,
                                high = tvQuote.high,
                                low = tvQuote.low,
                                close = tvQuote.close,
                                volume = tvQuote.volume
                            )
                        )
                        val prev = if (tvQuote.changePct != -100.0) {
                            tvQuote.close / (1.0 + tvQuote.changePct / 100.0)
                        } else tvQuote.open
                        TechnicalAnalyzer.analyze(
                            info = info,
                            candles = synthetic,
                            currentPrice = tvQuote.close,
                            previousClose = prev,
                            dayHigh = tvQuote.high,
                            dayLow = tvQuote.low,
                            latestVolume = tvQuote.volume,
                            weeklyChangePct = tvQuote.weeklyChangePct,
                            monthlyChangePct = tvQuote.monthlyChangePct,
                            yearlyChangePct = tvQuote.yearlyChangePct,
                            dataSourceLabel = "TradingView • ~15dk"
                        )
                    }
                    bpQuote != null -> {
                        val synthetic = listOf(
                            Candle(
                                timestampSec = System.currentTimeMillis() / 1000L,
                                open = bpQuote.open,
                                high = bpQuote.high,
                                low = bpQuote.low,
                                close = bpQuote.lastPrice,
                                volume = bpQuote.volume
                            )
                        )
                        TechnicalAnalyzer.analyze(
                            info = info,
                            candles = synthetic,
                            currentPrice = bpQuote.lastPrice,
                            previousClose = bpQuote.previousClose,
                            dayHigh = bpQuote.high,
                            dayLow = bpQuote.low,
                            latestVolume = bpQuote.volume,
                            dataSourceLabel = "Bigpara • ~15dk"
                        )
                    }
                    cachedCandles.isNotEmpty() -> {
                        val lastC = cachedCandles.last()
                        val prevC = cachedCandles.dropLast(1).lastOrNull()?.close ?: lastC.open
                        TechnicalAnalyzer.analyze(
                            info = info,
                            candles = cachedCandles,
                            currentPrice = lastC.close,
                            previousClose = prevC,
                            dayHigh = lastC.high,
                            dayLow = lastC.low,
                            latestVolume = lastC.volume,
                            dataSourceLabel = "Yahoo Önbellek"
                        )
                    }
                    else -> null
                }

                if (analysis != null) {
                    valid.add(analysis)
                } else {
                    failed.add(info.symbol)
                }
            }

            if (valid.isEmpty()) {
                MarketLoadResult.Error(
                    "Ücretsiz BIST veri kaynaklarına (TradingView / Bigpara / Yahoo) ulaşılamadı. İnternet bağlantınızı kontrol edip yenileyin."
                )
            } else {
                val isFirstSnapshot = previousQuoteSignatures.isEmpty()
                var changedCount = 0
                valid.forEach { stock ->
                    val nextSig = stock.currentPrice to stock.latestVolume
                    val prevSig = previousQuoteSignatures[stock.info.symbol]
                    if (prevSig == null || prevSig.first != nextSig.first || prevSig.second != nextSig.second) {
                        changedCount++
                        previousQuoteSignatures[stock.info.symbol] = nextSig
                    }
                }
                MarketLoadResult.Success(
                    stocks = valid.sortedByDescending { it.totalScore },
                    failedSymbols = failed,
                    fetchedAtMillis = System.currentTimeMillis(),
                    hasFreshTick = isFirstSnapshot || changedCount > 0
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed fetching warrant stock universe", e)
            MarketLoadResult.Error(
                "Piyasa verisi çekilirken bağlantı hatası oluştu: ${e.localizedMessage ?: "Bilinmeyen hata"}"
            )
        }
    }

    private fun buildMergedAnalysis(
        info: WarrantStockInfo,
        historyCandles: List<Candle>,
        tvQuote: TvLiveQuote,
        bigparaQuote: BigparaLiveQuote? = null
    ): StockAnalysis {
        val nowSec = System.currentTimeMillis() / 1000L
        val lastHist = historyCandles.last()
        val updatedCandles = if (nowSec - lastHist.timestampSec > 3600L) {
            historyCandles + Candle(
                timestampSec = nowSec,
                open = tvQuote.open,
                high = tvQuote.high,
                low = tvQuote.low,
                close = tvQuote.close,
                volume = tvQuote.volume
            )
        } else {
            historyCandles.dropLast(1) + lastHist.copy(
                close = tvQuote.close,
                high = maxOf(lastHist.high, tvQuote.high),
                low = minOf(lastHist.low, tvQuote.low),
                volume = maxOf(lastHist.volume, tvQuote.volume)
            )
        }
        val prevClose = if (tvQuote.changePct != -100.0 && tvQuote.close > 0.0) {
            tvQuote.close / (1.0 + tvQuote.changePct / 100.0)
        } else {
            historyCandles.dropLast(1).lastOrNull()?.close ?: tvQuote.open
        }
        val sourceLabel = if (bigparaQuote != null) {
            "TV + Bigpara • ~15dk"
        } else {
            "TV + Yahoo • ~15dk"
        }
        return TechnicalAnalyzer.analyze(
            info = info,
            candles = updatedCandles,
            currentPrice = tvQuote.close,
            previousClose = prevClose,
            dayHigh = tvQuote.high,
            dayLow = tvQuote.low,
            latestVolume = tvQuote.volume,
            weeklyChangePct = tvQuote.weeklyChangePct,
            monthlyChangePct = tvQuote.monthlyChangePct,
            yearlyChangePct = tvQuote.yearlyChangePct,
            dataSourceLabel = sourceLabel
        )
    }

    private fun buildBigparaMergedAnalysis(
        info: WarrantStockInfo,
        historyCandles: List<Candle>,
        bpQuote: BigparaLiveQuote,
        tvQuote: TvLiveQuote? = null
    ): StockAnalysis {
        val nowSec = System.currentTimeMillis() / 1000L
        val lastHist = historyCandles.last()
        val updatedCandles = if (nowSec - lastHist.timestampSec > 3600L) {
            historyCandles + Candle(
                timestampSec = nowSec,
                open = bpQuote.open,
                high = bpQuote.high,
                low = bpQuote.low,
                close = bpQuote.lastPrice,
                volume = bpQuote.volume
            )
        } else {
            historyCandles.dropLast(1) + lastHist.copy(
                close = bpQuote.lastPrice,
                high = maxOf(lastHist.high, bpQuote.high),
                low = minOf(lastHist.low, bpQuote.low),
                volume = maxOf(lastHist.volume, bpQuote.volume)
            )
        }
        val sourceLabel = if (tvQuote != null) {
            "Bigpara + TV • ~15dk"
        } else {
            "Bigpara + Yahoo • ~15dk"
        }
        return TechnicalAnalyzer.analyze(
            info = info,
            candles = updatedCandles,
            currentPrice = bpQuote.lastPrice,
            previousClose = bpQuote.previousClose,
            dayHigh = bpQuote.high,
            dayLow = bpQuote.low,
            latestVolume = maxOf(bpQuote.volume, lastHist.volume),
            weeklyChangePct = tvQuote?.weeklyChangePct,
            monthlyChangePct = tvQuote?.monthlyChangePct,
            yearlyChangePct = tvQuote?.yearlyChangePct,
            dataSourceLabel = sourceLabel
        )
    }

    private suspend fun fetchBigparaBatch(
        universe: List<WarrantStockInfo>
    ): Map<String, BigparaLiveQuote> = coroutineScope {
        val map = ConcurrentHashMap<String, BigparaLiveQuote>()
        universe.map { info ->
            async {
                bigparaSemaphore.withPermit {
                    fetchBigparaQuote(info.symbol)?.let { quote ->
                        map[info.symbol] = quote
                    }
                }
            }
        }.awaitAll()
        map
    }

    private suspend fun fetchBigparaQuote(symbol: String): BigparaLiveQuote? {
        val now = System.currentTimeMillis()
        bigparaQuoteCache[symbol]?.let { (cached, cachedAt) ->
            if (now - cachedAt < 20_000L) return cached
        }
        return try {
            val raw = bigparaApi.getStockQuoteRaw(symbol).use { it.string() }
            val parsed = BigparaApi.parseQuote(symbol, raw)
            if (parsed != null) {
                bigparaQuoteCache[symbol] = parsed to now
            }
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bigpara quote failed for $symbol: ${e.message}")
            null
        }
    }

    private suspend fun fetchTradingViewBatch(
        universe: List<WarrantStockInfo>
    ): Map<String, TvLiveQuote> = try {
        val tickers = universe.map { "BIST:${it.symbol}" }
        val resp = tvApi.scanTurkey(
            TvScanRequest(
                symbols = TvSymbols(tickers = tickers),
                range = listOf(0, tickers.size + 5)
            )
        )
        val map = mutableMapOf<String, TvLiveQuote>()
        resp.data.orEmpty().forEach { row ->
            val d = row.d ?: return@forEach
            val name = (d.getOrNull(0) as? String)?.uppercase() ?: return@forEach
            val close = (d.getOrNull(1) as? Number)?.toDouble() ?: return@forEach
            val changePct = (d.getOrNull(2) as? Number)?.toDouble() ?: 0.0
            val volume = (d.getOrNull(3) as? Number)?.toLong() ?: 0L
            val open = (d.getOrNull(4) as? Number)?.toDouble() ?: close
            val high = (d.getOrNull(5) as? Number)?.toDouble() ?: close
            val low = (d.getOrNull(6) as? Number)?.toDouble() ?: close
            val rsi = (d.getOrNull(7) as? Number)?.toDouble()
            val perfW = (d.getOrNull(10) as? Number)?.toDouble()
            val perf1M = (d.getOrNull(11) as? Number)?.toDouble()
            val perfY = (d.getOrNull(12) as? Number)?.toDouble()
            if (close > 0.0) {
                map[name] = TvLiveQuote(
                    symbol = name,
                    close = close,
                    changePct = changePct,
                    volume = volume,
                    open = open,
                    high = high,
                    low = low,
                    rsi = rsi,
                    weeklyChangePct = perfW,
                    monthlyChangePct = perf1M,
                    yearlyChangePct = perfY
                )
            }
        }
        map
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "TradingView batch scan failed, falling back to Bigpara/Yahoo: ${e.message}")
        emptyMap()
    }

    suspend fun fetchSingleStock(
        info: WarrantStockInfo,
        timeFrame: TimeFrame = TimeFrame.MONTH_3
    ): StockAnalysis? = withContext(Dispatchers.IO) {
        try {
            val tvDeferred = async { fetchTradingViewBatch(listOf(info))[info.symbol] }
            val bpDeferred = async { fetchBigparaQuote(info.symbol) }
            val candlesDeferred = async { fetchYahooCandles(info, timeFrame) }

            val tvQuote = tvDeferred.await()
            val bpQuote = bpDeferred.await()
            val candles = candlesDeferred.await()

            if (candles.isEmpty() && tvQuote == null && bpQuote == null) return@withContext null

            if (candles.isNotEmpty() && timeFrame != TimeFrame.YEAR_1) {
                if (tvQuote != null) {
                    return@withContext buildMergedAnalysis(info, candles, tvQuote, bpQuote)
                }
                if (bpQuote != null) {
                    return@withContext buildBigparaMergedAnalysis(info, candles, bpQuote)
                }
            }

            val response = yahooApi.getChart(
                symbol = info.yahooTicker,
                interval = timeFrame.yahooInterval,
                range = timeFrame.yahooRange
            )
            val result = response.chart?.result?.firstOrNull()
            val meta = result?.meta
            val lastCandle = candles.lastOrNull() ?: return@withContext null
            val currentPrice = bpQuote?.lastPrice?.takeIf { it > 0.0 }
                ?: tvQuote?.close?.takeIf { it > 0.0 }
                ?: meta?.regularMarketPrice?.takeIf { it > 0.0 }
                ?: lastCandle.close
            val previousClose = bpQuote?.previousClose?.takeIf { it > 0.0 }
                ?: meta?.chartPreviousClose?.takeIf { it > 0.0 }
                ?: meta?.previousClose?.takeIf { it > 0.0 }
                ?: candles.dropLast(1).lastOrNull()?.close
                ?: lastCandle.open
            val dayHigh = meta?.regularMarketDayHigh?.takeIf { it > 0.0 } ?: maxOf(lastCandle.high, currentPrice)
            val dayLow = meta?.regularMarketDayLow?.takeIf { it > 0.0 } ?: minOf(lastCandle.low, currentPrice)
            val latestVol = meta?.regularMarketVolume?.takeIf { it > 0L } ?: lastCandle.volume

            val sourceLabel = when {
                bpQuote != null && tvQuote != null -> "Bigpara + TV • ~15dk"
                bpQuote != null -> "Bigpara + Yahoo • ~15dk"
                tvQuote != null -> "TV + Yahoo • ~15dk"
                else -> "Yahoo • ~15dk"
            }

            TechnicalAnalyzer.analyze(
                info = info,
                candles = candles,
                currentPrice = currentPrice,
                previousClose = previousClose,
                dayHigh = dayHigh,
                dayLow = dayLow,
                latestVolume = latestVol,
                weeklyChangePct = tvQuote?.weeklyChangePct,
                monthlyChangePct = tvQuote?.monthlyChangePct,
                yearlyChangePct = tvQuote?.yearlyChangePct,
                dataSourceLabel = sourceLabel
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching ${info.symbol} (${timeFrame.label}): ${e.message}")
            null
        }
    }

    private suspend fun fetchYahooCandles(
        info: WarrantStockInfo,
        timeFrame: TimeFrame
    ): List<Candle> {
        return try {
            val response = yahooApi.getChart(
                symbol = info.yahooTicker,
                interval = timeFrame.yahooInterval,
                range = timeFrame.yahooRange
            )
            val result = response.chart?.result?.firstOrNull() ?: return emptyList()
            val timestamps = result.timestamp.orEmpty()
            val quote = result.indicators?.quote?.firstOrNull()

            val opens = quote?.open.orEmpty()
            val highs = quote?.high.orEmpty()
            val lows = quote?.low.orEmpty()
            val closes = quote?.close.orEmpty()
            val volumes = quote?.volume.orEmpty()

            buildList {
                for (i in timestamps.indices) {
                    val c = closes.getOrNull(i) ?: continue
                    val o = opens.getOrNull(i) ?: c
                    val h = highs.getOrNull(i) ?: maxOf(o, c)
                    val l = lows.getOrNull(i) ?: minOf(o, c)
                    val v = volumes.getOrNull(i) ?: 0L
                    if (c > 0.0) {
                        add(
                            Candle(
                                timestampSec = timestamps[i],
                                open = o,
                                high = h,
                                low = l,
                                close = c,
                                volume = v
                            )
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo candles failed for ${info.symbol}: ${e.message}")
            emptyList()
        }
    }
}
