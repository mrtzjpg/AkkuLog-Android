package com.akku.tracker.data.log

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val shortLabel: String) {
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E")
}

data class AppLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
)

/**
 * Thread-safe in-memory ring buffer logger mirrored to Android Logcat.
 * Allows inspecting Shizuku handshakes, dumpsys parsing, deltas, and errors on-device.
 */
object AppLogger {

    private const val MAX_ENTRIES = 1500
    private val lock = Any()
    private val buffer = ArrayDeque<AppLogEntry>(MAX_ENTRIES)
    private var nextId = 1L

    private val _entriesFlow = MutableStateFlow<List<AppLogEntry>>(emptyList())
    val entriesFlow: StateFlow<List<AppLogEntry>> = _entriesFlow.asStateFlow()

    fun d(tag: String, message: String) = append(LogLevel.DEBUG, tag, message, null)

    fun i(tag: String, message: String) = append(LogLevel.INFO, tag, message, null)

    fun w(tag: String, message: String, throwable: Throwable? = null) =
        append(LogLevel.WARN, tag, message, throwable)

    fun e(tag: String, message: String, throwable: Throwable? = null) =
        append(LogLevel.ERROR, tag, message, throwable)

    private fun append(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        val fullMsg = if (throwable != null) {
            "$message | ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}"
        } else {
            message
        }

        runCatching {
            when (level) {
                LogLevel.DEBUG -> Log.d(tag, fullMsg)
                LogLevel.INFO -> Log.i(tag, fullMsg)
                LogLevel.WARN -> Log.w(tag, fullMsg, throwable)
                LogLevel.ERROR -> Log.e(tag, fullMsg, throwable)
            }
        }

        val snapshot: List<AppLogEntry>
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) {
                buffer.removeFirst()
            }
            buffer.addLast(
                AppLogEntry(
                    id = nextId++,
                    timestampMillis = System.currentTimeMillis(),
                    level = level,
                    tag = tag,
                    message = fullMsg
                )
            )
            snapshot = buffer.toList()
        }
        _entriesFlow.value = snapshot
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
        _entriesFlow.value = emptyList()
    }

    fun formatAllAsText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val entries = synchronized(lock) { buffer.toList() }
        if (entries.isEmpty()) return "AkkuLog diagnostics log is empty."
        return buildString(entries.size * 96) {
            for (entry in entries) {
                append(fmt.format(Date(entry.timestampMillis)))
                append(' ')
                append(entry.level.shortLabel)
                append('/')
                append(entry.tag)
                append(": ")
                append(entry.message)
                append('\n')
            }
        }
    }
}
