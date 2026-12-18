package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AutopilotStrategy
import com.example.domain.model.ClosedPaperTrade
import com.example.domain.model.PaperPortfolioState
import com.example.domain.model.PaperPosition
import com.example.domain.model.TradeInstrument
import com.example.ui.components.EquityCurveChart
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OtopilotScreen(
    portfolio: PaperPortfolioState,
    onToggleAutopilot: (Boolean) -> Unit,
    onSelectStrategy: (AutopilotStrategy) -> Unit,
    onRunCycleNow: () -> Unit,
    onClosePosition: (String) -> Unit,
    onResetPortfolio: (Double) -> Unit,
    onStockClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("tr-TR")) }
    val tradeDateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR")) }
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var capitalInput by remember(portfolio.initialCapitalTl) {
        mutableStateOf(portfolio.initialCapitalTl.toLong().toString())
    }
    var showCapitalEditor by remember { mutableStateOf(false) }

    val totalPnlPositive = portfolio.totalPnlTl >= 0.0
    val totalPnlColor = if (totalPnlPositive) fc.bullish else fc.bearish
    val totalPnlSign = if (totalPnlPositive) "+" else ""

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (portfolio.isAutopilotEnabled) fc.bullish else fc.neutral)
                        )
                        Text(
                            text = if (portfolio.isAutopilotEnabled) {
                                "OTOPİLOT AKTİF • SANAL SİMÜLASYON"
                            } else {
                                "OTOPİLOT DURAKLATILDI"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (portfolio.isAutopilotEnabled) fc.bullish else fc.neutral
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Otopilot Portföy",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Switch(
                    checked = portfolio.isAutopilotEnabled,
                    onCheckedChange = onToggleAutopilot,
                    modifier = Modifier.testTag("autopilot_switch")
                )
            }
        }

        // Total Equity & P&L Hero Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, totalPnlColor.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text(
                                text = "Toplam Sanal Varlık",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "₺${String.format("%,.2f", portfolio.totalEquityTl)}",
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Net K/Z: ${totalPnlSign}₺${String.format("%,.2f", portfolio.totalPnlTl)} (${totalPnlSign}${String.format("%.2f", portfolio.totalPnlPct)}%)",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = totalPnlColor
                            )
                        }

                        OutlinedButton(
                            onClick = { showCapitalEditor = !showCapitalEditor },
                            modifier = Modifier.testTag("toggle_capital_editor_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sermaye")
                        }
                    }

                    if (portfolio.equityCurve.size >= 2) {
                        EquityCurveChart(
                            points = portfolio.equityCurve,
                            initialCapitalTl = portfolio.initialCapitalTl
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PortfolioStatCell(
                            label = "Boşta Nakit",
                            value = "₺${String.format("%,.0f", portfolio.cashBalanceTl)}",
                            color = fc.accentCyan,
                            modifier = Modifier.weight(1f)
                        )
                        PortfolioStatCell(
                            label = "Gerçekleşen K/Z",
                            value = "${if (portfolio.realizedPnlTl >= 0) "+" else ""}₺${String.format("%,.0f", portfolio.realizedPnlTl)}",
                            color = if (portfolio.realizedPnlTl >= 0) fc.bullish else fc.bearish,
                            modifier = Modifier.weight(1f)
                        )
                        PortfolioStatCell(
                            label = "Başarı Oranı",
                            value = if (portfolio.closedTrades.isEmpty()) "--" else "%${String.format("%.0f", portfolio.winRatePct)} (${portfolio.winCount}/${portfolio.closedTrades.size})",
                            color = if (portfolio.winRatePct >= 50.0) fc.bullish else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = portfolio.lastActionSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (portfolio.lastEvaluationMillis > 0L) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = timeFmt.format(Date(portfolio.lastEvaluationMillis)),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = fc.accentCyan
                                )
                            }
                        }
                    }
                }
            }
        }

        // Optional Capital Reset / Adjust Drawer
        if (showCapitalEditor) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, fc.accentCyan.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Sanal Başlangıç Sermayesini Sıfırla",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = capitalInput,
                            onValueChange = { raw -> capitalInput = raw.filter { it.isDigit() } },
                            modifier = Modifier.fillMaxWidth().testTag("autopilot_capital_input"),
                            label = { Text("Başlangıç Sermayesi (TL)") },
                            prefix = { Text("₺ ", fontFamily = MonoFontFamily) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = fc.accentCyan)
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("5000" to "5.000 ₺", "15000" to "15.000 ₺", "50000" to "50.000 ₺", "100000" to "100.000 ₺").forEach { (raw, lbl) ->
                                FilterChip(
                                    selected = capitalInput == raw,
                                    onClick = { capitalInput = raw },
                                    label = { Text(lbl, fontFamily = MonoFontFamily) }
                                )
                            }
                        }
                        val parsed = capitalInput.toDoubleOrNull() ?: 15_000.0
                        Button(
                            onClick = {
                                onResetPortfolio(parsed)
                                showCapitalEditor = false
                            },
                            enabled = parsed >= 1_000.0,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reset_portfolio_confirm_button")
                        ) {
                            Text("Portföyü ₺${String.format("%,.0f", parsed)} İle Sıfırla ve Başlat")
                        }
                    }
                }
            }
        }

        // Strategy Selector & Instant Cycle Trigger
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.AutoGraph, contentDescription = null, tint = fc.bullish, modifier = Modifier.size(18.dp))
                            Text("Otopilot Stratejisi", style = MaterialTheme.typography.titleSmall)
                        }
                        Button(
                            onClick = onRunCycleNow,
                            colors = ButtonDefaults.buttonColors(containerColor = fc.bullish, contentColor = Color.Black),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("run_autopilot_now_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Şimdi Tara", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutopilotStrategy.entries.forEach { strat ->
                            val selected = portfolio.strategy == strat
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectStrategy(strat) },
                                label = { Text(strat.shortLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.bullishContainer,
                                    selectedLabelColor = fc.bullish
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = portfolio.strategy.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Sub-Tabs: Açık Pozisyonlar | Kapanan İşlemler
        item {
            PrimaryTabRow(
                selectedTabIndex = selectedSubTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = fc.bullish,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    text = { Text("Açık (${portfolio.openPositions.size})") },
                    modifier = Modifier.testTag("autopilot_tab_open")
                )
                Tab(
                    selected = selectedSubTab == 1,
                    onClick = { selectedSubTab = 1 },
                    text = { Text("İşlem Geçmişi (${portfolio.closedTrades.size})") },
                    modifier = Modifier.testTag("autopilot_tab_closed")
                )
            }
        }

        if (selectedSubTab == 0) {
            if (portfolio.openPositions.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, tint = fc.accentCyan, modifier = Modifier.size(32.dp))
                            Text("Şu an açık sanal pozisyon yok", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Otopilot aktifken canlı veriler her tarandığında stop-loss ve kâr çizgili fırsatlar otomatik açılır.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(portfolio.openPositions, key = { it.id }) { pos ->
                    OpenPositionCard(
                        position = pos,
                        onStockClick = { onStockClick(pos.symbol) },
                        onCloseClick = { onClosePosition(pos.id) }
                    )
                }
            }
        } else {
            if (portfolio.closedTrades.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Henüz kapanmış sanal işlem yok", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Açık pozisyonlar Kâr Al (TP), İzleyen Stop veya Zarar Kes (SL) çizgisine ulaştığında burada kâr/zarar dökümü oluşur.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(portfolio.closedTrades, key = { "${it.id}_${it.closedAtMillis}" }) { trade ->
                    ClosedTradeCard(
                        trade = trade,
                        dateFmt = tradeDateFmt,
                        onStockClick = { onStockClick(trade.symbol) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PortfolioStatCell(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenPositionCard(
    position: PaperPosition,
    onStockClick: () -> Unit,
    onCloseClick: () -> Unit
) {
    val fc = LocalFinanceColors.current
    val isProfit = position.unrealizedPnlTl >= 0.0
    val pnlColor = if (isProfit) fc.bullish else fc.bearish
    val pnlSign = if (isProfit) "+" else ""
    val instrColor = when (position.instrument) {
        TradeInstrument.WARRANT_CALL, TradeInstrument.VIOP_LONG, TradeInstrument.SPOT_STOCK -> fc.bullish
        TradeInstrument.WARRANT_PUT, TradeInstrument.VIOP_SHORT -> fc.bearish
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onStockClick)
            .testTag("open_pos_${position.symbol}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, pnlColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = position.symbol,
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = instrColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = position.instrument.shortBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = instrColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    if (position.trailingActivated) {
                        Surface(
                            color = fc.accentCyanContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = fc.accentCyan, modifier = Modifier.size(11.dp))
                                Text(
                                    text = "Kâr Kilitli",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fc.accentCyan
                                )
                            }
                        }
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${pnlSign}₺${String.format("%.2f", position.unrealizedPnlTl)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = pnlColor
                    )
                    Text(
                        text = "${pnlSign}${String.format("%.2f", position.leveragedReturnPct)}% (Güncel: ₺${String.format("%,.0f", position.currentValueTl)})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = pnlColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Giriş: ₺${String.format("%.2f", position.entryUnderlyingPrice)} → Canlı: ₺${String.format("%.2f", position.currentUnderlyingPrice)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Yatırım: ₺${String.format("%,.0f", position.investedTl)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Loss-Stop vs Take-Profit Guard Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (position.trailingActivated) {
                            "İzleyen Stop: ₺${String.format("%.2f", position.effectiveStopUnderlyingPrice)}"
                        } else {
                            "Zarar Kes: ₺${String.format("%.2f", position.effectiveStopUnderlyingPrice)}"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (position.trailingActivated) fc.accentCyan else fc.bearish
                    )
                    Text(
                        text = "Kâr Al: ₺${String.format("%.2f", position.takeProfitUnderlyingPrice)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = fc.bullish
                    )
                }
                LinearProgressIndicator(
                    progress = { position.progressBetweenSlAndTp },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = pnlColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            if (position.entryReason.isNotBlank()) {
                Text(
                    text = position.entryReason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val thetaNote = if (position.instrument.dailyThetaPct > 0.1) {
                    "Günlük Teta: -%${String.format("%.1f", position.instrument.dailyThetaPct)}"
                } else {
                    "Kaldıraç: ${String.format("%.0f", position.instrument.leverage)}x"
                }
                Text(
                    text = thetaNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onCloseClick,
                    modifier = Modifier.height(48.dp).testTag("close_pos_${position.symbol}")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = fc.bearish)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pozisyonu Kapat", color = fc.bearish)
                }
            }
        }
    }
}

@Composable
private fun ClosedTradeCard(
    trade: ClosedPaperTrade,
    dateFmt: SimpleDateFormat,
    onStockClick: () -> Unit
) {
    val fc = LocalFinanceColors.current
    val isProfit = trade.realizedPnlTl >= 0.0
    val pnlColor = if (isProfit) fc.bullish else fc.bearish
    val sign = if (isProfit) "+" else ""

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onStockClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = trade.symbol,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = trade.instrument.shortBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = fc.accentCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = pnlColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = trade.closeReason.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = pnlColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${sign}₺${String.format("%.2f", trade.realizedPnlTl)} (${sign}${String.format("%.1f", trade.returnPct)}%)",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = pnlColor
                )
            }
            Text(
                text = "Giriş: ₺${String.format("%.2f", trade.entryUnderlyingPrice)} → Çıkış: ₺${String.format("%.2f", trade.exitUnderlyingPrice)} • Yatırım: ₺${String.format("%,.0f", trade.investedTl)}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${dateFmt.format(Date(trade.closedAtMillis))} • ${trade.entryReason}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
