package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiCommentState
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.StockAnalysis
import com.example.domain.model.TimeFrame
import com.example.ui.DetailChartState
import com.example.ui.components.AiCommentaryCard
import com.example.ui.components.InteractivePriceChart
import com.example.ui.components.MacdIndicatorChart
import com.example.ui.components.RsiIndicatorChart
import com.example.ui.components.ScoreArcGauge
import com.example.ui.components.ScoreFactorBar
import com.example.ui.components.VolumeBarChart
import com.example.ui.components.verdictColors
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun StockDetailScreen(
    symbol: String,
    detailState: DetailChartState,
    isFavorite: Boolean,
    aiState: AiCommentState,
    onBack: () -> Unit,
    onTimeFrameChange: (TimeFrame) -> Unit,
    onToggleFavorite: () -> Unit,
    onGenerateAi: (StockAnalysis) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fc = LocalFinanceColors.current

    LaunchedEffect(symbol) {
        if (detailState.symbol != symbol) {
            onTimeFrameChange(TimeFrame.MONTH_3)
        }
    }

    var isCandlestick by remember { mutableStateOf(true) }
    var showEma by remember { mutableStateOf(true) }
    var showBollinger by remember { mutableStateOf(true) }
    var showSr by remember { mutableStateOf(true) }
    var showRsi by remember { mutableStateOf(true) }
    var showMacd by remember { mutableStateOf(true) }
    var selectedReportTab by remember { mutableIntStateOf(0) }

    val stock = detailState.analysis

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("detail_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Geri dön"
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stock?.info?.symbol ?: symbol,
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stock?.info?.companyName ?: "Yükleniyor...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (stock != null) {
                IconButton(
                    onClick = {
                        val reportText = buildShareReport(stock)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${stock.info.symbol} Varant Radar Raporu")
                            putExtra(Intent.EXTRA_TEXT, reportText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Raporu Paylaş"))
                    },
                    modifier = Modifier.testTag("share_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Teknik raporu paylaş",
                        tint = fc.accentCyan
                    )
                }
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("detail_favorite_button")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (isFavorite) "Favorilerden çıkar" else "Favorilere ekle",
                    tint = if (isFavorite) fc.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (detailState.isLoading && stock == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = fc.bullish)
            }
            return@Column
        }

        if (stock == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = detailState.errorMessage ?: "Hisse verisi bulunamadı.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        val isPositive = stock.changePercent >= 0
        val changeColor = if (isPositive) fc.bullish else fc.bearish
        val changeSign = if (isPositive) "+" else ""
        val (verdictFg, verdictBg) = verdictColors(stock.verdict)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Price & Warrant Coverage Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "₺${String.format("%.2f", stock.currentPrice)}",
                                style = MaterialTheme.typography.displaySmall.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$changeSign₺${String.format("%.2f", stock.changeAmount)} ($changeSign${String.format("%.2f", stock.changePercent)}%)",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                color = changeColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                color = fc.accentCyanContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${stock.info.activeWarrantCount} Aktif Varant",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fc.accentCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stock.dataSourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = fc.bullish
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val warrantDesc = if (stock.info.hasWarrant) {
                        "Varant: ${stock.info.warrantIssuers.joinToString(", ")} (${stock.info.callCount} Call / ${stock.info.putCount} Put)"
                    } else {
                        "Varant: Yok"
                    }
                    val viopDesc = if (stock.info.hasViopFutures) {
                        "VİOP Kontrat: ${stock.info.viopContractCode}"
                    } else {
                        "VİOP: Yok"
                    }
                    Text(
                        text = "$warrantDesc  •  $viopDesc",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DetailPerfChip("1G", stock.changePercent, Modifier.weight(1f))
                        DetailPerfChip("1H", stock.weeklyChangePct, Modifier.weight(1f))
                        DetailPerfChip("1A", stock.monthlyChangePct, Modifier.weight(1f))
                        DetailPerfChip("1Y", stock.yearlyChangePct, Modifier.weight(1f))
                    }
                }
            }

            // Buyability Score Hero Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, verdictFg.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ScoreArcGauge(score = stock.totalScore)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = verdictBg,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = stock.verdict.title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = verdictFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = if (stock.isBuyable) {
                                "Teknik göstergeler alım yönünde güçlü/pozitif puan üretiyor."
                            } else {
                                "Göstergeler şu an kademeli alım için yeterli teyit vermiyor."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stock.warrantSuitability.recommendedDirection.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = fc.accentCyan
                        )
                    }
                }
            }

            // Mean Reversion & Shock Move Analysis Card
            MeanReversionCard(stock = stock)

            // Chart Controls
            if (detailState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = fc.accentCyan)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimeFrame.entries.forEach { tf ->
                    FilterChip(
                        selected = detailState.timeFrame == tf,
                        onClick = { onTimeFrameChange(tf) },
                        label = { Text(tf.label, fontFamily = MonoFontFamily) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = fc.bullishContainer,
                            selectedLabelColor = fc.bullish
                        ),
                        modifier = Modifier.testTag("timeframe_${tf.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = isCandlestick,
                        onClick = { isCandlestick = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) { Text("Mum") }
                    SegmentedButton(
                        selected = !isCandlestick,
                        onClick = { isCandlestick = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) { Text("Alan") }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = showEma,
                        onClick = { showEma = !showEma },
                        label = { Text("EMA") }
                    )
                    FilterChip(
                        selected = showBollinger,
                        onClick = { showBollinger = !showBollinger },
                        label = { Text("BB") }
                    )
                }
            }

            InteractivePriceChart(
                candles = stock.candles,
                indicators = stock.indicators,
                isCandlestick = isCandlestick,
                showEma = showEma,
                showBollinger = showBollinger,
                showSupportResistance = showSr
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(selected = showSr, onClick = { showSr = !showSr }, label = { Text("Destek/Direnç") })
                FilterChip(selected = showRsi, onClick = { showRsi = !showRsi }, label = { Text("RSI (14)") })
                FilterChip(selected = showMacd, onClick = { showMacd = !showMacd }, label = { Text("MACD") })
            }

            Text(
                text = "İşlem Hacmi",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            VolumeBarChart(candles = stock.candles)

            if (showRsi) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("RSI (14)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = String.format("%.1f", stock.indicators.latestRsi14),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = fc.accentCyan
                    )
                }
                RsiIndicatorChart(rsiSeries = stock.indicators.rsi14Series)
            }

            if (showMacd) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("MACD (12, 26, 9)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "Hist: ${String.format("%.3f", stock.indicators.latestMacdHist)}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = if (stock.indicators.latestMacdHist >= 0) fc.bullish else fc.bearish
                    )
                }
                MacdIndicatorChart(
                    macdLine = stock.indicators.macdLineSeries,
                    signalLine = stock.indicators.macdSignalSeries,
                    histogram = stock.indicators.macdHistogramSeries
                )
            }

            PrimaryTabRow(
                selectedTabIndex = selectedReportTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = fc.bullish,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedReportTab == 0,
                    onClick = { selectedReportTab = 0 },
                    text = { Text("Teknik Rapor") }
                )
                Tab(
                    selected = selectedReportTab == 1,
                    onClick = { selectedReportTab = 1 },
                    text = { Text("Varant Analizi") }
                )
                Tab(
                    selected = selectedReportTab == 2,
                    onClick = { selectedReportTab = 2 },
                    text = { Text("AI Yorum") }
                )
            }

            when (selectedReportTab) {
                0 -> TechnicalReportSection(stock = stock)
                1 -> WarrantAnalysisSection(stock = stock)
                else -> AiCommentaryCard(
                    state = aiState,
                    title = "${stock.info.symbol} Yapay Zeka Raporu",
                    onGenerateClick = { onGenerateAi(stock) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MeanReversionCard(stock: StockAnalysis) {
    val fc = LocalFinanceColors.current
    val mr = stock.meanReversion
    val accent = when (mr.signal) {
        MeanReversionSignal.OVERSOLD_SHOCK_REBOUND -> fc.accentCyan
        MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK -> fc.bearish
        MeanReversionSignal.MODERATE_DEVIATION -> fc.neutral
        MeanReversionSignal.BALANCED -> fc.bullish
    }
    val emaSign = if (mr.distanceFromEma21Pct >= 0) "+" else ""
    val zSign = if (mr.zScore >= 0) "+" else ""
    val potSign = if (mr.reversionPotentialPct >= 0) "+" else ""

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ortalamaya Dönüş & Şok Analizi",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = mr.signal.shortTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LevelRow("EMA21'e Uzaklık", "$emaSign${f2(mr.distanceFromEma21Pct)}%", accent)
            LevelRow("Ortalamadan Sapma (Z-Skor)", "$zSign${f2(mr.zScore)}σ", accent)
            LevelRow(
                "Ortalama Hedef (EMA21/SMA20)",
                "₺${f2(mr.targetMeanPrice)} ($potSign${String.format("%.1f", mr.reversionPotentialPct)}%)",
                if (mr.reversionPotentialPct >= 0) fc.bullish else fc.bearish
            )
            Text(
                text = mr.strategyNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TechnicalReportSection(stock: StockAnalysis) {
    val fc = LocalFinanceColors.current
    val sb = stock.scoreBreakdown
    val ind = stock.indicators

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Alınabilirlik Puan Dağılımı (${stock.totalScore}/100)",
                    style = MaterialTheme.typography.titleMedium
                )
                ScoreFactorBar(
                    label = "RSI (14) Momentum",
                    points = sb.rsiPoints,
                    maxPoints = 25,
                    detail = "Güncel RSI: ${String.format("%.1f", ind.latestRsi14)} (30-62 arası ideal fırsat)"
                )
                ScoreFactorBar(
                    label = "Trend & EMA (9/21/50)",
                    points = sb.trendEmaPoints,
                    maxPoints = 25,
                    detail = "EMA9: ₺${f2(ind.latestEma9)} • EMA21: ₺${f2(ind.latestEma21)} • EMA50: ₺${f2(ind.latestEma50)}"
                )
                ScoreFactorBar(
                    label = "MACD (12, 26, 9)",
                    points = sb.macdPoints,
                    maxPoints = 20,
                    detail = "MACD: ${f3(ind.latestMacd)} • Sinyal: ${f3(ind.latestMacdSignal)} • Hist: ${f3(ind.latestMacdHist)}"
                )
                ScoreFactorBar(
                    label = "Bollinger Bant Konumu",
                    points = sb.bollingerPoints,
                    maxPoints = 15,
                    detail = "Alt: ₺${f2(ind.latestBollingerLower)} • Üst: ₺${f2(ind.latestBollingerUpper)}"
                )
                ScoreFactorBar(
                    label = "Hacim Teyidi (20G Ort.)",
                    points = sb.volumePoints,
                    maxPoints = 15,
                    detail = "Hacim Oranı: ${String.format("%.2f", ind.volumeRatio)}x"
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Kritik Pivot, Destek ve Direnç Seviyeleri",
                    style = MaterialTheme.typography.titleMedium
                )
                LevelRow("Direnç 2 (R2)", "₺${f2(ind.resistance2)}", fc.bearish)
                LevelRow("Direnç 1 (R1)", "₺${f2(ind.resistance1)}", fc.bearish.copy(alpha = 0.85f))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                LevelRow("Güncel Fiyat", "₺${f2(stock.currentPrice)}", fc.accentCyan)
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                LevelRow("Destek 1 (S1)", "₺${f2(ind.support1)}", fc.bullish.copy(alpha = 0.85f))
                LevelRow("Destek 2 (S2)", "₺${f2(ind.support2)}", fc.bullish)
                LevelRow("ATR (14) Günlük Oynaklık", "₺${f2(ind.atr14)}", MaterialTheme.colorScheme.onSurface)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Fırsat Bulguları & Risk Uyarıları", style = MaterialTheme.typography.titleMedium)
                stock.opportunityHighlights.forEach { item ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircleOutline,
                            contentDescription = null,
                            tint = fc.bullish,
                            modifier = Modifier.width(18.dp)
                        )
                        Text(item, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                stock.riskWarnings.forEach { warn ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = fc.neutral,
                            modifier = Modifier.width(18.dp)
                        )
                        Text(warn, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun WarrantAnalysisSection(stock: StockAnalysis) {
    val fc = LocalFinanceColors.current
    val ws = stock.warrantSuitability

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, fc.accentCyan.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Varant Uygunluk Profili", style = MaterialTheme.typography.titleMedium)
                LevelRow("Önerilen Varant Yönü", ws.recommendedDirection.label, fc.accentCyan)
                LevelRow("İdeal Delta Aralığı", ws.idealDeltaRange, MaterialTheme.colorScheme.onSurface)
                LevelRow("Önerilen Etkin Kaldıraç", ws.effectiveLeverageRange, fc.bullish)
                LevelRow("Teta (Zaman Erozyonu) Riski", ws.thetaRiskLabel, fc.neutral)
                Text(
                    text = ws.volatilityNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Kaldıraçlı Varant Duyarlılık Simülasyonu",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Dayanak hisse hareketine göre yaklaşık varant fiyat değişimi (Teta hariç):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Hisse Hareketi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("4x Kaldıraç", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("6x Kaldıraç", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ws.callSensitivityLevels.forEach { row ->
                    val isPos = row.underlyingMovePct >= 0
                    val c = if (isPos) fc.bullish else fc.bearish
                    val s = if (isPos) "+" else ""
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "$s${String.format("%.1f", row.underlyingMovePct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = c,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$s${String.format("%.1f", row.estWarrantMove4xPct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = c,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$s${String.format("%.1f", row.estWarrantMove6xPct)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = c,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailPerfChip(
    label: String,
    valuePct: Double?,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val clr = when {
        valuePct == null -> MaterialTheme.colorScheme.onSurfaceVariant
        valuePct >= 0.0 -> fc.bullish
        else -> fc.bearish
    }
    val txt = if (valuePct == null) {
        "--"
    } else {
        val s = if (valuePct >= 0.0) "+" else ""
        "$s${String.format("%.1f", valuePct)}%"
    }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = txt,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                fontWeight = FontWeight.Bold,
                color = clr
            )
        }
    }
}

@Composable
private fun LevelRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
            color = valueColor,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun buildShareReport(stock: StockAnalysis): String {
    val ind = stock.indicators
    val mr = stock.meanReversion
    val sign = if (stock.changePercent >= 0) "+" else ""
    return """
        📊 VARANT RADAR TEKNİK & ORTALAMAYA DÖNÜŞ RAPORU
        Hisse: ${stock.info.symbol} (${stock.info.companyName})
        Fiyat: ₺${f2(stock.currentPrice)} ($sign${f2(stock.changePercent)}%)
        Alınabilirlik Skoru: ${stock.totalScore}/100 (${stock.verdict.title})
        
        ⚡ Ortalamaya Dönüş (Mean Reversion):
        • Sinyal: ${mr.signal.label}
        • EMA21 Uzaklık: ${f2(mr.distanceFromEma21Pct)}% | Z-Skor: ${f2(mr.zScore)}σ
        • Ortalama Hedef: ₺${f2(mr.targetMeanPrice)} (${String.format("%.1f", mr.reversionPotentialPct)}%)
        
        📈 Teknik Göstergeler:
        • RSI(14): ${String.format("%.1f", ind.latestRsi14)}
        • EMA9 / EMA21 / EMA50: ₺${f2(ind.latestEma9)} / ₺${f2(ind.latestEma21)} / ₺${f2(ind.latestEma50)}
        • MACD Hist: ${f3(ind.latestMacdHist)}
        • Destekler: S1 ₺${f2(ind.support1)}, S2 ₺${f2(ind.support2)}
        • Dirençler: R1 ₺${f2(ind.resistance1)}, R2 ₺${f2(ind.resistance2)}
        
        ⚡ Varant Analizi:
        • Yön: ${stock.warrantSuitability.recommendedDirection.label}
        • Delta: ${stock.warrantSuitability.idealDeltaRange} | Kaldıraç: ${stock.warrantSuitability.effectiveLeverageRange}
    """.trimIndent()
}

private fun f2(v: Double): String = String.format("%.2f", v)
private fun f3(v: Double): String = String.format("%.3f", v)
