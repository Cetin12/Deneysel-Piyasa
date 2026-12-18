package com.example.domain.model

enum class TimeFrame(
    val label: String,
    val yahooInterval: String,
    val yahooRange: String
) {
    DAY_1("1G", "1m", "1d"),
    WEEK_1("1H", "15m", "5d"),
    MONTH_1("1A", "1d", "1mo"),
    MONTH_3("3A", "1d", "3mo"),
    YEAR_1("1Y", "1wk", "1y")
}

data class Candle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

enum class MeanReversionSignal(val label: String, val shortTag: String) {
    OVERSOLD_SHOCK_REBOUND("Ani Düşüş • Ortalamaya Dönüş (Call Tepki)", "Dip Tepki Fırsatı"),
    OVERBOUGHT_SHOCK_PULLBACK("Ani Yükseliş • Ortalamadan Sapma (Put / Kâr Al)", "Aşırı Prim Riski"),
    MODERATE_DEVIATION("Ortalamadan Sapma Mevcut", "Sapma İzle"),
    BALANCED("Ortalamaya Yakın / Dengeli", "Dengeli")
}

data class MeanReversionMetrics(
    val signal: MeanReversionSignal,
    val distanceFromEma21Pct: Double,
    val distanceFromSma20Pct: Double,
    val zScore: Double,
    val recentBarShockPct: Double,
    val targetMeanPrice: Double,
    val reversionPotentialPct: Double,
    val strategyNote: String
)

data class TechnicalIndicators(
    val rsi14Series: List<Double?>,
    val latestRsi14: Double,
    val ema9Series: List<Double?>,
    val ema21Series: List<Double?>,
    val ema50Series: List<Double?>,
    val latestEma9: Double,
    val latestEma21: Double,
    val latestEma50: Double,
    val latestSma20: Double,
    val macdLineSeries: List<Double?>,
    val macdSignalSeries: List<Double?>,
    val macdHistogramSeries: List<Double?>,
    val latestMacd: Double,
    val latestMacdSignal: Double,
    val latestMacdHist: Double,
    val bollingerUpperSeries: List<Double?>,
    val bollingerMiddleSeries: List<Double?>,
    val bollingerLowerSeries: List<Double?>,
    val latestBollingerUpper: Double,
    val latestBollingerLower: Double,
    val atr14: Double,
    val annualizedVolatilityPct: Double,
    val volumeRatio: Double,
    val support1: Double,
    val support2: Double,
    val resistance1: Double,
    val resistance2: Double
)

data class ScoreBreakdown(
    val rsiPoints: Int,
    val trendEmaPoints: Int,
    val macdPoints: Int,
    val bollingerPoints: Int,
    val volumePoints: Int
) {
    val total: Int get() = (rsiPoints + trendEmaPoints + macdPoints + bollingerPoints + volumePoints).coerceIn(0, 100)
}

enum class BuyabilityVerdict(val title: String, val shortLabel: String) {
    STRONG_BUY("GÜÇLÜ ALIM FIRSATI", "Güçlü Alım"),
    BUYABLE("ALINABİLİR / POZİTİF", "Alınabilir"),
    WAIT("BEKLE / NÖTR", "Bekle"),
    AVOID("ALINAMAZ / RİSKLİ", "Riskli")
}

enum class WarrantDirection(val label: String) {
    CALL("Alım Varantı (Call) Uygun"),
    PUT("Satım Varantı (Put) / Hedge"),
    NEUTRAL("Beklemede Kal / Kırılım İzle")
}

data class WarrantSuitability(
    val recommendedDirection: WarrantDirection,
    val idealDeltaRange: String,
    val effectiveLeverageRange: String,
    val thetaRiskLabel: String,
    val volatilityNote: String,
    val callSensitivityLevels: List<WarrantSensitivityRow>
)

data class WarrantSensitivityRow(
    val underlyingMovePct: Double,
    val estWarrantMove4xPct: Double,
    val estWarrantMove6xPct: Double
)

data class StockAnalysis(
    val info: WarrantStockInfo,
    val currentPrice: Double,
    val previousClose: Double,
    val dayHigh: Double,
    val dayLow: Double,
    val latestVolume: Long,
    val candles: List<Candle>,
    val indicators: TechnicalIndicators,
    val meanReversion: MeanReversionMetrics,
    val scoreBreakdown: ScoreBreakdown,
    val verdict: BuyabilityVerdict,
    val warrantSuitability: WarrantSuitability,
    val opportunityHighlights: List<String>,
    val riskWarnings: List<String>,
    val weeklyChangePct: Double? = null,
    val monthlyChangePct: Double? = null,
    val yearlyChangePct: Double? = null,
    val dataSourceLabel: String,
    val lastUpdatedMillis: Long
) {
    val changeAmount: Double get() = currentPrice - previousClose
    val changePercent: Double
        get() = if (previousClose > 0.0) ((currentPrice - previousClose) / previousClose) * 100.0 else 0.0
    val totalScore: Int get() = scoreBreakdown.total
    val isBuyable: Boolean get() = totalScore >= 65
    val isStrongOpportunity: Boolean get() = totalScore >= 75

    val isBuyOpportunity: Boolean
        get() = warrantSuitability.recommendedDirection == WarrantDirection.CALL ||
            meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND ||
            (totalScore >= 65 && meanReversion.signal != MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK)

    val isSellOpportunity: Boolean
        get() = warrantSuitability.recommendedDirection == WarrantDirection.PUT ||
            meanReversion.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK ||
            totalScore < 45

    fun isShockMove(thresholdPct: Double): Boolean =
        kotlin.math.abs(changePercent) >= thresholdPct || kotlin.math.abs(meanReversion.recentBarShockPct) >= thresholdPct
}

enum class RadarSection(val label: String) {
    ALL("Tümü"),
    BUY_OPPORTUNITIES("Alım Fırsatı"),
    SELL_OPPORTUNITIES("Satım Fırsatı")
}

enum class InstrumentFilter(val label: String) {
    ALL("Tümü"),
    WARRANT_ONLY("Varantlı"),
    VIOP_ONLY("VİOP Vadeli")
}

enum class SortOption(val label: String, val shortLabel: String) {
    SCORE_DESC("Fırsat Puanı (Yüksek)", "Puan"),
    DAILY_DESC("Günlük En Çok Artan (1G)", "1G +"),
    DAILY_ASC("Günlük En Çok Düşen (1G)", "1G -"),
    WEEKLY_DESC("Haftalık Değişim (1H)", "1H"),
    MONTHLY_DESC("Aylık Değişim (1A)", "1A"),
    YEARLY_DESC("Yıllık Değişim (1Y)", "1Y"),
    ABS_CHANGE_DESC("En Sert Hareket (±%)", "Şok ±%"),
    MEAN_DEVIATION_DESC("Ortalamaya Uzaklık (Z-Skor)", "Z-Skor")
}

enum class RiskTolerance(val label: String, val shortLabel: String, val description: String) {
    CONSERVATIVE(
        label = "Düşük Risk (Dengeli)",
        shortLabel = "Düşük",
        description = "Sermayenin bir kısmı nakit/VİOP koruma + yüksek puanlı güçlü Call hisseleri"
    ),
    MODERATE(
        label = "Orta Risk (Kademeli)",
        shortLabel = "Orta",
        description = "Dengeli Call/Put varant + VİOP pay vadeli ve ortalamaya dönüş fırsatları"
    ),
    AGGRESSIVE(
        label = "Yüksek Risk (Radikal)",
        shortLabel = "Radikal",
        description = "Yüksek kaldıraçlı varantlar, ani şok tepkileri ve agresif konsantre pozisyonlar"
    )
}

enum class AlertType {
    OPPORTUNITY_SCORE,
    SHOCK_DROP_REVERSION,
    SHOCK_SURGE_REVERSION
}

data class AlertEvent(
    val id: String,
    val symbol: String,
    val companyName: String,
    val price: Double,
    val changePercent: Double,
    val score: Int,
    val verdictLabel: String,
    val triggerReason: String,
    val alertType: AlertType = AlertType.OPPORTUNITY_SCORE,
    val timestampMillis: Long,
    val isRead: Boolean = false,
    val isAiVerified: Boolean = false
)

data class AlertCooldownEntry(
    val lastSentMillis: Long,
    val lastPrice: Double,
    val lastChangePct: Double
)

data class UserSettings(
    val notificationsEnabled: Boolean = true,
    val minOpportunityScore: Int = 78,
    val shockAlertsEnabled: Boolean = true,
    val shockThresholdPct: Double = 3.5,
    val autoPollSeconds: Int = 10,
    val backgroundAlertsEnabled: Boolean = true,
    val onlyFavoritesAlerts: Boolean = false,
    val onlyDuringMarketHours: Boolean = true,
    val aiFilterEnabled: Boolean = true,
    val maxAlertsPerCycle: Int = 2
)
