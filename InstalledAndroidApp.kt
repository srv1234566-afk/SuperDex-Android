package com.superdex.data

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import java.util.Locale

/** Informasi aplikasi Android yang memiliki ikon launcher. */
data class InstalledAndroidApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

/**
 * Mengambil aplikasi yang dapat dibuka dari launcher Android.
 * Package visibility dibatasi pada intent MAIN + LAUNCHER melalui AndroidManifest.xml.
 */
@Suppress("DEPRECATION")
fun queryInstalledAndroidApps(context: Context): List<InstalledAndroidApp> {
    val packageManager = context.packageManager
    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    return packageManager.queryIntentActivities(launcherIntent, 0)
        .mapNotNull { resolveInfo ->
            val activityInfo = resolveInfo.activityInfo ?: return@mapNotNull null
            val packageName = activityInfo.packageName
            if (packageName == context.packageName) return@mapNotNull null

            val label = resolveInfo.loadLabel(packageManager)?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() } ?: packageName
            val icon = runCatching { resolveInfo.loadIcon(packageManager) }.getOrNull()
                ?: return@mapNotNull null

            InstalledAndroidApp(
                packageName = packageName,
                label = label,
                icon = icon
            )
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase(Locale.getDefault()) }
}
