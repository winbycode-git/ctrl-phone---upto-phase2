package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import com.probob.ctrlphone.domain.workout.PlankPhase
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun PlankWorkoutScreen(
    viewModel: PlankWorkoutViewModel,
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

    LaunchedEffect(state.milestonePulseCounter) {
        if (state.milestonePulseCounter > 0) {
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
                WorkoutLoadingView(label = "SAVING PLANK HOLD...")
            }
            state.lifecycleState == WorkoutLifecycleState.COMPLETED && state.completedSummary != null -> {
                val summary = state.completedSummary!!
                WorkoutCompletionView(
                    summary = summary,
                    verifiedBadgeLabel = "PLANK HOLD VERIFIED",
                    primaryMetricLabel = "VALID HOLD",
                    primaryMetricValue = "${summary.verifiedUnits}s",
                    successHeadline = "CORE LOCKED IN.\nREWARD EARNED.",
                    successSubtitle = "Every verified second counts toward your screen time.",
                    emptyHeadline = "READY WHEN\nYOU ARE.",
                    emptySubtitle = "Hold a straight shoulder-to-ankle line with legs extended to start earning seconds.",
                    returnButtonLabel = returnButtonLabel,
                    onReturn = onExit,
                    onWorkoutAgain = viewModel::resetToReadyPreview,
                    onRetrySave = viewModel::retrySaveWorkout,
                )
            }
            !state.hasCameraPermission -> {
                WorkoutCameraPermissionView(
                    title = "PLANK HOLD",
                    headline = "CAMERA ACCESS\nFOR PLANK CHECK",
                    explanation = "REPLOCK verifies your plank posture strictly on-device via ML Kit Pose Detection. Video stays private in memory and is never recorded or uploaded.",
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
                LandscapePlankContent(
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
                PortraitPlankContent(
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
private fun PortraitPlankContent(
    state: PlankWorkoutUiState,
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
            title = "PLANK HOLD",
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
                    if (state.phase == PlankPhase.HOLDING_PLANK) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(26.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.PLANK,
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

            PlankGuidanceBanner(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                AnimatedPlankTimerDisplay(
                    validHoldSeconds = state.validHoldSeconds,
                    milestonePulseCounter = state.milestonePulseCounter,
                    phase = state.phase,
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlankAlignmentStatusChip(
                        isPostureValid = state.isPostureValid,
                        trackingStatus = state.trackingStatus,
                        bodyAngleDeg = state.bodyAlignmentDeg,
                    )
                    PlankAlignmentGauge(
                        alignmentProgress = state.alignmentProgress,
                        isPostureValid = state.isPostureValid,
                    )
                }
            }
        }

        if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
            PlankPositioningCard()
        }

        PlankMetricsAndControls(
            state = state,
            onStart = onStart,
            onPause = onPause,
            onResume = onResume,
            onEnd = onEnd,
        )
    }
}

@Composable
private fun LandscapePlankContent(
    state: PlankWorkoutUiState,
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
                    if (state.phase == PlankPhase.HOLDING_PLANK) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(24.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.PLANK,
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize(),
            )

            PlankGuidanceBanner(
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
                AnimatedPlankTimerDisplay(
                    validHoldSeconds = state.validHoldSeconds,
                    milestonePulseCounter = state.milestonePulseCounter,
                    phase = state.phase,
                )
                PlankAlignmentGauge(
                    alignmentProgress = state.alignmentProgress,
                    isPostureValid = state.isPostureValid,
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
                title = "PLANK HOLD",
                lifecycleState = state.lifecycleState,
                trackingStatus = state.trackingStatus,
                onFlipCamera = onFlipCamera,
                onClose = onClose,
            )

            if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
                PlankPositioningCard()
            }

            PlankMetricsAndControls(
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
private fun PlankGuidanceBanner(
    message: String,
    phase: PlankPhase,
    trackingStatus: PoseTrackingStatus,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        phase == PlankPhase.HOLDING_PLANK -> ReplockColors.PrimaryAccent
        phase == PlankPhase.POSTURE_LOST ||
            phase == PlankPhase.LANDMARKS_LOST ||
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
private fun AnimatedPlankTimerDisplay(
    validHoldSeconds: Int,
    milestonePulseCounter: Int,
    phase: PlankPhase,
) {
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(milestonePulseCounter) {
        if (milestonePulseCounter > 0) {
            burst = true
            delay(240.milliseconds)
            burst = false
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (burst) 1.14f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 480f),
        label = "PlankTimerScale",
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ReplockStatusPill(
            label = phase.label,
            accentColor = when (phase) {
                PlankPhase.HOLDING_PLANK -> ReplockColors.PrimaryAccent
                PlankPhase.POSTURE_LOST,
                PlankPhase.LANDMARKS_LOST -> ReplockColors.Warning
                PlankPhase.WAITING_FOR_POSITION -> ReplockColors.TextSecondary
            },
            pulsing = phase == PlankPhase.HOLDING_PLANK,
        )
        Text(
            text = formatWorkoutDuration(validHoldSeconds),
            style = ReplockTextStyles.HeroMetric.copy(fontSize = 54.sp, lineHeight = 58.sp),
            color = when {
                burst || phase == PlankPhase.HOLDING_PLANK -> ReplockColors.PrimaryAccent
                else -> ReplockColors.TextPrimary
            },
            modifier = Modifier.scale(scale),
        )
        Text(
            text = "VERIFIED HOLD TIME",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun PlankAlignmentStatusChip(
    isPostureValid: Boolean,
    trackingStatus: PoseTrackingStatus,
    bodyAngleDeg: Float?,
) {
    val activeAligned = trackingStatus == PoseTrackingStatus.TRACKING_READY && isPostureValid
    val color = if (activeAligned) ReplockColors.SecondaryAccent else ReplockColors.Warning
    val angleSuffix = bodyAngleDeg?.let { " · ${it.toInt()}°" }.orEmpty()
    val label = if (activeAligned) "ALIGNED$angleSuffix" else "FIX FORM$angleSuffix"

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ReplockColors.Background.copy(alpha = 0.8f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = color,
        )
    }
}

@Composable
private fun PlankAlignmentGauge(
    alignmentProgress: Float,
    isPostureValid: Boolean,
) {
    val animated by animateFloatAsState(
        targetValue = alignmentProgress.coerceIn(0f, 1f),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "PlankLineGauge",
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
                        if (isPostureValid) {
                            ReplockColors.PrimaryAccent
                        } else {
                            ReplockColors.Warning.copy(alpha = 0.85f)
                        }
                    ),
            )
        }
        Text(
            text = "FORM",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun PlankPositioningCard() {
    ReplockCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PlankIllustrationArt(
                modifier = Modifier
                    .width(72.dp)
                    .height(50.dp),
                animatePulse = false,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Side or front-angled · Straight line",
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary,
                )
                Text(
                    text = "Keep shoulders, hips, knees, and ankles visible. Timer runs only during valid plank alignment (+${EconomyConfig.POINTS_PER_PLANK_SECOND} pt/s).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun PlankMetricsAndControls(
    state: PlankWorkoutUiState,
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
                    label = "SESSION",
                    value = formatWorkoutDuration(state.elapsedSeconds),
                    accent = false,
                    modifier = Modifier.weight(1f),
                )
                WorkoutMetricCell(
                    label = "HOLD GOAL",
                    value = "${state.validHoldSeconds}/${EconomyConfig.PLANK_SESSION_TARGET_SECONDS}s",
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
