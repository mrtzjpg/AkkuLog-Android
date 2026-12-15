package com.akku.tracker.data.shizuku

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import com.akku.tracker.shizuku.IShellUserService
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

@Keep
class ShizukuShellUserService(
    @Suppress("UNUSED_PARAMETER") private val context: Context? = null
) : IShellUserService.Stub() {

    @Keep
    constructor() : this(null)

    override fun execute(args: Array<out String>?): String {
        if (args == null || args.isEmpty()) return ""
        return try {
            val process = ProcessBuilder(args.toList())
                .redirectErrorStream(true)
                .start()

            val output = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    if (output.length < MAX_DIRECT_BINDER_CHARS) {
                        output.append(line).append('\n')
                    }
                }
            }
            val finished = process.waitFor(12, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return "ERR:Timeout:Command timed out"
            }
            output.toString()
        } catch (t: Throwable) {
            "ERR:${t.javaClass.simpleName}:${t.message}"
        }
    }

    /**
     * Streams stdout/stderr through a ParcelFileDescriptor pipe so multi-megabyte outputs
     * like `dumpsys batterystats --checkin` never trigger Binder TransactionTooLargeException.
     */
    override fun executeToPipe(args: Array<out String>?): ParcelFileDescriptor? {
        if (args == null || args.isEmpty()) return null
        return try {
            val pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]
            val cmd = args.toList()

            val worker = Thread(
                {
                    var process: java.lang.Process? = null
                    try {
                        ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                            process = ProcessBuilder(cmd)
                                .redirectErrorStream(true)
                                .start()
                            val p = process!!
                            p.inputStream.use { input ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    out.write(buf, 0, read)
                                }
                            }
                            out.flush()
                            val finished = p.waitFor(15, TimeUnit.SECONDS)
                            if (!finished) {
                                p.destroyForcibly()
                            }
                        }
                    } catch (t: Throwable) {
                        runCatching {
                            ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                                out.write("ERR:${t.javaClass.simpleName}:${t.message}\n".toByteArray(Charsets.UTF_8))
                            }
                        }
                    } finally {
                        runCatching { process?.destroy() }
                    }
                },
                "akku-shizuku-pipe"
            )
            worker.isDaemon = true
            worker.start()
            readEnd
        } catch (_: Throwable) {
            null
        }
    }

    override fun destroy() {
        Process.killProcess(Process.myPid())
    }

    companion object {
        private const val MAX_DIRECT_BINDER_CHARS = 256 * 1024
    }
}
