package com.example.appfirewall.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("app_firewall", Context.MODE_PRIVATE)

    @Suppress("DEPRECATION")
    fun installedApps(): List<AppInfo> {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= 33) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        }
        return packages.map { info ->
            val requested = try {
                val pkg = if (Build.VERSION.SDK_INT >= 33)
                    pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
                else pm.getPackageInfo(info.packageName, PackageManager.GET_PERMISSIONS)
                pkg.requestedPermissions?.toList().orEmpty()
            } catch (_: Exception) { emptyList() }

            val label = try { pm.getApplicationLabel(info).toString() } catch (_: Exception) { info.packageName }
            AppInfo(
                label = label,
                packageName = info.packageName,
                permissionCount = requested.size,
                permissions = requested,
                systemApp = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
                protected = prefs.getBoolean("protected_${info.packageName}", false)
            )
        }.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun setProtected(packageName: String, enabled: Boolean) {
        prefs.edit().putBoolean("protected_$packageName", enabled).apply()
    }

    fun protectedPackages(): Set<String> = prefs.all
        .filterKeys { it.startsWith("protected_") }
        .filterValues { it == true }
        .keys.map { it.removePrefix("protected_") }.toSet()

    fun addEvent(summary: String): ActivityEvent {
        return ActivityEvent(summary, SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date()))
    }
}
