package com.akku.tracker.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.akku.tracker.BuildConfig
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.shizuku.IShellUserService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

enum class ShizukuAvailability {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

data class ShizukuDiagnostics(
    val availability: ShizukuAvailability,
    val packageInstalled: Boolean,
    val managerVersion: String?,
    val pingBinder: Boolean,
    val serverVersion: Int?,
    val serverUid: Int?,
    val permissionGranted: Boolean,
    val idCommandOutput: String?,
    val batteryStatsLines: Int?,
    val batteryStatsBytes: Int?,
    val lastError: String?
)

class ShizukuBridge(private val context: Context) {

    private val mutex = Mutex()
    private val initialized = AtomicBoolean(false)

    private val _availabilityFlow = MutableStateFlow(ShizukuAvailability.NOT_RUNNING)
    val availabilityFlow: StateFlow<ShizukuAvailability> = _availabilityFlow.asStateFlow()

    @Volatile
    private var lastDiagnosticError: String? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        AppLogger.i(TAG, "onBinderReceived callback triggered")
        refreshAvailabilitySync()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        AppLogger.w(TAG, "onBinderDead callback triggered")
        refreshAvailabilitySync()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        AppLogger.i(TAG, "onRequestPermissionResult code=$requestCode grantResult=$grantResult")
        refreshAvailabilitySync()
    }

    fun initialize() {
        if (!initialized.compareAndSet(false, true)) {
            refreshAvailabilitySync()
            return
        }
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            AppLogger.d(TAG, "Shizuku sticky binder/dead/permission listeners registered")
        }.onFailure { err ->
            lastDiagnosticError = "${err.javaClass.simpleName}: ${err.message}"
            AppLogger.w(TAG, "Failed to register Shizuku listeners", err)
        }
        refreshAvailabilitySync()
    }

    fun getShizukuManagerVersion(): String? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName ?: "?"} ($code)"
        } catch (_: PackageManager.NameNotFoundException) {
            null
        } catch (t: Throwable) {
            AppLogger.w(TAG, "Error querying Shizuku manager package", t)
            null
        }
    }

    fun isShizukuPackageInstalled(): Boolean = getShizukuManagerVersion() != null

    fun refreshAvailabilitySync(): ShizukuAvailability {
        val state = evaluateCurrentState()
        _availabilityFlow.value = state
        return state
    }

    fun checkAvailability(): ShizukuAvailability = refreshAvailabilitySync()

    suspend fun awaitAvailability(timeoutMs: Long = BINDER_WAIT_TIMEOUT_MS): ShizukuAvailability {
        initialize()

        val managerVer = getShizukuManagerVersion()
        if (managerVer == null) {
            AppLogger.w(TAG, "Package $SHIZUKU_PACKAGE not found -> NOT_INSTALLED")
            _availabilityFlow.value = ShizukuAvailability.NOT_INSTALLED
            return ShizukuAvailability.NOT_INSTALLED
        }

        val immediate = evaluateCurrentState()
        if (immediate == ShizukuAvailability.READY || immediate == ShizukuAvailability.PERMISSION_REQUIRED) {
            _availabilityFlow.value = immediate
            return immediate
        }

        runCatching {
            ShizukuProvider.requestBinderForNonProviderProcess(context)
        }.onFailure { err ->
            AppLogger.d(TAG, "requestBinderForNonProviderProcess note: ${err.message}")
        }

        val received = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val completed = AtomicBoolean(false)
                var tempListener: Shizuku.OnBinderReceivedListener? = null
                tempListener = Shizuku.OnBinderReceivedListener {
                    if (completed.compareAndSet(false, true)) {
                        tempListener?.let { l -> runCatching { Shizuku.removeBinderReceivedListener(l) } }
                        if (cont.isActive) cont.resume(true)
                    }
                }
                cont.invokeOnCancellation {
                    tempListener?.let { l -> runCatching { Shizuku.removeBinderReceivedListener(l) } }
                }

                runCatching {
                    Shizuku.addBinderReceivedListenerSticky(tempListener)
                    if (Shizuku.pingBinder() && completed.compareAndSet(false, true)) {
                        runCatching { Shizuku.removeBinderReceivedListener(tempListener) }
                        if (cont.isActive) cont.resume(true)
                    }
                }.onFailure { err ->
                    lastDiagnosticError = "${err.javaClass.simpleName}: ${err.message}"
                    AppLogger.w(TAG, "Failed adding temporary binder listener", err)
                    if (completed.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(false)
                    }
                }
            }
        } ?: false

        val finalState = evaluateCurrentState()
        AppLogger.i(TAG, "awaitAvailability(manager=$managerVer, received=$received) -> $finalState")
        _availabilityFlow.value = finalState
        return finalState
    }

    private fun evaluateCurrentState(): ShizukuAvailability {
        if (!isShizukuPackageInstalled()) {
            return ShizukuAvailability.NOT_INSTALLED
        }
        return try {
            val alive = Shizuku.pingBinder()
            if (!alive) {
                AppLogger.d(TAG, "evaluateCurrentState: pingBinder() == false -> NOT_RUNNING")
                ShizukuAvailability.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                AppLogger.w(TAG, "evaluateCurrentState: pre-v11 server unsupported -> NOT_RUNNING")
                ShizukuAvailability.NOT_RUNNING
            } else {
                val perm = Shizuku.checkSelfPermission()
                val version = runCatching { Shizuku.getVersion() }.getOrNull()
                val uid = runCatching { Shizuku.getUid() }.getOrNull()
                if (perm == PackageManager.PERMISSION_GRANTED) {
                    lastDiagnosticError = null
                    AppLogger.d(TAG, "evaluateCurrentState: READY (api=$version, uid=$uid)")
                    ShizukuAvailability.READY
                } else {
                    AppLogger.i(TAG, "evaluateCurrentState: PERMISSION_REQUIRED (api=$version, uid=$uid, perm=$perm)")
                    ShizukuAvailability.PERMISSION_REQUIRED
                }
            }
        } catch (t: Throwable) {
            lastDiagnosticError = "${t.javaClass.simpleName}: ${t.message}"
            AppLogger.e(TAG, "Exception during evaluateCurrentState()", t)
            ShizukuAvailability.NOT_RUNNING
        }
    }

    fun requestPermission(requestCode: Int = REQUEST_CODE_SHIZUKU) {
        initialize()
        try {
            if (!isShizukuPackageInstalled()) {
                _availabilityFlow.value = ShizukuAvailability.NOT_INSTALLED
                AppLogger.w(TAG, "requestPermission aborted: Shizuku not installed")
                return
            }
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                val perm = Shizuku.checkSelfPermission()
                if (perm != PackageManager.PERMISSION_GRANTED) {
                    AppLogger.i(TAG, "Requesting Shizuku permission (code=$requestCode)")
                    Shizuku.requestPermission(requestCode)
                } else {
                    _availabilityFlow.value = ShizukuAvailability.READY
                }
            } else {
                AppLogger.w(TAG, "Cannot request permission: pingBinder=${Shizuku.pingBinder()}")
            }
        } catch (t: Throwable) {
            lastDiagnosticError = "${t.javaClass.simpleName}: ${t.message}"
            AppLogger.e(TAG, "Error requesting Shizuku permission", t)
        }
    }

    suspend fun runDiagnostics(): ShizukuDiagnostics = withContext(Dispatchers.IO) {
        AppLogger.i(TAG, "=== Starting Shizuku Diagnostics (SDK=${Build.VERSION.SDK_INT}) ===")
        val managerVer = getShizukuManagerVersion()
        val availability = awaitAvailability(BINDER_WAIT_TIMEOUT_MS)
        val ping = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val serverVersion = if (ping) runCatching { Shizuku.getVersion() }.getOrNull() else null
        val serverUid = if (ping) runCatching { Shizuku.getUid() }.getOrNull() else null
        val permGranted = if (ping) {
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        } else {
            false
        }

        var idOutput: String? = null
        var statsLines: Int? = null
        var statsBytes: Int? = null
        var error: String? = lastDiagnosticError

        if (availability == ShizukuAvailability.READY) {
            val idRes = runCommand("id")
            idRes.onSuccess {
                idOutput = it.trim()
                AppLogger.i(TAG, "Diagnostics `id` -> $idOutput")
            }.onFailure { err ->
                error = err.message
                AppLogger.e(TAG, "Diagnostics `id` failed", err)
            }

            val statsRes = runCommand("dumpsys", "batterystats", "--checkin")
            statsRes.onSuccess { raw ->
                statsBytes = raw.toByteArray(Charsets.UTF_8).size
                statsLines = raw.lineSequence().count { it.isNotBlank() }
                AppLogger.i(TAG, "Diagnostics `dumpsys batterystats --checkin` -> $statsLines lines, $statsBytes bytes")
            }.onFailure { err ->
                error = err.message
                AppLogger.e(TAG, "Diagnostics `dumpsys batterystats --checkin` failed", err)
            }
        } else {
            AppLogger.w(TAG, "Diagnostics skipped shell commands because state=$availability (ping=$ping, perm=$permGranted)")
        }

        ShizukuDiagnostics(
            availability = availability,
            packageInstalled = managerVer != null,
            managerVersion = managerVer,
            pingBinder = ping,
            serverVersion = serverVersion,
            serverUid = serverUid,
            permissionGranted = permGranted,
            idCommandOutput = idOutput,
            batteryStatsLines = statsLines,
            batteryStatsBytes = statsBytes,
            lastError = error
        )
    }

    suspend fun runCommand(vararg args: String): Result<String> = withContext(Dispatchers.IO) {
        val availability = awaitAvailability(BINDER_WAIT_TIMEOUT_MS)
        if (availability != ShizukuAvailability.READY) {
            AppLogger.w(TAG, "runCommand(${args.joinToString(" ")}) aborted: state=$availability")
            return@withContext Result.failure(IllegalStateException("Shizuku unavailable: $availability"))
        }

        mutex.withLock {
            val serviceArgs = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuShellUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(BuildConfig.DEBUG)
                .version(2)

            val deferred = CompletableDeferred<IShellUserService?>()
            val connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    deferred.complete(service?.let { IShellUserService.Stub.asInterface(it) })
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (!deferred.isCompleted) deferred.complete(null)
                }
            }

            try {
                Shizuku.bindUserService(serviceArgs, connection)
                val proxy = withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
                    ?: run {
                        lastDiagnosticError = "Timed out binding Shizuku UserService"
                        AppLogger.e(TAG, "Timed out binding Shizuku UserService for ${args.joinToString(" ")}")
                        return@withLock Result.failure(IllegalStateException("Timed out binding Shizuku UserService"))
                    }

                val output = readOutputFromService(proxy, args)
                if (output.startsWith("ERR:")) {
                    lastDiagnosticError = output.trim()
                    AppLogger.e(TAG, "Shizuku command failed: ${output.trim()}")
                    Result.failure(IllegalStateException(output.trim()))
                } else {
                    Result.success(output)
                }
            } catch (t: Throwable) {
                lastDiagnosticError = "${t.javaClass.simpleName}: ${t.message}"
                AppLogger.e(TAG, "Exception executing Shizuku command ${args.joinToString(" ")}", t)
                Result.failure(t)
            } finally {
                runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
            }
        }
    }

    private fun readOutputFromService(proxy: IShellUserService, args: Array<out String>): String {
        val pfd: ParcelFileDescriptor? = runCatching { proxy.executeToPipe(args) }.getOrNull()
        if (pfd != null) {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                val baos = ByteArrayOutputStream(32 * 1024)
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    baos.write(buf, 0, n)
                }
                return baos.toString(Charsets.UTF_8.name())
            }
        }
        AppLogger.w(TAG, "executeToPipe returned null; falling back to direct Binder execute()")
        return proxy.execute(args)
    }

    companion object {
        private const val TAG = "AkkuShizuku"
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 4102
        const val BINDER_WAIT_TIMEOUT_MS = 2_500L
        private const val BIND_TIMEOUT_MS = 6_000L
    }
}
