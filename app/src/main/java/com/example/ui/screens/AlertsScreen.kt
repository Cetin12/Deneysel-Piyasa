package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.domain.model.AlertEvent
import com.example.domain.model.AlertType
import com.example.domain.model.UserSettings
import com.example.domain.util.BistMarketHours
import com.example.notifications.OpportunityNotificationManager
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AlertsScreen(
    settings: UserSettings,
    alertHistory: List<AlertEvent>,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onSendTestAlert: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAlerts: () -> Unit,
    onAlertStockClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val fc = LocalFinanceColors.current
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.forLanguageTag("tr-TR")) }

    var hasPermission by remember {
        mutableStateOf(OpportunityNotificationManager.hasNotificationPermission(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val isMarketOpen = remember { BistMarketHours.isMarketOpen() }
            val sessionLabel = remember { BistMarketHours.statusLabel() }
            val sessionColor = if (isMarketOpen) fc.bullish else fc.neutral
            val sessionBg = if (isMarketOpen) fc.bullishContainer else fc.neutralContainer

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Akıllı Fırsat Bildirimleri",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Sadece BIST seans saatlerinde ve kritik hareketlerde (AI önem filtresiyle) bildirim gönderilir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = sessionBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, sessionColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = sessionColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = sessionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = sessionColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Surface(
                    color = fc.neutralContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, fc.neutral.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsOff,
                                contentDescription = null,
                                tint = fc.neutral
                            )
                            Text(
                                text = "Bildirim İzni Gerekli",
                                style = MaterialTheme.typography.titleMedium,
                                color = fc.neutral
                            )
                        }
                        Text(
                            text = "Ani düşüşlerde (-%4 gibi) ve fırsat alımlarında anında bildirim alabilmek için izin verin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Button(
                            onClick = {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = fc.neutral,
                                contentColor = MaterialTheme.colorScheme.background
                            ),
                            modifier = Modifier.testTag("grant_notification_permission_button")
                        ) {
                            Text("Bildirimlere İzin Ver")
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingSwitchRow(
                        title = "Anlık Bildirimler",
                        subtitle = "Fırsat skoru ve ani hareket alarmlarında bildirim gönder",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onUpdateSettings { it.copy(notificationsEnabled = enabled) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Ani Şok & Ortalamaya Dönüş Alarmı",
                        subtitle = "Sert düşüş (-%4) veya sert yükseliş (+%4) anında ortalamaya dönüş sinyali gönder",
                        checked = settings.shockAlertsEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(shockAlertsEnabled = enabled) }
                        }
                    )

                    Text(
                        text = "Ani Hareket Eşiği (±%${String.format("%.1f", settings.shockThresholdPct)})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(2.5, 3.0, 3.5, 4.0, 5.0).forEach { pct ->
                            FilterChip(
                                selected = settings.shockThresholdPct == pct,
                                onClick = {
                                    onUpdateSettings { it.copy(shockThresholdPct = pct) }
                                },
                                label = { Text("±%${String.format("%.1f", pct)}", fontFamily = MonoFontFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.neutralContainer,
                                    selectedLabelColor = fc.neutral
                                )
                            )
                        }
                    }

                    Text(
                        text = "Minimum Fırsat Puan Eşiği (${settings.minOpportunityScore}/100)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(65, 70, 75, 80, 85).forEach { threshold ->
                            FilterChip(
                                selected = settings.minOpportunityScore == threshold,
                                onClick = {
                                    onUpdateSettings { it.copy(minOpportunityScore = threshold) }
                                },
                                label = { Text("$threshold+", fontFamily = MonoFontFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.bullishContainer,
                                    selectedLabelColor = fc.bullish
                                )
                            )
                        }
                    }

                    Text(
                        text = "Canlı Tarama Hızı",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(5 to "5 sn", 10 to "10 sn", 15 to "15 sn", 30 to "30 sn", 60 to "60 sn", 0 to "Manuel").forEach { (sec, label) ->
                            FilterChip(
                                selected = settings.autoPollSeconds == sec,
                                onClick = {
                                    onUpdateSettings { it.copy(autoPollSeconds = sec) }
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.accentCyanContainer,
                                    selectedLabelColor = fc.accentCyan
                                )
                            )
                        }
                    }

                    SettingSwitchRow(
                        title = "Sadece BIST Seans Saatlerinde",
                        subtitle = "Hafta içi 10:00–18:10 TRT dışında (gece / hafta sonu / tatil) bildirim göndermez",
                        checked = settings.onlyDuringMarketHours,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(onlyDuringMarketHours = enabled) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Yapay Zeka (AI) Önem Filtresi",
                        subtitle = "Sıradan hareketleri eler; yalnızca yüksek hacimli ve kritik gelişmeleri onaylar",
                        checked = settings.aiFilterEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(aiFilterEnabled = enabled) }
                        }
                    )

                    Text(
                        text = "Tek Taramada Maksimum Bildirim (${settings.maxAlertsPerCycle})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1, 2, 3).forEach { count ->
                            FilterChip(
                                selected = settings.maxAlertsPerCycle == count,
                                onClick = {
                                    onUpdateSettings { it.copy(maxAlertsPerCycle = count) }
                                },
                                label = { Text("Maks. $count", fontFamily = MonoFontFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = fc.accentCyanContainer,
                                    selectedLabelColor = fc.accentCyan
                                )
                            )
                        }
                    }

                    SettingSwitchRow(
                        title = "Arka Plan Fırsat Taraması (15 dk)",
                        subtitle = "Uygulama kapalıyken sadece seans açıksa BIST hisselerini tarar",
                        checked = settings.backgroundAlertsEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(backgroundAlertsEnabled = enabled) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Sadece Favori Hisseler",
                        subtitle = "Yalnızca yıldızladığınız hisseler için bildirim al",
                        checked = settings.onlyFavoritesAlerts,
                        onCheckedChange = { onlyFav ->
                            onUpdateSettings { it.copy(onlyFavoritesAlerts = onlyFav) }
                        }
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp)
                            )
                            Text(
                                text = "Veri kaynakları: Ücretsiz TradingView + Bigpara + Yahoo Finance (~15 dk borsa gecikmeli). Aynı hisse için 2 saat soğuma süresi uygulanır (%2+ ek şok olmadıkça tekrar bildirmez).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSendTestAlert()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_notification_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = fc.bullish
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("En Sert Hareket / Fırsat İçin Test Bildirimi Gönder")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Bildirim Geçmişi (${alertHistory.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (alertHistory.isNotEmpty()) {
                    Row {
                        IconButton(onClick = onMarkAllRead) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = "Tümünü okundu işaretle",
                                tint = fc.accentCyan
                            )
                        }
                        IconButton(onClick = onClearAlerts) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Bildirim geçmişini temizle",
                                tint = fc.bearish
                            )
                        }
                    }
                }
            }
        }

        if (alertHistory.isEmpty()) {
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
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = fc.bullish,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Henüz tetiklenen bildirim yok",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Puan eşiği (${settings.minOpportunityScore}+) veya ani şok (±%${String.format("%.1f", settings.shockThresholdPct)}) aşıldığında burada listelenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(alertHistory, key = { it.id }) { alert ->
                val isPos = alert.changePercent >= 0
                val changeColor = if (isPos) fc.bullish else fc.bearish
                val sign = if (isPos) "+" else ""
                val badgeColors = when (alert.alertType) {
                    AlertType.SHOCK_DROP_REVERSION -> fc.accentCyan to fc.accentCyanContainer
                    AlertType.SHOCK_SURGE_REVERSION -> fc.neutral to fc.neutralContainer
                    AlertType.OPPORTUNITY_SCORE -> fc.bullish to fc.bullishContainer
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onAlertStockClick(alert.symbol) },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (!alert.isRead) badgeColors.first.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                    text = alert.symbol,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    color = badgeColors.second,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = alert.verdictLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                        color = badgeColors.first,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (alert.isAiVerified) {
                                    Surface(
                                        color = fc.accentCyanContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = "Yapay zeka onaylı",
                                                tint = fc.accentCyan,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = "AI",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                                color = fc.accentCyan
                                            )
                                        }
                                    }
                                }
                            }
                            Text(
                                text = "₺${String.format("%.2f", alert.price)} ($sign${String.format("%.2f", alert.changePercent)}%)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                color = changeColor
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = alert.triggerReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = dateFmt.format(Date(alert.timestampMillis)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
