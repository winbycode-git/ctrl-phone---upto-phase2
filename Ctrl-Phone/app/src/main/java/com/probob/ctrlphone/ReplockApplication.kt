package com.probob.ctrlphone

import android.app.Application
import com.probob.ctrlphone.data.local.db.ReplockDatabase
import com.probob.ctrlphone.data.local.prefs.UserPreferencesDataStore
import com.probob.ctrlphone.data.repository.AnalyticsRepository
import com.probob.ctrlphone.data.repository.AppBlockerRepository
import com.probob.ctrlphone.data.repository.AppSelectionRepository
import com.probob.ctrlphone.data.repository.PointEconomyRepository
import com.probob.ctrlphone.data.repository.WorkoutRepository
import com.probob.ctrlphone.service.blocking.AppBlockerEngine
import com.probob.ctrlphone.service.blocking.BlockingGuardianService
import com.probob.ctrlphone.service.blocking.PermissionChecker
import com.probob.ctrlphone.service.blocking.UsageStatsForegroundDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(application: Application) {

    private val appContext = application.applicationContext

    val database: ReplockDatabase by lazy {
        ReplockDatabase.getInstance(appContext)
    }

    val preferencesDataStore: UserPreferencesDataStore by lazy {
        UserPreferencesDataStore(appContext)
    }

    val pointEconomyRepository: PointEconomyRepository by lazy {
        PointEconomyRepository(database = database)
    }

    val workoutRepository: WorkoutRepository by lazy {
        WorkoutRepository(pointEconomyRepository = pointEconomyRepository)
    }

    val analyticsRepository: AnalyticsRepository by lazy {
        AnalyticsRepository(database = database)
    }

    val appSelectionRepository: AppSelectionRepository by lazy {
        AppSelectionRepository(
            context = appContext,
            selectedAppDao = database.selectedAppDao()
        )
    }

    val appBlockerRepository: AppBlockerRepository by lazy {
        AppBlockerRepository(preferencesDataStore = preferencesDataStore)
    }

    val appBlockerEngine: AppBlockerEngine by lazy {
        AppBlockerEngine(selfPackageName = appContext.packageName)
    }

    val permissionChecker: PermissionChecker by lazy {
        PermissionChecker(context = appContext)
    }

    val usageStatsDetector: UsageStatsForegroundDetector by lazy {
        UsageStatsForegroundDetector(context = appContext)
    }
}

class ReplockApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        applicationScope.launch {
            container.pointEconomyRepository.ensureInitialized()
            BlockingGuardianService.syncFromContainer(this@ReplockApplication, container)
        }
    }
}
