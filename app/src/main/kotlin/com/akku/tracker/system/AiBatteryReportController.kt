package com.akku.tracker.system

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import com.akku.tracker.data.log.AppLogger
import com.akku.tracker.domain.engine.InstantBatteryReportEngine
import com.akku.tracker.domain.model.InstantBatteryReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface AiReportResult {
    data class Generated(
        val text: String,
        val languageTag: String,
        val providerName: String
    ) : AiReportResult

    data class NanoUnavailableComingSoon(
        val reason: String,
        val languageTag: String
    ) : AiReportResult
}

class AiBatteryReportController(
    private val context: Context,
    private val reportEngine: InstantBatteryReportEngine = InstantBatteryReportEngine()
) {

    fun resolveActiveLanguageTag(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val tag = if (!appLocales.isEmpty) {
            appLocales[0]?.toLanguageTag()
        } else {
            Locale.getDefault().toLanguageTag()
        }
        return tag?.takeIf { it.isNotBlank() } ?: "en"
    }

    fun isAiCoreInstalled(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(AICORE_PACKAGE, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(AICORE_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    suspend fun generateAiReport(report: InstantBatteryReport): AiReportResult = withContext(Dispatchers.Default) {
        val languageTag = resolveActiveLanguageTag()
        val digest = reportEngine.buildCompactDigestForAi(report, languageTag)

        if (!isAiCoreInstalled()) {
            return@withContext AiReportResult.NanoUnavailableComingSoon(
                reason = "AICORE_NOT_INSTALLED",
                languageTag = languageTag
            )
        }

        val nanoOutput = tryInvokeMlKitGenAi(digest)
        if (!nanoOutput.isNullOrBlank()) {
            return@withContext AiReportResult.Generated(
                text = nanoOutput.trim(),
                languageTag = languageTag,
                providerName = "Gemini Nano (AICore)"
            )
        }

        AiReportResult.NanoUnavailableComingSoon(
            reason = "GEMINI_NANO_UNAVAILABLE",
            languageTag = languageTag
        )
    }

    private fun tryInvokeMlKitGenAi(prompt: String): String? {
        return runCatching {
            val genClass = Class.forName("com.google.mlkit.genai.prompt.Generation")
            val client = genClass.getMethod("getClient").invoke(null) ?: return null
            val statusTask = client.javaClass.getMethod("checkStatus").invoke(client)
            val tasksClass = Class.forName("com.google.android.gms.tasks.Tasks")
            val awaitMethod = tasksClass.getMethod("await", Class.forName("com.google.android.gms.tasks.Task"))
            val status = (awaitMethod.invoke(null, statusTask) as? Int) ?: return null
            if (status != 3) return null

            val genTask = client.javaClass.getMethod("generateContent", String::class.java).invoke(client, prompt)
            val response = awaitMethod.invoke(null, genTask) ?: return null
            val candidates = response.javaClass.getMethod("getCandidates").invoke(response) as? List<*>
            val first = candidates?.firstOrNull() ?: return null
            first.javaClass.getMethod("getText").invoke(first) as? String
        }.onFailure {
            AppLogger.d(TAG, "ML Kit GenAI bridge skipped: ${it.javaClass.simpleName}: ${it.message}")
        }.getOrNull()
    }

    companion object {
        private const val TAG = "AiReportCtrl"
        private const val AICORE_PACKAGE = "com.google.android.aicore"
    }
}
