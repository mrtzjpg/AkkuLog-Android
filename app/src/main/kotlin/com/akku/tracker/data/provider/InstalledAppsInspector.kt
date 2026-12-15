package com.akku.tracker.data.provider

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.akku.tracker.domain.model.AppCategory
import com.akku.tracker.domain.model.AppUsageColorGroup

data class InstalledAppMeta(
    val packageName: String,
    val label: String,
    val category: AppCategory,
    val colorGroup: AppUsageColorGroup,
    val isSystemApp: Boolean,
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

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            val cat = mapCategory(appInfo)
            val group = resolveColorGroup(pkgInfo.packageName, cat, isSystem)

            result[pkgInfo.packageName] = InstalledAppMeta(
                packageName = pkgInfo.packageName,
                label = label,
                category = cat,
                colorGroup = group,
                isSystemApp = isSystem,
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

    fun resolveColorGroup(
        packageName: String,
        category: AppCategory,
        isSystemApp: Boolean
    ): AppUsageColorGroup {
        val pkg = packageName.lowercase()
        return when {
            category == AppCategory.GAME -> AppUsageColorGroup.GAMES
            category == AppCategory.VIDEO || category == AppCategory.AUDIO -> AppUsageColorGroup.STREAMING
            category == AppCategory.SOCIAL -> AppUsageColorGroup.SOCIAL
            category == AppCategory.MAPS -> AppUsageColorGroup.NAVIGATION
            category == AppCategory.PRODUCTIVITY || category == AppCategory.NEWS -> AppUsageColorGroup.PRODUCTIVITY
            pkg.contains("youtube") || pkg.contains("spotify") || pkg.contains("netflix") ||
                pkg.contains("twitch") || pkg.contains("jellyfin") || pkg.contains("tidal") -> AppUsageColorGroup.STREAMING
            pkg.contains("whatsapp") || pkg.contains("instagram") || pkg.contains("telegram") ||
                pkg.contains("signal") || pkg.contains("reddit") || pkg.contains("discord") -> AppUsageColorGroup.SOCIAL
            pkg.contains("maps") || pkg.contains("waze") || pkg.contains("komoot") ||
                pkg.contains("navigation") -> AppUsageColorGroup.NAVIGATION
            isSystemApp || pkg.startsWith("com.android.") || pkg.startsWith("android") -> AppUsageColorGroup.SYSTEM
            else -> AppUsageColorGroup.OTHER
        }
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
