package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.AiCommentState
import com.example.domain.model.RiskTolerance
import com.example.domain.model.StockAnalysis
import com.example.ui.MarketUiState
import com.example.ui.components.AiCommentaryCard
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun AiMarketScreen(
    marketState: MarketUiState,
    aiState: AiCommentState,
    allocationAiState: AiCommentState,
    onGenerateOverview: (String?) -> Unit,
    onGenerateAllocation: (Double, RiskTolerance) -> Unit,
    onStockClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var budgetInput by remember { mutableStateOf("15000") }
    var selectedRisk by remember { mutableStateOf(RiskTolerance.MODERATE) }
    var customQuestion by remember { mutableStateOf("") }

    val stocks: List<StockAnalysis> = (marketState as? MarketUiState.Ready)?.allStocks.orEmpty()
    val topOpportunities = stocks.filter { it.totalScore >= 70 }.take(6)

    val quickPrompts = listOf(
        "En net alım (Call) ve satım (Put) fırsatları?",
        "VİOP pay vadeli için öne çıkan hisseler?",
        "Ani düşüşle ortalamaya dönecek kağıtlar?",
        "Haftalık ve aylık en güçlü trendler?"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(18.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_radar_hero_1797608398461),
                contentDescription = "Yapay zeka varant ve VİOP karar motoru görseli",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.35f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = fc.bullish,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "YAPAY ZEKA KARAR & DAĞITIM MOTORU",
                        style = MaterialTheme.typography.labelSmall,
                        color = fc.bullish
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "AI Bütçe Dağıt & Piyasa Yorumu",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${stocks.size} Varant & VİOP hissesinin canlı verileriyle deneysel strateji",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Clean 2-tab mode switch
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = fc.bullish,
            modifier = Modifier.clip(RoundedCornerShape(12.dp))
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Bütçe Dağıt (AI)") },
                modifier = Modifier.testTag("ai_tab_allocation")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Piyasa Yorumu") },
                modifier = Modifier.testTag("ai_tab_overview")
            )
        }

        if (selectedTab == 0) {
            // AI Capital Allocator Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, fc.bullish.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = fc.bullish
                        )
                        Text(
                            text = "Sermaye & Risk Profili Seçimi",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { raw ->
                            budgetInput = raw.filter { it.isDigit() }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("budget_tl_input"),
                        label = { Text("Dağıtılacak Toplam Bütçe (TL)") },
                        prefix = { Text("₺ ", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = fc.bullish,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("5000" to "5.000 ₺", "15000" to "15.000 ₺", "50000" to "50.000 ₺", "100000" to "100.000 ₺").forEach { (raw, label) ->
                            FilterChip(
                                selected = budgetInput == raw,
                                onClick = { budgetInput = raw },
                                label = { Text(label, fontFamily = MonoFontFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.bullishContainer,
                                    selectedLabelColor = fc.bullish
                                )
                            )
                        }
                    }

                    Text(
                        text = "Karar / Risk Düzeyi",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RiskTolerance.entries.forEach { risk ->
                            val isSelected = selectedRisk == risk
                            val riskColor = when (risk) {
                                RiskTolerance.CONSERVATIVE -> fc.accentCyan
                                RiskTolerance.MODERATE -> fc.neutral
                                RiskTolerance.AGGRESSIVE -> fc.bearish
                            }
                            Surface(
                                onClick = { selectedRisk = risk },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("risk_tier_${risk.name.lowercase()}"),
                                color = if (isSelected) riskColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) riskColor else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = risk.shortLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) riskColor else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = selectedRisk.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val parsedBudget = budgetInput.toDoubleOrNull() ?: 0.0
                    Button(
                        onClick = { onGenerateAllocation(parsedBudget, selectedRisk) },
                        enabled = parsedBudget > 0.0 && allocationAiState !is AiCommentState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_allocation_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = fc.bullish,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (allocationAiState is AiCommentState.Loading) {
                                "Canlı Piyasa Analiz Ediliyor..."
                            } else {
                                "Bütçeyi Parça Parça Dağıt"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            AiCommentaryCard(
                state = allocationAiState,
                title = "AI Sermaye Dağıtım & Karar Planı",
                onGenerateClick = {
                    val amt = budgetInput.toDoubleOrNull() ?: 15000.0
                    onGenerateAllocation(amt, selectedRisk)
                },
                modifier = Modifier.testTag("ai_allocation_card")
            )
        } else {
            if (topOpportunities.isNotEmpty()) {
                Text(
                    text = "Öne Çıkan Yüksek Skorlu Hisseler",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topOpportunities.forEach { stock ->
                        Surface(
                            onClick = { onStockClick(stock.info.symbol) },
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, fc.bullish.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = stock.info.symbol,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Skor ${stock.totalScore} • ₺${String.format("%.2f", stock.currentPrice)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = fc.bullish
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Hızlı Piyasa Soruları",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { q ->
                    AssistChip(
                        onClick = { onGenerateOverview(q) },
                        label = { Text(q) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }

            OutlinedTextField(
                value = customQuestion,
                onValueChange = { customQuestion = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_custom_question_input"),
                placeholder = { Text("Canlı veriler hakkında soru sor (ör. THYAO Call varantı?)") },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (customQuestion.isNotBlank()) {
                                onGenerateOverview(customQuestion.trim())
                            }
                        },
                        enabled = customQuestion.isNotBlank() && aiState !is AiCommentState.Loading,
                        modifier = Modifier.testTag("ai_send_question_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Soruyu gönder",
                            tint = fc.accentCyan
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = fc.accentCyan,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )

            AiCommentaryCard(
                state = aiState,
                title = "Genel BIST Varant & VİOP Stratejisi",
                onGenerateClick = { onGenerateOverview(null) },
                modifier = Modifier.testTag("ai_overview_card")
            )
        }

        Text(
            text = "Deneysel karar destek ve teknik analiz simülasyonudur; doğrudan emir iletimi veya resmi yatırım danışmanlığı hizmeti sunmaz.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 16.dp)
        )
    }
}
