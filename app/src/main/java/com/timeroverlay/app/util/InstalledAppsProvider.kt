package com.timeroverlay.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

/**
 * Loads launchable installed apps via ACTION_MAIN + CATEGORY_LAUNCHER
 * (backed by <queries> in AndroidManifest.xml — avoids QUERY_ALL_PACKAGES).
 * Cached in memory after first load.
 */
object InstalledAppsProvider {

    @Volatile
    private var cachedApps: List<InstalledAppInfo>? = null

    suspend fun getLaunchableApps(
        context: Context,
        forceRefresh: Boolean = false
    ): List<InstalledAppInfo> {
        if (!forceRefresh) {
            cachedApps?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, 0)
            }

            val ownPackage = context.packageName
            val seen = HashSet<String>()
            val apps = ArrayList<InstalledAppInfo>(resolveInfos.size)

            for (info in resolveInfos) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == ownPackage || !seen.add(pkg)) continue
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                apps.add(
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        icon = icon
                    )
                )
            }

            apps.sortBy { it.label.lowercase() }
            cachedApps = apps
            apps
        }
    }
}
