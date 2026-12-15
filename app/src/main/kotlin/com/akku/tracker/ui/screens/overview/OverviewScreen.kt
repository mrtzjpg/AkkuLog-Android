package com.akku.tracker.ui.screens.overview

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.akku.tracker.ui.components.LivePulseDot
import com.akku.tracker.ui.theme.LocalReducedMotion
import com.akku.tracker.ui.theme.expressiveSpringSpec
import androidx.lifecycle.viewmodel.compose.viewModel
import com.akku.tracker.AkkuAppContainer
import com.akku.tracker.R
import com.akku.tracker.domain.model.BackgroundLiveTrackingMode
import com.akku.tracker.domain.model.DataSource
import com.akku.tracker.domain.model.EtaEstimate
import com.akku.tracker.domain.model.EtaMode
import com.akku.tracker.domain.model.EtaSnapshotCache
import com.akku.tracker.domain.model.TimeRange
import com.akku.tracker.ui.components.AppBrakeBottomSheet
import com.akku.tracker.ui.components.AppIcon
import com.akku.tracker.ui.components.CircularRingGauge
import com.akku.tracker.ui.components.ProviderStatusBadge
import com.akku.tracker.ui.components.SegmentedForecastBars
import com.akku.tracker.ui.components.WavySparkline
import com.akku.tracker.ui.screens.dashboard.AllAppsSubmenu
import com.akku.tracker.ui.screens.dashboard.AllAppsSubmenuBody
import com.akku.tracker.ui.screens.dashboard.BentoHealthAndSessionSummary
import com.akku.tracker.ui.screens.dashboard.BentoPopup
import com.akku.tracker.ui.screens.dashboard.BentoPopupContent
import com.akku.tracker.ui.screens.dashboard.BentoPopupHost
import com.akku.tracker.ui.screens.dashboard.BentoSubmenu
import com.akku.tracker.ui.screens.dashboard.DiagnosticsLogSubmenu
import com.akku.tracker.ui.screens.dashboard.DiagnosticsLogSubmenuBody
import com.akku.tracker.ui.screens.dashboard.ShizukuActionsSubmenu
import com.akku.tracker.ui.screens.dashboard.ShizukuActionsSubmenuBody
import com.akku.tracker.ui.screens.detail.AppDetailViewModel
import com.akku.tracker.ui.screens.health.BatteryHealthViewModel
import com.akku.tracker.ui.screens.settings.SettingsUiState
import com.akku.tracker.ui.screens.settings.SettingsViewModel
import com.akku.tracker.ui.theme.AkkuTheme
import com.akku.tracker.ui.theme.BatteryChargeGreen
import com.akku.tracker.ui.theme.BatteryChargeGreenDark
import com.akku.tracker.ui.theme.BatteryDischargeCoral
import com.akku.tracker.ui.theme.BatteryDischargeCoralDark
import com.akku.tracker.ui.theme.DarkBadgePillDark
import com.akku.tracker.ui.theme.DarkBadgePillLight
import com.akku.tracker.ui.theme.ExpressiveCardShape
import com.akku.tracker.ui.theme.HeroCardShape
import com.akku.tracker.ui.theme.ListItemCardShape
import com.akku.tracker.ui.theme.PillShape
import com.akku.tracker.ui.theme.tabular
import com.akku.tracker.ui.util.formatClockTime
import com.akku.tracker.ui.util.formatDurationMinutes
import com.akku.tracker.ui.util.formatDurationMs
import com.akku.tracker.ui.util.formatMah
import kotlinx.coroutines.launch
import java.util.Locale

private val TABLET_BREAKPOINT = 600.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    healthViewModel: BatteryHealthViewModel,
    settingsViewModel: SettingsViewModel,
    container: AkkuAppContainer,
    initialPackageName: String? = null,
    modifier: Modifier = Modifier
) {
    val overviewState by viewModel.uiState.collectAsStateWithLifecycle()
    val healthState by healthViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val copiedMsg = stringResource(R.string.diag_log_copied)

    LifecycleResumeEffect(viewModel) {
        viewModel.setForegroundLiveActive(true)
        viewModel.triggerForegroundOpenSnapshot()
        onPauseOrDispose {
            viewModel.setForegroundLiveActive(false)
        }
    }

    var activeSubmenu by remember { mutableStateOf<BentoSubmenu>(BentoSubmenu.None) }
    var activePopup by remember {
        mutableStateOf<BentoPopup?>(
            initialPackageName?.takeIf { it.isNotBlank() }?.let { BentoPopup.AppDetail(it) }
        )
    }
    var returnToAllAppsInPane by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var brakeTarget by remember { mutableStateOf<OverviewAppItem?>(null) }

    val csvExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let(settingsViewModel::exportCsvToUri) }

    val jsonExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(settingsViewModel::exportBackupToUri) }

    val jsonImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(settingsViewModel::restoreBackupFromUri) }

    val logExporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri -> uri?.let(settingsViewModel::exportLogToUri) }

    LaunchedEffect(overviewState.actionFeedback) {
        overviewState.actionFeedback?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(settingsState.statusMessage) {
        settingsState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            settingsViewModel.clearStatusMessage()
        }
    }

    if (showDatePicker) {
        CustomDateRangeModal(
            onConfirm = { start, end ->
                viewModel.setCustomDateRange(start, end)
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    brakeTarget?.let { target ->
        AppBrakeBottomSheet(
            appLabel = target.appLabel,
            packageName = target.packageName,
            shizukuReady = overviewState.shizukuReady,
            onForceStop = {
                viewModel.forceStopApp(target.packageName)
                brakeTarget = null
            },
            onSetStandbyRare = {
                viewModel.setStandbyBucket(target.packageName, "rare")
                brakeTarget = null
            },
            onSetStandbyRestricted = {
                viewModel.setStandbyBucket(target.packageName, "restricted")
                brakeTarget = null
            },
            onRestrictBackground = {
                viewModel.restrictBackground(target.packageName)
                brakeTarget = null
            },
            onDismiss = { brakeTarget = null }
        )
    }

    val onCopyLogAction: () -> Unit = {
        val text = settingsViewModel.getDiagnosticLogText()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("AkkuLog Diagnostics", text))
        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
    }

    val onCycleRangeAction: () -> Unit = {
        val next = when (overviewState.timeRange) {
            TimeRange.TODAY -> TimeRange.DAYS_7
            TimeRange.DAYS_7 -> TimeRange.DAYS_30
            TimeRange.DAYS_30 -> TimeRange.ALL_TIME
            else -> TimeRange.TODAY
        }
        viewModel.selectTimeRange(next)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTabletTwoPane = maxWidth >= TABLET_BREAKPOINT

        if (isTabletTwoPane) {
            // TABLET / WIDE TWO-PANE SPLIT VIEW (matching Battery Guru tablet screenshots)
            val effectivePopup: BentoPopup? = when {
                activeSubmenu != BentoSubmenu.None -> null
                activePopup != null -> activePopup
                else -> BentoPopup.BatteryInfo
            }
            val appDetailVm: AppDetailViewModel? = if (effectivePopup is BentoPopup.AppDetail) {
                viewModel(
                    key = "app_detail_${effectivePopup.packageName}",
                    factory = AppDetailViewModel.Factory(effectivePopup.packageName, container)
                )
            } else {
                null
            }

            TabletTwoPaneDashboard(
                overviewState = overviewState,
                healthSummary = healthState.bentoSummary,
                settingsState = settingsState,
                activeSubmenu = activeSubmenu,
                effectivePopup = effectivePopup,
                appDetailViewModel = appDetailVm,
                showBackToAllApps = returnToAllAppsInPane && effectivePopup is BentoPopup.AppDetail,
                snackbarHostState = snackbarHostState,
                onRefresh = viewModel::triggerManualSnapshot,
                onOpenUsageAccess = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                },
                onCycleRange = onCycleRangeAction,
                onSelectPopup = { popup ->
                    returnToAllAppsInPane = false
                    activeSubmenu = BentoSubmenu.None
                    activePopup = popup
                },
                onSelectSubmenu = { submenu ->
                    returnToAllAppsInPane = false
                    activePopup = null
                    activeSubmenu = submenu
                },
                onBackToAllApps = {
                    returnToAllAppsInPane = false
                    activePopup = null
                    activeSubmenu = BentoSubmenu.AllApps
                },
                onSelectTimeRange = { range ->
                    if (range == TimeRange.CUSTOM) showDatePicker = true
                    else viewModel.selectTimeRange(range)
                },
                onSelectPowerContext = viewModel::selectPowerContext,
                onSelectUsageFilter = viewModel::selectUsageFilter,
                onSelectSort = viewModel::selectSortBy,
                onToggleMinorApps = viewModel::toggleShowMinorApps,
                onAppClickFromAllApps = { pkg ->
                    returnToAllAppsInPane = true
                    activeSubmenu = BentoSubmenu.None
                    activePopup = BentoPopup.AppDetail(pkg)
                },
                onBrakeClick = { brakeTarget = it },
                onSelectEtaMode = viewModel::selectEtaMode,
                onSetProviderMode = settingsViewModel::setProviderMode,
                onRequestShizukuPermission = settingsViewModel::requestShizukuPermission,
                onRefreshPermissions = settingsViewModel::refreshPermissionsAndCapabilities,
                onSetSnapshotInterval = settingsViewModel::setSnapshotInterval,
                onSetLiveChargingNotif = settingsViewModel::setLiveChargingNotification,
                onSetAnomalyAlerts = settingsViewModel::setAnomalyAlerts,
                onSetTileOpensApp = settingsViewModel::setTileTapOpensApp,
                onSetAmoledBlack = settingsViewModel::setAmoledBlack,
                onSetAppLanguage = settingsViewModel::setAppLanguage,
                onExportCsv = { csvExporter.launch("akkulog_stats.csv") },
                onExportJson = { jsonExporter.launch("akkulog_backup.json") },
                onRestoreJson = { jsonImporter.launch(arrayOf("application/json")) },
                onSeedDemo = settingsViewModel::seedDemoHistory,
                onResetTracking = settingsViewModel::resetAllTrackingData,
                onApplyProfile = settingsViewModel::applyProfile,
                onRunSnapshotNow = settingsViewModel::runManualSnapshotNow,
                onRunShizukuDiagnostics = settingsViewModel::runShizukuDiagnostics,
                onCopyLog = onCopyLogAction,
                onExportLog = { logExporter.launch("akkulog_diagnostics.txt") },
                onClearLog = settingsViewModel::clearDiagnosticLog,
                onSelectHourBucket = viewModel::selectHourBucket,
                onToggleHighlightApp = viewModel::toggleHighlightApp,
                onSetManualCapacity = settingsViewModel::setManualCapacityOverride,
                onResetManualCapacity = settingsViewModel::resetManualCapacityOverride,
                onRequestAiReport = healthViewModel::requestAiReport,
                onSetBackgroundLiveMode = settingsViewModel::setBackgroundLiveTrackingMode
            )
        } else {
            // PHONE / COMPACT: Single-pane Bento + ModalBottomSheet Popups + Full-Screen Submenus
            activePopup?.let { popup ->
                val appDetailVm: AppDetailViewModel? = if (popup is BentoPopup.AppDetail) {
                    viewModel(
                        key = "app_detail_${popup.packageName}",
                        factory = AppDetailViewModel.Factory(popup.packageName, container)
                    )
                } else {
                    null
                }

                BentoPopupHost(
                    popup = popup,
                    overviewState = overviewState,
                    healthSummary = healthState.bentoSummary,
                    settingsState = settingsState,
                    appDetailViewModel = appDetailVm,
                    onDismiss = { activePopup = null },
                    onSelectEtaMode = viewModel::selectEtaMode,
                    onSetProviderMode = settingsViewModel::setProviderMode,
                    onRequestShizukuPermission = settingsViewModel::requestShizukuPermission,
                    onRefreshPermissions = settingsViewModel::refreshPermissionsAndCapabilities,
                    onOpenUsageAccess = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    },
                    onSetSnapshotInterval = settingsViewModel::setSnapshotInterval,
                    onSetLiveChargingNotif = settingsViewModel::setLiveChargingNotification,
                    onSetAnomalyAlerts = settingsViewModel::setAnomalyAlerts,
                    onSetTileOpensApp = settingsViewModel::setTileTapOpensApp,
                    onSetAmoledBlack = settingsViewModel::setAmoledBlack,
                    onSetAppLanguage = settingsViewModel::setAppLanguage,
                    onExportCsv = { csvExporter.launch("akkulog_stats.csv") },
                    onExportJson = { jsonExporter.launch("akkulog_backup.json") },
                    onRestoreJson = { jsonImporter.launch(arrayOf("application/json")) },
                    onSeedDemo = settingsViewModel::seedDemoHistory,
                    onResetTracking = settingsViewModel::resetAllTrackingData,
                    onSetManualCapacity = settingsViewModel::setManualCapacityOverride,
                    onResetManualCapacity = settingsViewModel::resetManualCapacityOverride,
                    onRequestAiReport = healthViewModel::requestAiReport,
                    onSetBackgroundLiveMode = settingsViewModel::setBackgroundLiveTrackingMode
                )
            }

            when (activeSubmenu) {
                BentoSubmenu.AllApps -> {
                    AllAppsSubmenu(
                        state = overviewState,
                        onBack = { activeSubmenu = BentoSubmenu.None },
                        onSelectTimeRange = { range ->
                            if (range == TimeRange.CUSTOM) showDatePicker = true
                            else viewModel.selectTimeRange(range)
                        },
                        onSelectPowerContext = viewModel::selectPowerContext,
                        onSelectUsageFilter = viewModel::selectUsageFilter,
                        onSelectSort = viewModel::selectSortBy,
                        onToggleMinorApps = viewModel::toggleShowMinorApps,
                        onAppClick = { pkg -> activePopup = BentoPopup.AppDetail(pkg) },
                        onBrakeClick = { brakeTarget = it },
                        onSelectHourBucket = viewModel::selectHourBucket,
                        onToggleHighlightApp = viewModel::toggleHighlightApp
                    )
                }

                BentoSubmenu.ShizukuActions -> {
                    ShizukuActionsSubmenu(
                        state = settingsState,
                        onBack = { activeSubmenu = BentoSubmenu.None },
                        onRefresh = settingsViewModel::refreshPermissionsAndCapabilities,
                        onRequestPermission = settingsViewModel::requestShizukuPermission,
                        onApplyProfile = settingsViewModel::applyProfile
                    )
                }

                BentoSubmenu.DiagnosticsLog -> {
                    DiagnosticsLogSubmenu(
                        state = settingsState,
                        onBack = { activeSubmenu = BentoSubmenu.None },
                        onRunSnapshotNow = settingsViewModel::runManualSnapshotNow,
                        onRunShizukuDiagnostics = settingsViewModel::runShizukuDiagnostics,
                        onCopyLog = onCopyLogAction,
                        onExportLog = { logExporter.launch("akkulog_diagnostics.txt") },
                        onClearLog = settingsViewModel::clearDiagnosticLog
                    )
                }

                BentoSubmenu.None -> {
                    PortraitBentoDashboardContent(
                        overviewState = overviewState,
                        healthSummary = healthState.bentoSummary,
                        snackbarHostState = snackbarHostState,
                        onRefresh = viewModel::triggerManualSnapshot,
                        onOpenUsageAccess = {
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                        },
                        onCycleRange = onCycleRangeAction,
                        onOpenPopup = { activePopup = it },
                        onOpenSubmenu = { activeSubmenu = it }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TabletTwoPaneDashboard(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    settingsState: SettingsUiState,
    activeSubmenu: BentoSubmenu,
    effectivePopup: BentoPopup?,
    appDetailViewModel: AppDetailViewModel?,
    showBackToAllApps: Boolean,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onCycleRange: () -> Unit,
    onSelectPopup: (BentoPopup) -> Unit,
    onSelectSubmenu: (BentoSubmenu) -> Unit,
    onBackToAllApps: () -> Unit,
    onSelectTimeRange: (TimeRange) -> Unit,
    onSelectPowerContext: (com.akku.tracker.domain.model.PowerContextFilter) -> Unit,
    onSelectUsageFilter: (com.akku.tracker.domain.model.UsageFilter) -> Unit,
    onSelectSort: (com.akku.tracker.domain.model.AppSortBy) -> Unit,
    onToggleMinorApps: () -> Unit,
    onAppClickFromAllApps: (String) -> Unit,
    onBrakeClick: (OverviewAppItem) -> Unit,
    onSelectEtaMode: (EtaMode) -> Unit,
    onSetProviderMode: (com.akku.tracker.domain.model.ProviderMode) -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSetSnapshotInterval: (Int) -> Unit,
    onSetLiveChargingNotif: (Boolean) -> Unit,
    onSetAnomalyAlerts: (Boolean) -> Unit,
    onSetTileOpensApp: (Boolean) -> Unit,
    onSetAmoledBlack: (Boolean) -> Unit,
    onSetAppLanguage: (String) -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onRestoreJson: () -> Unit,
    onSeedDemo: () -> Unit,
    onResetTracking: () -> Unit,
    onApplyProfile: (com.akku.tracker.domain.model.PowerProfile) -> Unit,
    onRunSnapshotNow: () -> Unit,
    onRunShizukuDiagnostics: () -> Unit,
    onCopyLog: () -> Unit,
    onExportLog: () -> Unit,
    onClearLog: () -> Unit,
    onSelectHourBucket: (Long?) -> Unit = {},
    onToggleHighlightApp: (String?) -> Unit = {},
    onSetManualCapacity: (Double) -> Unit = {},
    onResetManualCapacity: () -> Unit = {},
    onRequestAiReport: () -> Unit = {},
    onSetBackgroundLiveMode: (BackgroundLiveTrackingMode) -> Unit = {}
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            BentoTopBar(
                overviewState = overviewState,
                onOpenShizukuActions = { onSelectSubmenu(BentoSubmenu.ShizukuActions) },
                onRefresh = onRefresh,
                onOpenSettings = { onSelectPopup(BentoPopup.GeneralSettings) }
            )
        }
    ) { padding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left Pane: Bento Cards Overview (46%)
            BentoCardsLazyColumn(
                overviewState = overviewState,
                healthSummary = healthSummary,
                selectedPopup = effectivePopup,
                selectedSubmenu = activeSubmenu,
                onOpenUsageAccess = onOpenUsageAccess,
                onCycleRange = onCycleRange,
                onOpenPopup = onSelectPopup,
                onOpenSubmenu = onSelectSubmenu,
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight()
            )

            // Right Pane: Live Detail / Submenu Container (54%)
            Surface(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight()
                    .padding(bottom = 8.dp),
                shape = HeroCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (showBackToAllApps) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onBackToAllApps) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.bento_all_apps))
                            }
                        }
                    }

                    when (activeSubmenu) {
                        BentoSubmenu.AllApps -> {
                            AllAppsSubmenuBody(
                                state = overviewState,
                                onSelectTimeRange = onSelectTimeRange,
                                onSelectPowerContext = onSelectPowerContext,
                                onSelectUsageFilter = onSelectUsageFilter,
                                onSelectSort = onSelectSort,
                                onToggleMinorApps = onToggleMinorApps,
                                onAppClick = onAppClickFromAllApps,
                                onBrakeClick = onBrakeClick,
                                showHeaderTitle = true,
                                onSelectHourBucket = onSelectHourBucket,
                                onToggleHighlightApp = onToggleHighlightApp
                            )
                        }

                        BentoSubmenu.ShizukuActions -> {
                            ShizukuActionsSubmenuBody(
                                state = settingsState,
                                onRefresh = onRefreshPermissions,
                                onRequestPermission = onRequestShizukuPermission,
                                onApplyProfile = onApplyProfile,
                                showHeaderTitle = true
                            )
                        }

                        BentoSubmenu.DiagnosticsLog -> {
                            DiagnosticsLogSubmenuBody(
                                state = settingsState,
                                onRunSnapshotNow = onRunSnapshotNow,
                                onRunShizukuDiagnostics = onRunShizukuDiagnostics,
                                onCopyLog = onCopyLog,
                                onExportLog = onExportLog,
                                onClearLog = onClearLog,
                                showHeaderTitle = true
                            )
                        }

                        BentoSubmenu.None -> {
                            if (effectivePopup != null) {
                                BentoPopupContent(
                                    popup = effectivePopup,
                                    overviewState = overviewState,
                                    healthSummary = healthSummary,
                                    settingsState = settingsState,
                                    appDetailViewModel = appDetailViewModel,
                                    onSelectEtaMode = onSelectEtaMode,
                                    onSetProviderMode = onSetProviderMode,
                                    onRequestShizukuPermission = onRequestShizukuPermission,
                                    onRefreshPermissions = onRefreshPermissions,
                                    onOpenUsageAccess = onOpenUsageAccess,
                                    onSetSnapshotInterval = onSetSnapshotInterval,
                                    onSetLiveChargingNotif = onSetLiveChargingNotif,
                                    onSetAnomalyAlerts = onSetAnomalyAlerts,
                                    onSetTileOpensApp = onSetTileOpensApp,
                                    onSetAmoledBlack = onSetAmoledBlack,
                                    onSetAppLanguage = onSetAppLanguage,
                                    onExportCsv = onExportCsv,
                                    onExportJson = onExportJson,
                                    onRestoreJson = onRestoreJson,
                                    onSeedDemo = onSeedDemo,
                                    onResetTracking = onResetTracking,
                                    onSetManualCapacity = onSetManualCapacity,
                                    onResetManualCapacity = onResetManualCapacity,
                                    onRequestAiReport = onRequestAiReport,
                                    onSetBackgroundLiveMode = onSetBackgroundLiveMode
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PortraitBentoDashboardContent(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onCycleRange: () -> Unit,
    onOpenPopup: (BentoPopup) -> Unit,
    onOpenSubmenu: (BentoSubmenu) -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            BentoTopBar(
                overviewState = overviewState,
                onOpenShizukuActions = { onOpenSubmenu(BentoSubmenu.ShizukuActions) },
                onRefresh = onRefresh,
                onOpenSettings = { onOpenPopup(BentoPopup.GeneralSettings) }
            )
        }
    ) { padding ->
        BentoCardsLazyColumn(
            overviewState = overviewState,
            healthSummary = healthSummary,
            selectedPopup = null,
            selectedSubmenu = BentoSubmenu.None,
            onOpenUsageAccess = onOpenUsageAccess,
            onCycleRange = onCycleRange,
            onOpenPopup = onOpenPopup,
            onOpenSubmenu = onOpenSubmenu,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BentoTopBar(
    overviewState: OverviewUiState,
    onOpenShizukuActions: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit
) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium
                )
                ProviderStatusBadge(source = overviewState.activeSource)
            }
        },
        actions = {
            IconButton(onClick = onOpenShizukuActions) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = stringResource(R.string.nav_actions)
                )
            }
            IconButton(onClick = onRefresh, enabled = !overviewState.isRefreshing) {
                if (overviewState.isRefreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_capture_now)
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.nav_settings)
                )
            }
        }
    )
}

@Composable
private fun BentoCardsLazyColumn(
    overviewState: OverviewUiState,
    healthSummary: BentoHealthAndSessionSummary,
    selectedPopup: BentoPopup?,
    selectedSubmenu: BentoSubmenu,
    onOpenUsageAccess: () -> Unit,
    onCycleRange: () -> Unit,
    onOpenPopup: (BentoPopup) -> Unit,
    onOpenSubmenu: (BentoSubmenu) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val chargeColor = if (isDark) BatteryChargeGreenDark else BatteryChargeGreen
    val dischargeColor = if (isDark) BatteryDischargeCoralDark else BatteryDischargeCoral
    val darkPillBg = if (isDark) DarkBadgePillDark else DarkBadgePillLight
    val darkPillFg = if (isDark) Color(0xFF1A1740) else Color.White
    val telemetry = overviewState.liveTelemetry
    val activeBorder = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)

    LazyColumn(
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!overviewState.hasUsageAccess && !overviewState.shizukuReady) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenUsageAccess),
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.diag_banner_usage_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.diag_banner_usage_desc),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        // 1. HERO BENTO CARD: Akkuinfo (Circular Ring + Segmented Forecast Bars)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPopup(BentoPopup.BatteryInfo) },
                shape = HeroCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (selectedPopup == BentoPopup.BatteryInfo) activeBorder else null
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bento_battery_info),
                            style = MaterialTheme.typography.titleMedium
                        )

                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (telemetry.isCharging) {
                                        Icons.Rounded.BatteryChargingFull
                                    } else {
                                        Icons.Rounded.PowerSettingsNew
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = if (telemetry.isCharging) chargeColor else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(
                                        if (telemetry.isCharging) R.string.bento_state_charging else R.string.bento_state_discharging
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val reduced = LocalReducedMotion.current
                        val animPercent by animateIntAsState(
                            targetValue = telemetry.batteryPercent,
                            animationSpec = if (reduced) snap() else expressiveSpringSpec(),
                            label = "hero_battery_pct"
                        )
                        CircularRingGauge(
                            progress = animPercent / 100f,
                            centerText = "${animPercent}%",
                            ringSize = 86.dp,
                            strokeWidth = 8.dp,
                            accentColor = if (telemetry.isCharging) chargeColor else MaterialTheme.colorScheme.primary
                        )

                        SegmentedForecastBars(
                            batteryPercent = telemetry.batteryPercent,
                            isCharging = telemetry.isCharging,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. BENTO ROW: Verbleibend & Aktuelle Sitzung
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.BatteryInfo) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_remaining))

                        val etaCache = overviewState.etaCache
                        val currentDisEta = etaCache?.currentDischargingEta()
                        val mainRuntime = if (etaCache?.isCharging == true) {
                            val mins = etaCache.chargingEta?.minutesTo80 ?: etaCache.chargingEta?.minutesTo100
                            mins?.let { formatDurationMinutes(it) } ?: stringResource(R.string.notif_charged_full)
                        } else if (currentDisEta != null && currentDisEta.confidenceLow && currentDisEta.mode != EtaMode.LIVE_TREND) {
                            stringResource(R.string.calibration_eta_learning)
                        } else {
                            currentDisEta?.let { formatDurationMinutes(it.remainingMinutes) } ?: "—"
                        }
                        val clockSub = if (etaCache?.isCharging == true) {
                            val target = etaCache.chargingEta?.target80AtMillis ?: etaCache.chargingEta?.target100AtMillis
                            target?.let { stringResource(R.string.tile_eta_until, formatClockTime(it)) } ?: ""
                        } else {
                            etaCache?.currentDischargingEta()?.let {
                                stringResource(R.string.tile_eta_until, formatClockTime(it.estimatedEmptyAtMillis))
                            } ?: stringResource(R.string.tile_eta_no_data)
                        }

                        Text(
                            text = mainRuntime,
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = clockSub,
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.CurrentSession) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (selectedPopup == BentoPopup.CurrentSession) activeBorder else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_current_session))

                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "-${healthSummary.sessionPercentDelta}%",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                fontWeight = FontWeight.Bold,
                                color = dischargeColor
                            )
                            Text(
                                text = formatMah(healthSummary.sessionMahDelta),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "${formatDurationMs(overviewState.screenOnTimeMs)} ${stringResource(R.string.metric_sot)}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        WavySparkline(
                            values = healthSummary.currentSeries.map { it.value },
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 3. BENTO ROW: Akkuzustand & Akku-Score
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.BatteryHealth) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = if (selectedPopup == BentoPopup.BatteryHealth) activeBorder else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_battery_health))
                        val cal = healthSummary.calibration

                        AnimatedContent(targetState = cal.isHealthCalibrated, label = "card_health_cal") { calibrated ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (calibrated) "${healthSummary.healthPercent}%" else stringResource(R.string.calibration_measuring),
                                    style = MaterialTheme.typography.headlineSmall.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Surface(shape = PillShape, color = darkPillBg) {
                                    Text(
                                        text = if (calibrated) {
                                            "${healthSummary.estimatedCapacityMah.toInt()} / ${healthSummary.designCapacityMah.toInt()} mAh"
                                        } else {
                                            "${cal.completedQualifyingCharges}/${cal.requiredQualifyingCharges} · ${healthSummary.designCapacityMah.toInt()} mAh"
                                        },
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = darkPillFg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (calibrated) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = if (calibrated) {
                                            stringResource(R.string.bento_verified)
                                        } else {
                                            stringResource(
                                                R.string.calibration_charges_short,
                                                cal.remainingChargesNeeded
                                            )
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.WeeklySummary) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (selectedPopup == BentoPopup.WeeklySummary) activeBorder else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_weekly_score))

                        val scoreVal = healthSummary.batteryScore
                        val calScore = healthSummary.calibration
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularRingGauge(
                                progress = if (scoreVal != null) scoreVal / 100f else (calScore.observedUsageDays.toFloat() / calScore.requiredUsageDays.coerceAtLeast(1)).coerceIn(0.08f, 1f),
                                centerText = scoreVal?.toString() ?: "—",
                                ringSize = 54.dp,
                                strokeWidth = 6.dp
                            )
                            Column {
                                Surface(
                                    shape = PillShape,
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (scoreVal != null) R.string.bento_rating_good else R.string.calibration_measuring
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = if (scoreVal != null) {
                                        String.format(
                                            Locale.getDefault(),
                                            "%.1f %s",
                                            healthSummary.cycleCount,
                                            stringResource(R.string.health_cycles)
                                        )
                                    } else {
                                        stringResource(
                                            R.string.calibration_days_short,
                                            calScore.observedUsageDays,
                                            calScore.requiredUsageDays
                                        )
                                    },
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
        }

        // 4. BENTO ROW: Stromfluss & Akkutemperatur
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.CurrentFlow) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (selectedPopup == BentoPopup.CurrentFlow) activeBorder else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_current_flow))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            val reducedCur = LocalReducedMotion.current
                            val animMa by animateIntAsState(
                                targetValue = telemetry.currentMa,
                                animationSpec = if (reducedCur) snap() else expressiveSpringSpec(),
                                label = "live_ma"
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LivePulseDot(color = if (telemetry.isCharging) chargeColor else MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "$animMa mA",
                                    style = MaterialTheme.typography.titleLarge.tabular(),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(Locale.getDefault(), "%.1f W", telemetry.powerWatts),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.getDefault(), "%.0f mV", telemetry.voltageVolts * 1000.0),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val curSpark = if (overviewState.liveCurrentBuffer.size >= 4) {
                            overviewState.liveCurrentBuffer.map { it.value }
                        } else {
                            healthSummary.currentSeries.map { it.value }
                        }
                        WavySparkline(
                            values = curSpark,
                            color = if (telemetry.isCharging) chargeColor else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenPopup(BentoPopup.Temperature) },
                    shape = ExpressiveCardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (selectedPopup == BentoPopup.Temperature) activeBorder else null
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BentoCardHeader(title = stringResource(R.string.bento_battery_temp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = String.format(Locale.getDefault(), "%.1f °C", telemetry.temperatureCelsius),
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                fontWeight = FontWeight.Bold
                            )
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = String.format(Locale.getDefault(), "↑ %.1f", healthSummary.maxTempCelsius),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = String.format(Locale.getDefault(), "↓ %.1f", healthSummary.minTempCelsius),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        val tmpSpark = if (overviewState.liveTempBuffer.size >= 4) {
                            overviewState.liveTempBuffer.map { it.value }
                        } else {
                            healthSummary.tempSeries.map { it.value }
                        }
                        WavySparkline(
                            values = tmpSpark,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // 5. FULL-WIDTH BENTO CARD: App-Nutzung
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = ExpressiveCardShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = if (selectedSubmenu == BentoSubmenu.AllApps) activeBorder else null
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bento_app_usage),
                            style = MaterialTheme.typography.titleMedium
                        )

                        Surface(
                            shape = PillShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.clickable(onClick = onCycleRange)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        when (overviewState.timeRange) {
                                            TimeRange.TODAY -> R.string.range_today
                                            TimeRange.DAYS_7 -> R.string.range_7d
                                            TimeRange.DAYS_30 -> R.string.range_30d
                                            TimeRange.ALL_TIME -> R.string.range_all
                                            TimeRange.CUSTOM -> R.string.range_custom
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatMah(overviewState.totalMah),
                            style = MaterialTheme.typography.headlineMedium.tabular(),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${formatDurationMs(overviewState.screenOnTimeMs)} ${stringResource(R.string.metric_sot)}",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }

                    if (overviewState.apps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.state_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val topPreviewApps = overviewState.apps.take(4)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            topPreviewApps.forEach { app ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenPopup(BentoPopup.AppDetail(app.packageName)) }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AppIcon(
                                        packageName = app.packageName,
                                        appLabel = app.appLabel,
                                        isUninstalled = app.isUninstalled,
                                        size = 32.dp
                                    )
                                    Text(
                                        text = app.appLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${formatMah(app.displayMah)} · ${app.displayPercent}%",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = formatDurationMs(app.displayTimeMs),
                                        style = MaterialTheme.typography.labelMedium.tabular(),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenSubmenu(BentoSubmenu.AllApps) }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bento_open_all_apps),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 6. WERKZEUGE SECTION
        item {
            Text(
                text = stringResource(R.string.bento_tools_section),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BentoToolTile(
                        icon = Icons.Rounded.Bolt,
                        iconTint = MaterialTheme.colorScheme.primary,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        label = stringResource(R.string.bento_tool_shizuku),
                        selected = selectedSubmenu == BentoSubmenu.ShizukuActions,
                        onClick = { onOpenSubmenu(BentoSubmenu.ShizukuActions) },
                        modifier = Modifier.weight(1f)
                    )
                    BentoToolTile(
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = MaterialTheme.colorScheme.tertiary,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        label = stringResource(R.string.bento_tool_alerts),
                        selected = selectedPopup == BentoPopup.AlertsAndTile,
                        onClick = { onOpenPopup(BentoPopup.AlertsAndTile) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BentoToolTile(
                        icon = Icons.Rounded.CloudDownload,
                        iconTint = MaterialTheme.colorScheme.secondary,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        label = stringResource(R.string.bento_tool_export),
                        selected = selectedPopup == BentoPopup.ExportAndBackup,
                        onClick = { onOpenPopup(BentoPopup.ExportAndBackup) },
                        modifier = Modifier.weight(1f)
                    )
                    BentoToolTile(
                        icon = Icons.Rounded.BugReport,
                        iconTint = MaterialTheme.colorScheme.error,
                        iconBg = MaterialTheme.colorScheme.errorContainer,
                        label = stringResource(R.string.bento_tool_diagnostics),
                        selected = selectedSubmenu == BentoSubmenu.DiagnosticsLog,
                        onClick = { onOpenSubmenu(BentoSubmenu.DiagnosticsLog) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun BentoCardHeader(title: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun BentoToolTile(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = ListItemCardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
                color = iconBg
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateRangeModal(
    onConfirm: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val pickerState = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = pickerState.selectedStartDateMillis
                    val end = pickerState.selectedEndDateMillis ?: start
                    if (start != null && end != null) onConfirm(start, end)
                    else onDismiss()
                }
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    ) {
        DateRangePicker(state = pickerState, modifier = Modifier.weight(1f, fill = false))
    }
}

private fun previewSampleData(): Pair<OverviewUiState, BentoHealthAndSessionSummary> {
    val now = 1_765_746_000_000L
    val overview = OverviewUiState(
        isLoading = false,
        totalMah = 652.0,
        totalPercentOfCapacity = 13,
        screenOnTimeMs = 6_420_000L,
        activeSource = DataSource.SHIZUKU,
        lastSnapshotMillis = now,
        shizukuReady = true,
        hasUsageAccess = true,
        liveTelemetry = LiveSensorTelemetry(
            batteryPercent = 83,
            isCharging = false,
            currentMa = 632,
            powerWatts = 2.5,
            voltageVolts = 3.943,
            temperatureCelsius = 33.7f
        ),
        etaCache = EtaSnapshotCache(
            updatedAtMillis = now,
            batteryLevelPercent = 83,
            isCharging = false,
            activeMode = EtaMode.DAILY_MIX,
            dischargingEtas = listOf(
                EtaEstimate(EtaMode.DAILY_MIX, 1353L, now + 1353L * 60_000L, 185.0),
                EtaEstimate(EtaMode.LIVE_TREND, 372L, now + 372L * 60_000L, 632.0),
                EtaEstimate(EtaMode.PURE_STANDBY, 3948L, now + 3948L * 60_000L, 62.0)
            )
        ),
        apps = listOf(
            OverviewAppItem("com.google.android.youtube", "YouTube", false, 340.0, 340.0, 0.0, 3_600_000L, 600_000L, 3_600_000L, 12, 200.0, sharePercent = 0.52f, displayPercent = 52),
            OverviewAppItem("com.android.chrome", "Chrome", false, 180.0, 180.0, 0.0, 1_800_000L, 300_000L, 1_800_000L, 10, 180.0, sharePercent = 0.28f, displayPercent = 28)
        )
    )
    val health = BentoHealthAndSessionSummary(
        estimatedCapacityMah = 4683.0,
        designCapacityMah = 5000.0,
        healthPercent = 94,
        cycleCount = 21.0,
        batteryScore = 82,
        sessionPercentDelta = 17,
        sessionMahDelta = 1001.0,
        minTempCelsius = 27.7f,
        maxTempCelsius = 34.1f
    )
    return overview to health
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "Phone Portrait Light")
@Preview(showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Phone Portrait Dark")
@Composable
private fun PortraitBentoDashboardPreview() {
    val (overview, health) = previewSampleData()
    AkkuTheme(dynamicColor = false) {
        PortraitBentoDashboardContent(
            overviewState = overview,
            healthSummary = health,
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onOpenUsageAccess = {},
            onCycleRange = {},
            onOpenPopup = {},
            onOpenSubmenu = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 1024, heightDp = 640, name = "Tablet Split View")
@Composable
private fun TabletSplitDashboardPreview() {
    val (overview, health) = previewSampleData()
    AkkuTheme(dynamicColor = false) {
        TabletTwoPaneDashboard(
            overviewState = overview,
            healthSummary = health,
            settingsState = SettingsUiState(),
            activeSubmenu = BentoSubmenu.None,
            effectivePopup = BentoPopup.BatteryInfo,
            appDetailViewModel = null,
            showBackToAllApps = false,
            snackbarHostState = remember { SnackbarHostState() },
            onRefresh = {},
            onOpenUsageAccess = {},
            onCycleRange = {},
            onSelectPopup = {},
            onSelectSubmenu = {},
            onBackToAllApps = {},
            onSelectTimeRange = {},
            onSelectPowerContext = {},
            onSelectUsageFilter = {},
            onSelectSort = {},
            onToggleMinorApps = {},
            onAppClickFromAllApps = {},
            onBrakeClick = {},
            onSelectEtaMode = {},
            onSetProviderMode = {},
            onRequestShizukuPermission = {},
            onRefreshPermissions = {},
            onSetSnapshotInterval = {},
            onSetLiveChargingNotif = {},
            onSetAnomalyAlerts = {},
            onSetTileOpensApp = {},
            onSetAmoledBlack = {},
            onSetAppLanguage = {},
            onExportCsv = {},
            onExportJson = {},
            onRestoreJson = {},
            onSeedDemo = {},
            onResetTracking = {},
            onApplyProfile = {},
            onRunSnapshotNow = {},
            onRunShizukuDiagnostics = {},
            onCopyLog = {},
            onExportLog = {},
            onClearLog = {}
        )
    }
}
