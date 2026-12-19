package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.workout.JumpingJackPhase
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun JumpingJackWorkoutScreen(
    viewModel: JumpingJackWorkoutViewModel,
    returnButtonLabel: String = "Return to Dashboard",
    onExit: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onPermissionResult(granted)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCameraPermission()
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                if (viewModel.uiState.value.lifecycleState == WorkoutLifecycleState.ACTIVE) {
                    viewModel.pauseWorkout()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.repPulseCounter) {
        if (state.repPulseCounter > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background),
    ) {
        when {
            state.lifecycleState == WorkoutLifecycleState.SAVING -> {
                WorkoutLoadingView(label = "SAVING JUMPING JACKS...")
            }
            state.lifecycleState == WorkoutLifecycleState.COMPLETED && state.completedSummary != null -> {
                val summary = state.completedSummary!!
                WorkoutCompletionView(
                    summary = summary,
                    verifiedBadgeLabel = "CARDIO SET VERIFIED",
                    primaryMetricLabel = "VALID JACKS",
                    primaryMetricValue = summary.verifiedUnits.toString(),
                    successHeadline = "ENERGY EARNED.\nKEEP MOVING.",
                    successSubtitle = "Every full jumping jack adds directly to your balance.",
                    emptyHeadline = "READY WHEN\nYOU ARE.",
                    emptySubtitle = "Raise both arms overhead while jumping feet wide, then close cleanly to count reps.",
                    returnButtonLabel = returnButtonLabel,
                    onReturn = onExit,
                    onWorkoutAgain = viewModel::resetToReadyPreview,
                    onRetrySave = viewModel::retrySaveWorkout,
                )
            }
            !state.hasCameraPermission -> {
                WorkoutCameraPermissionView(
                    title = "JUMPING JACKS",
                    headline = "CAMERA ACCESS\nFOR AI JACKS",
                    explanation = "REPLOCK counts your jumping jacks entirely on-device using ML Kit Pose Detection. Frames stay private in memory and are never recorded or uploaded.",
                    permissionRequestedOnce = state.permissionRequestedOnce,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenAppSettings = {
                        runCatching { context.startActivity(viewModel.createAppSettingsIntent()) }
                    },
                    onClose = onExit,
                )
            }
            state.cameraError != null -> {
                WorkoutCameraErrorView(
                    message = state.cameraError.orEmpty(),
                    onRetry = { viewModel.refreshCameraPermission() },
                    onExit = onExit,
                )
            }
            isLandscape -> {
                LandscapeJumpingJackContent(
                    state = state,
                    onFlipCamera = viewModel::toggleCameraFacing,
                    onClose = onExit,
                    onPoseFrame = viewModel::onPoseFrame,
                    onCameraError = viewModel::onCameraError,
                    onStart = viewModel::startWorkout,
                    onPause = viewModel::pauseWorkout,
                    onResume = viewModel::resumeWorkout,
                    onEnd = viewModel::endWorkout,
                )
            }
            else -> {
                PortraitJumpingJackContent(
                    state = state,
                    onFlipCamera = viewModel::toggleCameraFacing,
                    onClose = onExit,
                    onPoseFrame = viewModel::onPoseFrame,
                    onCameraError = viewModel::onCameraError,
                    onStart = viewModel::startWorkout,
                    onPause = viewModel::pauseWorkout,
                    onResume = viewModel::resumeWorkout,
                    onEnd = viewModel::endWorkout,
                )
            }
        }
    }
}

@Composable
private fun PortraitJumpingJackContent(
    state: JumpingJackWorkoutUiState,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit,
    onPoseFrame: (PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WorkoutHeaderBar(
            title = "JUMPING JACKS",
            lifecycleState = state.lifecycleState,
            trackingStatus = state.trackingStatus,
            onFlipCamera = onFlipCamera,
            onClose = onClose,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(ReplockColors.CardBackground)
                .border(
                    1.dp,
                    if (state.phase == JumpingJackPhase.VALID_REP_COMPLETED) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(26.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.JUMPING_JACK,
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize(),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .height(104.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ReplockColors.Scrim, Color.Transparent),
                        )
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(136.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ReplockColors.Scrim),
                        )
                    ),
            )

            JumpingJackGuidanceBanner(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = state.phase == JumpingJackPhase.VALID_REP_COMPLETED,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ReplockColors.PrimaryAccent.copy(alpha = 0.22f))
                        .border(1.dp, ReplockColors.PrimaryAccent, RoundedCornerShape(50))
                        .padding(horizontal = 20.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "+${EconomyConfig.POINTS_PER_JUMPING_JACK_REP} PTS · JACK +1",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                AnimatedJumpingJackRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase,
                )

                JumpingJackExtensionGauge(
                    extensionProgress = state.extensionProgress,
                    phase = state.phase,
                )
            }
        }

        if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
            JumpingJackPositioningCard()
        }

        JumpingJackMetricsAndControls(
            state = state,
            onStart = onStart,
            onPause = onPause,
            onResume = onResume,
            onEnd = onEnd,
        )
    }
}

@Composable
private fun LandscapeJumpingJackContent(
    state: JumpingJackWorkoutUiState,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit,
    onPoseFrame: (PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1.2f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(ReplockColors.CardBackground)
                .border(
                    1.dp,
                    if (state.phase == JumpingJackPhase.VALID_REP_COMPLETED) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(24.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.JUMPING_JACK,
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize(),
            )

            JumpingJackGuidanceBanner(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                AnimatedJumpingJackRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase,
                )
                JumpingJackExtensionGauge(
                    extensionProgress = state.extensionProgress,
                    phase = state.phase,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            WorkoutHeaderBar(
                title = "JUMPING JACKS",
                lifecycleState = state.lifecycleState,
                trackingStatus = state.trackingStatus,
                onFlipCamera = onFlipCamera,
                onClose = onClose,
            )

            if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
                JumpingJackPositioningCard()
            }

            JumpingJackMetricsAndControls(
                state = state,
                onStart = onStart,
                onPause = onPause,
                onResume = onResume,
                onEnd = onEnd,
            )
        }
    }
}

@Composable
private fun JumpingJackGuidanceBanner(
    message: String,
    phase: JumpingJackPhase,
    trackingStatus: PoseTrackingStatus,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        phase == JumpingJackPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
        phase == JumpingJackPhase.OPEN_PEAK -> ReplockColors.SecondaryAccent
        trackingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE ||
            trackingStatus == PoseTrackingStatus.FRAMING_TOO_FAR -> ReplockColors.Warning
        else -> ReplockColors.TextPrimary
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(ReplockColors.Background.copy(alpha = 0.84f))
            .border(1.dp, accent.copy(alpha = 0.42f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun AnimatedJumpingJackRepDisplay(
    repCount: Int,
    repPulseCounter: Int,
    phase: JumpingJackPhase,
) {
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(repPulseCounter) {
        if (repPulseCounter > 0) {
            burst = true
            delay(240.milliseconds)
            burst = false
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (burst) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "JackRepScale",
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ReplockStatusPill(
            label = phase.label,
            accentColor = when (phase) {
                JumpingJackPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
                JumpingJackPhase.OPEN_PEAK -> ReplockColors.SecondaryAccent
                JumpingJackPhase.CLOSED_READY,
                JumpingJackPhase.OPENING,
                JumpingJackPhase.CLOSING -> ReplockColors.PrimaryAccent
                JumpingJackPhase.WAITING_FOR_POSITION -> ReplockColors.TextSecondary
            },
        )
        Text(
            text = repCount.toString(),
            style = ReplockTextStyles.HeroMetric.copy(fontSize = 62.sp, lineHeight = 64.sp),
            color = if (burst) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            modifier = Modifier.scale(scale),
        )
        Text(
            text = "VALID JACKS",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun JumpingJackExtensionGauge(
    extensionProgress: Float,
    phase: JumpingJackPhase,
) {
    val animated by animateFloatAsState(
        targetValue = extensionProgress.coerceIn(0f, 1f),
        animationSpec = tween(140, easing = FastOutSlowInEasing),
        label = "JackExtensionGauge",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(86.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ReplockColors.Background.copy(alpha = 0.78f))
                .border(1.dp, ReplockColors.Border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animated.coerceAtLeast(0.06f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (phase == JumpingJackPhase.OPEN_PEAK || animated >= 0.85f) {
                            ReplockColors.PrimaryAccent
                        } else {
                            ReplockColors.SecondaryAccent.copy(alpha = 0.8f)
                        }
                    ),
            )
        }
        Text(
            text = "OPEN",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun JumpingJackPositioningCard() {
    ReplockCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            JumpingJackIllustrationArt(
                modifier = Modifier
                    .width(72.dp)
                    .height(50.dp),
                animateMotion = false,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Full body upright · Step back 2m",
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary,
                )
                Text(
                    text = "Keep overhead wrists and ankles in view. Each valid rep earns +${EconomyConfig.POINTS_PER_JUMPING_JACK_REP} pts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun JumpingJackMetricsAndControls(
    state: JumpingJackWorkoutUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    WorkoutControlsCard(
        lifecycleState = state.lifecycleState,
        progressRatio = state.sessionProgressRatio,
        metricsRow = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                WorkoutMetricCell(
                    label = "POINTS",
                    value = "+${state.pointsEarned}",
                    accent = true,
                    modifier = Modifier.weight(1f),
                )
                WorkoutMetricCell(
                    label = "DURATION",
                    value = formatWorkoutDuration(state.elapsedSeconds),
                    accent = false,
                    modifier = Modifier.weight(1f),
                )
                WorkoutMetricCell(
                    label = "SET TARGET",
                    value = "${state.repCount}/${EconomyConfig.JUMPING_JACK_SESSION_TARGET_REPS}",
                    accent = false,
                    modifier = Modifier.weight(1f),
                )
            }
        },
        onStart = onStart,
        onPause = onPause,
        onResume = onResume,
        onEnd = onEnd,
    )
}
