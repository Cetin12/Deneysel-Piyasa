package com.example.domain.util

import java.util.Calendar
import java.util.TimeZone

/**
 * Borsa İstanbul (BIST) equity market session helper.
 * Uses java.util.Calendar + Europe/Istanbul TimeZone for full API 24+ compatibility.
 */
object BistMarketHours {

    private const val ISTANBUL_TZ_ID = "Europe/Istanbul"

    // Regular equity session: 10:00 - 18:10 TRT (Mon-Fri)
    private const val OPEN_MINUTE_OF_DAY = 10 * 60
    private const val CLOSE_MINUTE_OF_DAY = 18 * 60 + 10
    // Allow 10 extra minutes past close for ~15 min delayed free public feeds to print final bar
    private const val ALERT_WINDOW_CLOSE_MINUTE = 18 * 60 + 25

    // Fixed Turkish national holidays (month 1-indexed, day 1-indexed)
    private val FIXED_HOLIDAYS = setOf(
        1 to 1,   // Yılbaşı
        4 to 23,  // Ulusal Egemenlik ve Çocuk Bayramı
        5 to 1,   // Emek ve Dayanışma Günü
        5 to 19,  // Atatürk'ü Anma, Gençlik ve Spor Bayramı
        7 to 15,  // Demokrasi ve Milli Birlik Günü
        8 to 30,  // Zafer Bayramı
        10 to 29  // Cumhuriyet Bayramı
    )

    private fun istanbulCalendar(nowMillis: Long): Calendar {
        return Calendar.getInstance(TimeZone.getTimeZone(ISTANBUL_TZ_ID)).apply {
            timeInMillis = nowMillis
        }
    }

    fun isFixedHoliday(cal: Calendar): Boolean {
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return (month to day) in FIXED_HOLIDAYS
    }

    fun isWeekend(cal: Calendar): Boolean {
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    fun isMarketOpen(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = istanbulCalendar(nowMillis)
        if (isWeekend(cal) || isFixedHoliday(cal)) return false
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return minuteOfDay in OPEN_MINUTE_OF_DAY..CLOSE_MINUTE_OF_DAY
    }

    /**
     * Slightly extended window after 18:10 for delayed free API feeds delivering closing prints.
     */
    fun isAlertWindowOpen(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cal = istanbulCalendar(nowMillis)
        if (isWeekend(cal) || isFixedHoliday(cal)) return false
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return minuteOfDay in OPEN_MINUTE_OF_DAY..ALERT_WINDOW_CLOSE_MINUTE
    }

    fun statusLabel(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = istanbulCalendar(nowMillis)
        if (isWeekend(cal)) return "BIST Kapalı • Hafta Sonu (Pzt 10:00 açılır)"
        if (isFixedHoliday(cal)) return "BIST Kapalı • Resmi Tatil"
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when {
            minuteOfDay < OPEN_MINUTE_OF_DAY -> "BIST Kapalı • 10:00'da açılır (TRT)"
            minuteOfDay <= CLOSE_MINUTE_OF_DAY -> "BIST Açık • 10:00–18:10 TRT"
            minuteOfDay <= ALERT_WINDOW_CLOSE_MINUTE -> "BIST Kapanış Gecikmeli Akışı • 18:25'e kadar"
            else -> "BIST Kapalı • Seans bitti (Yarın 10:00 açılır)"
        }
    }

    fun shortBadge(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = istanbulCalendar(nowMillis)
        if (isWeekend(cal)) return "BIST KAPALI (HAFTA SONU)"
        if (isFixedHoliday(cal)) return "BIST KAPALI (TATİL)"
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return when {
            minuteOfDay in OPEN_MINUTE_OF_DAY..CLOSE_MINUTE_OF_DAY -> "BIST AÇIK"
            else -> "BIST KAPALI"
        }
    }

    fun formatIstanbulTime(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = istanbulCalendar(nowMillis)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return String.format(java.util.Locale.US, "%02d:%02d TRT", hour, minute)
    }
}
