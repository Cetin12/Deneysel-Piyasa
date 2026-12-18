package com.example.data.ai

import android.util.Log
import com.example.domain.model.RiskTolerance
import com.example.domain.model.StockAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray

private const val TAG = "AiMarketRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val ALERT_FILTER_TIMEOUT_MS = 12_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "timeout",
    "timed out",
    "reset",
    "connection"
)

sealed interface AiCommentState {
    data object Idle : AiCommentState
    data object Loading : AiCommentState
    data class Streaming(val text: String) : AiCommentState
    data class Success(val text: String) : AiCommentState
    data class Error(val message: String) : AiCommentState
}

data class AiAlertDecision(
    val symbol: String,
    val importance: Int,
    val reason: String
)

sealed interface AiAlertFilterResult {
    data class Filtered(val decisions: List<AiAlertDecision>) : AiAlertFilterResult
    data object Unavailable : AiAlertFilterResult
}

class AiMarketRepository {

    private val systemPrompt = content {
        text(
            """
            Sen Borsa İstanbul (BIST) hisse senetleri, BIST Varantları (Call/Put) ve VİOP Pay Vadeli Sözleşmeleri konusunda uzman kıdemli bir kantitatif portföy ve türev stratejistisin.
            Kurallar:
            - Daima net, kararlı, Türkçe ve veri odaklı analiz yaz.
            - Deneysel karar destek / portföy dağılımı istendiğinde çekimser veya yuvarlak konuşma; sermayeyi verilen risk profiline (Düşük, Orta, Yüksek/Radikal) göre parça parça TL bazında dağıt, her kalem için yön (Call Varant / Put Varant / VİOP Pay Vadeli / Nakit), giriş, hedef (ortalamaya dönüş / direnç) ve stop seviyelerini net belirt.
            - Analizini teknik göstergelere (RSI, EMA9/21/50, MACD, Bollinger, Hacim, HV20%), 1G/1H/1A/1Y performanslara, ani fiyat şoklarına (-%3.5 / +%3.5 gibi) ve ortalamaya dönüş (Mean Reversion / Z-Skor / EMA21 uzaklığı) dinamiklerine dayandır.
            - Kısa, taranabilir başlıklar ve madde işaretleri kullan.
            - Sadece verilen canlı verileri referans al; uydurma fiyat ekleme.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isNonTransientClientError(e: Exception): Boolean {
        val fullMsg = "${e.message.orEmpty()} ${e.cause?.message.orEmpty()}".lowercase()
        return "app check" in fullMsg ||
            "attestation" in fullMsg ||
            "api key" in fullMsg ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(fullMsg)
    }

    private fun isTransientOrRecoverableFailure(e: Exception): Boolean {
        if (isNonTransientClientError(e)) return false
        if (e is RequestTimeoutException || e is QuotaExceededException || e is UnknownException) {
            return true
        }
        if (e is ServerException) {
            val message = "${e.message.orEmpty()} ${e.cause?.message.orEmpty()}".lowercase()
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun streamWithFallbackAndUnaryRecovery(
        prompt: String,
        onChunk: suspend (String) -> Unit
    ): String {
        // Attempt 1: Primary model streaming
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val acc = StringBuilder()
                primaryModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onChunk(acc.toString())
                    }
                }
                acc.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary stream timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientOrRecoverableFailure(e)) {
                throw e
            }
            Log.w(
                TAG,
                "Primary stream failed (${e.javaClass.simpleName}: ${e.message}, cause=${e.cause?.message}); falling back to flash-lite",
                e
            )
        }

        // Attempt 2: Fallback model streaming
        try {
            return withTimeout(FALLBACK_TIMEOUT_MS) {
                val acc = StringBuilder()
                fallbackModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onChunk(acc.toString())
                    }
                }
                acc.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fallback stream timed out; trying unary generateContent", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Fallback stream hit UnknownException (cause=${e.cause?.message}); trying unary generateContent", e)
        }

        // Attempt 3: Unary fallback (protects against SSE stream chunk parsing UnknownException)
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val response = fallbackModel.generateContent(prompt)
            val text = response.text.orEmpty()
            if (text.isNotBlank()) {
                onChunk(text)
            }
            text
        }
    }

    private fun formatErrorMessage(e: Exception, defaultMsg: String): String {
        val causeMsg = e.cause?.localizedMessage?.takeIf { it.isNotBlank() }
        val baseMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
        return when {
            causeMsg != null && baseMsg != null && causeMsg != baseMsg -> "$defaultMsg ($causeMsg)"
            causeMsg != null -> "$defaultMsg ($causeMsg)"
            baseMsg != null -> "$defaultMsg ($baseMsg)"
            else -> defaultMsg
        }
    }

    fun streamMarketOverview(
        stocks: List<StockAnalysis>,
        customQuestion: String? = null
    ): Flow<AiCommentState> = flow {
        emit(AiCommentState.Loading)
        val snapshotSummary = buildMarketSnapshot(stocks)

        val prompt = if (customQuestion.isNullOrBlank()) {
            """
            Aşağıda Borsa İstanbul'da aktif Varant ve VİOP Pay Vadeli kontratı bulunan hisselerin CANLI teknik ve ortalamaya dönüş (Mean Reversion) özeti yer almaktadır:

            $snapshotSummary

            Lütfen şunları içeren net bir "Canlı Varant & VİOP Piyasa Yorumu" hazırla:
            1. Piyasa Nabzı & Sektör Rotasyonu (1G / 1H / 1A / 1Y trendleri)
            2. En Net Alım Fırsatları (Call Varantı / VİOP Uzun)
            3. En Net Satım Fırsatları (Put Varantı / VİOP Kısa / Aşırı Primli Kağıtlar)
            4. Ani Düşüş & Ortalamaya Dönüş (Mean Reversion) Adayları
            """.trimIndent()
        } else {
            """
            Canlı BIST Varant & VİOP Hisse Verileri:
            $snapshotSummary

            Kullanıcı Sorusu: "$customQuestion"
            Lütfen yukarıdaki canlı verileri, 1G/1H/1A/1Y değişimleri ve ortalamaya uzaklık (EMA21 / Z-Skor) değerlerini kullanarak net bir Türkçe yanıt ver.
            """.trimIndent()
        }

        try {
            val fullText = streamWithFallbackAndUnaryRecovery(prompt) { partial ->
                emit(AiCommentState.Streaming(partial))
            }
            if (fullText.isNotBlank()) {
                emit(AiCommentState.Success(fullText))
            } else {
                emit(AiCommentState.Error("Yapay zeka boş yanıt döndürdü. Lütfen tekrar deneyin."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Market overview AI timed out", e)
            emit(AiCommentState.Error("Yapay zeka yanıt süresi aşıldı. Lütfen tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Market overview AI failed (cause=${e.cause?.message})", e)
            emit(AiCommentState.Error(formatErrorMessage(e, "Yapay zeka yorumu oluşturulamadı.")))
        }
    }

    fun streamCapitalAllocation(
        budgetTl: Double,
        riskTolerance: RiskTolerance,
        stocks: List<StockAnalysis>
    ): Flow<AiCommentState> = flow {
        emit(AiCommentState.Loading)
        val snapshotSummary = buildMarketSnapshot(stocks)
        val formattedBudget = String.format("%,.0f", budgetTl)

        val riskInstruction = when (riskTolerance) {
            RiskTolerance.CONSERVATIVE ->
                "Düşük Risk / Dengeli Strateji: Sermayenin %25-%35'ini nakit/likit koruma tamponunda tut; kalanını en yüksek skorlu (75+) likit BIST30 hisselerinde düşük kaldıraçlı (3x-4x) Call veya VİOP Pay Vadeli ağırlıklı dağıt."
            RiskTolerance.MODERATE ->
                "Orta Risk / Kademeli Strateji: Sermayenin %10-%15'ini yedek nakit bırak; %85-%90'ını 3-4 farklı hisseye (hem güçlü trend Call/VİOP hem de ortalamaya dönüş fırsatları) dengeli dağıt."
            RiskTolerance.AGGRESSIVE ->
                "Yüksek Risk / Radikal Strateji: Çekingen olma! Sermayenin tamamına yakınını (%95-%100) en sert fırsatlara (yüksek kaldıraçlı 5x-6x Call/Put varantları, -%3.5/+%3.5 şok ortalamaya dönüş tepkileri veya VİOP kaldıraçlı pozisyonlara) 2-4 konsantre parça halinde cesurca dağıt."
        }

        val prompt = """
            KULLANICI DENEYSEL SERMAYE DAĞITIM TALEBİ:
            - Toplam Bütçe: ₺$formattedBudget TL
            - Seçilen Risk Seviyesi: ${riskTolerance.label}
            - Strateji Kuralı: $riskInstruction

            CANLI BIST VARANT & VİOP PİYASA VERİLERİ:
            $snapshotSummary

            GÖREVİN (DENEYSEL KARAR MOTORU):
            Yukarıdaki canlı verileri analiz et ve ₺$formattedBudget TL'yi parça parça, toplamı tam ₺$formattedBudget (%100) olacak şekilde somut bir dağıtım planına böl.
            Çıktı formatın şu şekilde net ve kararlı olsun:
            1. **Piyasa Özeti & Karar Duruşu**: Bugünkü genel piyasa yönü ve neden bu dağılımı seçtiğin (2-3 cümle).
            2. **₺$formattedBudget TL Parça Parça Dağıtım Planı**:
               Her parça için mutlaka şunları yaz:
               - **Hisse / Enstrüman** (ör. THYAO • Alım Varantı (Call) veya F_GARAN VİOP Vadeli veya Nakit Tampon)
               - **Ayrılan Tutar & Oran**: ₺... (%...)
               - **Neden Bu Kağıt?**: Canlı Skor, 1G/1H/1A/1Y performansı, RSI ve EMA21/Z-Skor gerekçesi
               - **Giriş / Hedef / Stop Seviyeleri**: Anlık ₺..., Hedef ₺..., Stop ₺...
            3. **Radikal Aksiyon & Risk Yönetimi Notu**: Vade seçimi (teta erimesi), pozisyonların aynı anda nasıl yönetileceği ve deneysel uyarı notu.
        """.trimIndent()

        try {
            val fullText = streamWithFallbackAndUnaryRecovery(prompt) { partial ->
                emit(AiCommentState.Streaming(partial))
            }
            if (fullText.isNotBlank()) {
                emit(AiCommentState.Success(fullText))
            } else {
                emit(AiCommentState.Error("Yapay zeka boş yanıt döndürdü. Lütfen tekrar deneyin."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Capital allocation AI timed out", e)
            emit(AiCommentState.Error("Yapay zeka yanıt süresi aşıldı. Lütfen tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Capital allocation AI failed (cause=${e.cause?.message})", e)
            emit(AiCommentState.Error(formatErrorMessage(e, "Bütçe dağıtım planı oluşturulamadı.")))
        }
    }

    private fun buildMarketSnapshot(stocks: List<StockAnalysis>): String {
        val topScore = stocks.sortedByDescending { it.totalScore }.take(12)
        val topMovers = stocks.sortedByDescending { kotlin.math.abs(it.changePercent) }.take(10)
        val sellCandidates = stocks.filter { it.isSellOpportunity }.take(8)
        val selected = (topScore + topMovers + sellCandidates).distinctBy { it.info.symbol }.take(28)

        return selected.joinToString("\n") { s ->
            val sign = if (s.changePercent >= 0) "+" else ""
            val mr = s.meanReversion
            val instr = buildString {
                if (s.info.hasWarrant) append("Varant")
                if (s.info.hasWarrant && s.info.hasViopFutures) append("+")
                if (s.info.hasViopFutures) append("VİOP(${s.info.viopContractCode})")
            }
            val wStr = s.weeklyChangePct?.let { "${if (it >= 0) "+" else ""}${String.format("%.1f", it)}%" } ?: "-"
            val mStr = s.monthlyChangePct?.let { "${if (it >= 0) "+" else ""}${String.format("%.1f", it)}%" } ?: "-"
            val yStr = s.yearlyChangePct?.let { "${if (it >= 0) "+" else ""}${String.format("%.1f", it)}%" } ?: "-"
            "- ${s.info.symbol} [$instr]: ₺${String.format("%.2f", s.currentPrice)} | 1G:$sign${String.format("%.2f", s.changePercent)}% 1H:$wStr 1A:$mStr 1Y:$yStr | Skor:${s.totalScore}/100 (${s.verdict.shortLabel}) | RSI:${String.format("%.1f", s.indicators.latestRsi14)} | EMA21Fark:${String.format("%.1f", mr.distanceFromEma21Pct)}% Z:${String.format("%.2f", mr.zScore)}σ | Yön:${s.warrantSuitability.recommendedDirection.label}"
        }
    }

    fun streamStockAnalysis(stock: StockAnalysis): Flow<AiCommentState> = flow {
        emit(AiCommentState.Loading)
        val ind = stock.indicators
        val sb = stock.scoreBreakdown
        val mr = stock.meanReversion
        val sign = if (stock.changePercent >= 0) "+" else ""
        val prompt = """
            ${stock.info.symbol} (${stock.info.companyName}) - ${stock.info.sector.label} | ${stock.info.indexMembership}
            Aktif Varantlar: ${stock.info.activeWarrantCount} adet (${stock.info.callCount} Alım / ${stock.info.putCount} Satım) - İhraççılar: ${stock.info.warrantIssuers.joinToString()}

            CANLI TEKNİK VE ORTALAMAYA DÖNÜŞ VERİLERİ:
            - Anlık Fiyat: ₺${String.format("%.2f", stock.currentPrice)} ($sign${String.format("%.2f", stock.changePercent)}%)
            - Fırsat / Alınabilirlik Skoru: ${stock.totalScore}/100 -> ${stock.verdict.title} (RSI=${sb.rsiPoints}/25, Trend=${sb.trendEmaPoints}/25, MACD=${sb.macdPoints}/20, BB=${sb.bollingerPoints}/15, Hacim=${sb.volumePoints}/15)
            - Ortalamaya Uzaklık (EMA21): ${String.format("%.2f", mr.distanceFromEma21Pct)}% | Z-Skor: ${String.format("%.2f", mr.zScore)}σ
            - Ortalamaya Dönüş Hedefi (EMA21/SMA20): ₺${String.format("%.2f", mr.targetMeanPrice)} (${String.format("%.1f", mr.reversionPotentialPct)}% mesafe)
            - Ortalamaya Dönüş Sinyali: ${mr.signal.label}
            - RSI(14): ${String.format("%.1f", ind.latestRsi14)} | EMA9=₺${String.format("%.2f", ind.latestEma9)}, EMA21=₺${String.format("%.2f", ind.latestEma21)}, EMA50=₺${String.format("%.2f", ind.latestEma50)}
            - Destekler: S1 ₺${String.format("%.2f", ind.support1)}, S2 ₺${String.format("%.2f", ind.support2)} | Dirençler: R1 ₺${String.format("%.2f", ind.resistance1)}, R2 ₺${String.format("%.2f", ind.resistance2)}
            - HV20 Volatilite: %${String.format("%.1f", ind.annualizedVolatilityPct)} | Hacim Oranı: ${String.format("%.2f", ind.volumeRatio)}x

            Lütfen bu hisse ve varantları için şu başlıklarla net bir rapor yaz:
            1. Alınabilirlik ve Ani Hareket / Ortalamaya Dönüş Değerlendirmesi
            2. Teknik Görünüm & Kritik Destek/Direnç Seviyeleri
            3. Varant Stratejisi (Call/Put yönü, ortalamaya dönüşte kâr alma/stop disiplini ve teta uyarısı)
        """.trimIndent()

        try {
            val fullText = streamWithFallbackAndUnaryRecovery(prompt) { partial ->
                emit(AiCommentState.Streaming(partial))
            }
            if (fullText.isNotBlank()) {
                emit(AiCommentState.Success(fullText))
            } else {
                emit(AiCommentState.Error("Yapay zeka boş yanıt döndürdü."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Stock AI timed out for ${stock.info.symbol}", e)
            emit(AiCommentState.Error("Yapay zeka yanıt süresi aşıldı. Tekrar deneyin."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Stock AI failed for ${stock.info.symbol} (cause=${e.cause?.message})", e)
            emit(AiCommentState.Error(formatErrorMessage(e, "Hisse yapay zeka yorumu alınamadı.")))
        }
    }

    /**
     * Strict Gemini gatekeeper for push notifications.
     * Returns only genuinely high-conviction/important developments so the user isn't spammed.
     * If AI decides nothing is urgent enough, returns Filtered(emptyList()).
     * On timeout/network failure, returns Unavailable so caller can apply a strict fallback.
     */
    suspend fun filterImportantAlertsWithAi(
        candidates: List<StockAnalysis>,
        maxAlerts: Int,
        nowIstanbulLabel: String
    ): AiAlertFilterResult {
        if (candidates.isEmpty()) return AiAlertFilterResult.Filtered(emptyList())

        val candidateLines = candidates.joinToString("\n") { s ->
            val sign = if (s.changePercent >= 0) "+" else ""
            val mr = s.meanReversion
            val wStr = s.weeklyChangePct?.let { "${if (it >= 0) "+" else ""}${String.format("%.1f", it)}%" } ?: "-"
            val instr = buildString {
                if (s.info.hasWarrant) append("Varant")
                if (s.info.hasWarrant && s.info.hasViopFutures) append("+")
                if (s.info.hasViopFutures) append("VİOP")
            }
            "- ${s.info.symbol} [$instr]: ₺${String.format("%.2f", s.currentPrice)} | Günlük:$sign${String.format("%.2f", s.changePercent)}% | Haftalık:$wStr | Skor:${s.totalScore}/100 | RSI:${String.format("%.1f", s.indicators.latestRsi14)} | Hacim:${String.format("%.2f", s.indicators.volumeRatio)}x | Z-Skor:${String.format("%.2f", mr.zScore)}σ | EMA21Fark:${String.format("%.1f", mr.distanceFromEma21Pct)}% | Sinyal:${mr.signal.shortTag}"
        }

        val prompt = """
            Saat: $nowIstanbulLabel
            Görevin bir bildirim filtresi olmak. Kullanıcı gereksiz/sıradan bildirimlerden rahatsız oluyor.
            Aşağıdaki aday BIST hisselerini incele ve YALNIZCA gerçekten önemli, olağanüstü hacimli, sert fiyat şoklu veya çok yüksek olasılıklı (önem puanı >= 7/10) en fazla $maxAlerts gelişmeyi seç.
            Sıradan, zayıf hacimli veya yeterince net olmayan hareketleri ELE. Eğer hiçbiri acil bildirim hak etmiyorsa boş JSON dizisi [] döndür.

            Adaylar:
            $candidateLines

            SADECE geçerli bir JSON dizisi döndür, başka hiçbir açıklama veya markdown ekleme.
            Format:
            [{"symbol":"THYAO","importance":8,"reason":"Tek cümlelik net Türkçe gerekçe (neden şimdi önemli)"}]
        """.trimIndent()

        return try {
            val responseText = withTimeout(ALERT_FILTER_TIMEOUT_MS) {
                fallbackModel.generateContent(prompt).text.orEmpty()
            }
            val parsed = parseAlertDecisions(responseText, maxAlerts)
            if (parsed != null) {
                AiAlertFilterResult.Filtered(parsed)
            } else {
                Log.w(TAG, "AI alert filter returned unparseable output: ${responseText.take(180)}")
                AiAlertFilterResult.Unavailable
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Log.w(TAG, "AI alert filter timed out")
                AiAlertFilterResult.Unavailable
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.w(TAG, "AI alert filter failed: ${e.message}")
            AiAlertFilterResult.Unavailable
        }
    }

    private fun parseAlertDecisions(rawText: String, maxAlerts: Int): List<AiAlertDecision>? {
        val start = rawText.indexOf('[')
        val end = rawText.lastIndexOf(']')
        if (start == -1 || end == -1 || end < start) return null
        return try {
            val arr = JSONArray(rawText.substring(start, end + 1))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val symbol = obj.optString("symbol").trim().uppercase()
                    val importance = obj.optInt("importance", 0)
                    val reason = obj.optString("reason").trim()
                    if (symbol.isNotBlank() && importance >= 7 && reason.isNotBlank()) {
                        add(AiAlertDecision(symbol = symbol, importance = importance, reason = reason))
                    }
                }
            }
                .sortedByDescending { it.importance }
                .distinctBy { it.symbol }
                .take(maxAlerts.coerceIn(1, 3))
        } catch (_: Exception) {
            null
        }
    }
}
