package com.apkagent.apk

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import com.apkagent.data.TargetApp
import java.io.File

object AppDiscovery {
    fun installedApps(context: Context, includeSystem: Boolean = false): List<TargetApp> {
        val pm = context.packageManager
        val flags = PackageManager.GET_META_DATA
        return pm.getInstalledApplications(flags)
            .filter { includeSystem || (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .mapNotNull { app ->
                val apkPath = runCatching { app.sourceDir }.getOrNull() ?: return@mapNotNull null
                if (!File(apkPath).exists()) return@mapNotNull null
                val info = runCatching { pm.getPackageInfo(app.packageName, 0) }.getOrNull()
                TargetApp(
                    label = app.loadLabel(pm).toString(),
                    packageName = app.packageName,
                    apkPath = apkPath,
                    versionName = info?.versionName,
                    isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun copyFromUri(context: Context, uri: Uri, dest: File): Result<File> = runCatching {
        dest.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "تعذر فتح الملف المختار" }
            dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }
        require(dest.exists() && dest.length() > 0) { "الملف فارغ" }
        dest
    }
}
