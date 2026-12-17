package com.probob.ctrlphone.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import com.probob.ctrlphone.data.local.db.dao.SelectedAppDao
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext

class AppSelectionRepository(
    private val context: Context,
    private val selectedAppDao: SelectedAppDao
) {
    private val packageManager: PackageManager = context.packageManager
    private val selfPackageName: String = context.packageName

    fun observeSelectedApps(): Flow<List<SelectedAppEntity>> {
        return selectedAppDao.observeEnabledApps()
            .catch { emit(emptyList()) }
    }

    suspend fun getSelectedPackageNames(): Set<String> {
        return runCatching {
            selectedAppDao.getEnabledPackageNames().toSet()
        }.getOrDefault(emptySet())
    }

    suspend fun getSelectedApp(packageName: String): SelectedAppEntity? {
        return runCatching { selectedAppDao.getByPackage(packageName) }.getOrNull()
    }

    /**
     * Queries user-launchable installed apps via Android package visibility (<queries> MAIN/LAUNCHER),
     * strictly excluding REPLOCK itself and system home/settings infrastructure so the user cannot
     * accidentally trap themselves out of system permissions.
     */
    suspend fun loadSelectableInstalledApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val selectedPackages = getSelectedPackageNames()
        val launcherPackage = resolveDefaultHomePackage()
        val excludedPackages = buildSet {
            add(selfPackageName)
            add("com.android.settings")
            add("com.google.android.packageinstaller")
            add("com.android.packageinstaller")
            if (!launcherPackage.isNullOrBlank()) {
                add(launcherPackage)
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos: List<ResolveInfo> = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(mainIntent, 0)
            }
        }.getOrDefault(emptyList())

        val seenPackages = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>(resolveInfos.size)

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg in excludedPackages || !seenPackages.add(pkg)) continue

            val appInfo = activityInfo.applicationInfo
            val label = runCatching {
                info.loadLabel(packageManager)?.toString()?.trim()
            }.getOrNull().takeUnless { it.isNullOrBlank() } ?: pkg

            val isSystem = appInfo != null &&
                ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0) &&
                ((appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0)

            result.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isSystemApp = isSystem,
                    isSelected = pkg in selectedPackages
                )
            )
        }

        result.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isSelected }
                .thenBy { it.appName.lowercase() }
        )
    }

    suspend fun saveSelection(selectedApps: List<InstalledAppInfo>) {
        val nowMs = System.currentTimeMillis()
        val entities = selectedApps
            .filter { it.packageName != selfPackageName }
            .distinctBy { it.packageName }
            .map { app ->
                SelectedAppEntity(
                    packageName = app.packageName,
                    appName = app.appName,
                    addedAtEpochMs = nowMs,
                    isEnabled = true
                )
            }
        selectedAppDao.replaceAll(entities)
    }

    fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        }.getOrDefault(packageName)
    }

    private fun resolveDefaultHomePackage(): String? {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.resolveActivity(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrNull()
        return resolveInfo?.activityInfo?.packageName
    }
}
