package com.akku.tracker.data.provider

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.akku.tracker.domain.model.AppCategory

data class InstalledAppMeta(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val versionCode: Long,
    val versionName: String,
    val lastUpdateTime: Long
)

class InstalledAppsInspector(private val context: Context) {

    private val packageManager: PackageManager = context.packageManager

    fun inspectAll(): Map<String, InstalledAppMeta> {
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(0)
        }

        val result = HashMap<String, InstalledAppMeta>(packages.size)
        for (pkgInfo in packages) {
            val appInfo = pkgInfo.applicationInfo ?: continue
            val label = runCatching {
                packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(pkgInfo.packageName)

            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            result[pkgInfo.packageName] = InstalledAppMeta(
                packageName = pkgInfo.packageName,
                label = label,
                category = mapCategory(appInfo),
                versionCode = versionCode,
                versionName = pkgInfo.versionName ?: versionCode.toString(),
                lastUpdateTime = pkgInfo.lastUpdateTime
            )
        }
        return result
    }

    fun resolveLabel(packageName: String): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    fun isInstalled(packageName: String): Boolean {
        return runCatching {
            getPackageInfo(packageName)
            true
        }.getOrDefault(false)
    }

    private fun getPackageInfo(packageName: String): PackageInfo {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
    }

    private fun mapCategory(appInfo: ApplicationInfo): AppCategory {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return AppCategory.UNDEFINED
        return when (appInfo.category) {
            ApplicationInfo.CATEGORY_GAME -> AppCategory.GAME
            ApplicationInfo.CATEGORY_AUDIO -> AppCategory.AUDIO
            ApplicationInfo.CATEGORY_VIDEO -> AppCategory.VIDEO
            ApplicationInfo.CATEGORY_IMAGE -> AppCategory.IMAGE
            ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
            ApplicationInfo.CATEGORY_NEWS -> AppCategory.NEWS
            ApplicationInfo.CATEGORY_MAPS -> AppCategory.MAPS
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
            ApplicationInfo.CATEGORY_ACCESSIBILITY -> AppCategory.ACCESSIBILITY
            else -> AppCategory.UNDEFINED
        }
    }
}
