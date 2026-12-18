package com.example.data.network

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class TvScanRequest(
    val symbols: TvSymbols? = null,
    val columns: List<String> = listOf(
        "name",
        "close",
        "change",
        "volume",
        "open",
        "high",
        "low",
        "RSI",
        "EMA20",
        "EMA50",
        "Perf.W",
        "Perf.1M",
        "Perf.Y"
    ),
    val range: List<Int> = listOf(0, 80)
)

@JsonClass(generateAdapter = true)
data class TvSymbols(
    val tickers: List<String>,
    val query: TvQuery = TvQuery()
)

@JsonClass(generateAdapter = true)
data class TvQuery(
    val types: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TvScanResponse(
    val totalCount: Int?,
    val data: List<TvScanRow>?
)

@JsonClass(generateAdapter = true)
data class TvScanRow(
    val s: String?,
    val d: List<Any?>?
)

data class TvLiveQuote(
    val symbol: String,
    val close: Double,
    val changePct: Double,
    val volume: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val rsi: Double?,
    val weeklyChangePct: Double? = null,
    val monthlyChangePct: Double? = null,
    val yearlyChangePct: Double? = null
)

interface TradingViewScannerApi {
    @POST("turkey/scan")
    suspend fun scanTurkey(@Body body: TvScanRequest): TvScanResponse

    companion object {
        private const val BASE_URL = "https://scanner.tradingview.com/"

        fun create(): TradingViewScannerApi {
            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                        .header("Origin", "https://www.tradingview.com")
                        .header("Referer", "https://www.tradingview.com/")
                        .header("Content-Type", "application/json")
                        .build()
                    chain.proceed(req)
                }
                .addInterceptor(logging)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create())
                .build()
                .create(TradingViewScannerApi::class.java)
        }
    }
}
