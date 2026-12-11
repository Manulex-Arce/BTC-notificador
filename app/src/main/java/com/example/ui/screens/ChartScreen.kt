package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PriceAlertEntity
import com.example.domain.AlertDirection
import com.example.domain.AlertStatus
import com.example.domain.Candle
import com.example.domain.ChartMode
import com.example.domain.ConnectionStatus
import com.example.domain.MarketSource
import com.example.domain.PriceFormatter
import com.example.domain.TickDirection
import com.example.domain.TickerSnapshot
import com.example.domain.Timeframe
import com.example.ui.components.BitcoinChartCanvas
import com.example.ui.components.BrandLogo
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.theme.LocalMarketColors
import kotlinx.coroutines.delay
import java.math.BigDecimal

@Composable
fun ChartScreen(
    ticker: TickerSnapshot?,
    tickDirection: TickDirection,
    candles: List<Candle>,
    isLoadingCandles: Boolean,
    errorMessage: String?,
    timeframe: Timeframe,
    chartMode: ChartMode,
    marketSource: MarketSource,
    connectionStatus: ConnectionStatus,
    simulationEnabled: Boolean,
    allAlerts: List<PriceAlertEntity>,
    activeAlertsCount: Int,
    onToggleChartMode: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onRefresh: () -> Unit,
    onOpenFullscreen: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onCreateAlertAtPrice: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val activeSourceAlerts = remember(allAlerts, marketSource) {
        allAlerts.filter {
            it.status == AlertStatus.ACTIVE.id && it.marketSource == marketSource.id
        }
    }

    val (nextUp, nextDown) = remember(activeSourceAlerts, ticker?.price) {
        val current = ticker?.price ?: return@remember (null to null)
        val up = activeSourceAlerts
            .filter { AlertDirection.fromId(it.direction) == AlertDirection.UP }
            .mapNotNull { it.targetPrice.toBigDecimalOrNull() }
            .filter { it >= current }
            .minOrNull()
        val down = activeSourceAlerts
            .filter { AlertDirection.fromId(it.direction) == AlertDirection.DOWN }
            .mapNotNull { it.targetPrice.toBigDecimalOrNull() }
            .filter { it <= current }
            .maxOrNull()
        up to down
    }

    // Brief subtle color pulse when real price ticks change
    var flashDirection by remember { mutableStateOf(TickDirection.FLAT) }
    LaunchedEffect(ticker?.price) {
        if (tickDirection != TickDirection.FLAT) {
            flashDirection = tickDirection
            delay(420)
            flashDirection = TickDirection.FLAT
        }
    }
    val priceTextColor by animateColorAsState(
        targetValue = when (flashDirection) {
            TickDirection.UP -> marketColors.bullText
            TickDirection.DOWN -> marketColors.bearText
            TickDirection.FLAT -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 220),
        label = "price_tick_flash"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Sticky Top Brand Header (matches BTC_Radar___Gr_fico_AMOLED.html)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .statusBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BrandLogo(size = 40.dp, cornerRadius = 12.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brand_btc),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.brand_radar),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primaryContainer
                    )
                }
            }

            ConnectionStatusPill(
                status = connectionStatus,
                simulationEnabled = simulationEnabled
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (simulationEnabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.chart_sim_banner),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Asset Row + Chart Mode Toggle Chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CurrencyBitcoin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.asset_name_bitcoin),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val sourceSuffix = ticker?.activeEndpointLabel?.let { " · $it" } ?: ""
                        Text(
                            text = "${marketSource.pairLabel}$sourceSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = onOpenFullscreen,
                        modifier = Modifier.testTag("chart_fullscreen_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fullscreen,
                            contentDescription = stringResource(R.string.chart_fullscreen_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    ChartModeToggleChip(
                        chartMode = chartMode,
                        onClick = onToggleChartMode
                    )
                }
            }

            // Price & 24h Variation
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = ticker?.let { PriceFormatter.formatCurrency(it.price) } ?: "--",
                    style = MaterialTheme.typography.displayMedium,
                    color = priceTextColor,
                    modifier = Modifier.testTag("radar_price_text")
                )
                if (ticker != null) {
                    val isPositive = ticker.changePercent24h >= 0.0
                    val trendColor = if (isPositive) marketColors.bullText else marketColors.bearText
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isPositive) {
                                Icons.AutoMirrored.Filled.TrendingUp
                            } else {
                                Icons.AutoMirrored.Filled.TrendingDown
                            },
                            contentDescription = null,
                            tint = trendColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${PriceFormatter.formatSignedPercent(ticker.changePercent24h)} " +
                                "${stringResource(R.string.chart_last_24h)} " +
                                "(${PriceFormatter.formatSignedDelta(ticker.changeAmount24h)})",
                            style = MaterialTheme.typography.labelLarge,
                            color = trendColor
                        )
                    }
                } else if (errorMessage != null) {
                    Text(
                        text = stringResource(R.string.chart_error_no_data),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Text(
                        text = stringResource(R.string.chart_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Interactive Candlestick & Line Chart
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(236.dp)
            ) {
                when {
                    candles.isNotEmpty() -> {
                        BitcoinChartCanvas(
                            candles = candles,
                            currentPrice = ticker?.price?.toDouble(),
                            chartMode = chartMode,
                            timeframe = timeframe,
                            activeAlerts = activeSourceAlerts,
                            onCreateAlertAtPrice = onCreateAlertAtPrice,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    isLoadingCandles -> {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = errorMessage ?: stringResource(R.string.chart_error_no_data),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            OutlinedButton(
                                onClick = onRefresh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.testTag("chart_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.chart_retry))
                            }
                        }
                    }
                }
            }

            // All 8 Timeframe Selector Pills (15M, 1H, 4H, 24H, 7D, 1M, 3M, 1A)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Timeframe.entries.forEach { tf ->
                    val selected = timeframe == tf
                    Surface(
                        shape = CircleShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .widthIn(min = 52.dp)
                            .height(38.dp)
                            .clip(CircleShape)
                            .testTag("tf_pill_${tf.label}")
                            .clickable(role = Role.Tab) { onSelectTimeframe(tf) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = tf.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }

            // 24h High / Low Cards (exact 2-column surface-container cards from Stitch HTML)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MarketStatCard(
                    label = stringResource(R.string.chart_high_24h),
                    value = ticker?.let { PriceFormatter.formatCurrency(it.high24h) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                MarketStatCard(
                    label = stringResource(R.string.chart_low_24h),
                    value = ticker?.let { PriceFormatter.formatCurrency(it.low24h) } ?: "--",
                    modifier = Modifier.weight(1f)
                )
            }

            // Secondary compact telemetry strip (Open, 24h Volume, Last update time)
            if (ticker != null) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.chart_open_24h)} ${PriceFormatter.formatCurrency(ticker.open24h, 0)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${stringResource(R.string.chart_volume_24h)} ${PriceFormatter.formatVolumeBtc(ticker.volumeBtc24h)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            R.string.chart_updated_at,
                            PriceFormatter.formatTime(ticker.updatedAtMillis, "HH:mm:ss")
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Primary High-Contrast White Pill CTA + Active Alerts Row (exact match to Stitch HTML)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onNavigateToAlerts,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.onSurface,
                        contentColor = MaterialTheme.colorScheme.surface
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chart_create_alert_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddAlert,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.chart_create_alert_cta),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .testTag("chart_active_alerts_row")
                        .clickable(role = Role.Button, onClick = onNavigateToAlerts)
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.chart_active_alerts_row),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activeAlertsCount.toString(),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (nextUp != null || nextDown != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        NextAlertsPreview(nextUp = nextUp, nextDown = nextDown)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun NextAlertsPreview(nextUp: BigDecimal?, nextDown: BigDecimal?) {
    val marketColors = LocalMarketColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (nextUp != null) {
            Text(
                text = stringResource(R.string.chart_next_up, PriceFormatter.formatTargetDisplay(nextUp)),
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.bullText
            )
        }
        if (nextDown != null) {
            Text(
                text = stringResource(R.string.chart_next_down, PriceFormatter.formatTargetDisplay(nextDown)),
                style = MaterialTheme.typography.labelSmall,
                color = marketColors.bearText
            )
        }
    }
}

@Composable
private fun ChartModeToggleChip(
    chartMode: ChartMode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val isCandles = chartMode == ChartMode.CANDLES
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .testTag("chart_mode_toggle_button")
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.chart_mode_toggle_cd),
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = if (isCandles) Icons.Filled.CandlestickChart else Icons.Filled.ShowChart,
                contentDescription = null,
                tint = if (isCandles) marketColors.bullText else MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = stringResource(
                    if (isCandles) R.string.chart_mode_candles else R.string.chart_mode_line
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun MarketStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun FullscreenChartScreen(
    ticker: TickerSnapshot?,
    candles: List<Candle>,
    timeframe: Timeframe,
    chartMode: ChartMode,
    marketSource: MarketSource,
    allAlerts: List<PriceAlertEntity>,
    onToggleChartMode: () -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onCreateAlertAtPrice: (Double) -> Unit,
    onExit: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val activeSourceAlerts = remember(allAlerts, marketSource) {
        allAlerts.filter {
            it.status == AlertStatus.ACTIVE.id && it.marketSource == marketSource.id
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = marketSource.pairLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = ticker?.let { PriceFormatter.formatCurrency(it.price) } ?: "--",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (ticker != null) {
                        val pos = ticker.changePercent24h >= 0.0
                        Text(
                            text = PriceFormatter.formatSignedPercent(ticker.changePercent24h),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (pos) marketColors.bullText else marketColors.bearText
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartModeToggleChip(chartMode = chartMode, onClick = onToggleChartMode)
                IconButton(
                    onClick = onExit,
                    modifier = Modifier.testTag("chart_exit_fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FullscreenExit,
                        contentDescription = stringResource(R.string.chart_exit_fullscreen_cd),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        BitcoinChartCanvas(
            candles = candles,
            currentPrice = ticker?.price?.toDouble(),
            chartMode = chartMode,
            timeframe = timeframe,
            activeAlerts = activeSourceAlerts,
            onCreateAlertAtPrice = onCreateAlertAtPrice,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Timeframe.entries.forEach { tf ->
                val selected = timeframe == tf
                Surface(
                    shape = CircleShape,
                    color = if (selected) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = if (selected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .clickable { onSelectTimeframe(tf) }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = tf.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        Text(
            text = stringResource(R.string.chart_tap_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}
