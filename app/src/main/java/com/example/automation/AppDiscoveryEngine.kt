package com.example.automation

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

interface AppDiscoveryEngine {
    fun getInstalledLaunchableApps(forceRefresh: Boolean = false): List<InstalledAppInfo>
    fun findAppByQuery(query: String): InstalledAppInfo?
    fun searchApps(query: String): List<InstalledAppInfo>
    fun launchApp(packageName: String): Result<InstalledAppInfo>
    fun openAppSettings(packageName: String): Result<Unit>
}

class AndroidAppDiscoveryEngine(
    private val context: Context
) : AppDiscoveryEngine {

    private var cachedApps: List<InstalledAppInfo> = emptyList()
    private var lastCacheTimeMs: Long = 0L

    override fun getInstalledLaunchableApps(forceRefresh: Boolean): List<InstalledAppInfo> {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedApps.isNotEmpty() && now - lastCacheTimeMs < 30_000L) {
            return cachedApps
        }
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
        val apps = resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isBlank()) return@mapNotNull null
                InstalledAppInfo(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        cachedApps = apps
        lastCacheTimeMs = now
        return apps
    }

    override fun findAppByQuery(query: String): InstalledAppInfo? {
        val normalized = query.trim().lowercase()
        if (normalized.isBlank()) return null
        val apps = getInstalledLaunchableApps()

        // 1. Exact label match
        apps.firstOrNull { it.label.lowercase() == normalized }?.let { return it }

        // 2. Prefix match on label
        apps.firstOrNull { it.label.lowercase().startsWith(normalized) }?.let { return it }

        // 3. Contains match on label or package segment
        apps.firstOrNull { it.label.lowercase().contains(normalized) }?.let { return it }
        apps.firstOrNull { app ->
            app.packageName.lowercase().split('.').any { segment ->
                segment == normalized || segment.contains(normalized)
            }
        }?.let { return it }

        // 4. Token overlap match
        val queryTokens = normalized.split(Regex("\\s+")).filter { it.length >= 2 }
        return apps.maxByOrNull { app ->
            val labelLower = app.label.lowercase()
            queryTokens.count { token -> labelLower.contains(token) }
        }?.takeIf { app ->
            val labelLower = app.label.lowercase()
            queryTokens.any { token -> labelLower.contains(token) }
        }
    }

    override fun searchApps(query: String): List<InstalledAppInfo> {
        val normalized = query.trim().lowercase()
        val apps = getInstalledLaunchableApps()
        if (normalized.isBlank()) return apps
        return apps.filter {
            it.label.lowercase().contains(normalized) ||
                it.packageName.lowercase().contains(normalized)
        }
    }

    override fun launchApp(packageName: String): Result<InstalledAppInfo> {
        return runCatching {
            val pm = context.packageManager
            val launchIntent = pm.getLaunchIntentForPackage(packageName)
                ?: error("No launchable activity found for package $packageName")
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(launchIntent)
            val app = getInstalledLaunchableApps().firstOrNull { it.packageName == packageName }
                ?: InstalledAppInfo(packageName, packageName)
            app
        }
    }

    override fun openAppSettings(packageName: String): Result<Unit> {
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
