package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.PushUpPhase
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockProgressRing
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun PushUpWorkoutScreen(
    viewModel: PushUpWorkoutViewModel,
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
            !state.isSetupStateLoaded -> {
                PushUpLoadingOverlay(label = "PREPARING AI TRAINER...")
            }
            state.lifecycleState == WorkoutLifecycleState.SAVING -> {
                PushUpLoadingOverlay(label = "SAVING WORKOUT REWARDS...")
            }
            state.lifecycleState == WorkoutLifecycleState.COMPLETED && state.completedSummary != null -> {
                PushUpCompletionScreen(
                    summary = state.completedSummary!!,
                    returnButtonLabel = returnButtonLabel,
                    onReturn = onExit,
                    onWorkoutAgain = viewModel::resetToReadyPreview,
                    onRetrySave = viewModel::retrySaveWorkout,
                )
            }
            state.showSetupGuide -> {
                PushUpFirstTimeSetupScreen(
                    onContinue = viewModel::acknowledgeSetupGuide,
                    onClose = onExit,
                )
            }
            !state.hasCameraPermission -> {
                PushUpCameraPermissionScreen(
                    permissionRequestedOnce = state.permissionRequestedOnce,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenAppSettings = {
                        runCatching { context.startActivity(viewModel.createAppSettingsIntent()) }
                    },
                    onClose = onExit,
                )
            }
            state.cameraError != null -> {
                PushUpCameraErrorScreen(
                    message = state.cameraError.orEmpty(),
                    onRetry = { viewModel.refreshCameraPermission() },
                    onExit = onExit,
                )
            }
            isLandscape -> {
                LandscapePushUpWorkoutContent(
                    state = state,
                    onOpenSetupGuide = viewModel::openSetupGuide,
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
                PortraitPushUpWorkoutContent(
                    state = state,
                    onOpenSetupGuide = viewModel::openSetupGuide,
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
private fun PushUpFirstTimeSetupScreen(
    onContinue: () -> Unit,
    onClose: () -> Unit,
) {
    val guidelines = listOf(
        "Keep the phone at a stable position" to "Prop your device securely on the floor or a low stand so it stays steady.",
        "Place the camera for a side view" to "Angle the camera perpendicular to your body so reps track cleanly.",
        "Keep shoulders, elbows, hips, and legs visible" to "Step back until your head-to-ankle line fits comfortably inside the frame.",
        "Ensure sufficient lighting" to "Avoid heavy backlighting so ML Kit pose landmarks stay locked on.",
        "Keep the entire exercise area within the frame" to "Leave a little breathing room around your hands and feet.",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ReplockStatusPill(
                    label = "FIRST-TIME CAMERA SETUP",
                    accentColor = ReplockColors.PrimaryAccent,
                    pulsing = true,
                )
                Text(
                    text = "PUSH-UPS",
                    style = MaterialTheme.typography.headlineLarge,
                    color = ReplockColors.TextPrimary,
                )
            }

            PushUpCircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Close",
                onClick = onClose,
            )
        }

        PushUpSetupPlacementDiagram(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
        )

        ReplockCard(
            highlightAccent = true,
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(
                text = "FRAME YOUR SIDE PROFILE",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.PrimaryAccent,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Every verified push-up earns +${EconomyConfig.POINTS_PER_PUSH_UP_REP} pts (${EconomyConfig.POINTS_PER_MINUTE} pts = 1 min screen time).",
                style = MaterialTheme.typography.bodyMedium,
                color = ReplockColors.TextSecondary,
            )
            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                guidelines.forEachIndexed { index, (title, detail) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(ReplockColors.PrimaryAccent.copy(alpha = 0.14f))
                                .border(1.dp, ReplockColors.PrimaryAccent.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = ReplockTextStyles.MonoBadge,
                                color = ReplockColors.PrimaryAccent,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = ReplockColors.TextPrimary,
                            )
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ReplockColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        ReplockPrimaryButton(
            text = "Continue to Camera",
            icon = ReplockIcons.Camera,
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PortraitPushUpWorkoutContent(
    state: PushUpWorkoutUiState,
    onOpenSetupGuide: () -> Unit,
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
        PushUpTopBar(
            lifecycleState = state.lifecycleState,
            trackingStatus = state.trackingStatus,
            onOpenSetupGuide = onOpenSetupGuide,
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
                    if (state.phase == PushUpPhase.VALID_REP_COMPLETED) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(26.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.PUSH_UP,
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

            PushUpGuidanceBannerPill(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = state.phase == PushUpPhase.VALID_REP_COMPLETED,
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
                        text = "+${EconomyConfig.POINTS_PER_PUSH_UP_REP} PTS · REP COMPLETED",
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
                AnimatedPushUpRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase,
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PushUpAlignmentChip(
                        isAligned = state.isBodyAligned,
                        trackingStatus = state.trackingStatus,
                    )
                    PushUpDepthGauge(
                        depthProgress = state.depthProgress,
                        phase = state.phase,
                    )
                }
            }
        }

        if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
            PushUpCompactPositioningBanner(onOpenGuide = onOpenSetupGuide)
        }

        PushUpMetricsAndControlsCard(
            state = state,
            onStart = onStart,
            onPause = onPause,
            onResume = onResume,
            onEnd = onEnd,
        )
    }
}

@Composable
private fun LandscapePushUpWorkoutContent(
    state: PushUpWorkoutUiState,
    onOpenSetupGuide: () -> Unit,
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
                    if (state.phase == PushUpPhase.VALID_REP_COMPLETED) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(24.dp),
                ),
        ) {
            PoseCameraViewport(
                exerciseType = ExerciseType.PUSH_UP,
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize(),
            )

            PushUpGuidanceBannerPill(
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
                AnimatedPushUpRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase,
                )
                PushUpDepthGauge(
                    depthProgress = state.depthProgress,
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
            PushUpTopBar(
                lifecycleState = state.lifecycleState,
                trackingStatus = state.trackingStatus,
                onOpenSetupGuide = onOpenSetupGuide,
                onFlipCamera = onFlipCamera,
                onClose = onClose,
            )

            if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
                PushUpCompactPositioningBanner(onOpenGuide = onOpenSetupGuide)
            }

            PushUpMetricsAndControlsCard(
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
private fun PushUpTopBar(
    lifecycleState: WorkoutLifecycleState,
    trackingStatus: PoseTrackingStatus,
    onOpenSetupGuide: () -> Unit,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit,
) {
    val (pillLabel, pillColor, pulsing) = when (lifecycleState) {
        WorkoutLifecycleState.ACTIVE -> Triple("LIVE AI TRACKING", ReplockColors.SecondaryAccent, true)
        WorkoutLifecycleState.PAUSED -> Triple("PAUSED", ReplockColors.Warning, false)
        else -> when (trackingStatus) {
            PoseTrackingStatus.TRACKING_READY -> Triple("FRAME READY", ReplockColors.PrimaryAccent, true)
            else -> Triple("POSITIONING", ReplockColors.TextSecondary, false)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "PUSH-UPS",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary,
            )
            ReplockStatusPill(
                label = pillLabel,
                accentColor = pillColor,
                pulsing = pulsing,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PushUpCircleIconButton(
                icon = ReplockIcons.Info,
                contentDescription = "Positioning Guide",
                onClick = onOpenSetupGuide,
            )
            PushUpCircleIconButton(
                icon = ReplockIcons.FlipCamera,
                contentDescription = "Flip Camera",
                onClick = onFlipCamera,
            )
            PushUpCircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Exit Workout",
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun PushUpCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(ReplockColors.CardBackground)
            .border(1.dp, ReplockColors.Border, CircleShape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ReplockColors.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun PushUpGuidanceBannerPill(
    message: String,
    phase: PushUpPhase,
    trackingStatus: PoseTrackingStatus,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        phase == PushUpPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
        phase == PushUpPhase.BOTTOM_POSITION -> ReplockColors.SecondaryAccent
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
private fun AnimatedPushUpRepDisplay(
    repCount: Int,
    repPulseCounter: Int,
    phase: PushUpPhase,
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
        label = "PushUpRepScale",
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ReplockStatusPill(
            label = phase.label,
            accentColor = when (phase) {
                PushUpPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
                PushUpPhase.BOTTOM_POSITION -> ReplockColors.SecondaryAccent
                PushUpPhase.READY_POSITION,
                PushUpPhase.DESCENDING,
                PushUpPhase.ASCENDING -> ReplockColors.PrimaryAccent
                PushUpPhase.WAITING_FOR_POSITION -> ReplockColors.TextSecondary
            },
        )
        Text(
            text = repCount.toString(),
            style = ReplockTextStyles.HeroMetric.copy(fontSize = 62.sp, lineHeight = 64.sp),
            color = if (burst) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            modifier = Modifier.scale(scale),
        )
        Text(
            text = "VALID PUSH-UPS",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun PushUpAlignmentChip(
    isAligned: Boolean,
    trackingStatus: PoseTrackingStatus,
) {
    val showAligned = trackingStatus == PoseTrackingStatus.TRACKING_READY && isAligned
    val color = if (showAligned) ReplockColors.SecondaryAccent else ReplockColors.Warning
    val label = if (showAligned) "ALIGNED" else "CHECK PLANK"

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
private fun PushUpDepthGauge(
    depthProgress: Float,
    phase: PushUpPhase,
) {
    val animatedDepth by animateFloatAsState(
        targetValue = depthProgress.coerceIn(0f, 1f),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "PushUpDepthGauge",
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
                    .fillMaxHeight(animatedDepth.coerceAtLeast(0.06f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (phase == PushUpPhase.BOTTOM_POSITION || animatedDepth >= 0.85f) {
                            ReplockColors.PrimaryAccent
                        } else {
                            ReplockColors.SecondaryAccent.copy(alpha = 0.8f)
                        }
                    ),
            )
        }
        Text(
            text = "DEPTH",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun PushUpCompactPositioningBanner(
    onOpenGuide: () -> Unit,
) {
    ReplockCard(
        onClick = onOpenGuide,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PushUpIllustrationArt(
                modifier = Modifier
                    .width(68.dp)
                    .height(48.dp),
                animateMotion = false,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Side or front-angled floor view",
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary,
                )
                Text(
                    text = "Keep shoulders, elbows, hips, and ankles visible. Tap for setup guide.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun PushUpMetricsAndControlsCard(
    state: PushUpWorkoutUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.sessionProgressRatio,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "PushUpSetProgress",
    )

    ReplockCard(
        highlightAccent = state.lifecycleState == WorkoutLifecycleState.ACTIVE,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PushUpMetricPill(
                label = "POINTS",
                value = "+${state.pointsEarned}",
                accent = true,
                modifier = Modifier.weight(1f),
            )
            PushUpMetricPill(
                label = "DURATION",
                value = formatPushUpDuration(state.elapsedSeconds),
                accent = false,
                modifier = Modifier.weight(1f),
            )
            PushUpMetricPill(
                label = "SET TARGET",
                value = "${state.repCount}/${EconomyConfig.PUSH_UP_SESSION_TARGET_REPS}",
                accent = false,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = ReplockColors.PrimaryAccent,
            trackColor = ReplockColors.Border,
        )

        Spacer(Modifier.height(14.dp))

        when (state.lifecycleState) {
            WorkoutLifecycleState.READY_PREVIEW -> {
                ReplockPrimaryButton(
                    text = "Start Workout",
                    icon = ReplockIcons.Play,
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            WorkoutLifecycleState.ACTIVE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ReplockSecondaryButton(
                        text = "Pause",
                        icon = ReplockIcons.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f),
                    )
                    ReplockPrimaryButton(
                        text = "End Workout",
                        onClick = onEnd,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            WorkoutLifecycleState.PAUSED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ReplockPrimaryButton(
                        text = "Resume",
                        icon = ReplockIcons.Play,
                        onClick = onResume,
                        modifier = Modifier.weight(1f),
                    )
                    ReplockSecondaryButton(
                        text = "End Workout",
                        onClick = onEnd,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            WorkoutLifecycleState.SAVING,
            WorkoutLifecycleState.COMPLETED -> Unit
        }
    }
}

@Composable
private fun PushUpMetricPill(
    label: String,
    value: String,
    accent: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            color = if (accent) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            fontWeight = FontWeight.Black,
        )
    }
}

@Composable
private fun PushUpCameraPermissionScreen(
    permissionRequestedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "PUSH-UPS",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary,
            )
            PushUpCircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Close",
                onClick = onClose,
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(ReplockColors.PrimaryAccent.copy(alpha = 0.14f))
                    .border(1.dp, ReplockColors.PrimaryAccent.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = ReplockIcons.Camera,
                    contentDescription = null,
                    tint = ReplockColors.PrimaryAccent,
                    modifier = Modifier.size(38.dp),
                )
            }

            Text(
                text = "CAMERA ACCESS\nFOR AI PUSH-UPS",
                style = MaterialTheme.typography.displayMedium,
                color = ReplockColors.TextPrimary,
                textAlign = TextAlign.Center,
            )

            Text(
                text = "REPLOCK verifies your push-up form entirely on-device using ML Kit Pose Detection. Video stays private in memory and is never recorded or uploaded.",
                style = MaterialTheme.typography.bodyLarge,
                color = ReplockColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ReplockPrimaryButton(
                text = "Allow Camera Access",
                icon = ReplockIcons.Camera,
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth(),
            )

            if (permissionRequestedOnce) {
                ReplockSecondaryButton(
                    text = "Open Android App Settings",
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ReplockSecondaryButton(
                text = "Back",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PushUpCameraErrorScreen(
    message: String,
    onRetry: () -> Unit,
    onExit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = ReplockIcons.Warning,
            contentDescription = null,
            tint = ReplockColors.Warning,
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Camera Unavailable",
            style = MaterialTheme.typography.headlineLarge,
            color = ReplockColors.TextPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = ReplockColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        ReplockPrimaryButton(
            text = "Retry Camera",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        ReplockSecondaryButton(
            text = "Return",
            onClick = onExit,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PushUpLoadingOverlay(label: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator(
                color = ReplockColors.PrimaryAccent,
                strokeWidth = 3.dp,
            )
            Text(
                text = label,
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun PushUpCompletionScreen(
    summary: CompletedPushUpSummaryUi,
    returnButtonLabel: String,
    onReturn: () -> Unit,
    onWorkoutAgain: () -> Unit,
    onRetrySave: (() -> Unit)? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val badgeScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 280f),
        label = "PushUpCompletionScale",
    )

    val pulseTransition = rememberInfiniteTransition(label = "PushUpCelebrationGlow")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "GlowAlpha",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = glowAlpha),
                        Color.Transparent,
                    )
                ),
                radius = size.minDimension * 0.65f,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ReplockStatusPill(
                label = if (summary.totalPushUps > 0) "PUSH-UP SESSION VERIFIED" else "SESSION ENDED",
                accentColor = if (summary.totalPushUps > 0) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary,
                pulsing = summary.totalPushUps > 0,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(modifier = Modifier.scale(badgeScale)) {
                    ReplockProgressRing(
                        progress = if (summary.totalPushUps > 0) 1f else 0f,
                        centerPrimaryText = "+${summary.pointsEarned}",
                        centerSecondaryText = "PTS EARNED",
                        ringSize = 154.dp,
                        strokeWidth = 11.dp,
                    )
                }

                Text(
                    text = if (summary.totalPushUps > 0) {
                        "ANOTHER REP.\nANOTHER REWARD."
                    } else {
                        "READY WHEN\nYOU ARE."
                    },
                    style = MaterialTheme.typography.displayMedium,
                    color = ReplockColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (summary.totalPushUps > 0) {
                        "You earned every point."
                    } else {
                        "No complete push-ups were recorded. Lower with elbows bent and press all the way up to count reps."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = ReplockColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )

                if (summary.capNotice != null) {
                    Text(
                        text = summary.capNotice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.Warning,
                        textAlign = TextAlign.Center,
                    )
                }

                if (summary.errorMessage != null) {
                    Text(
                        text = summary.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.Danger,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            ReplockCard(highlightAccent = summary.totalPushUps > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PushUpMetricPill(
                        label = "TOTAL PUSH-UPS",
                        value = summary.totalPushUps.toString(),
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                    PushUpMetricPill(
                        label = "DURATION",
                        value = formatPushUpDuration(summary.durationSeconds),
                        accent = false,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ReplockColors.CardElevated)
                        .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "UPDATED BALANCE",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = "${summary.updatedPointsBalance} pts",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ReplockColors.PrimaryAccent,
                            fontWeight = FontWeight.Black,
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "UNLOCK CAPACITY",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = "${summary.updatedUnlockCapacityMinutes} min",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.SecondaryAccent,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (summary.canRetrySave && onRetrySave != null) {
                    ReplockPrimaryButton(
                        text = "Retry Save",
                        icon = ReplockIcons.Bolt,
                        onClick = onRetrySave,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                ReplockPrimaryButton(
                    text = returnButtonLabel,
                    icon = ReplockIcons.Home,
                    onClick = onReturn,
                    modifier = Modifier.fillMaxWidth(),
                )
                ReplockSecondaryButton(
                    text = "Do Another Set",
                    icon = ReplockIcons.ActivityPulse,
                    onClick = onWorkoutAgain,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun formatPushUpDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}
