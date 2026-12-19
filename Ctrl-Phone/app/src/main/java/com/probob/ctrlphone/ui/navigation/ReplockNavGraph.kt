package com.probob.ctrlphone.ui.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.probob.ctrlphone.ReplockApplication
import com.probob.ctrlphone.ui.ReplockViewModelFactory
import com.probob.ctrlphone.ui.apps.AppSelectionScreen
import com.probob.ctrlphone.ui.apps.AppSelectionViewModel
import com.probob.ctrlphone.ui.components.ReplockBottomBar
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockNavItem
import com.probob.ctrlphone.ui.home.HomeScreen
import com.probob.ctrlphone.ui.home.HomeViewModel
import com.probob.ctrlphone.ui.lock.LockScreen
import com.probob.ctrlphone.ui.lock.LockViewModel
import com.probob.ctrlphone.ui.onboarding.OnboardingScreen
import com.probob.ctrlphone.ui.onboarding.OnboardingViewModel
import com.probob.ctrlphone.ui.settings.EconomySettingsScreen
import com.probob.ctrlphone.ui.settings.EconomySettingsViewModel
import com.probob.ctrlphone.ui.settings.SettingsScreen
import com.probob.ctrlphone.ui.settings.SettingsViewModel
import com.probob.ctrlphone.ui.splash.SplashScreen
import com.probob.ctrlphone.ui.splash.SplashViewModel
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.workout.JumpingJackWorkoutScreen
import com.probob.ctrlphone.ui.workout.JumpingJackWorkoutViewModel
import com.probob.ctrlphone.ui.workout.PlankWorkoutScreen
import com.probob.ctrlphone.ui.workout.PlankWorkoutViewModel
import com.probob.ctrlphone.ui.workout.PushUpWorkoutScreen
import com.probob.ctrlphone.ui.workout.PushUpWorkoutViewModel
import com.probob.ctrlphone.ui.workout.SquatWorkoutScreen
import com.probob.ctrlphone.ui.workout.SquatWorkoutViewModel
import com.probob.ctrlphone.ui.workout.WorkoutSelectionScreen
import com.probob.ctrlphone.ui.workout.WorkoutSelectionViewModel

object ReplockRoutes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val APPS = "apps"
    const val SETTINGS = "settings"
    const val ECONOMY_SETTINGS = "economy_settings"
    const val WORKOUT_SELECTION = "workout_selection"
    const val WORKOUT = "workout_squat"
    const val WORKOUT_PUSH_UP = "workout_push_up"
    const val WORKOUT_PLANK = "workout_plank"
    const val WORKOUT_JUMPING_JACK = "workout_jumping_jack"
    const val LOCK_PREVIEW_PATTERN = "lock_preview?pkg={pkg}&name={name}"

    fun lockPreview(packageName: String, appName: String): String {
        return "lock_preview?pkg=${Uri.encode(packageName)}&name=${Uri.encode(appName)}"
    }
}

@Composable
fun ReplockAppRoot() {
    val context = LocalContext.current
    val app = context.applicationContext as ReplockApplication
    val factory = ReplockViewModelFactory(app, app.container)

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val bottomNavItems = listOf(
        ReplockNavItem(ReplockRoutes.HOME, "Home", ReplockIcons.Home),
        ReplockNavItem(ReplockRoutes.APPS, "Apps", ReplockIcons.AppsGrid),
        ReplockNavItem(ReplockRoutes.SETTINGS, "Settings", ReplockIcons.Sliders)
    )
    val showBottomBar = currentRoute in bottomNavItems.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(ReplockRoutes.HOME) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        containerColor = ReplockColors.Background,
        bottomBar = {
            if (showBottomBar) {
                ReplockBottomBar(
                    items = bottomNavItems,
                    currentRoute = currentRoute,
                    onNavigate = ::navigateTopLevel
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            NavHost(
                navController = navController,
                startDestination = ReplockRoutes.SPLASH,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                composable(ReplockRoutes.SPLASH) {
                    val vm: SplashViewModel = viewModel(factory = factory)
                    SplashScreen(
                        viewModel = vm,
                        onNavigateToOnboarding = {
                            navController.navigate(ReplockRoutes.ONBOARDING) {
                                popUpTo(ReplockRoutes.SPLASH) { inclusive = true }
                            }
                        },
                        onNavigateToHome = {
                            navController.navigate(ReplockRoutes.HOME) {
                                popUpTo(ReplockRoutes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }

                composable(ReplockRoutes.ONBOARDING) {
                    val vm: OnboardingViewModel = viewModel(factory = factory)
                    OnboardingScreen(
                        viewModel = vm,
                        onCompleted = {
                            navController.navigate(ReplockRoutes.HOME) {
                                popUpTo(ReplockRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                composable(ReplockRoutes.HOME) {
                    val vm: HomeViewModel = viewModel(factory = factory)
                    HomeScreen(
                        viewModel = vm,
                        onNavigateToApps = { navigateTopLevel(ReplockRoutes.APPS) },
                        onNavigateToSettings = { navigateTopLevel(ReplockRoutes.SETTINGS) },
                        onNavigateToWorkout = {
                            navController.navigate(ReplockRoutes.WORKOUT_SELECTION) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(ReplockRoutes.APPS) {
                    val vm: AppSelectionViewModel = viewModel(factory = factory)
                    AppSelectionScreen(viewModel = vm)
                }

                composable(ReplockRoutes.SETTINGS) {
                    val vm: SettingsViewModel = viewModel(factory = factory)
                    SettingsScreen(
                        viewModel = vm,
                        onPreviewLockScreen = {
                            navController.navigate(
                                ReplockRoutes.lockPreview(
                                    packageName = app.packageName,
                                    appName = "Sample Restricted App"
                                )
                            )
                        },
                        onOpenEconomySettings = {
                            navController.navigate(ReplockRoutes.ECONOMY_SETTINGS) {
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable(ReplockRoutes.ECONOMY_SETTINGS) {
                    val vm: EconomySettingsViewModel = viewModel(factory = factory)
                    EconomySettingsScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = ReplockRoutes.LOCK_PREVIEW_PATTERN,
                    arguments = listOf(
                        navArgument("pkg") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("name") {
                            type = NavType.StringType
                            defaultValue = "Restricted App"
                        }
                    )
                ) { entry ->
                    val vm: LockViewModel = viewModel(factory = factory)
                    val pkg = entry.arguments?.getString("pkg").orEmpty()
                    val name = entry.arguments?.getString("name").orEmpty()

                    LaunchedEffect(pkg, name) {
                        vm.setTargetApp(pkg, name)
                    }

                    LockScreen(
                        viewModel = vm,
                        isPreviewMode = true,
                        onStartWorkout = {
                            navController.navigate(ReplockRoutes.WORKOUT_SELECTION) {
                                launchSingleTop = true
                            }
                        },
                        onReturnHome = { navController.popBackStack() },
                        onUnlocked = { navController.popBackStack() }
                    )
                }

                composable(ReplockRoutes.WORKOUT_SELECTION) {
                    val vm: WorkoutSelectionViewModel = viewModel(factory = factory)
                    WorkoutSelectionScreen(
                        viewModel = vm,
                        onSelectExercise = { type ->
                            when (type) {
                                ExerciseType.SQUAT -> {
                                    navController.navigate(ReplockRoutes.WORKOUT) {
                                        launchSingleTop = true
                                    }
                                }
                                ExerciseType.PUSH_UP -> {
                                    navController.navigate(ReplockRoutes.WORKOUT_PUSH_UP) {
                                        launchSingleTop = true
                                    }
                                }
                                ExerciseType.PLANK -> {
                                    navController.navigate(ReplockRoutes.WORKOUT_PLANK) {
                                        launchSingleTop = true
                                    }
                                }
                                ExerciseType.JUMPING_JACK -> {
                                    navController.navigate(ReplockRoutes.WORKOUT_JUMPING_JACK) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(ReplockRoutes.WORKOUT) {
                    val vm: SquatWorkoutViewModel = viewModel(factory = factory)
                    SquatWorkoutScreen(
                        viewModel = vm,
                        returnButtonLabel = "Return to Home",
                        onExit = {
                            if (!navController.popBackStack(ReplockRoutes.HOME, inclusive = false)) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(ReplockRoutes.WORKOUT_PUSH_UP) {
                    val vm: PushUpWorkoutViewModel = viewModel(factory = factory)
                    PushUpWorkoutScreen(
                        viewModel = vm,
                        returnButtonLabel = "Return to Dashboard",
                        onExit = {
                            if (!navController.popBackStack(ReplockRoutes.HOME, inclusive = false)) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(ReplockRoutes.WORKOUT_PLANK) {
                    val vm: PlankWorkoutViewModel = viewModel(factory = factory)
                    PlankWorkoutScreen(
                        viewModel = vm,
                        returnButtonLabel = "Return to Dashboard",
                        onExit = {
                            if (!navController.popBackStack(ReplockRoutes.HOME, inclusive = false)) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(ReplockRoutes.WORKOUT_JUMPING_JACK) {
                    val vm: JumpingJackWorkoutViewModel = viewModel(factory = factory)
                    JumpingJackWorkoutScreen(
                        viewModel = vm,
                        returnButtonLabel = "Return to Dashboard",
                        onExit = {
                            if (!navController.popBackStack(ReplockRoutes.HOME, inclusive = false)) {
                                navController.popBackStack()
                            }
                        }
                    )
                }
            }
        }
    }
}
