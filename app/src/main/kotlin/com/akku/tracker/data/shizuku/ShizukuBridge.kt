package com.akku.tracker.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.akku.tracker.BuildConfig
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

enum class ShizukuAvailability {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    READY
}

class ShizukuBridge(private val context: Context) {

    private val mutex = Mutex()
    private val initialized = AtomicBoolean(false)

    private val _availabilityFlow = MutableStateFlow(ShizukuAvailability.NOT_RUNNING)
    val availabilityFlow: StateFlow<ShizukuAvailability> = _availabilityFlow.asStateFlow()

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.d(TAG, "onBinderReceived callback triggered")
        refreshAvailabilitySync()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.w(TAG, "onBinderDead callback triggered")
        refreshAvailabilitySync()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        Log.d(TAG, "onRequestPermissionResult code=$requestCode grantResult=$grantResult")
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
            Log.d(TAG, "Shizuku sticky binder/dead/permission listeners registered")
        }.onFailure { err ->
            Log.w(TAG, "Failed to register Shizuku listeners", err)
        }
        refreshAvailabilitySync()
    }

    fun isShizukuPackageInstalled(): Boolean {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(SHIZUKU_PACKAGE, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (t: Throwable) {
            Log.w(TAG, "Error checking Shizuku package installation", t)
            false
        }
    }

    fun refreshAvailabilitySync(): ShizukuAvailability {
        val state = evaluateCurrentState()
        _availabilityFlow.value = state
        return state
    }

    fun checkAvailability(): ShizukuAvailability = refreshAvailabilitySync()

    suspend fun awaitAvailability(timeoutMs: Long = BINDER_WAIT_TIMEOUT_MS): ShizukuAvailability {
        initialize()

        if (!isShizukuPackageInstalled()) {
            Log.d(TAG, "Shizuku package $SHIZUKU_PACKAGE not installed -> NOT_INSTALLED")
            _availabilityFlow.value = ShizukuAvailability.NOT_INSTALLED
            return ShizukuAvailability.NOT_INSTALLED
        }

        val immediate = evaluateCurrentState()
        if (immediate == ShizukuAvailability.READY || immediate == ShizukuAvailability.PERMISSION_REQUIRED) {
            _availabilityFlow.value = immediate
            return immediate
        }

        // Request binder explicitly for processes where provider initialization lagged behind
        runCatching {
            ShizukuProvider.requestBinderForNonProviderProcess(context)
        }.onFailure { err ->
            Log.d(TAG, "requestBinderForNonProviderProcess note: ${err.message}")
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
                    Log.w(TAG, "Failed adding temporary binder listener", err)
                    if (completed.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(false)
                    }
                }
            }
        } ?: false

        val finalState = evaluateCurrentState()
        Log.d(TAG, "awaitAvailability finished (received=$received) -> $finalState")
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
                Log.d(TAG, "pingBinder() == false -> NOT_RUNNING")
                ShizukuAvailability.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                Log.w(TAG, "Shizuku server is pre-v11 (unsupported) -> NOT_RUNNING")
                ShizukuAvailability.NOT_RUNNING
            } else {
                val perm = Shizuku.checkSelfPermission()
                if (perm == PackageManager.PERMISSION_GRANTED) {
                    ShizukuAvailability.READY
                } else {
                    Log.d(TAG, "Shizuku binder alive, permission=$perm -> PERMISSION_REQUIRED")
                    ShizukuAvailability.PERMISSION_REQUIRED
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Exception during evaluateCurrentState()", t)
            ShizukuAvailability.NOT_RUNNING
        }
    }

    fun requestPermission(requestCode: Int = REQUEST_CODE_SHIZUKU) {
        initialize()
        try {
            if (!isShizukuPackageInstalled()) {
                _availabilityFlow.value = ShizukuAvailability.NOT_INSTALLED
                return
            }
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                val perm = Shizuku.checkSelfPermission()
                if (perm != PackageManager.PERMISSION_GRANTED) {
                    Log.d(TAG, "Requesting Shizuku permission (code=$requestCode)")
                    Shizuku.requestPermission(requestCode)
                } else {
                    _availabilityFlow.value = ShizukuAvailability.READY
                }
            } else {
                Log.w(TAG, "Cannot request permission: pingBinder=${Shizuku.pingBinder()}")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error requesting Shizuku permission", t)
        }
    }

    suspend fun runCommand(vararg args: String): Result<String> = withContext(Dispatchers.IO) {
        val availability = awaitAvailability(BINDER_WAIT_TIMEOUT_MS)
        if (availability != ShizukuAvailability.READY) {
            Log.w(TAG, "runCommand(${args.joinToString(" ")}) aborted: state=$availability")
            return@withContext Result.failure(IllegalStateException("Shizuku unavailable: $availability"))
        }

        mutex.withLock {
            val serviceArgs = Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuShellUserService::class.java.name)
            )
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(BuildConfig.DEBUG)
                .version(1)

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
                        Log.w(TAG, "Timed out binding Shizuku UserService for ${args.firstOrNull()}")
                        return@withLock Result.failure(IllegalStateException("Timed out binding Shizuku UserService"))
                    }

                val output = proxy.execute(args)
                if (output.startsWith("ERR:")) {
                    Log.w(TAG, "Shizuku command failed: $output")
                    Result.failure(IllegalStateException(output))
                } else {
                    Result.success(output)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Exception executing Shizuku command ${args.joinToString(" ")}", t)
                Result.failure(t)
            } finally {
                runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
            }
        }
    }

    companion object {
        private const val TAG = "AkkuShizuku"
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val REQUEST_CODE_SHIZUKU = 4102
        const val BINDER_WAIT_TIMEOUT_MS = 2_000L
        private const val BIND_TIMEOUT_MS = 6_000L
    }
}
