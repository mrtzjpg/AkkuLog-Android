package com.akku.tracker

import android.content.Context
import com.akku.tracker.data.db.AkkuDatabase
import com.akku.tracker.data.prefs.PreferencesRepository
import com.akku.tracker.data.provider.BatteryCapacityDetector
import com.akku.tracker.data.provider.BluetoothBatteryInspector
import com.akku.tracker.data.provider.DeviceHardwareSampler
import com.akku.tracker.data.provider.HybridBatteryProvider
import com.akku.tracker.data.provider.InstalledAppsInspector
import com.akku.tracker.data.provider.ShizukuBatteryProvider
import com.akku.tracker.data.provider.StandardApiProvider
import com.akku.tracker.data.repository.BatteryRepository
import com.akku.tracker.data.shizuku.ShizukuBridge
import com.akku.tracker.data.shizuku.ShizukuPowerActionsManager
import com.akku.tracker.system.AiBatteryReportController
import com.akku.tracker.system.AnomalyNotificationManager
import com.akku.tracker.system.ChargingLiveNotificationManager
import com.akku.tracker.system.LiveTelemetryBuffer
import com.akku.tracker.system.SnapshotCoordinator

class AkkuAppContainer(context: Context) {

    val database: AkkuDatabase = AkkuDatabase.build(context)
    val preferencesRepository = PreferencesRepository(context)
    val appsInspector = InstalledAppsInspector(context)
    val bluetoothInspector = BluetoothBatteryInspector(context)
    val hardwareSampler = DeviceHardwareSampler(context)
    val shizukuBridge = ShizukuBridge(context)
    val shizukuPowerActionsManager = ShizukuPowerActionsManager(shizukuBridge)
    val capacityDetector = BatteryCapacityDetector(context, shizukuBridge)
    val aiReportController = AiBatteryReportController(context)

    val shizukuProvider = ShizukuBatteryProvider(
        shizukuBridge = shizukuBridge,
        hardwareSampler = hardwareSampler,
        appsInspector = appsInspector
    )
    val standardProvider = StandardApiProvider(
        context = context,
        hardwareSampler = hardwareSampler,
        appsInspector = appsInspector
    )
    val hybridProvider = HybridBatteryProvider(
        shizukuBridge = shizukuBridge,
        shizukuProvider = shizukuProvider,
        standardProvider = standardProvider,
        preferencesRepository = preferencesRepository
    )

    val batteryRepository = BatteryRepository(
        database = database,
        appsInspector = appsInspector
    )

    val liveTelemetryBuffer = LiveTelemetryBuffer(
        repository = batteryRepository
    )

    val chargingLiveNotificationManager = ChargingLiveNotificationManager(context)
    val anomalyNotificationManager = AnomalyNotificationManager(context)

    val snapshotCoordinator = SnapshotCoordinator(
        context = context,
        dataProvider = hybridProvider,
        hardwareSampler = hardwareSampler,
        capacityDetector = capacityDetector,
        standardProvider = standardProvider,
        appsInspector = appsInspector,
        repository = batteryRepository,
        preferencesRepository = preferencesRepository,
        chargingNotificationManager = chargingLiveNotificationManager,
        anomalyNotificationManager = anomalyNotificationManager
    )
}
