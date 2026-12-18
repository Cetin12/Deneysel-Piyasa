package com.example

import com.example.data.network.BigparaApi
import com.example.domain.analysis.TechnicalAnalyzer
import com.example.domain.model.AlertCooldownEntry
import com.example.domain.model.AlertType
import com.example.domain.model.BistWarrantUniverse
import com.example.domain.model.Candle
import com.example.domain.util.BistMarketHours
import com.example.notifications.OpportunityNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BistMarketHoursAndAlertFilterTest {

    private fun trtMillis(year: Int, monthOneBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("Europe/Istanbul")).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthOneBased - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun buildAnalysis(
        symbol: String,
        currentPrice: Double,
        previousClose: Double,
        historyClose: Double = previousClose,
        latestVolume: Long = 3_500_000L
    ) = run {
        val info = BistWarrantUniverse.findBySymbol(symbol)!!
        val candles = (0 until 59).map { idx ->
            Candle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = historyClose,
                high = historyClose + 0.8,
                low = historyClose - 0.8,
                close = historyClose,
                volume = 1_500_000L
            )
        } + Candle(
            timestampSec = 1_700_000_000L + 59 * 86_400L,
            open = previousClose,
            high = maxOf(previousClose, currentPrice) + 0.2,
            low = minOf(previousClose, currentPrice) - 0.2,
            close = currentPrice,
            volume = latestVolume
        )
        TechnicalAnalyzer.analyze(
            info = info,
            candles = candles,
            currentPrice = currentPrice,
            previousClose = previousClose,
            dayHigh = maxOf(previousClose, currentPrice) + 0.2,
            dayLow = minOf(previousClose, currentPrice) - 0.2,
            latestVolume = latestVolume
        )
    }

    @Test
    fun bistMarketHoursMatchesSessionWeekendsAndHolidays() {
        // Wednesday 18 Nov 2026
        assertFalse(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 18, 9, 59)))
        assertTrue(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 18, 10, 0)))
        assertTrue(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 18, 14, 30)))
        assertTrue(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 18, 18, 10)))
        assertFalse(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 18, 18, 11)))
        // Delayed alert feed window stays open until 18:25 TRT
        assertTrue(BistMarketHours.isAlertWindowOpen(trtMillis(2026, 11, 18, 18, 20)))
        assertFalse(BistMarketHours.isAlertWindowOpen(trtMillis(2026, 11, 18, 18, 26)))

        // Saturday 21 Nov 2026 & Sunday 22 Nov 2026
        assertFalse(BistMarketHours.isMarketOpen(trtMillis(2026, 11, 21, 12, 0)))
        assertFalse(BistMarketHours.isAlertWindowOpen(trtMillis(2026, 11, 22, 12, 0)))

        // Fixed national holiday: 29 October (Republic Day)
        assertFalse(BistMarketHours.isMarketOpen(trtMillis(2026, 10, 29, 13, 0)))
        assertFalse(BistMarketHours.isAlertWindowOpen(trtMillis(2026, 10, 29, 13, 0)))
    }

    @Test
    fun closedMarketBlocksAlertCandidatesWhenGuardEnabled() {
        val shockStock = buildAnalysis("THYAO", currentPrice = 95.0, previousClose = 100.0)
        val saturdayNoon = trtMillis(2026, 11, 21, 12, 0)

        val blocked = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(shockStock),
            minScore = 75,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = emptyMap(),
            nowMillis = saturdayNoon
        )
        assertTrue(blocked.isEmpty())

        val openWednesday = trtMillis(2026, 11, 18, 14, 0)
        val allowed = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(shockStock),
            minScore = 75,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = emptyMap(),
            nowMillis = openWednesday
        )
        assertEquals(1, allowed.size)
        assertEquals(AlertType.SHOCK_DROP_REVERSION, allowed.first().alertType)
    }

    @Test
    fun stalePreviousDaysSwingDoesNotTriggerShockAlertOnFlatDay() {
        // Historical close was 100, previousClose is 94 (fell days ago), today is flat at 94.1 (+0.1%)
        val flatAfterOldDrop = buildAnalysis(
            symbol = "GARAN",
            currentPrice = 94.1,
            previousClose = 94.0,
            historyClose = 100.0,
            latestVolume = 1_200_000L
        )
        val openWednesday = trtMillis(2026, 11, 18, 11, 30)

        val candidates = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(flatAfterOldDrop),
            minScore = 78,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = emptyMap(),
            nowMillis = openWednesday
        )
        assertTrue(candidates.none { it.alertType == AlertType.SHOCK_DROP_REVERSION })
    }

    @Test
    fun persistentCooldownBlocksDuplicateAndAllowsEscalationOrExpiry() {
        val shock4Pct = buildAnalysis("THYAO", currentPrice = 96.0, previousClose = 100.0)
        val shock6_5Pct = buildAnalysis("THYAO", currentPrice = 93.5, previousClose = 100.0)
        val t0 = trtMillis(2026, 11, 18, 11, 0)
        val cooldownMap = mapOf(
            "THYAO_SHOCK_DROP_REVERSION" to AlertCooldownEntry(
                lastSentMillis = t0,
                lastPrice = 96.0,
                lastChangePct = -4.0
            )
        )

        // 30 minutes later, same -4% move -> MUST be blocked
        val blocked = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(shock4Pct),
            minScore = 78,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = cooldownMap,
            nowMillis = t0 + 30 * 60 * 1000L
        )
        assertTrue(blocked.isEmpty())

        // 30 minutes later, escalated to -6.5% (delta 2.5% >= 2.0%) -> ALLOWED
        val escalated = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(shock6_5Pct),
            minScore = 78,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = cooldownMap,
            nowMillis = t0 + 30 * 60 * 1000L
        )
        assertEquals(1, escalated.size)

        // 2 hours + 1 minute later -> ALLOWED again
        val afterExpiry = OpportunityNotificationManager.selectAlertCandidates(
            analyses = listOf(shock4Pct),
            minScore = 78,
            shockAlertsEnabled = true,
            shockThresholdPct = 3.5,
            onlyFavorites = false,
            favorites = emptySet(),
            onlyDuringMarketHours = true,
            cooldowns = cooldownMap,
            nowMillis = t0 + OpportunityNotificationManager.COOLDOWN_MILLIS + 60_000L
        )
        assertEquals(1, afterExpiry.size)
    }

    @Test
    fun bigparaParserHandlesNestedObjectAndTurkishDecimals() {
        val sampleJson = """
            {
              "data": {
                "hisseYuzeysel": {
                  "sembol": "THYAO",
                  "fiyat": "312,50",
                  "kapanis": "300,00",
                  "yuzdedegisim": "4,17",
                  "acilis": "301,00",
                  "yuksek": "314,25",
                  "dusuk": "300,50",
                  "hacimlot": 18500000,
                  "tarih": "18.12.2026 17:45:00"
                }
              }
            }
        """.trimIndent()

        val parsed = BigparaApi.parseQuote("THYAO", sampleJson)
        assertNotNull(parsed)
        assertEquals(312.50, parsed!!.lastPrice, 0.001)
        assertEquals(300.00, parsed.previousClose, 0.001)
        assertEquals(4.17, parsed.changePct, 0.001)
        assertEquals(314.25, parsed.high, 0.001)
        assertEquals(300.50, parsed.low, 0.001)
        assertEquals(18_500_000L, parsed.volume)
    }
}
