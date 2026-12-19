package com.probob.ctrlphone.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.probob.ctrlphone.AppContainer
import com.probob.ctrlphone.ui.analytics.AnalyticsViewModel
import com.probob.ctrlphone.ui.apps.AppSelectionViewModel
import com.probob.ctrlphone.ui.commitment.CommitmentViewModel
import com.probob.ctrlphone.ui.home.HomeViewModel
import com.probob.ctrlphone.ui.lock.LockViewModel
import com.probob.ctrlphone.ui.onboarding.OnboardingViewModel
import com.probob.ctrlphone.ui.settings.EconomySettingsViewModel
import com.probob.ctrlphone.ui.settings.SettingsViewModel
import com.probob.ctrlphone.ui.splash.SplashViewModel
import com.probob.ctrlphone.ui.workout.JumpingJackWorkoutViewModel
import com.probob.ctrlphone.ui.workout.PlankWorkoutViewModel
import com.probob.ctrlphone.ui.workout.PushUpWorkoutViewModel
import com.probob.ctrlphone.ui.workout.SquatWorkoutViewModel
import com.probob.ctrlphone.ui.workout.WorkoutSelectionViewModel

class ReplockViewModelFactory(
    private val application: Application,
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(SplashViewModel::class.java) -> {
                SplashViewModel(container.appBlockerRepository) as T
            }
            modelClass.isAssignableFrom(OnboardingViewModel::class.java) -> {
                OnboardingViewModel(
                    appBlockerRepository = container.appBlockerRepository,
                    pointEconomyRepository = container.pointEconomyRepository
                ) as T
            }
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> {
                HomeViewModel(
                    application = application,
                    pointEconomyRepository = container.pointEconomyRepository,
                    appSelectionRepository = container.appSelectionRepository,
                    appBlockerRepository = container.appBlockerRepository,
                    appBlockerEngine = container.appBlockerEngine,
                    permissionChecker = container.permissionChecker
                ) as T
            }
            modelClass.isAssignableFrom(AppSelectionViewModel::class.java) -> {
                AppSelectionViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(LockViewModel::class.java) -> {
                LockViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> {
                SettingsViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(EconomySettingsViewModel::class.java) -> {
                EconomySettingsViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(CommitmentViewModel::class.java) -> {
                CommitmentViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(AnalyticsViewModel::class.java) -> {
                AnalyticsViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(WorkoutSelectionViewModel::class.java) -> {
                WorkoutSelectionViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(SquatWorkoutViewModel::class.java) -> {
                SquatWorkoutViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(PushUpWorkoutViewModel::class.java) -> {
                PushUpWorkoutViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(PlankWorkoutViewModel::class.java) -> {
                PlankWorkoutViewModel(
                    application = application,
                    container = container
                ) as T
            }
            modelClass.isAssignableFrom(JumpingJackWorkoutViewModel::class.java) -> {
                JumpingJackWorkoutViewModel(
                    application = application,
                    container = container
                ) as T
            }
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
