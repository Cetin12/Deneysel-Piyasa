package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.Candle
import com.example.domain.model.EquityPoint
import com.example.domain.model.TechnicalIndicators
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun MiniSparklineChart(
    candles: List<Candle>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val strokeColor = if (isPositive) financeColors.bullish else financeColors.bearish

    Canvas(modifier = modifier) {
        val pts = candles.takeLast(24).map { it.close }
        if (pts.size < 2) return@Canvas
        val minVal = pts.minOrNull() ?: return@Canvas
        val maxVal = pts.maxOrNull() ?: return@Canvas
        val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0

        val path = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, value ->
            val x = (idx.toFloat() / (pts.size - 1)) * size.width
            val y = size.height - (((value - minVal) / span).toFloat() * (size.height * 0.85f) + size.height * 0.08f)
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun EquityCurveChart(
    points: List<EquityPoint>,
    initialCapitalTl: Double,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val latestEquity = points.lastOrNull()?.totalEquityTl ?: initialCapitalTl
    val isProfit = latestEquity >= initialCapitalTl
    val lineColor = if (isProfit) financeColors.bullish else financeColors.bearish

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        if (points.size < 2) return@Canvas
        val vals = points.map { it.totalEquityTl } + initialCapitalTl
        val rawMin = vals.minOrNull() ?: return@Canvas
        val rawMax = vals.maxOrNull() ?: return@Canvas
        val pad = ((rawMax - rawMin) * 0.12).coerceAtLeast(10.0)
        val minV = rawMin - pad
        val maxV = rawMax + pad
        val span = (maxV - minV).coerceAtLeast(1.0)

        fun yFor(v: Double): Float = size.height - (((v - minV) / span).toFloat() * size.height)

        val baseY = yFor(initialCapitalTl)
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        drawLine(
            color = Color.White.copy(alpha = 0.25f),
            start = Offset(0f, baseY),
            end = Offset(size.width, baseY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = dash
        )

        val path = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, pt ->
            val x = (idx.toFloat() / (points.size - 1)) * size.width
            val y = yFor(pt.totalEquityTl)
            if (idx == 0) {
                path.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun ScoreArcGauge(
    score: Int,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val animatedSweep by animateFloatAsState(
        targetValue = (score.coerceIn(0, 100) / 100f) * 240f,
        animationSpec = tween(durationMillis = 700),
        label = "scoreGauge"
    )
    val gaugeColor = when {
        score >= 80 -> financeColors.bullish
        score >= 65 -> financeColors.accentCyan
        score >= 45 -> financeColors.neutral
        else -> financeColors.bearish
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Box(
        modifier = modifier.size(116.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            val strokeWidth = 10.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = gaugeColor,
                startAngle = 150f,
                sweepAngle = animatedSweep,
                useCenter = false,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = gaugeColor
                )
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun InteractivePriceChart(
    candles: List<Candle>,
    indicators: TechnicalIndicators,
    isCandlestick: Boolean,
    showEma: Boolean,
    showBollinger: Boolean,
    showSupportResistance: Boolean,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val visibleCount = min(candles.size, 80)
    val visibleCandles = remember(candles, visibleCount) { candles.takeLast(visibleCount) }
    val ema9Slice = remember(indicators, visibleCount) { indicators.ema9Series.takeLast(visibleCount) }
    val ema21Slice = remember(indicators, visibleCount) { indicators.ema21Series.takeLast(visibleCount) }
    val bbUpperSlice = remember(indicators, visibleCount) { indicators.bollingerUpperSeries.takeLast(visibleCount) }
    val bbLowerSlice = remember(indicators, visibleCount) { indicators.bollingerLowerSeries.takeLast(visibleCount) }

    var selectedIndex by remember(candles) { mutableStateOf<Int?>(null) }

    val selectedCandle = selectedIndex?.let { visibleCandles.getOrNull(it) } ?: visibleCandles.lastOrNull()
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("tr-TR")) }

    Column(modifier = modifier) {
        if (selectedCandle != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateFmt.format(Date(selectedCandle.timestampSec * 1000L)),
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor
                )
                Text(
                    text = "A:${f2(selectedCandle.open)} Y:${f2(selectedCandle.high)} D:${f2(selectedCandle.low)} K:${f2(selectedCandle.close)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(visibleCandles) {
                        detectTapGestures { offset ->
                            if (visibleCandles.isNotEmpty() && size.width > 0) {
                                val idx = ((offset.x / size.width) * (visibleCandles.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, visibleCandles.lastIndex)
                                selectedIndex = idx
                            }
                        }
                    }
                    .pointerInput(visibleCandles) {
                        detectDragGestures(
                            onDragEnd = { selectedIndex = null },
                            onDragCancel = { selectedIndex = null }
                        ) { change, _ ->
                            change.consume()
                            if (visibleCandles.isNotEmpty() && size.width > 0) {
                                val idx = ((change.position.x / size.width) * (visibleCandles.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, visibleCandles.lastIndex)
                                selectedIndex = idx
                            }
                        }
                    }
            ) {
                if (visibleCandles.size < 2) return@Canvas

                val allValues = buildList {
                    visibleCandles.forEach {
                        add(it.high)
                        add(it.low)
                    }
                    if (showBollinger) {
                        bbUpperSlice.filterNotNull().forEach { add(it) }
                        bbLowerSlice.filterNotNull().forEach { add(it) }
                    }
                }
                val rawMin = allValues.minOrNull() ?: return@Canvas
                val rawMax = allValues.maxOrNull() ?: return@Canvas
                val pad = ((rawMax - rawMin) * 0.08).coerceAtLeast(0.05)
                val minP = rawMin - pad
                val maxP = rawMax + pad
                val span = (maxP - minP).coerceAtLeast(0.01)

                fun yFor(price: Double): Float =
                    size.height - (((price - minP) / span).toFloat() * size.height)

                fun xFor(index: Int): Float =
                    (index.toFloat() / (visibleCandles.size - 1)) * size.width

                // Horizontal grid lines
                for (g in 1..3) {
                    val gy = size.height * (g / 4f)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, gy),
                        end = Offset(size.width, gy),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Support & Resistance dashed lines
                if (showSupportResistance) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    val s1y = yFor(indicators.support1)
                    val r1y = yFor(indicators.resistance1)
                    if (s1y in 0f..size.height) {
                        drawLine(
                            color = financeColors.bullish.copy(alpha = 0.55f),
                            start = Offset(0f, s1y),
                            end = Offset(size.width, s1y),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                    if (r1y in 0f..size.height) {
                        drawLine(
                            color = financeColors.bearish.copy(alpha = 0.55f),
                            start = Offset(0f, r1y),
                            end = Offset(size.width, r1y),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = dash
                        )
                    }
                }

                // Bollinger Bands
                if (showBollinger) {
                    val upperPath = Path()
                    val lowerPath = Path()
                    var startedU = false
                    var startedL = false
                    visibleCandles.indices.forEach { i ->
                        val x = xFor(i)
                        bbUpperSlice.getOrNull(i)?.let { u ->
                            val y = yFor(u)
                            if (!startedU) { upperPath.moveTo(x, y); startedU = true } else upperPath.lineTo(x, y)
                        }
                        bbLowerSlice.getOrNull(i)?.let { l ->
                            val y = yFor(l)
                            if (!startedL) { lowerPath.moveTo(x, y); startedL = true } else lowerPath.lineTo(x, y)
                        }
                    }
                    drawPath(upperPath, financeColors.accentCyan.copy(alpha = 0.45f), style = Stroke(1.2.dp.toPx()))
                    drawPath(lowerPath, financeColors.accentCyan.copy(alpha = 0.45f), style = Stroke(1.2.dp.toPx()))
                }

                // Price series: Candlestick vs Area
                if (isCandlestick) {
                    val slotWidth = size.width / visibleCandles.size
                    val bodyWidth = (slotWidth * 0.58f).coerceIn(2.dp.toPx(), 10.dp.toPx())
                    visibleCandles.forEachIndexed { i, candle ->
                        val cx = xFor(i)
                        val isBull = candle.close >= candle.open
                        val color = if (isBull) financeColors.bullish else financeColors.bearish
                        val yHigh = yFor(candle.high)
                        val yLow = yFor(candle.low)
                        val yOpen = yFor(candle.open)
                        val yClose = yFor(candle.close)

                        drawLine(
                            color = color,
                            start = Offset(cx, yHigh),
                            end = Offset(cx, yLow),
                            strokeWidth = 1.3.dp.toPx()
                        )
                        val top = min(yOpen, yClose)
                        val bodyH = max(abs(yClose - yOpen), 2.dp.toPx())
                        drawRect(
                            color = color,
                            topLeft = Offset(cx - bodyWidth / 2f, top),
                            size = Size(bodyWidth, bodyH)
                        )
                    }
                } else {
                    val linePath = Path()
                    val fillPath = Path()
                    val isBullTrend = visibleCandles.last().close >= visibleCandles.first().close
                    val lineColor = if (isBullTrend) financeColors.bullish else financeColors.bearish
                    visibleCandles.forEachIndexed { i, c ->
                        val x = xFor(i)
                        val y = yFor(c.close)
                        if (i == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // EMA 9 and EMA 21 overlays
                if (showEma) {
                    val ema9Path = Path()
                    val ema21Path = Path()
                    var s9 = false
                    var s21 = false
                    visibleCandles.indices.forEach { i ->
                        val x = xFor(i)
                        ema9Slice.getOrNull(i)?.let { v ->
                            val y = yFor(v)
                            if (!s9) { ema9Path.moveTo(x, y); s9 = true } else ema9Path.lineTo(x, y)
                        }
                        ema21Slice.getOrNull(i)?.let { v ->
                            val y = yFor(v)
                            if (!s21) { ema21Path.moveTo(x, y); s21 = true } else ema21Path.lineTo(x, y)
                        }
                    }
                    drawPath(ema9Path, financeColors.neutral, style = Stroke(1.5.dp.toPx()))
                    drawPath(ema21Path, financeColors.accentCyan, style = Stroke(1.6.dp.toPx()))
                }

                // Active touch crosshair
                selectedIndex?.let { idx ->
                    val candle = visibleCandles.getOrNull(idx) ?: return@let
                    val cx = xFor(idx)
                    val cy = yFor(candle.close)
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.6f),
                        start = Offset(cx, 0f),
                        end = Offset(cx, size.height),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.45f),
                        start = Offset(0f, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}

@Composable
fun VolumeBarChart(
    candles: List<Candle>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val visible = remember(candles) { candles.takeLast(80) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (visible.isEmpty()) return@Canvas
        val maxVol = visible.maxOf { it.volume }.coerceAtLeast(1L).toFloat()
        val barW = (size.width / visible.size) * 0.62f
        visible.forEachIndexed { i, c ->
            val x = (i.toFloat() / max(1, visible.size - 1)) * size.width
            val h = ((c.volume.toFloat() / maxVol) * size.height).coerceAtLeast(2.dp.toPx())
            val color = if (c.close >= c.open) financeColors.bullish.copy(alpha = 0.65f) else financeColors.bearish.copy(alpha = 0.65f)
            drawRect(
                color = color,
                topLeft = Offset(x - barW / 2f, size.height - h),
                size = Size(barW, h)
            )
        }
    }
}

@Composable
fun RsiIndicatorChart(
    rsiSeries: List<Double?>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val visible = remember(rsiSeries) { rsiSeries.takeLast(80) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        if (visible.size < 2) return@Canvas
        fun yForRsi(v: Double): Float = size.height - ((v.coerceIn(0.0, 100.0) / 100.0).toFloat() * size.height)

        val y70 = yForRsi(70.0)
        val y30 = yForRsi(30.0)
        drawRect(
            color = financeColors.accentCyan.copy(alpha = 0.08f),
            topLeft = Offset(0f, y70),
            size = Size(size.width, y30 - y70)
        )
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        drawLine(financeColors.bearish.copy(alpha = 0.55f), Offset(0f, y70), Offset(size.width, y70), 1.dp.toPx(), pathEffect = dash)
        drawLine(financeColors.bullish.copy(alpha = 0.55f), Offset(0f, y30), Offset(size.width, y30), 1.dp.toPx(), pathEffect = dash)

        val path = Path()
        var started = false
        visible.forEachIndexed { i, v ->
            if (v != null) {
                val x = (i.toFloat() / max(1, visible.size - 1)) * size.width
                val y = yForRsi(v)
                if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
            }
        }
        drawPath(path, financeColors.accentCyan, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun MacdIndicatorChart(
    macdLine: List<Double?>,
    signalLine: List<Double?>,
    histogram: List<Double?>,
    modifier: Modifier = Modifier
) {
    val financeColors = LocalFinanceColors.current
    val mVis = remember(macdLine) { macdLine.takeLast(80) }
    val sVis = remember(signalLine) { signalLine.takeLast(80) }
    val hVis = remember(histogram) { histogram.takeLast(80) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        val all = (mVis + sVis + hVis).filterNotNull()
        if (all.size < 2) return@Canvas
        val maxAbs = all.maxOf { abs(it) }.coerceAtLeast(0.01)
        val midY = size.height / 2f

        fun yFor(v: Double): Float = midY - ((v / maxAbs).toFloat() * (size.height * 0.44f))
        fun xFor(i: Int): Float = (i.toFloat() / max(1, mVis.size - 1)) * size.width

        drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, midY), Offset(size.width, midY), 1.dp.toPx())

        val barW = (size.width / max(1, hVis.size)) * 0.55f
        hVis.forEachIndexed { i, h ->
            if (h != null) {
                val x = xFor(i)
                val y = yFor(h)
                val top = min(y, midY)
                val height = abs(y - midY).coerceAtLeast(1.dp.toPx())
                drawRect(
                    color = if (h >= 0) financeColors.bullish.copy(alpha = 0.65f) else financeColors.bearish.copy(alpha = 0.65f),
                    topLeft = Offset(x - barW / 2f, top),
                    size = Size(barW, height)
                )
            }
        }

        val mPath = Path()
        val sPath = Path()
        var sm = false
        var ss = false
        mVis.indices.forEach { i ->
            val x = xFor(i)
            mVis[i]?.let { v ->
                val y = yFor(v)
                if (!sm) { mPath.moveTo(x, y); sm = true } else mPath.lineTo(x, y)
            }
            sVis[i]?.let { v ->
                val y = yFor(v)
                if (!ss) { sPath.moveTo(x, y); ss = true } else sPath.lineTo(x, y)
            }
        }
        drawPath(mPath, financeColors.accentCyan, style = Stroke(1.6.dp.toPx()))
        drawPath(sPath, financeColors.neutral, style = Stroke(1.4.dp.toPx()))
    }
}

private fun f2(value: Double): String = String.format("%.2f", value)
