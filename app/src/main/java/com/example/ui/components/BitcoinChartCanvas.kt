package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.PriceAlertEntity
import com.example.domain.AlertDirection
import com.example.domain.Candle
import com.example.domain.ChartMode
import com.example.domain.PriceFormatter
import com.example.domain.Timeframe
import com.example.ui.theme.LocalMarketColors
import kotlin.math.roundToInt

/**
 * Interactive native Canvas financial chart reproducing the Stitch AMOLED candlestick & area-line
 * aesthetic with pinch zoom, horizontal pan (preserved across live ticks), active alert overlays,
 * subtle volume histogram, pulsing live price beacon, and tap precision OHLC crosshair.
 */
@Composable
fun BitcoinChartCanvas(
    candles: List<Candle>,
    currentPrice: Double?,
    chartMode: ChartMode,
    timeframe: Timeframe,
    activeAlerts: List<PriceAlertEntity>,
    onCreateAlertAtPrice: (Double) -> Unit,
    modifier: Modifier = Modifier,
    showVolume: Boolean = true
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val marketColors = LocalMarketColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val crosshairColor = MaterialTheme.colorScheme.outline
    val surfaceColor = MaterialTheme.colorScheme.surface
    val btcOrange = marketColors.btcAccent
    val onBtcOrange = marketColors.onBtcAccent
    val bullColor = marketColors.bull
    val bearColor = marketColors.bear

    val livePulseTransition = rememberInfiniteTransition(label = "live_chart_beacon")
    val liveBeaconScale by livePulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beacon_scale"
    )

    val rawLivePrice = currentPrice ?: candles.lastOrNull()?.close ?: 0.0
    val animatedLivePrice by animateFloatAsState(
        targetValue = rawLivePrice.toFloat(),
        animationSpec = tween(durationMillis = 180),
        label = "animated_live_price"
    )

    val monoTypeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.spline_sans_mono) }.getOrNull()
            ?: Typeface.MONOSPACE
    }

    // Preserve user zoom & pan across live WebSocket updates
    var visibleCountFloat by remember(timeframe) { mutableFloatStateOf(28f) }
    var panOffsetFloat by remember(timeframe) { mutableFloatStateOf(0f) } // candles from latest right edge
    var selectedVisibleIndex by remember(timeframe) { mutableStateOf<Int?>(null) }
    var selectedTouchPrice by remember(timeframe) { mutableStateOf<Double?>(null) }

    val total = candles.size
    val minVisible = 10f.coerceAtMost(total.coerceAtLeast(1).toFloat())
    val maxVisible = total.coerceAtLeast(10).toFloat()
    val visibleCount = visibleCountFloat.roundToInt().coerceIn(minVisible.roundToInt().coerceAtLeast(1), total.coerceAtLeast(1))
    val maxPan = (total - visibleCount).coerceAtLeast(0).toFloat()
    val panOffset = panOffsetFloat.coerceIn(0f, maxPan).roundToInt()
    val endIndex = (total - panOffset).coerceIn(0, total)
    val startIndex = (endIndex - visibleCount).coerceIn(0, endIndex)
    val visibleCandles = remember(candles, startIndex, endIndex) {
        if (candles.isEmpty()) emptyList() else candles.subList(startIndex, endIndex)
    }

    val yAxisWidthPx = with(density) { 64.dp.toPx() }
    val topPadPx = with(density) { 14.dp.toPx() }
    val bottomAxisHeightPx = with(density) { 24.dp.toPx() }
    val labelTextSizePx = with(density) { 10.sp.toPx() }

    val yLabelPaint = remember(labelColor, monoTypeface, labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor.toArgb()
            textSize = labelTextSizePx
            typeface = monoTypeface
            textAlign = Paint.Align.LEFT
        }
    }
    val xLabelPaint = remember(labelColor, monoTypeface, labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor.toArgb()
            textSize = labelTextSizePx
            typeface = monoTypeface
        }
    }
    val badgeTextPaint = remember(onBtcOrange, monoTypeface, labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = onBtcOrange.toArgb()
            textSize = labelTextSizePx
            typeface = Typeface.create(monoTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val alertTextPaint = remember(surfaceColor, monoTypeface, labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.White.toArgb()
            textSize = labelTextSizePx * 0.92f
            typeface = Typeface.create(monoTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    // Calculate visible Y range including current price (and nearby active alerts)
    val (minPrice, maxPrice) = remember(visibleCandles, currentPrice, activeAlerts) {
        if (visibleCandles.isEmpty()) {
            0.0 to 1.0
        } else {
            var low = visibleCandles.minOf { it.low }
            var high = visibleCandles.maxOf { it.high }
            if (currentPrice != null && currentPrice.isFinite()) {
                low = minOf(low, currentPrice)
                high = maxOf(high, currentPrice)
            }
            val baseSpan = (high - low).coerceAtLeast(high * 0.002).coerceAtLeast(1.0)
            // Expand slightly to include alerts within 60% of the visible span so users see nearby targets
            activeAlerts.forEach { alert ->
                val target = alert.targetPrice.toDoubleOrNull() ?: return@forEach
                if (target in (low - baseSpan * 0.6)..(high + baseSpan * 0.6)) {
                    low = minOf(low, target)
                    high = maxOf(high, target)
                }
            }
            val pad = (high - low).coerceAtLeast(1.0) * 0.12
            (low - pad) to (high + pad)
        }
    }

    val inspectedCandle = selectedVisibleIndex?.let { idx ->
        visibleCandles.getOrNull(idx)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Precision OHLC readout overlay bar when user taps a point on the chart
        if (inspectedCandle != null) {
            val isBull = inspectedCandle.close >= inspectedCandle.open
            val tone = if (isBull) marketColors.bullText else marketColors.bearText
            val quickPrice = selectedTouchPrice ?: inspectedCandle.close
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = PriceFormatter.formatDateTime(inspectedCandle.openTimeMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "A ${PriceFormatter.formatCompactPrice(inspectedCandle.open)}  " +
                                "M ${PriceFormatter.formatCompactPrice(inspectedCandle.high)}  " +
                                "m ${PriceFormatter.formatCompactPrice(inspectedCandle.low)}  " +
                                "C ${PriceFormatter.formatCompactPrice(inspectedCandle.close)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tone,
                            maxLines = 1
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, btcOrange.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .testTag("chart_quick_alert_chip")
                            .clickable {
                                onCreateAlertAtPrice(quickPrice)
                                selectedVisibleIndex = null
                                selectedTouchPrice = null
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddAlert,
                                contentDescription = null,
                                tint = btcOrange,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.chart_quick_alert_at,
                                    "$${PriceFormatter.formatCompactPrice(quickPrice)}"
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.settings_test_banner_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable {
                                selectedVisibleIndex = null
                                selectedTouchPrice = null
                            }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("bitcoin_interactive_chart")
                    .pointerInput(visibleCandles.size, minPrice, maxPrice) {
                        detectTapGestures { offset ->
                            val plotW = (size.width - yAxisWidthPx).coerceAtLeast(1f)
                            val plotH = (size.height - topPadPx - bottomAxisHeightPx).coerceAtLeast(1f)
                            if (offset.x in 0f..plotW && visibleCandles.isNotEmpty()) {
                                val step = plotW / visibleCandles.size.toFloat()
                                val idx = (offset.x / step).toInt().coerceIn(0, visibleCandles.lastIndex)
                                val clampedY = offset.y.coerceIn(topPadPx, topPadPx + plotH)
                                val ratio = 1.0 - ((clampedY - topPadPx) / plotH)
                                val tappedPrice = minPrice + ratio * (maxPrice - minPrice)
                                if (selectedVisibleIndex == idx) {
                                    selectedVisibleIndex = null
                                    selectedTouchPrice = null
                                } else {
                                    selectedVisibleIndex = idx
                                    selectedTouchPrice = tappedPrice
                                }
                            } else {
                                selectedVisibleIndex = null
                                selectedTouchPrice = null
                            }
                        }
                    }
                    .pointerInput(total) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (total <= 2) return@detectTransformGestures
                            val plotW = (size.width - yAxisWidthPx).coerceAtLeast(1f)
                            if (zoom != 1f) {
                                visibleCountFloat = (visibleCountFloat / zoom).coerceIn(minVisible, maxVisible)
                            }
                            if (pan.x != 0f) {
                                val candlesPerPx = visibleCountFloat / plotW
                                panOffsetFloat = (panOffsetFloat + pan.x * candlesPerPx)
                                    .coerceIn(0f, (total - visibleCountFloat.roundToInt()).coerceAtLeast(0).toFloat())
                            }
                        }
                    }
            ) {
                if (visibleCandles.isEmpty()) return@Canvas

                val plotWidth = (size.width - yAxisWidthPx).coerceAtLeast(1f)
                val plotTop = topPadPx
                val plotBottom = (size.height - bottomAxisHeightPx).coerceAtLeast(plotTop + 1f)
                val plotHeight = plotBottom - plotTop
                val priceSpan = (maxPrice - minPrice).coerceAtLeast(1e-6)

                fun priceToY(price: Double): Float {
                    val normalized = ((price - minPrice) / priceSpan).toFloat().coerceIn(0f, 1f)
                    return plotBottom - normalized * plotHeight
                }

                val dashedGrid = PathEffect.dashPathEffect(floatArrayOf(5f, 8f), 0f)
                val gridRows = 5
                for (i in 0 until gridRows) {
                    val fraction = i / (gridRows - 1).toFloat()
                    val y = plotTop + fraction * plotHeight
                    val levelPrice = maxPrice - fraction * priceSpan
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(plotWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashedGrid
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        PriceFormatter.formatCompactPrice(levelPrice),
                        plotWidth + 8.dp.toPx(),
                        y + labelTextSizePx * 0.35f,
                        yLabelPaint
                    )
                }

                val stepX = plotWidth / visibleCandles.size.toFloat()

                // Subtle volume bars along bottom edge
                if (showVolume) {
                    val maxVol = visibleCandles.maxOf { it.volume }.coerceAtLeast(1e-6)
                    val volMaxHeight = plotHeight * 0.16f
                    val barW = (stepX * 0.56f).coerceIn(2f, 10.dp.toPx())
                    visibleCandles.forEachIndexed { i, c ->
                        val cx = (i + 0.5f) * stepX
                        val barH = ((c.volume / maxVol).toFloat()) * volMaxHeight
                        val isBull = c.close >= c.open
                        drawRect(
                            color = (if (isBull) bullColor else bearColor).copy(alpha = 0.16f),
                            topLeft = Offset(cx - barW / 2f, plotBottom - barH),
                            size = Size(barW, barH)
                        )
                    }
                }

                // Candles or smooth area line
                when (chartMode) {
                    ChartMode.CANDLES -> {
                        val candleW = (stepX * 0.62f).coerceIn(2.5f, 12.dp.toPx())
                        val wickW = 1.5.dp.toPx()
                        val radius = 1.5.dp.toPx()
                        visibleCandles.forEachIndexed { i, candle ->
                            val cx = (i + 0.5f) * stepX
                            val isBull = candle.close >= candle.open
                            val color = if (isBull) bullColor else bearColor
                            val highY = priceToY(candle.high)
                            val lowY = priceToY(candle.low)
                            val openY = priceToY(candle.open)
                            val closeY = priceToY(candle.close)
                            val bodyTop = minOf(openY, closeY)
                            val bodyHeight = (maxOf(openY, closeY) - bodyTop).coerceAtLeast(2.dp.toPx())

                            drawLine(
                                color = color,
                                start = Offset(cx, highY),
                                end = Offset(cx, lowY),
                                strokeWidth = wickW,
                                cap = StrokeCap.Round
                            )
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(cx - candleW / 2f, bodyTop),
                                size = Size(candleW, bodyHeight),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    }
                    ChartMode.LINE -> {
                        val linePath = Path()
                        val fillPath = Path()
                        var firstX = 0f
                        var lastX = 0f
                        var lastY = plotBottom
                        visibleCandles.forEachIndexed { i, candle ->
                            val x = (i + 0.5f) * stepX
                            val y = priceToY(candle.close)
                            if (i == 0) {
                                firstX = x
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                            lastX = x
                            lastY = y
                        }
                        fillPath.lineTo(lastX, plotBottom)
                        fillPath.lineTo(firstX, plotBottom)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(btcOrange.copy(alpha = 0.30f), Color.Transparent),
                                startY = plotTop,
                                endY = plotBottom
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = btcOrange,
                            style = Stroke(
                                width = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                        drawCircle(
                            color = btcOrange.copy(alpha = 0.24f),
                            radius = (6.dp.toPx() * liveBeaconScale),
                            center = Offset(lastX, lastY)
                        )
                        drawCircle(
                            color = btcOrange,
                            radius = 4.dp.toPx(),
                            center = Offset(lastX, lastY)
                        )
                    }
                }

                // Active alert target lines
                val alertDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                val badgeW = (yAxisWidthPx - 6.dp.toPx()).coerceAtLeast(44.dp.toPx())
                val smallBadgeH = 17.dp.toPx()
                activeAlerts.forEach { alert ->
                    val target = alert.targetPrice.toDoubleOrNull() ?: return@forEach
                    if (target !in minPrice..maxPrice) return@forEach
                    val y = priceToY(target)
                    val isUp = AlertDirection.fromId(alert.direction) == AlertDirection.UP
                    val lineColor = if (isUp) bullColor else bearColor
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, y),
                        end = Offset(plotWidth + 2.dp.toPx(), y),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = alertDash
                    )
                    drawRoundRect(
                        color = lineColor,
                        topLeft = Offset(plotWidth + 4.dp.toPx(), y - smallBadgeH / 2f),
                        size = Size(badgeW, smallBadgeH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        PriceFormatter.formatCompactPrice(target),
                        plotWidth + 4.dp.toPx() + badgeW / 2f,
                        y + labelTextSizePx * 0.32f,
                        alertTextPaint
                    )
                }

                // Current live price dashed line, pulsing beacon & Bitcoin orange Y-axis badge
                val displayLivePrice = if (animatedLivePrice > 0f) animatedLivePrice.toDouble() else visibleCandles.last().close
                val liveY = priceToY(displayLivePrice)
                val priceDash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                drawLine(
                    color = btcOrange,
                    start = Offset(0f, liveY),
                    end = Offset(plotWidth + 2.dp.toPx(), liveY),
                    strokeWidth = 1.3.dp.toPx(),
                    pathEffect = priceDash
                )
                if (panOffset == 0 && chartMode == ChartMode.CANDLES) {
                    val tipX = (visibleCandles.lastIndex + 0.5f) * stepX
                    drawCircle(
                        color = btcOrange.copy(alpha = 0.28f),
                        radius = 5.5.dp.toPx() * liveBeaconScale,
                        center = Offset(tipX, liveY)
                    )
                    drawCircle(
                        color = btcOrange,
                        radius = 3.dp.toPx(),
                        center = Offset(tipX, liveY)
                    )
                }
                val badgeH = 20.dp.toPx()
                drawRoundRect(
                    color = btcOrange,
                    topLeft = Offset(plotWidth + 4.dp.toPx(), liveY - badgeH / 2f),
                    size = Size(badgeW, badgeH),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
                drawContext.canvas.nativeCanvas.drawText(
                    PriceFormatter.formatCompactPrice(rawLivePrice),
                    plotWidth + 4.dp.toPx() + badgeW / 2f,
                    liveY + labelTextSizePx * 0.35f,
                    badgeTextPaint
                )

                // Crosshair cursor if tapped
                selectedVisibleIndex?.let { selIdx ->
                    if (selIdx in visibleCandles.indices) {
                        val cx = (selIdx + 0.5f) * stepX
                        val cy = priceToY(selectedTouchPrice ?: visibleCandles[selIdx].close)
                        val crossDash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        drawLine(
                            color = crosshairColor,
                            start = Offset(cx, plotTop),
                            end = Offset(cx, plotBottom),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = crossDash
                        )
                        drawLine(
                            color = crosshairColor,
                            start = Offset(0f, cy),
                            end = Offset(plotWidth, cy),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = crossDash
                        )
                        drawCircle(
                            color = btcOrange,
                            radius = 4.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }

                // X-axis time ticks (start, mid, end matching Stitch HTML)
                val firstTime = PriceFormatter.formatTime(visibleCandles.first().openTimeMillis, timeframe.timePattern)
                val midTime = PriceFormatter.formatTime(visibleCandles[visibleCandles.size / 2].openTimeMillis, timeframe.timePattern)
                val lastTime = PriceFormatter.formatTime(visibleCandles.last().openTimeMillis, timeframe.timePattern)
                val textY = size.height - 4.dp.toPx()

                xLabelPaint.textAlign = Paint.Align.LEFT
                drawContext.canvas.nativeCanvas.drawText(firstTime, 4.dp.toPx(), textY, xLabelPaint)

                xLabelPaint.textAlign = Paint.Align.CENTER
                drawContext.canvas.nativeCanvas.drawText(midTime, plotWidth / 2f, textY, xLabelPaint)

                xLabelPaint.textAlign = Paint.Align.RIGHT
                drawContext.canvas.nativeCanvas.drawText(lastTime, plotWidth - 4.dp.toPx(), textY, xLabelPaint)
            }
        }
    }
}
