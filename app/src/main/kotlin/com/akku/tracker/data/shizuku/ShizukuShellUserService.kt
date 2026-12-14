package com.akku.tracker.data.shizuku

import android.content.Context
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
                    output.append(line).append('\n')
                }
            }
            process.waitFor(12, TimeUnit.SECONDS)
            output.toString()
        } catch (t: Throwable) {
            "ERR:${t.javaClass.simpleName}:${t.message}"
        }
    }

    override fun destroy() {
        Process.killProcess(Process.myPid())
    }
}
