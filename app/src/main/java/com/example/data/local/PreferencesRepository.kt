package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AlertCooldownEntry
import com.example.domain.model.AlertEvent
import com.example.domain.model.AlertType
import com.example.domain.model.AutopilotStrategy
import com.example.domain.model.ClosedPaperTrade
import com.example.domain.model.EquityPoint
import com.example.domain.model.PaperPortfolioState
import com.example.domain.model.PaperPosition
import com.example.domain.model.TradeCloseReason
import com.example.domain.model.TradeInstrument
import com.example.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "varant_radar_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITE_SYMBOLS = stringSetPreferencesKey("favorite_symbols")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MIN_OPPORTUNITY_SCORE = intPreferencesKey("min_opportunity_score")
        val SHOCK_ALERTS_ENABLED = booleanPreferencesKey("shock_alerts_enabled")
        val SHOCK_THRESHOLD_PCT = doublePreferencesKey("shock_threshold_pct")
        val AUTO_POLL_SECONDS = intPreferencesKey("auto_poll_seconds")
        val BACKGROUND_ALERTS_ENABLED = booleanPreferencesKey("background_alerts_enabled")
        val ONLY_FAVORITES_ALERTS = booleanPreferencesKey("only_favorites_alerts")
        val ONLY_DURING_MARKET_HOURS = booleanPreferencesKey("only_during_market_hours")
        val AI_FILTER_ENABLED = booleanPreferencesKey("ai_filter_enabled")
        val MAX_ALERTS_PER_CYCLE = intPreferencesKey("max_alerts_per_cycle")
        val ALERT_HISTORY_JSON = stringPreferencesKey("alert_history_json")
        val ALERT_COOLDOWNS_JSON = stringPreferencesKey("alert_cooldowns_json")
        val PAPER_PORTFOLIO_JSON = stringPreferencesKey("paper_portfolio_json")
    }

    val favoriteSymbolsFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_SYMBOLS] ?: setOf("THYAO", "GARAN", "AKBNK", "TUPRS", "ASELS")
    }

    val userSettingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            minOpportunityScore = prefs[Keys.MIN_OPPORTUNITY_SCORE] ?: 78,
            shockAlertsEnabled = prefs[Keys.SHOCK_ALERTS_ENABLED] ?: true,
            shockThresholdPct = prefs[Keys.SHOCK_THRESHOLD_PCT] ?: 3.5,
            autoPollSeconds = prefs[Keys.AUTO_POLL_SECONDS] ?: 10,
            backgroundAlertsEnabled = prefs[Keys.BACKGROUND_ALERTS_ENABLED] ?: true,
            onlyFavoritesAlerts = prefs[Keys.ONLY_FAVORITES_ALERTS] ?: false,
            onlyDuringMarketHours = prefs[Keys.ONLY_DURING_MARKET_HOURS] ?: true,
            aiFilterEnabled = prefs[Keys.AI_FILTER_ENABLED] ?: true,
            maxAlertsPerCycle = prefs[Keys.MAX_ALERTS_PER_CYCLE] ?: 2
        )
    }

    val alertHistoryFlow: Flow<List<AlertEvent>> = context.dataStore.data.map { prefs ->
        parseAlerts(prefs[Keys.ALERT_HISTORY_JSON].orEmpty())
    }

    val paperPortfolioFlow: Flow<PaperPortfolioState> = context.dataStore.data.map { prefs ->
        parsePortfolio(prefs[Keys.PAPER_PORTFOLIO_JSON].orEmpty())
    }

    suspend fun getAlertCooldowns(): Map<String, AlertCooldownEntry> {
        val raw = context.dataStore.data.first()[Keys.ALERT_COOLDOWNS_JSON].orEmpty()
        return parseCooldowns(raw)
    }

    suspend fun recordAlertCooldowns(updates: Map<String, AlertCooldownEntry>) {
        if (updates.isEmpty()) return
        val cutoffMillis = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        context.dataStore.edit { prefs ->
            val current = parseCooldowns(prefs[Keys.ALERT_COOLDOWNS_JSON].orEmpty())
                .filterValues { it.lastSentMillis >= cutoffMillis }
                .toMutableMap()
            current.putAll(updates)
            prefs[Keys.ALERT_COOLDOWNS_JSON] = serializeCooldowns(current)
        }
    }

    suspend fun toggleFavorite(symbol: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_SYMBOLS] ?: setOf("THYAO", "GARAN", "AKBNK", "TUPRS", "ASELS")
            val updated = current.toMutableSet()
            if (!updated.add(symbol)) {
                updated.remove(symbol)
            }
            prefs[Keys.FAVORITE_SYMBOLS] = updated
        }
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        context.dataStore.edit { prefs ->
            val current = UserSettings(
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                minOpportunityScore = prefs[Keys.MIN_OPPORTUNITY_SCORE] ?: 78,
                shockAlertsEnabled = prefs[Keys.SHOCK_ALERTS_ENABLED] ?: true,
                shockThresholdPct = prefs[Keys.SHOCK_THRESHOLD_PCT] ?: 3.5,
                autoPollSeconds = prefs[Keys.AUTO_POLL_SECONDS] ?: 10,
                backgroundAlertsEnabled = prefs[Keys.BACKGROUND_ALERTS_ENABLED] ?: true,
                onlyFavoritesAlerts = prefs[Keys.ONLY_FAVORITES_ALERTS] ?: false,
                onlyDuringMarketHours = prefs[Keys.ONLY_DURING_MARKET_HOURS] ?: true,
                aiFilterEnabled = prefs[Keys.AI_FILTER_ENABLED] ?: true,
                maxAlertsPerCycle = prefs[Keys.MAX_ALERTS_PER_CYCLE] ?: 2
            )
            val next = transform(current)
            prefs[Keys.NOTIFICATIONS_ENABLED] = next.notificationsEnabled
            prefs[Keys.MIN_OPPORTUNITY_SCORE] = next.minOpportunityScore
            prefs[Keys.SHOCK_ALERTS_ENABLED] = next.shockAlertsEnabled
            prefs[Keys.SHOCK_THRESHOLD_PCT] = next.shockThresholdPct
            prefs[Keys.AUTO_POLL_SECONDS] = next.autoPollSeconds
            prefs[Keys.BACKGROUND_ALERTS_ENABLED] = next.backgroundAlertsEnabled
            prefs[Keys.ONLY_FAVORITES_ALERTS] = next.onlyFavoritesAlerts
            prefs[Keys.ONLY_DURING_MARKET_HOURS] = next.onlyDuringMarketHours
            prefs[Keys.AI_FILTER_ENABLED] = next.aiFilterEnabled
            prefs[Keys.MAX_ALERTS_PER_CYCLE] = next.maxAlertsPerCycle.coerceIn(1, 5)
        }
    }

    suspend fun appendAlerts(newAlerts: List<AlertEvent>) {
        if (newAlerts.isEmpty()) return
        context.dataStore.edit { prefs ->
            val existing = parseAlerts(prefs[Keys.ALERT_HISTORY_JSON].orEmpty())
            val merged = (newAlerts + existing).take(80)
            prefs[Keys.ALERT_HISTORY_JSON] = serializeAlerts(merged)
        }
    }

    suspend fun markAllAlertsRead() {
        context.dataStore.edit { prefs ->
            val existing = parseAlerts(prefs[Keys.ALERT_HISTORY_JSON].orEmpty())
            val updated = existing.map { it.copy(isRead = true) }
            prefs[Keys.ALERT_HISTORY_JSON] = serializeAlerts(updated)
        }
    }

    suspend fun clearAlerts() {
        context.dataStore.edit { prefs ->
            prefs[Keys.ALERT_HISTORY_JSON] = "[]"
        }
    }

    suspend fun updatePaperPortfolio(transform: (PaperPortfolioState) -> PaperPortfolioState) {
        context.dataStore.edit { prefs ->
            val current = parsePortfolio(prefs[Keys.PAPER_PORTFOLIO_JSON].orEmpty())
            val next = transform(current)
            prefs[Keys.PAPER_PORTFOLIO_JSON] = serializePortfolio(next)
        }
    }

    private fun parsePortfolio(jsonStr: String): PaperPortfolioState {
        if (jsonStr.isBlank()) return PaperPortfolioState()
        return try {
            val root = JSONObject(jsonStr)
            val strategy = runCatching {
                AutopilotStrategy.valueOf(root.optString("strategy", AutopilotStrategy.MAX_DAILY_WEEKLY.name))
            }.getOrDefault(AutopilotStrategy.MAX_DAILY_WEEKLY)

            val openArr = root.optJSONArray("openPositions") ?: JSONArray()
            val openPositions = buildList {
                for (i in 0 until openArr.length()) {
                    val o = openArr.getJSONObject(i)
                    val instr = runCatching {
                        TradeInstrument.valueOf(o.getString("instrument"))
                    }.getOrNull() ?: continue
                    add(
                        PaperPosition(
                            id = o.getString("id"),
                            symbol = o.getString("symbol"),
                            companyName = o.optString("companyName", o.getString("symbol")),
                            instrument = instr,
                            investedTl = o.getDouble("investedTl"),
                            entryUnderlyingPrice = o.getDouble("entryUnderlyingPrice"),
                            currentUnderlyingPrice = o.getDouble("currentUnderlyingPrice"),
                            stopLossUnderlyingPrice = o.getDouble("stopLossUnderlyingPrice"),
                            takeProfitUnderlyingPrice = o.getDouble("takeProfitUnderlyingPrice"),
                            trailingStopPct = o.optDouble("trailingStopPct", 1.4),
                            bestUnderlyingPrice = o.optDouble("bestUnderlyingPrice", o.getDouble("currentUnderlyingPrice")),
                            trailingActivated = o.optBoolean("trailingActivated", false),
                            entryReason = o.optString("entryReason", ""),
                            openedAtMillis = o.getLong("openedAtMillis"),
                            lastUpdatedMillis = o.optLong("lastUpdatedMillis", o.getLong("openedAtMillis"))
                        )
                    )
                }
            }

            val closedArr = root.optJSONArray("closedTrades") ?: JSONArray()
            val closedTrades = buildList {
                for (i in 0 until closedArr.length()) {
                    val o = closedArr.getJSONObject(i)
                    val instr = runCatching {
                        TradeInstrument.valueOf(o.getString("instrument"))
                    }.getOrNull() ?: continue
                    val reason = runCatching {
                        TradeCloseReason.valueOf(o.getString("closeReason"))
                    }.getOrDefault(TradeCloseReason.MANUAL)
                    add(
                        ClosedPaperTrade(
                            id = o.getString("id"),
                            symbol = o.getString("symbol"),
                            companyName = o.optString("companyName", o.getString("symbol")),
                            instrument = instr,
                            investedTl = o.getDouble("investedTl"),
                            entryUnderlyingPrice = o.getDouble("entryUnderlyingPrice"),
                            exitUnderlyingPrice = o.getDouble("exitUnderlyingPrice"),
                            realizedPnlTl = o.getDouble("realizedPnlTl"),
                            returnPct = o.getDouble("returnPct"),
                            closeReason = reason,
                            entryReason = o.optString("entryReason", ""),
                            openedAtMillis = o.getLong("openedAtMillis"),
                            closedAtMillis = o.getLong("closedAtMillis")
                        )
                    )
                }
            }

            val curveArr = root.optJSONArray("equityCurve") ?: JSONArray()
            val equityCurve = buildList {
                for (i in 0 until curveArr.length()) {
                    val o = curveArr.getJSONObject(i)
                    add(
                        EquityPoint(
                            timestampMillis = o.getLong("timestampMillis"),
                            totalEquityTl = o.getDouble("totalEquityTl")
                        )
                    )
                }
            }

            PaperPortfolioState(
                isAutopilotEnabled = root.optBoolean("isAutopilotEnabled", true),
                strategy = strategy,
                initialCapitalTl = root.optDouble("initialCapitalTl", 15_000.0),
                cashBalanceTl = root.optDouble("cashBalanceTl", 15_000.0),
                openPositions = openPositions,
                closedTrades = closedTrades,
                equityCurve = equityCurve,
                lastEvaluationMillis = root.optLong("lastEvaluationMillis", 0L),
                lastActionSummary = root.optString("lastActionSummary", "Otopilot canlı fiyatları bekliyor...")
            )
        } catch (_: Exception) {
            PaperPortfolioState()
        }
    }

    private fun serializePortfolio(state: PaperPortfolioState): String {
        val openArr = JSONArray()
        state.openPositions.forEach { p ->
            openArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("symbol", p.symbol)
                    put("companyName", p.companyName)
                    put("instrument", p.instrument.name)
                    put("investedTl", p.investedTl)
                    put("entryUnderlyingPrice", p.entryUnderlyingPrice)
                    put("currentUnderlyingPrice", p.currentUnderlyingPrice)
                    put("stopLossUnderlyingPrice", p.stopLossUnderlyingPrice)
                    put("takeProfitUnderlyingPrice", p.takeProfitUnderlyingPrice)
                    put("trailingStopPct", p.trailingStopPct)
                    put("bestUnderlyingPrice", p.bestUnderlyingPrice)
                    put("trailingActivated", p.trailingActivated)
                    put("entryReason", p.entryReason)
                    put("openedAtMillis", p.openedAtMillis)
                    put("lastUpdatedMillis", p.lastUpdatedMillis)
                }
            )
        }

        val closedArr = JSONArray()
        state.closedTrades.forEach { c ->
            closedArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("symbol", c.symbol)
                    put("companyName", c.companyName)
                    put("instrument", c.instrument.name)
                    put("investedTl", c.investedTl)
                    put("entryUnderlyingPrice", c.entryUnderlyingPrice)
                    put("exitUnderlyingPrice", c.exitUnderlyingPrice)
                    put("realizedPnlTl", c.realizedPnlTl)
                    put("returnPct", c.returnPct)
                    put("closeReason", c.closeReason.name)
                    put("entryReason", c.entryReason)
                    put("openedAtMillis", c.openedAtMillis)
                    put("closedAtMillis", c.closedAtMillis)
                }
            )
        }

        val curveArr = JSONArray()
        state.equityCurve.forEach { e ->
            curveArr.put(
                JSONObject().apply {
                    put("timestampMillis", e.timestampMillis)
                    put("totalEquityTl", e.totalEquityTl)
                }
            )
        }

        return JSONObject().apply {
            put("isAutopilotEnabled", state.isAutopilotEnabled)
            put("strategy", state.strategy.name)
            put("initialCapitalTl", state.initialCapitalTl)
            put("cashBalanceTl", state.cashBalanceTl)
            put("openPositions", openArr)
            put("closedTrades", closedArr)
            put("equityCurve", curveArr)
            put("lastEvaluationMillis", state.lastEvaluationMillis)
            put("lastActionSummary", state.lastActionSummary)
        }.toString()
    }

    private fun parseAlerts(jsonStr: String): List<AlertEvent> {
        if (jsonStr.isBlank()) return emptyList()
        return try {
            val array = JSONArray(jsonStr)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val typeName = obj.optString("alertType", AlertType.OPPORTUNITY_SCORE.name)
                    val alertType = runCatching { AlertType.valueOf(typeName) }.getOrDefault(AlertType.OPPORTUNITY_SCORE)
                    add(
                        AlertEvent(
                            id = obj.getString("id"),
                            symbol = obj.getString("symbol"),
                            companyName = obj.getString("companyName"),
                            price = obj.getDouble("price"),
                            changePercent = obj.getDouble("changePercent"),
                            score = obj.getInt("score"),
                            verdictLabel = obj.getString("verdictLabel"),
                            triggerReason = obj.getString("triggerReason"),
                            alertType = alertType,
                            timestampMillis = obj.getLong("timestampMillis"),
                            isRead = obj.optBoolean("isRead", false),
                            isAiVerified = obj.optBoolean("isAiVerified", false)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeAlerts(alerts: List<AlertEvent>): String {
        val array = JSONArray()
        alerts.forEach { alert ->
            val obj = JSONObject().apply {
                put("id", alert.id)
                put("symbol", alert.symbol)
                put("companyName", alert.companyName)
                put("price", alert.price)
                put("changePercent", alert.changePercent)
                put("score", alert.score)
                put("verdictLabel", alert.verdictLabel)
                put("triggerReason", alert.triggerReason)
                put("alertType", alert.alertType.name)
                put("timestampMillis", alert.timestampMillis)
                put("isRead", alert.isRead)
                put("isAiVerified", alert.isAiVerified)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun parseCooldowns(jsonStr: String): Map<String, AlertCooldownEntry> {
        if (jsonStr.isBlank()) return emptyMap()
        return try {
            val root = JSONObject(jsonStr)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = root.optJSONObject(key) ?: continue
                    put(
                        key,
                        AlertCooldownEntry(
                            lastSentMillis = obj.optLong("lastSentMillis", 0L),
                            lastPrice = obj.optDouble("lastPrice", 0.0),
                            lastChangePct = obj.optDouble("lastChangePct", 0.0)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun serializeCooldowns(cooldowns: Map<String, AlertCooldownEntry>): String {
        val root = JSONObject()
        cooldowns.forEach { (key, entry) ->
            root.put(
                key,
                JSONObject().apply {
                    put("lastSentMillis", entry.lastSentMillis)
                    put("lastPrice", entry.lastPrice)
                    put("lastChangePct", entry.lastChangePct)
                }
            )
        }
        return root.toString()
    }
}
