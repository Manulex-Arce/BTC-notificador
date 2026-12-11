package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.PriceAlertEntity
import com.example.domain.AlertDirection
import com.example.domain.AlertEngine
import com.example.domain.AlertFilter
import com.example.domain.AlertSort
import com.example.domain.AlertStatus
import com.example.domain.MarketSource
import com.example.domain.PriceFormatter
import com.example.domain.TickerSnapshot
import com.example.ui.AlertEditorState
import com.example.ui.components.BrandLogo
import com.example.ui.components.ChartShortcutIconButton
import com.example.ui.theme.LocalMarketColors
import kotlinx.coroutines.launch
import java.math.BigDecimal

@Composable
fun AlertsScreen(
    ticker: TickerSnapshot?,
    marketSource: MarketSource,
    editor: AlertEditorState,
    alerts: List<PriceAlertEntity>,
    activeCount: Int,
    selectedFilter: AlertFilter,
    selectedSort: AlertSort,
    onViewChart: () -> Unit,
    onDirectionChange: (AlertDirection) -> Unit,
    onTargetInputChange: (String) -> Unit,
    onLabelInputChange: (String) -> Unit,
    onQuickPercent: (Double) -> Unit,
    onRepeatingChange: (Boolean) -> Unit,
    onCooldownChange: (Int) -> Unit,
    onPushEnabledChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onSubmitWaitForCross: () -> Unit,
    onSubmitTriggerNow: () -> Unit,
    onCancelEdit: () -> Unit,
    onFilterChange: (AlertFilter) -> Unit,
    onSortChange: (AlertSort) -> Unit,
    onToggleActive: (PriceAlertEntity, Boolean) -> Unit,
    onEditAlert: (PriceAlertEntity) -> Unit,
    onDeleteAlert: (PriceAlertEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val marketColors = LocalMarketColors.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val quote = marketSource.quoteCurrency
    val isUp = editor.direction == AlertDirection.UP
    val parsedTarget = remember(editor.targetInput) {
        PriceFormatter.parsePositiveDecimal(editor.targetInput)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Shared Sticky Top Header (matches Alarmas_de_Precio_USD.html)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BrandLogo(size = 40.dp, cornerRadius = 12.dp)
                    Column {
                        Text(
                            text = stringResource(R.string.alerts_header_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subtitleText = if (ticker != null) {
                            "BTC ${PriceFormatter.formatCurrency(ticker.price)} (${PriceFormatter.formatSignedPercent(ticker.changePercent24h)})"
                        } else {
                            marketSource.pairLabel
                        }
                        val subtitleColor = when {
                            ticker == null -> MaterialTheme.colorScheme.onSurfaceVariant
                            ticker.changePercent24h >= 0.0 -> marketColors.bullText
                            else -> marketColors.bearText
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelSmall,
                            color = subtitleColor
                        )
                    }
                }

                ChartShortcutIconButton(
                    onClick = onViewChart,
                    modifier = Modifier.testTag("alerts_view_chart_button")
                )
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
        ) {
            // Creator Form Card Section
            item(key = "creator_form") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(
                                if (editor.editingId != null) R.string.alerts_edit_title
                                else R.string.alerts_create_title
                            ),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.alerts_create_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Direction Selector: Si sube de vs Si baja de
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DirectionButton(
                            label = stringResource(R.string.alerts_dir_up),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            selected = isUp,
                            activeColor = marketColors.bullText,
                            onClick = { onDirectionChange(AlertDirection.UP) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dir_up_button")
                        )
                        DirectionButton(
                            label = stringResource(R.string.alerts_dir_down),
                            icon = Icons.AutoMirrored.Filled.TrendingDown,
                            selected = !isUp,
                            activeColor = marketColors.bearText,
                            onClick = { onDirectionChange(AlertDirection.DOWN) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dir_down_button")
                        )
                    }

                    // Target Price Input
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(
                                if (isUp) R.string.alerts_target_label_up
                                else R.string.alerts_target_label_down,
                                quote
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = editor.targetInput,
                            onValueChange = onTargetInputChange,
                            singleLine = true,
                            isError = editor.inputError,
                            textStyle = MaterialTheme.typography.labelMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.alerts_target_placeholder),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isUp) {
                                        Icons.AutoMirrored.Filled.TrendingUp
                                    } else {
                                        Icons.AutoMirrored.Filled.TrendingDown
                                    },
                                    contentDescription = null,
                                    tint = if (isUp) marketColors.bullText else marketColors.bearText,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            trailingIcon = {
                                Text(
                                    text = quote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                errorBorderColor = MaterialTheme.colorScheme.error,
                                cursorColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("target_price_input")
                        )

                        if (editor.inputError) {
                            Text(
                                text = stringResource(R.string.alerts_invalid_price),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else if (parsedTarget != null && ticker != null) {
                            val delta = parsedTarget.subtract(ticker.price)
                            val pct = AlertEngine.computeDistancePercent(ticker.price, parsedTarget)
                            val distColor = if (delta >= BigDecimal.ZERO) {
                                marketColors.bullText
                            } else {
                                marketColors.bearText
                            }
                            Text(
                                text = "${PriceFormatter.formatSignedDelta(delta)} (${PriceFormatter.formatSignedPercent(pct)}) respecto al precio actual",
                                style = MaterialTheme.typography.labelSmall,
                                color = distColor
                            )
                        }
                    }

                    // 4 Quick Percentage Adjustment Chips (-10%, -1%, +1%, +10%)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val chips = listOf(
                            -0.10 to "10%",
                            -0.01 to "1%",
                            0.01 to "1%",
                            0.10 to "10%"
                        )
                        chips.forEach { (pct, label) ->
                            val positive = pct > 0
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .testTag("pct_chip_${if (positive) "plus" else "minus"}_$label")
                                    .clickable(role = Role.Button, enabled = ticker != null) {
                                        onQuickPercent(pct)
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (positive) Icons.Filled.AddCircle else Icons.Filled.RemoveCircle,
                                        contentDescription = null,
                                        tint = if (positive) marketColors.bullText else marketColors.bearText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Optional concise name field
                    OutlinedTextField(
                        value = editor.labelInput,
                        onValueChange = onLabelInputChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.alerts_optional_name),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alert_label_input")
                    )

                    // Frequency & Android Push Card (matches Stitch HTML)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.alerts_frequency_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FrequencyPill(
                                        label = stringResource(R.string.alerts_freq_once),
                                        selected = !editor.isRepeating,
                                        onClick = { onRepeatingChange(false) },
                                        modifier = Modifier.testTag("freq_once_button")
                                    )
                                    FrequencyPill(
                                        label = stringResource(R.string.alerts_freq_repeat),
                                        selected = editor.isRepeating,
                                        onClick = { onRepeatingChange(true) },
                                        modifier = Modifier.testTag("freq_repeat_button")
                                    )
                                }
                            }

                            AnimatedVisibility(visible = editor.isRepeating) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.alerts_cooldown_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(60 to "1m", 300 to "5m", 900 to "15m", 3600 to "1h").forEach { (sec, txt) ->
                                            val active = editor.cooldownSeconds == sec
                                            Surface(
                                                shape = CircleShape,
                                                color = if (active) {
                                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (active) marketColors.bullText else MaterialTheme.colorScheme.outlineVariant
                                                ),
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable { onCooldownChange(sec) }
                                            ) {
                                                Text(
                                                    text = txt,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (active) marketColors.bullText else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            val pushDesc = stringResource(R.string.alerts_android_push_cd)
                            val previewFormatted = parsedTarget?.let { PriceFormatter.formatTargetDisplay(it) } ?: "--"
                            val verb = if (isUp) "supere" else "baje de"
                            val freqText = if (editor.isRepeating) "cada vez" else "una vez"

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPushEnabledChange(!editor.pushEnabled) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = marketColors.bullText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = stringResource(R.string.alerts_android_push_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Avisar $freqText cuando 1 BTC $verb $previewFormatted $quote",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Checkbox(
                                    checked = editor.pushEnabled,
                                    onCheckedChange = onPushEnabledChange,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.secondaryContainer,
                                        checkmarkColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        uncheckedColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.semantics { contentDescription = pushDesc }
                                )
                            }
                        }
                    }

                    // Inline warning if current price already satisfies the configured threshold
                    AnimatedVisibility(visible = editor.conditionAlreadyMetWarning) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.alerts_condition_met_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = onSubmitWaitForCross,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.alerts_condition_met_wait),
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                    Button(
                                        onClick = onSubmitTriggerNow,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.alerts_condition_met_now),
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary Green Create / Save CTA
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSubmit,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_alert_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddAlert,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (editor.editingId != null) {
                                    stringResource(R.string.alerts_save_cta)
                                } else {
                                    stringResource(R.string.alerts_create_cta, quote)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (editor.editingId != null) {
                            TextButton(
                                onClick = onCancelEdit,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = stringResource(R.string.alerts_cancel_edit),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            // Alerts Section Header + Sort + Filter Chips
            item(key = "alerts_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(
                                if (selectedFilter == AlertFilter.ACTIVE) R.string.alerts_list_title
                                else R.string.alerts_list_all_title
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (activeCount == 1) {
                                    stringResource(R.string.alerts_count_one)
                                } else {
                                    stringResource(R.string.alerts_count_many, activeCount)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("alerts_active_count")
                            )
                            Box {
                                IconButton(
                                    onClick = { sortMenuExpanded = true },
                                    modifier = Modifier.testTag("alerts_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = stringResource(R.string.alerts_sort_cd),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false },
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    val options = listOf(
                                        AlertSort.PROXIMITY to R.string.alerts_sort_proximity,
                                        AlertSort.NEWEST to R.string.alerts_sort_newest,
                                        AlertSort.PRICE to R.string.alerts_sort_price
                                    )
                                    options.forEach { (sort, labelRes) ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    color = if (selectedSort == sort) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            onClick = {
                                                sortMenuExpanded = false
                                                onSortChange(sort)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        val filters = listOf(
                            AlertFilter.ALL to R.string.alerts_filter_all,
                            AlertFilter.ACTIVE to R.string.alerts_filter_active,
                            AlertFilter.UP to R.string.alerts_filter_up,
                            AlertFilter.DOWN to R.string.alerts_filter_down,
                            AlertFilter.TRIGGERED to R.string.alerts_filter_triggered,
                            AlertFilter.PAUSED to R.string.alerts_filter_paused
                        )
                        filters.forEach { (filter, labelRes) ->
                            val selected = selectedFilter == filter
                            Surface(
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onFilterChange(filter) }
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (alerts.isEmpty()) {
                item(key = "empty_alerts") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = stringResource(R.string.alerts_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.alerts_empty_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(items = alerts, key = { it.id }) { alert ->
                    AlertItemCard(
                        alert = alert,
                        currentTicker = ticker,
                        onToggleActive = { enabled -> onToggleActive(alert, enabled) },
                        onEdit = {
                            onEditAlert(alert)
                            scope.launch { listState.animateScrollToItem(0) }
                        },
                        onDelete = { onDeleteAlert(alert) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DirectionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) activeColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FrequencyPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bullText = LocalMarketColors.current.bullText
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            1.dp,
            if (selected) bullText else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) bullText else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AlertItemCard(
    alert: PriceAlertEntity,
    currentTicker: TickerSnapshot?,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val marketColors = LocalMarketColors.current
    val isUp = AlertDirection.fromId(alert.direction) == AlertDirection.UP
    val status = AlertStatus.fromId(alert.status)
    val isActive = status == AlertStatus.ACTIVE
    val targetBd = alert.targetPrice.toBigDecimalOrNull() ?: BigDecimal.ZERO
    val targetStr = PriceFormatter.formatTargetDisplay(targetBd)

    val distanceLabel = if (currentTicker != null && currentTicker.source.id == alert.marketSource) {
        val pct = AlertEngine.computeDistancePercent(currentTicker.price, targetBd)
        " · ${PriceFormatter.formatSignedPercent(pct)}"
    } else {
        ""
    }
    val freqLabel = stringResource(if (alert.isRepeating) R.string.alerts_freq_repeat else R.string.alerts_freq_once)
    val toggleDesc = stringResource(R.string.alerts_toggle_cd)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_item_card_${alert.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isUp) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = if (isUp) marketColors.bullText else marketColors.bearText,
                    modifier = Modifier.size(28.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (alert.label.isNotBlank()) {
                        Text(
                            text = alert.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "${if (isUp) "Sube de" else "Baja de"} $targetStr ${alert.quoteCurrency}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "$freqLabel$distanceLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (status != AlertStatus.ACTIVE) {
                            val badgeText = stringResource(
                                if (status == AlertStatus.TRIGGERED) R.string.alerts_status_triggered
                                else R.string.alerts_status_paused
                            )
                            val badgeColor = if (status == AlertStatus.TRIGGERED) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.outline
                            }
                            Text(
                                text = "· $badgeText",
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = isActive,
                    onCheckedChange = onToggleActive,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        checkedTrackColor = MaterialTheme.colorScheme.secondaryContainer,
                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    modifier = Modifier
                        .scale(0.82f)
                        .semantics { contentDescription = toggleDesc }
                )
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_alert_button_${alert.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.alerts_edit_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_alert_button_${alert.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.alerts_delete_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
