package com.akku.tracker.data.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.akku.tracker.BuildConfig
import com.akku.tracker.shizuku.IShellUserService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuAvailability {
    READY,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    UNSUPPORTED
}

class ShizukuBridge(private val context: Context) {

    private val mutex = Mutex()

    fun checkAvailability(): ShizukuAvailability {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuAvailability.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                ShizukuAvailability.UNSUPPORTED
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuAvailability.READY
            } else {
                ShizukuAvailability.PERMISSION_REQUIRED
            }
        } catch (_: Throwable) {
            ShizukuAvailability.NOT_RUNNING
        }
    }

    fun requestPermission(requestCode: Int = REQUEST_CODE_SHIZUKU) {
        try {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(requestCode)
            }
        } catch (_: Throwable) {
        }
    }

    suspend fun runCommand(vararg args: String): Result<String> = withContext(Dispatchers.IO) {
        if (checkAvailability() != ShizukuAvailability.READY) {
            return@withContext Result.failure(IllegalStateException("Shizuku is not ready"))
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
                    ?: return@withLock Result.failure(IllegalStateException("Timed out binding Shizuku UserService"))

                val output = proxy.execute(args)
                if (output.startsWith("ERR:")) {
                    Result.failure(IllegalStateException(output))
                } else {
                    Result.success(output)
                }
            } catch (t: Throwable) {
                Result.failure(t)
            } finally {
                runCatching { Shizuku.unbindUserService(serviceArgs, connection, true) }
            }
        }
    }

    companion object {
        const val REQUEST_CODE_SHIZUKU = 4102
        private const val BIND_TIMEOUT_MS = 6_000L
    }
}
