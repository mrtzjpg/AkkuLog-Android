package com.akku.tracker.ui.screens.dashboard

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akku.tracker.R
import com.akku.tracker.domain.model.DeviceEventRecord
import com.akku.tracker.domain.model.DeviceEventType
import com.akku.tracker.domain.model.IdleLogEntry
import com.akku.tracker.domain.model.OverlaySettings
import com.akku.tracker.ui.components.CircularRingGauge
import com.akku.tracker.ui.components.EmptyStateView
import com.akku.tracker.ui.components.ExpressiveSwitch
import com.akku.tracker.ui.components.stackedGroupItemShape
import com.akku.tracker.ui.screens.settings.SettingsUiState
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.tabular
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// ==================== 1. OVERLAYS SUBMENU (Material You) ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverlaysSubmenu(
    settingsState: SettingsUiState,
    onBack: () -> Unit,
    onUpdateOverlay: (OverlaySettings) -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_overlays)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { padding ->
        OverlaysSubmenuBody(
            settingsState = settingsState,
            onUpdateOverlay = onUpdateOverlay,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun OverlaysSubmenuBody(
    settingsState: SettingsUiState,
    onUpdateOverlay: (OverlaySettings) -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    val context = LocalContext.current
    val overlay = settingsState.prefs.overlaySettings
    val canDraw = remember(overlay) { Settings.canDrawOverlays(context) }

    val colorChoices = listOf(
        0xFF3F6900L, // Material Olive
        0xFF4D4798L, // Material Indigo
        0xFF006A6AL, // Material Teal
        0xFF984061L, // Material Rose
        0xFF7D5700L  // Material Amber
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Text(text = stringResource(R.string.tool_overlays), style = MaterialTheme.typography.headlineMedium)
            }
        }

        if (!canDraw) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.overlay_permission_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.overlay_permission_desc),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }
                            }
                        ) {
                            Text(stringResource(R.string.action_grant))
                        }
                    }
                }
            }
        }

        // Section: Fortgeschrittene Overlays
        item {
            Text(
                text = stringResource(R.string.overlay_section_advanced),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.overlay_all_in_one_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.overlay_all_in_one_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveSwitch(
                        checked = overlay.allInOneEnabled,
                        onCheckedChange = { onUpdateOverlay(overlay.copy(allInOneEnabled = it)) }
                    )
                }
            }
        }

        // Section: Einfache Overlays (stacked Material You list cards)
        item {
            Text(
                text = stringResource(R.string.overlay_section_simple),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        item {
            val simpleItems = listOf(
                Triple(R.string.overlay_item_level, overlay.showLevel) { v: Boolean -> overlay.copy(showLevel = v) },
                Triple(R.string.bento_current_flow, overlay.showCurrent) { v: Boolean -> overlay.copy(showCurrent = v) },
                Triple(R.string.overlay_item_power, overlay.showPower) { v: Boolean -> overlay.copy(showPower = v) },
                Triple(R.string.overlay_item_voltage, overlay.showVoltage) { v: Boolean -> overlay.copy(showVoltage = v) },
                Triple(R.string.bento_battery_temp, overlay.showTemp) { v: Boolean -> overlay.copy(showTemp = v) }
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                simpleItems.forEachIndexed { idx, (labelRes, checked, updater) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = stackedGroupItemShape(idx, simpleItems.size + 1),
                        color = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.titleSmall
                            )
                            ExpressiveSwitch(
                                checked = checked,
                                onCheckedChange = { onUpdateOverlay(updater(it)) }
                            )
                        }
                    }
                }
                // Only while gaming card as bottom item of the group
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = stackedGroupItemShape(simpleItems.size, simpleItems.size + 1),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.overlay_only_gaming_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.overlay_only_gaming_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ExpressiveSwitch(
                            checked = overlay.onlyWhileGaming,
                            onCheckedChange = { onUpdateOverlay(overlay.copy(onlyWhileGaming = it)) }
                        )
                    }
                }
            }
        }

        // Section: Position (Hochformat & Querformat)
        item {
            Text(
                text = stringResource(R.string.overlay_section_position),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                OverlayPositionCard(
                    title = stringResource(R.string.overlay_portrait),
                    xPercent = overlay.portraitXPercent,
                    yPercent = overlay.portraitYPercent,
                    shape = stackedGroupItemShape(0, 2),
                    onChangeX = { onUpdateOverlay(overlay.copy(portraitXPercent = it)) },
                    onChangeY = { onUpdateOverlay(overlay.copy(portraitYPercent = it)) }
                )
                OverlayPositionCard(
                    title = stringResource(R.string.overlay_landscape),
                    xPercent = overlay.landscapeXPercent,
                    yPercent = overlay.landscapeYPercent,
                    shape = stackedGroupItemShape(1, 2),
                    onChangeX = { onUpdateOverlay(overlay.copy(landscapeXPercent = it)) },
                    onChangeY = { onUpdateOverlay(overlay.copy(landscapeYPercent = it)) }
                )
            }
        }

        // Section: OLED-Pixelverschiebung & Farbe
        item {
            Text(
                text = stringResource(R.string.overlay_oled_shift_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = stackedGroupItemShape(0, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.overlay_oled_shift_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.overlay_oled_shift_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ExpressiveSwitch(
                            checked = overlay.oledPixelShift,
                            onCheckedChange = { onUpdateOverlay(overlay.copy(oledPixelShift = it)) }
                        )
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = stackedGroupItemShape(1, 2),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.overlay_color_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.overlay_color_system),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpressiveSwitch(
                                checked = overlay.useSystemColor,
                                onCheckedChange = { onUpdateOverlay(overlay.copy(useSystemColor = it)) }
                            )
                        }
                        if (!overlay.useSystemColor) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                colorChoices.forEach { argb ->
                                    val selected = overlay.customColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .then(
                                                if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                                else Modifier
                                            )
                                            .clickable { onUpdateOverlay(overlay.copy(customColorArgb = argb)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun OverlayPositionCard(
    title: String,
    xPercent: Int,
    yPercent: Int,
    shape: androidx.compose.ui.graphics.Shape,
    onChangeX: (Int) -> Unit,
    onChangeY: (Int) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.overlay_horizontal),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                Slider(
                    value = xPercent.toFloat(),
                    onValueChange = { onChangeX(it.roundToInt().coerceIn(0, 100)) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$xPercent%",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    modifier = Modifier.width(38.dp)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.overlay_vertical),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.width(80.dp)
                )
                Slider(
                    value = yPercent.toFloat(),
                    onValueChange = { onChangeY(it.roundToInt().coerceIn(0, 100)) },
                    valueRange = 0f..100f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$yPercent%",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    modifier = Modifier.width(38.dp)
                )
            }
        }
    }
}

// ==================== 2. DEVICE EVENTS SUBMENU + FILTER SHEET ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceEventsSubmenu(
    events: List<DeviceEventRecord>,
    onBack: () -> Unit,
    onClearEvents: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showFilterSheet by remember { mutableStateOf(false) }
    var activeFilters by remember { mutableStateOf(DeviceEventType.entries.toSet()) }

    if (showFilterSheet) {
        DeviceEventsFilterBottomSheet(
            activeFilters = activeFilters,
            onToggle = { type ->
                activeFilters = if (type in activeFilters) activeFilters - type else activeFilters + type
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_device_events)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(Icons.Rounded.FilterList, contentDescription = stringResource(R.string.events_filter_title))
                    }
                    if (events.isNotEmpty()) {
                        IconButton(onClick = onClearEvents) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.diag_clear_log))
                        }
                    }
                }
            )
        }
    ) { padding ->
        DeviceEventsSubmenuBody(
            events = events,
            activeFilters = activeFilters,
            onOpenFilter = { showFilterSheet = true },
            modifier = Modifier.padding(padding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceEventsSubmenuBody(
    events: List<DeviceEventRecord>,
    activeFilters: Set<DeviceEventType> = DeviceEventType.entries.toSet(),
    onOpenFilter: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    var localFilters by remember { mutableStateOf(activeFilters) }
    var showLocalSheet by remember { mutableStateOf(false) }
    val effectiveFilters = if (onOpenFilter != null) activeFilters else localFilters

    if (showLocalSheet) {
        DeviceEventsFilterBottomSheet(
            activeFilters = localFilters,
            onToggle = { type ->
                localFilters = if (type in localFilters) localFilters - type else localFilters + type
            },
            onDismiss = { showLocalSheet = false }
        )
    }

    val filtered = remember(events, effectiveFilters) {
        events.filter { it.eventType in effectiveFilters }
    }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now(zone) }
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd. MMM", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val grouped = remember(filtered) {
        filtered.groupBy { Instant.ofEpochMilli(it.timestampMillis).atZone(zone).toLocalDate() }
            .entries
            .sortedByDescending { it.key }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(R.string.tool_device_events), style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = { onOpenFilter?.invoke() ?: run { showLocalSheet = true } }) {
                        Icon(Icons.Rounded.FilterList, contentDescription = stringResource(R.string.events_filter_title))
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item {
                EmptyStateView(
                    title = stringResource(R.string.tool_device_events),
                    subtitle = stringResource(R.string.events_empty_subtitle)
                )
            }
        } else {
            grouped.forEach { (date, dayEvents) ->
                item(key = "hdr_$date") {
                    Text(
                        text = if (date == today) stringResource(R.string.range_today) else date.format(dateFmt),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                    )
                }
                item(key = "grp_$date") {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        dayEvents.forEachIndexed { idx, ev ->
                            DeviceEventRowCard(
                                event = ev,
                                timeText = timeFmt.format(Date(ev.timestampMillis)),
                                shape = stackedGroupItemShape(idx, dayEvents.size)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceEventRowCard(
    event: DeviceEventRecord,
    timeText: String,
    shape: androidx.compose.ui.graphics.Shape
) {
    val stateText = stringResource(
        if (event.isCharging) R.string.bento_state_charging else R.string.bento_state_discharging
    )
    val (icon, titleRes) = when (event.eventType) {
        DeviceEventType.HIGH_TEMP -> Icons.Rounded.Thermostat to R.string.event_high_temp
        DeviceEventType.NORMAL_TEMP -> Icons.Rounded.Thermostat to R.string.event_normal_temp
        DeviceEventType.BATTERY_FULL -> Icons.Rounded.BatteryFull to R.string.event_battery_full
        DeviceEventType.BATTERY_LOW -> Icons.Rounded.BatteryAlert to R.string.event_battery_low
        DeviceEventType.LEVEL_CHANGED -> Icons.Rounded.BatteryStd to R.string.event_level_changed
        DeviceEventType.CHARGING_STATE -> Icons.Rounded.BatteryChargingFull to R.string.event_charging_state
        DeviceEventType.SCREEN_STATUS -> if (event.detailText == "SCREEN_ON") {
            Icons.Rounded.WbSunny to R.string.event_screen_on
        } else {
            Icons.Rounded.DarkMode to R.string.event_screen_off
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${event.batteryPercent}% · $stateText",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (event.eventType == DeviceEventType.HIGH_TEMP || event.eventType == DeviceEventType.BATTERY_LOW) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.titleSmall
                )
                if (event.detailText.isNotBlank() && event.eventType != DeviceEventType.SCREEN_STATUS) {
                    Text(
                        text = "· ${event.detailText}",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceEventsFilterBottomSheet(
    activeFilters: Set<DeviceEventType>,
    onToggle: (DeviceEventType) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.events_filter_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            val rows = listOf(
                DeviceEventType.HIGH_TEMP to R.string.event_high_temp,
                DeviceEventType.NORMAL_TEMP to R.string.event_normal_temp,
                DeviceEventType.BATTERY_FULL to R.string.event_battery_full,
                DeviceEventType.BATTERY_LOW to R.string.event_battery_low,
                DeviceEventType.LEVEL_CHANGED to R.string.event_level_changed,
                DeviceEventType.SCREEN_STATUS to R.string.event_filter_screen_status,
                DeviceEventType.CHARGING_STATE to R.string.event_charging_state
            )
            rows.forEach { (type, labelRes) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggle(type) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Checkbox(
                        checked = type in activeFilters,
                        onCheckedChange = { onToggle(type) }
                    )
                    Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ==================== 3. IDLE LOG (LEERLAUFPROTOKOLL) SUBMENU ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IdleLogSubmenu(
    logs: List<IdleLogEntry>,
    onBack: () -> Unit,
    onClearLogs: () -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_idle_log)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (logs.isNotEmpty()) {
                        IconButton(onClick = onClearLogs) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.diag_clear_log))
                        }
                    }
                }
            )
        }
    ) { padding ->
        IdleLogSubmenuBody(
            logs = logs,
            onClearLogs = onClearLogs,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun IdleLogSubmenuBody(
    logs: List<IdleLogEntry>,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(R.string.tool_idle_log), style = MaterialTheme.typography.headlineMedium)
                    if (logs.isNotEmpty()) {
                        IconButton(onClick = onClearLogs) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.diag_clear_log))
                        }
                    }
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                EmptyStateView(
                    title = stringResource(R.string.tool_idle_log),
                    subtitle = stringResource(R.string.idle_log_empty_subtitle)
                )
            }
        } else {
            itemsIndexed(logs, key = { _, item -> item.id }) { idx, entry ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = stackedGroupItemShape(idx, logs.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.idle_log_device_in_doze),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = timeFmt.format(Date(entry.timestampMillis)),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ==================== 4. BLUETOOTH DEVICES SUBMENU ====================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BluetoothDevicesSubmenu(
    settingsState: SettingsUiState,
    onBack: () -> Unit,
    onRefreshBluetooth: () -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tool_bluetooth)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshBluetooth) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                }
            )
        }
    ) { padding ->
        BluetoothDevicesSubmenuBody(
            settingsState = settingsState,
            onRefreshBluetooth = onRefreshBluetooth,
            modifier = Modifier.padding(padding)
        )
    }
}

@Composable
fun BluetoothDevicesSubmenuBody(
    settingsState: SettingsUiState,
    onRefreshBluetooth: () -> Unit,
    modifier: Modifier = Modifier,
    showHeaderTitle: Boolean = false
) {
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { onRefreshBluetooth() }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showHeaderTitle) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(R.string.tool_bluetooth), style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = onRefreshBluetooth) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh))
                    }
                }
            }
        }

        if (!settingsState.hasBluetoothPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.bluetooth_perm_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.bluetooth_perm_desc),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        FilledTonalButton(
                            onClick = { permLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
                        ) {
                            Text(stringResource(R.string.action_grant))
                        }
                    }
                }
            }
        } else if (settingsState.pairedBluetoothDevices.isEmpty()) {
            item {
                EmptyStateView(
                    title = stringResource(R.string.tool_bluetooth),
                    subtitle = stringResource(R.string.bluetooth_empty_subtitle)
                )
            }
        } else {
            itemsIndexed(settingsState.pairedBluetoothDevices, key = { _, d -> d.address }) { idx, dev ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = stackedGroupItemShape(idx, settingsState.pairedBluetoothDevices.size),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = dev.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dev.address,
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = dev.transportLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = dev.deviceClassLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val pct = dev.batteryLevelPercent
                        Box(contentAlignment = Alignment.Center) {
                            CircularRingGauge(
                                progress = if (pct != null) pct / 100f else 0f,
                                centerText = if (pct != null) "$pct%" else "--",
                                ringSize = 62.dp,
                                strokeWidth = 5.dp,
                                accentColor = if (pct != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer
                            )
                            if (pct == null) {
                                Icon(
                                    imageVector = Icons.Rounded.Bluetooth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 10.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
