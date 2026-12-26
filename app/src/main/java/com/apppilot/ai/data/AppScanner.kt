package com.apppilot.ai.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File

object AppScanner {

    fun listInstalledApps(context: Context): List<SelectedAppInfo> {
        val pm = context.packageManager
        val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        }

        return packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val launchIntent = pm.getLaunchIntentForPackage(pkgInfo.packageName)
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && launchIntent == null) return@mapNotNull null

            val label = pm.getApplicationLabel(appInfo)?.toString()?.trim().orEmpty()
                .ifEmpty { pkgInfo.packageName }
            SelectedAppInfo(
                name = label,
                packageName = pkgInfo.packageName,
                versionName = pkgInfo.versionName ?: "غير معروف",
                source = AppSource.INSTALLED,
                permissions = pkgInfo.requestedPermissions?.toList().orEmpty()
            )
        }.sortedBy { it.name.lowercase() }
    }

    fun inspectApkFromUri(context: Context, uri: Uri, displayName: String?): SelectedAppInfo? {
        val tempFile = File(context.cacheDir, "picked_app.apk")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null

            val pm = context.packageManager
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    tempFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.GET_PERMISSIONS)
            } ?: return null

            val appInfo = archiveInfo.applicationInfo
            appInfo?.sourceDir = tempFile.absolutePath
            appInfo?.publicSourceDir = tempFile.absolutePath

            val label = appInfo?.let { pm.getApplicationLabel(it)?.toString()?.trim() }
                ?.takeIf { it.isNotEmpty() }
                ?: displayName
                ?: archiveInfo.packageName

            SelectedAppInfo(
                name = label,
                packageName = archiveInfo.packageName,
                versionName = archiveInfo.versionName ?: "غير معروف",
                source = AppSource.APK_FILE,
                permissions = archiveInfo.requestedPermissions?.toList().orEmpty(),
                apkFileName = displayName ?: tempFile.name
            )
        } catch (_: Exception) {
            null
        } finally {
            tempFile.delete()
        }
    }

    fun launchInstalledApp(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
