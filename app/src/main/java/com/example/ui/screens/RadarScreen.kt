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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.InstrumentFilter
import com.example.domain.model.MeanReversionSignal
import com.example.domain.model.RadarSection
import com.example.domain.model.SortOption
import com.example.domain.model.StockAnalysis
import com.example.domain.model.StockSector
import com.example.domain.model.WarrantDirection
import com.example.domain.util.BistMarketHours
import com.example.ui.FilterState
import com.example.ui.MarketUiState
import com.example.ui.components.MiniSparklineChart
import com.example.ui.components.VerdictBadge
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun RadarScreen(
    marketState: MarketUiState,
    filteredStocks: List<StockAnalysis>,
    filterState: FilterState,
    favorites: Set<String>,
    shockThresholdPct: Double,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSectionSelect: (RadarSection) -> Unit,
    onInstrumentSelect: (InstrumentFilter) -> Unit,
    onSectorSelect: (StockSector) -> Unit,
    onToggleOnlyFavorites: () -> Unit,
    onToggleOnlyShockMoves: () -> Unit,
    onSortSelect: (SortOption) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onStockClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.forLanguageTag("tr-TR")) }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        // Simplified Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isMarketOpen = remember { BistMarketHours.isMarketOpen() }
                    val statusColor = if (isMarketOpen) fc.bullish else fc.neutral
                    val sessionBadge = remember { BistMarketHours.shortBadge() }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    val readyTime = (marketState as? MarketUiState.Ready)?.let {
                        " • ${timeFmt.format(Date(it.lastUpdatedMillis))}"
                    }.orEmpty()
                    Text(
                        text = "$sessionBadge • ~15dk$readyTime",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Varant Radar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box {
                    IconButton(
                        onClick = { filterMenuExpanded = true },
                        modifier = Modifier.testTag("filter_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Sektör ve ek filtreler",
                            tint = if (filterState.selectedSector != StockSector.ALL ||
                                filterState.onlyFavorites ||
                                filterState.onlyShockMoves ||
                                filterState.selectedInstrument != InstrumentFilter.ALL
                            ) fc.accentCyan else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = filterMenuExpanded,
                        onDismissRequest = { filterMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (filterState.onlyFavorites) "✓ Sadece Favoriler (${favorites.size})" else "Sadece Favoriler (${favorites.size})",
                                    color = if (filterState.onlyFavorites) fc.neutral else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onToggleOnlyFavorites()
                                filterMenuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (filterState.onlyShockMoves) "✓ Ani Şok (±${String.format("%.1f", shockThresholdPct)}%)" else "Ani Şok Hareketleri",
                                    color = if (filterState.onlyShockMoves) fc.neutral else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                onToggleOnlyShockMoves()
                                filterMenuExpanded = false
                            }
                        )
                        HorizontalDivider()
                        InstrumentFilter.entries.forEach { instr ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (filterState.selectedInstrument == instr) "● Enstrüman: ${instr.label}" else "Enstrüman: ${instr.label}",
                                        fontWeight = if (filterState.selectedInstrument == instr) FontWeight.Bold else FontWeight.Normal,
                                        color = if (filterState.selectedInstrument == instr) fc.accentCyan else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    onInstrumentSelect(instr)
                                    filterMenuExpanded = false
                                }
                            )
                        }
                        HorizontalDivider()
                        StockSector.entries.forEach { sector ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (filterState.selectedSector == sector) "● Sektör: ${sector.label}" else "Sektör: ${sector.label}",
                                        fontWeight = if (filterState.selectedSector == sector) FontWeight.Bold else FontWeight.Normal,
                                        color = if (filterState.selectedSector == sector) fc.bullish else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    onSectorSelect(sector)
                                    filterMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("refresh_market_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Canlı verileri yenile",
                        tint = fc.accentCyan
                    )
                }
            }
        }

        if (isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = fc.bullish
            )
        }

        when (marketState) {
            is MarketUiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        CircularProgressIndicator(color = fc.bullish)
                        Text(
                            text = "BIST Varant & VİOP hisseleri canlı taranıyor...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Günlük, haftalık, aylık, yıllık değişimler ve alım/satım fırsatları hesaplanıyor",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is MarketUiState.Error -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = fc.bearish,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = marketState.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("retry_market_button")
                        ) {
                            Text("Tekrar Dene")
                        }
                    }
                }
            }

            is MarketUiState.Ready -> {
                val allStocks = marketState.allStocks
                val buyCount = allStocks.count { it.isBuyOpportunity }
                val sellCount = allStocks.count { it.isSellOpportunity }
                val shockStocks = allStocks.filter {
                    it.isShockMove(shockThresholdPct) ||
                        it.meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND ||
                        it.meanReversion.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK
                }

                // Clean 3-tab Primary Section Bar (Tümü | Alım Fırsatı | Satım Fırsatı)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionPillTab(
                        label = "Tümü",
                        count = allStocks.size,
                        selected = filterState.selectedSection == RadarSection.ALL,
                        accent = fc.accentCyan,
                        onClick = { onSectionSelect(RadarSection.ALL) },
                        modifier = Modifier.weight(0.85f).testTag("section_all")
                    )
                    SectionPillTab(
                        label = "Alım Fırsatı",
                        count = buyCount,
                        selected = filterState.selectedSection == RadarSection.BUY_OPPORTUNITIES,
                        accent = fc.bullish,
                        onClick = { onSectionSelect(RadarSection.BUY_OPPORTUNITIES) },
                        modifier = Modifier.weight(1.1f).testTag("section_buy")
                    )
                    SectionPillTab(
                        label = "Satım Fırsatı",
                        count = sellCount,
                        selected = filterState.selectedSection == RadarSection.SELL_OPPORTUNITIES,
                        accent = fc.bearish,
                        onClick = { onSectionSelect(RadarSection.SELL_OPPORTUNITIES) },
                        modifier = Modifier.weight(1.1f).testTag("section_sell")
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Search Bar
                    item {
                        OutlinedTextField(
                            value = filterState.searchQuery,
                            onValueChange = onSearchChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .testTag("stock_search_input"),
                            placeholder = {
                                Text("Varant / VİOP hisse ara (THYAO, ASTOR, GARAN...)")
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null)
                            },
                            trailingIcon = {
                                if (filterState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSearchChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Aramayı temizle")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = fc.bullish,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }

                    // Direct 1-Tap Period & Score Sorting Bar (1G, 1H, 1A, 1Y, Puan, Şok)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Sırala:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            SortOption.entries.forEach { option ->
                                val selected = filterState.sortOption == option
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSortSelect(option) },
                                    label = {
                                        Text(
                                            text = option.shortLabel,
                                            fontFamily = MonoFontFamily,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = fc.accentCyanContainer,
                                        selectedLabelColor = fc.accentCyan
                                    ),
                                    modifier = Modifier.testTag("sort_chip_${option.name.lowercase()}")
                                )
                            }
                        }
                    }

                    // Active secondary filter indicators (only shown if user enabled extra menu filters)
                    if (filterState.selectedInstrument != InstrumentFilter.ALL ||
                        filterState.selectedSector != StockSector.ALL ||
                        filterState.onlyFavorites ||
                        filterState.onlyShockMoves
                    ) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (filterState.selectedInstrument != InstrumentFilter.ALL) {
                                    FilterChip(
                                        selected = true,
                                        onClick = { onInstrumentSelect(InstrumentFilter.ALL) },
                                        label = { Text("${filterState.selectedInstrument.label} ✕") }
                                    )
                                }
                                if (filterState.selectedSector != StockSector.ALL) {
                                    FilterChip(
                                        selected = true,
                                        onClick = { onSectorSelect(StockSector.ALL) },
                                        label = { Text("${filterState.selectedSector.label} ✕") }
                                    )
                                }
                                if (filterState.onlyFavorites) {
                                    FilterChip(
                                        selected = true,
                                        onClick = onToggleOnlyFavorites,
                                        label = { Text("Favoriler ✕") }
                                    )
                                }
                                if (filterState.onlyShockMoves) {
                                    FilterChip(
                                        selected = true,
                                        onClick = onToggleOnlyShockMoves,
                                        label = { Text("Ani Şok ✕") }
                                    )
                                }
                            }
                        }
                    }

                    // Compact Live Shock Strip (Only on ALL tab when shock moves exist)
                    if (filterState.selectedSection == RadarSection.ALL && shockStocks.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "⚡ Ani Şok & Ortalamaya Dönüş (${shockStocks.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fc.neutral,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(shockStocks, key = { "shock_${it.info.symbol}" }) { shock ->
                                        val isDrop = shock.changePercent < 0 ||
                                            shock.meanReversion.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND
                                        val borderClr = if (isDrop) fc.accentCyan else fc.bearish
                                        val bgClr = if (isDrop) fc.accentCyanContainer else fc.bearishContainer
                                        val sign = if (shock.changePercent >= 0) "+" else ""
                                        Surface(
                                            onClick = { onStockClick(shock.info.symbol) },
                                            color = bgClr,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, borderClr.copy(alpha = 0.6f))
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = shock.info.symbol,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = "$sign${String.format("%.2f", shock.changePercent)}%",
                                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                                        color = borderClr,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Text(
                                                    text = if (isDrop) {
                                                        "Ort. Dönüş +${String.format("%.1f", abs(shock.meanReversion.reversionPotentialPct))}%"
                                                    } else {
                                                        "Ort. Fark +${String.format("%.1f", shock.meanReversion.distanceFromEma21Pct)}%"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section Explanation Banner for Buy / Sell Opportunities
                    if (filterState.selectedSection != RadarSection.ALL) {
                        item {
                            val isBuy = filterState.selectedSection == RadarSection.BUY_OPPORTUNITIES
                            val bannerClr = if (isBuy) fc.bullish else fc.bearish
                            val bannerBg = if (isBuy) fc.bullishContainer else fc.bearishContainer
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                color = bannerBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, bannerClr.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = if (isBuy) {
                                        "📈 Alım Fırsatı (Call / Uzun): Puanı 65+, güçlü trendli veya -%3.5 ani düşüşle ortalamaya tepki veren kağıtlar."
                                    } else {
                                        "📉 Satım Fırsatı (Put / Kısa): Zayıf trendli (<45 puan) veya ortalamadan aşırı primlenmiş (+%3.5 şok) kağıtlar."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bannerClr,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    if (filteredStocks.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Bu bölümde eşleşen hisse yok",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Diğer sekmeye geçebilir veya arama/ek filtreleri sıfırlayabilirsiniz.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = filteredStocks,
                            key = { it.info.symbol }
                        ) { stock ->
                            WarrantStockCard(
                                stock = stock,
                                isFavorite = stock.info.symbol in favorites,
                                shockThresholdPct = shockThresholdPct,
                                activeSortOption = filterState.sortOption,
                                onToggleFavorite = { onToggleFavorite(stock.info.symbol) },
                                onClick = { onStockClick(stock.info.symbol) },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionPillTab(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(5.dp))
            Surface(
                color = if (selected) accent.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun WarrantStockCard(
    stock: StockAnalysis,
    isFavorite: Boolean,
    shockThresholdPct: Double,
    activeSortOption: SortOption,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val isPositive = stock.changePercent >= 0.0
    val changeColor = if (isPositive) fc.bullish else fc.bearish
    val changeSign = if (isPositive) "+" else ""
    val mr = stock.meanReversion
    val hasShock = stock.isShockMove(shockThresholdPct) ||
        mr.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND ||
        mr.signal == MeanReversionSignal.OVERBOUGHT_SHOCK_PULLBACK

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("stock_card_${stock.info.symbol}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                hasShock -> fc.neutral.copy(alpha = 0.65f)
                stock.isStrongOpportunity -> fc.bullish.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.35f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stock.info.symbol,
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (stock.isStrongOpportunity || hasShock) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Fırsat / Şok sinyali",
                                tint = if (hasShock) fc.neutral else fc.bullish,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = stock.info.companyName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (stock.info.hasWarrant) {
                            SmallTagChip(
                                text = "Varant (${stock.info.activeWarrantCount})",
                                color = fc.accentCyan
                            )
                        }
                        if (stock.info.hasViopFutures) {
                            SmallTagChip(
                                text = "VİOP",
                                color = fc.bullish
                            )
                        }
                    }
                }

                MiniSparklineChart(
                    candles = stock.candles,
                    isPositive = isPositive,
                    modifier = Modifier
                        .weight(0.75f)
                        .height(38.dp)
                        .padding(horizontal = 6.dp)
                )

                Column(
                    modifier = Modifier.weight(0.9f),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = "₺${String.format("%.2f", stock.currentPrice)}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isPositive) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                            contentDescription = null,
                            tint = changeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "$changeSign${String.format("%.2f", stock.changePercent)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                            color = changeColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.testTag("fav_button_${stock.info.symbol}")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (isFavorite) "Favorilerden çıkar" else "Favorilere ekle",
                        tint = if (isFavorite) fc.neutral else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1G / 1H / 1A / 1Y Live Performance Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PeriodPerfCell(
                    label = "1G",
                    valuePct = stock.changePercent,
                    highlighted = activeSortOption == SortOption.DAILY_DESC || activeSortOption == SortOption.DAILY_ASC,
                    modifier = Modifier.weight(1f)
                )
                PeriodPerfCell(
                    label = "1H",
                    valuePct = stock.weeklyChangePct,
                    highlighted = activeSortOption == SortOption.WEEKLY_DESC,
                    modifier = Modifier.weight(1f)
                )
                PeriodPerfCell(
                    label = "1A",
                    valuePct = stock.monthlyChangePct,
                    highlighted = activeSortOption == SortOption.MONTHLY_DESC,
                    modifier = Modifier.weight(1f)
                )
                PeriodPerfCell(
                    label = "1Y",
                    valuePct = stock.yearlyChangePct,
                    highlighted = activeSortOption == SortOption.YEARLY_DESC,
                    modifier = Modifier.weight(1f)
                )
            }

            if (hasShock) {
                Spacer(modifier = Modifier.height(8.dp))
                val isDrop = stock.changePercent < 0 || mr.signal == MeanReversionSignal.OVERSOLD_SHOCK_REBOUND
                val pillFg = if (isDrop) fc.accentCyan else fc.neutral
                val pillBg = if (isDrop) fc.accentCyanContainer else fc.neutralContainer
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isDrop) {
                            "⚡ ANİ DÜŞÜŞ • Ortalamaya (₺${String.format("%.2f", mr.targetMeanPrice)}) dönüş potansiyeli +${String.format("%.1f", abs(mr.reversionPotentialPct))}%"
                        } else {
                            "🔥 ANİ YÜKSELİŞ • Ortalamanın %${String.format("%.1f", mr.distanceFromEma21Pct)} üstünde (Put / Kâr Al)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = pillFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VerdictBadge(
                    verdict = stock.verdict,
                    score = stock.totalScore
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dirText = when (stock.warrantSuitability.recommendedDirection) {
                        WarrantDirection.CALL -> "Alım (Call)"
                        WarrantDirection.PUT -> "Satım (Put)"
                        WarrantDirection.NEUTRAL -> "Nötr"
                    }
                    val dirClr = when (stock.warrantSuitability.recommendedDirection) {
                        WarrantDirection.CALL -> fc.bullish
                        WarrantDirection.PUT -> fc.bearish
                        WarrantDirection.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    MetricChip(label = dirText, color = dirClr)
                    MetricChip(
                        label = "RSI ${String.format("%.0f", stock.indicators.latestRsi14)}",
                        color = when {
                            stock.indicators.latestRsi14 <= 38.0 -> fc.bullish
                            stock.indicators.latestRsi14 >= 70.0 -> fc.bearish
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodPerfCell(
    label: String,
    valuePct: Double?,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val textColor = when {
        valuePct == null -> MaterialTheme.colorScheme.onSurfaceVariant
        valuePct >= 0.0 -> fc.bullish
        else -> fc.bearish
    }
    val formatted = if (valuePct == null) {
        "--"
    } else {
        val sign = if (valuePct >= 0.0) "+" else ""
        "$sign${String.format("%.1f", valuePct)}%"
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) fc.accentCyan.copy(alpha = 0.12f) else Color.Transparent)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) fc.accentCyan else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = formatted,
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            fontWeight = FontWeight.Bold,
            color = textColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SmallTagChip(
    text: String,
    color: Color
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(5.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun MetricChip(
    label: String,
    color: Color
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}
