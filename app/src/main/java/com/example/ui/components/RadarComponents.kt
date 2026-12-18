package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiCommentState
import com.example.domain.model.BuyabilityVerdict
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun verdictColors(verdict: BuyabilityVerdict): Pair<Color, Color> {
    val fc = LocalFinanceColors.current
    return when (verdict) {
        BuyabilityVerdict.STRONG_BUY -> fc.bullish to fc.bullishContainer
        BuyabilityVerdict.BUYABLE -> fc.accentCyan to fc.accentCyanContainer
        BuyabilityVerdict.WAIT -> fc.neutral to fc.neutralContainer
        BuyabilityVerdict.AVOID -> fc.bearish to fc.bearishContainer
    }
}

@Composable
fun VerdictBadge(
    verdict: BuyabilityVerdict,
    score: Int,
    modifier: Modifier = Modifier
) {
    val (fg, bg) = verdictColors(verdict)
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Text(
                text = "$score • ${verdict.shortLabel}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = fg
            )
        }
    }
}

@Composable
fun ScoreFactorBar(
    label: String,
    points: Int,
    maxPoints: Int,
    detail: String,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    val ratio = (points.toFloat() / maxPoints.coerceAtLeast(1)).coerceIn(0f, 1f)
    val barColor = when {
        ratio >= 0.75f -> fc.bullish
        ratio >= 0.50f -> fc.accentCyan
        ratio >= 0.35f -> fc.neutral
        else -> fc.bearish
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$points / $maxPoints",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = barColor,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun AiCommentaryCard(
    state: AiCommentState,
    title: String,
    onGenerateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fc = LocalFinanceColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, fc.accentCyan.copy(alpha = 0.32f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = fc.accentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = onGenerateClick,
                    enabled = state !is AiCommentState.Loading
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state is AiCommentState.Idle) "Yorumla" else "Yenile",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (state) {
                is AiCommentState.Idle -> {
                    Text(
                        text = "Canlı teknik veriler ve varant parametreleri üzerinden yapay zeka destekli anlık piyasa yorumu oluşturmak için dokunun.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is AiCommentState.Loading -> {
                    Row(
                        modifier = Modifier.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = fc.accentCyan
                        )
                        Text(
                            text = "Canlı veriler analiz ediliyor...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = fc.accentCyan
                        )
                    }
                }
                is AiCommentState.Streaming -> {
                    FormattedAiText(text = state.text)
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = fc.accentCyan
                    )
                }
                is AiCommentState.Success -> {
                    FormattedAiText(text = state.text)
                }
                is AiCommentState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(fc.bearishContainer)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = fc.bearish
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = fc.bearish
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FormattedAiText(text: String) {
    val primary = MaterialTheme.colorScheme.onSurface
    val accent = LocalFinanceColors.current.accentCyan
    val lines = text.lines()

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
            } else if (trimmed.startsWith("#")) {
                val heading = trimmed.trimStart('#', ' ')
                Text(
                    text = heading.replace("**", ""),
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            } else {
                val annotated = buildAnnotatedString {
                    var idx = 0
                    while (idx < trimmed.length) {
                        val startBold = trimmed.indexOf("**", idx)
                        if (startBold == -1) {
                            append(trimmed.substring(idx))
                            break
                        }
                        if (startBold > idx) {
                            append(trimmed.substring(idx, startBold))
                        }
                        val endBold = trimmed.indexOf("**", startBold + 2)
                        if (endBold == -1) {
                            append(trimmed.substring(startBold))
                            break
                        }
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primary)) {
                            append(trimmed.substring(startBold + 2, endBold))
                        }
                        idx = endBold + 2
                    }
                }
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                )
            }
        }
    }
}
