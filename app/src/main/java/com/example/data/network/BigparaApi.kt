package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class BigparaLiveQuote(
    val symbol: String,
    val lastPrice: Double,
    val previousClose: Double,
    val changePct: Double,
    val open: Double,
    val high: Double,
    val low: Double,
    val volume: Long,
    val timestampText: String? = null
)

interface BigparaApi {
    @GET("borsa/hisseyuzeysel/{symbol}")
    suspend fun getStockQuoteRaw(@Path("symbol") symbol: String): ResponseBody

    companion object {
        private const val TAG = "BigparaApi"
        private const val BASE_URL = "https://bigpara.hurriyet.com.tr/api/v1/"

        fun create(): BigparaApi {
            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(9, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        )
                        .header("Accept", "application/json, text/plain, */*")
                        .header("Referer", "https://bigpara.hurriyet.com.tr/borsa/canli-borsa/")
                        .header("Origin", "https://bigpara.hurriyet.com.tr")
                        .build()
                    chain.proceed(req)
                }
                .addInterceptor(logging)
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .build()
                .create(BigparaApi::class.java)
        }

        /**
         * Defensive parser for Bigpara hisseyuzeysel JSON responses.
         * Handles field variations across Bigpara API revisions and Turkish decimal commas.
         */
        fun parseQuote(symbol: String, rawJson: String): BigparaLiveQuote? {
            return try {
                val root = JSONObject(rawJson)
                val dataObj = root.optJSONObject("data") ?: root
                val node = dataObj.optJSONObject("hisseYuzeysel")
                    ?: root.optJSONObject("hisseYuzeysel")
                    ?: dataObj

                val price = readDouble(node, "fiyat", "son", "alis", "kapanis", "satis")
                    ?.takeIf { it > 0.0 }
                    ?: return null

                val changePct = readDouble(node, "yuzdedegisim", "yuzdeDegisim", "yuzdedegisimS1", "degisimYuzde") ?: 0.0
                val explicitPrevClose = readDouble(node, "oncekikapanis", "oncekiKapanis", "dunkikapanis", "kapanis")
                val prevClose = when {
                    explicitPrevClose != null && explicitPrevClose > 0.0 && explicitPrevClose != price -> explicitPrevClose
                    changePct != -100.0 && changePct != 0.0 -> price / (1.0 + changePct / 100.0)
                    explicitPrevClose != null && explicitPrevClose > 0.0 -> explicitPrevClose
                    else -> price
                }

                val open = readDouble(node, "acilis", "acilisfiyat") ?: prevClose
                val high = readDouble(node, "yuksek", "enYuksek", "yuksekseans", "yuksekgun") ?: maxOf(price, open)
                val low = readDouble(node, "dusuk", "enDusuk", "dusukseans", "dusukgun") ?: minOf(price, open)
                val volume = readLong(node, "hacimlot", "hacimLot", "adet", "hacim", "hacimtl") ?: 0L
                val timeText = node.optString("tarih").takeIf { it.isNotBlank() }
                    ?: node.optString("zaman").takeIf { it.isNotBlank() }

                val effectiveChangePct = if (changePct != 0.0) {
                    changePct
                } else if (prevClose > 0.0) {
                    ((price - prevClose) / prevClose) * 100.0
                } else {
                    0.0
                }

                BigparaLiveQuote(
                    symbol = symbol.uppercase(),
                    lastPrice = price,
                    previousClose = prevClose,
                    changePct = effectiveChangePct,
                    open = open,
                    high = maxOf(high, price),
                    low = minOf(low, price),
                    volume = volume,
                    timestampText = timeText
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to parse Bigpara quote for $symbol: ${e.message}")
                null
            }
        }

        private fun readDouble(obj: JSONObject, vararg keys: String): Double? {
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val value = obj.opt(key) ?: continue
                val parsed = when (value) {
                    is Number -> value.toDouble()
                    is String -> parseTurkishNumber(value)
                    else -> null
                }
                if (parsed != null && parsed.isFinite()) return parsed
            }
            return null
        }

        private fun readLong(obj: JSONObject, vararg keys: String): Long? {
            for (key in keys) {
                if (!obj.has(key) || obj.isNull(key)) continue
                val value = obj.opt(key) ?: continue
                val parsed = when (value) {
                    is Number -> value.toLong()
                    is String -> parseTurkishNumber(value)?.toLong()
                    else -> null
                }
                if (parsed != null && parsed >= 0L) return parsed
            }
            return null
        }

        private fun parseTurkishNumber(raw: String): Double? {
            val cleaned = raw.trim().replace("%", "").replace("+", "").replace(" ", "")
            if (cleaned.isEmpty()) return null
            val normalized = when {
                cleaned.contains(",") && cleaned.contains(".") -> {
                    // Turkish format: 1.234,56 vs US format: 1,234.56
                    if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                        cleaned.replace(".", "").replace(",", ".")
                    } else {
                        cleaned.replace(",", "")
                    }
                }
                cleaned.contains(",") -> cleaned.replace(",", ".")
                else -> cleaned
            }
            return normalized.toDoubleOrNull()
        }
    }
}
