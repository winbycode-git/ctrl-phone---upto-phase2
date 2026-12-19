package com.probob.ctrlphone.ui.workout

import android.Manifest
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.domain.workout.SquatPhase
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockProgressRing
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import kotlinx.coroutines.delay

@Composable
fun SquatWorkoutScreen(
    viewModel: SquatWorkoutViewModel,
    returnButtonLabel: String = "Return to Home",
    onExit: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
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

    // Subtle haptic celebration on every valid squat rep
    LaunchedEffect(state.repPulseCounter) {
        if (state.repPulseCounter > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
    ) {
        when {
            state.lifecycleState == WorkoutLifecycleState.SAVING -> {
                SavingWorkoutOverlay()
            }
            state.lifecycleState == WorkoutLifecycleState.COMPLETED && state.completedSummary != null -> {
                WorkoutCompletionScreen(
                    summary = state.completedSummary!!,
                    returnButtonLabel = returnButtonLabel,
                    onReturn = onExit,
                    onWorkoutAgain = viewModel::resetToReadyPreview,
                    onRetrySave = viewModel::retrySaveWorkout
                )
            }
            !state.hasCameraPermission -> {
                CameraPermissionScreen(
                    permissionRequestedOnce = state.permissionRequestedOnce,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    onOpenAppSettings = { runCatching { context.startActivity(viewModel.createAppSettingsIntent()) } },
                    onClose = onExit
                )
            }
            state.cameraError != null -> {
                CameraErrorState(
                    message = state.cameraError.orEmpty(),
                    onRetry = { viewModel.refreshCameraPermission() },
                    onExit = onExit
                )
            }
            isLandscape -> {
                LandscapeWorkoutContent(
                    state = state,
                    onFlipCamera = viewModel::toggleCameraFacing,
                    onClose = onExit,
                    onPoseFrame = viewModel::onPoseFrame,
                    onCameraError = viewModel::onCameraError,
                    onStart = viewModel::startWorkout,
                    onPause = viewModel::pauseWorkout,
                    onResume = viewModel::resumeWorkout,
                    onEnd = viewModel::endWorkout
                )
            }
            else -> {
                PortraitWorkoutContent(
                    state = state,
                    onFlipCamera = viewModel::toggleCameraFacing,
                    onClose = onExit,
                    onPoseFrame = viewModel::onPoseFrame,
                    onCameraError = viewModel::onCameraError,
                    onStart = viewModel::startWorkout,
                    onPause = viewModel::pauseWorkout,
                    onResume = viewModel::resumeWorkout,
                    onEnd = viewModel::endWorkout
                )
            }
        }
    }
}

@Composable
private fun PortraitWorkoutContent(
    state: SquatWorkoutUiState,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit,
    onPoseFrame: (com.probob.ctrlphone.domain.workout.PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WorkoutTopBar(
            lifecycleState = state.lifecycleState,
            trackingStatus = state.trackingStatus,
            onFlipCamera = onFlipCamera,
            onClose = onClose
        )

        // Camera Preview Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(26.dp))
                .background(ReplockColors.CardBackground)
                .border(
                    1.dp,
                    if (state.phase == SquatPhase.VALID_REP_COMPLETED) {
                        ReplockColors.PrimaryAccent
                    } else {
                        ReplockColors.Border
                    },
                    RoundedCornerShape(26.dp)
                )
        ) {
            SquatCameraViewport(
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            // Top/bottom readability gradients
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(ReplockColors.Scrim, Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ReplockColors.Scrim)
                        )
                    )
            )

            // Live guidance pill at top
            GuidanceBannerPill(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            )

            // Animated Rep Counter + Depth Bar inside camera bottom overlay
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                AnimatedRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase
                )

                SquatDepthGauge(
                    depthProgress = state.depthProgress,
                    phase = state.phase
                )
            }
        }

        // Setup guide strip before starting
        AnimatedVisibility(
            visible = state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            SetupPositioningCard()
        }

        // Live metrics + Controls Deck
        WorkoutMetricsAndControlsCard(
            state = state,
            onStart = onStart,
            onPause = onPause,
            onResume = onResume,
            onEnd = onEnd
        )
    }
}

@Composable
private fun LandscapeWorkoutContent(
    state: SquatWorkoutUiState,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit,
    onPoseFrame: (com.probob.ctrlphone.domain.workout.PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(ReplockColors.CardBackground)
                .border(1.dp, ReplockColors.Border, RoundedCornerShape(24.dp))
        ) {
            SquatCameraViewport(
                useFrontCamera = state.useFrontCamera,
                isAnalysisPaused = state.isAnalysisPaused,
                skeleton = state.skeleton,
                frameWidth = state.frameWidth,
                frameHeight = state.frameHeight,
                onPoseFrame = onPoseFrame,
                onCameraError = onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            GuidanceBannerPill(
                message = state.guidanceMessage,
                phase = state.phase,
                trackingStatus = state.trackingStatus,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
            )

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                AnimatedRepDisplay(
                    repCount = state.repCount,
                    repPulseCounter = state.repPulseCounter,
                    phase = state.phase
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WorkoutTopBar(
                lifecycleState = state.lifecycleState,
                trackingStatus = state.trackingStatus,
                onFlipCamera = onFlipCamera,
                onClose = onClose
            )

            if (state.lifecycleState == WorkoutLifecycleState.READY_PREVIEW) {
                SetupPositioningCard()
            }

            WorkoutMetricsAndControlsCard(
                state = state,
                onStart = onStart,
                onPause = onPause,
                onResume = onResume,
                onEnd = onEnd
            )
        }
    }
}

@Composable
private fun WorkoutTopBar(
    lifecycleState: WorkoutLifecycleState,
    trackingStatus: PoseTrackingStatus,
    onFlipCamera: () -> Unit,
    onClose: () -> Unit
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
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "SQUATS",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary
            )
            ReplockStatusPill(
                label = pillLabel,
                accentColor = pillColor,
                pulsing = pulsing
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircleIconButton(
                icon = ReplockIcons.FlipCamera,
                contentDescription = "Flip Camera",
                onClick = onFlipCamera
            )
            CircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Exit Workout",
                onClick = onClose
            )
        }
    }
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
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
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = ReplockColors.TextPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun GuidanceBannerPill(
    message: String,
    phase: SquatPhase,
    trackingStatus: PoseTrackingStatus,
    modifier: Modifier = Modifier
) {
    val accent = when {
        phase == SquatPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
        phase == SquatPhase.BOTTOM_POSITION -> ReplockColors.SecondaryAccent
        trackingStatus == PoseTrackingStatus.FRAMING_TOO_CLOSE ||
            trackingStatus == PoseTrackingStatus.FRAMING_TOO_FAR -> ReplockColors.Warning
        else -> ReplockColors.TextPrimary
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(ReplockColors.Background.copy(alpha = 0.82f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AnimatedRepDisplay(
    repCount: Int,
    repPulseCounter: Int,
    phase: SquatPhase
) {
    var burst by remember { mutableStateOf(false) }
    LaunchedEffect(repPulseCounter) {
        if (repPulseCounter > 0) {
            burst = true
            delay(240L)
            burst = false
        }
    }

    val scale by animateFloatAsState(
        targetValue = if (burst) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "RepScale"
    )

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ReplockStatusPill(
            label = phase.label,
            accentColor = when (phase) {
                SquatPhase.VALID_REP_COMPLETED -> ReplockColors.PrimaryAccent
                SquatPhase.BOTTOM_POSITION -> ReplockColors.SecondaryAccent
                SquatPhase.DESCENDING, SquatPhase.ASCENDING -> ReplockColors.PrimaryAccent
                SquatPhase.STANDING -> ReplockColors.TextSecondary
            }
        )
        Text(
            text = repCount.toString(),
            style = ReplockTextStyles.HeroMetric.copy(fontSize = 62.sp, lineHeight = 64.sp),
            color = if (burst) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            modifier = Modifier.scale(scale)
        )
        Text(
            text = "VALID SQUATS",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary
        )
    }
}

@Composable
private fun SquatDepthGauge(
    depthProgress: Float,
    phase: SquatPhase
) {
    val animatedDepth by animateFloatAsState(
        targetValue = depthProgress.coerceIn(0f, 1f),
        animationSpec = tween(160, easing = FastOutSlowInEasing),
        label = "DepthGauge"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(12.dp)
                .height(86.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ReplockColors.Background.copy(alpha = 0.78f))
                .border(1.dp, ReplockColors.Border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animatedDepth.coerceAtLeast(0.06f))
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (phase == SquatPhase.BOTTOM_POSITION || animatedDepth >= 0.85f) {
                            ReplockColors.PrimaryAccent
                        } else {
                            ReplockColors.SecondaryAccent.copy(alpha = 0.8f)
                        }
                    )
            )
        }
        Text(
            text = "DEPTH",
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary
        )
    }
}

@Composable
private fun SetupPositioningCard() {
    ReplockCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FramingDiagramMini(modifier = Modifier.size(48.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "Prop phone upright · Step back 1.5–2m",
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary
                )
                Text(
                    text = "Keep shoulders, hips, knees, and ankles in view. Each valid squat earns ${EconomyConfig.POINTS_PER_SQUAT_REP} pts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun FramingDiagramMini(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRoundRect(
            color = ReplockColors.CardElevated,
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = ReplockColors.PrimaryAccent.copy(alpha = 0.4f),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = 2f)
        )
        val cx = size.width / 2f
        // Simple stick-figure alignment icon inside frame
        drawCircle(
            color = ReplockColors.PrimaryAccent,
            radius = size.minDimension * 0.1f,
            center = Offset(cx, size.height * 0.28f)
        )
        drawLine(
            color = ReplockColors.TextPrimary,
            start = Offset(cx, size.height * 0.4f),
            end = Offset(cx, size.height * 0.62f),
            strokeWidth = 3f
        )
        drawLine(
            color = ReplockColors.SecondaryAccent,
            start = Offset(cx, size.height * 0.62f),
            end = Offset(cx - size.width * 0.14f, size.height * 0.84f),
            strokeWidth = 3f
        )
        drawLine(
            color = ReplockColors.SecondaryAccent,
            start = Offset(cx, size.height * 0.62f),
            end = Offset(cx + size.width * 0.14f, size.height * 0.84f),
            strokeWidth = 3f
        )
    }
}

@Composable
private fun WorkoutMetricsAndControlsCard(
    state: SquatWorkoutUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = state.sessionProgressRatio,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "SetProgress"
    )

    ReplockCard(
        highlightAccent = state.lifecycleState == WorkoutLifecycleState.ACTIVE,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WorkoutMetricPill(
                label = "POINTS",
                value = "+${state.pointsEarned}",
                accent = true,
                modifier = Modifier.weight(1f)
            )
            WorkoutMetricPill(
                label = "DURATION",
                value = formatDuration(state.elapsedSeconds),
                accent = false,
                modifier = Modifier.weight(1f)
            )
            WorkoutMetricPill(
                label = "SET TARGET",
                value = "${state.repCount}/${EconomyConfig.SQUAT_SESSION_TARGET_REPS}",
                accent = false,
                modifier = Modifier.weight(1f)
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
            trackColor = ReplockColors.Border
        )

        Spacer(Modifier.height(14.dp))

        when (state.lifecycleState) {
            WorkoutLifecycleState.READY_PREVIEW -> {
                ReplockPrimaryButton(
                    text = "Start Workout",
                    icon = ReplockIcons.Play,
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            WorkoutLifecycleState.ACTIVE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReplockSecondaryButton(
                        text = "Pause",
                        icon = ReplockIcons.Pause,
                        onClick = onPause,
                        modifier = Modifier.weight(1f)
                    )
                    ReplockPrimaryButton(
                        text = "End Workout",
                        onClick = onEnd,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            WorkoutLifecycleState.PAUSED -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReplockPrimaryButton(
                        text = "Resume",
                        icon = ReplockIcons.Play,
                        onClick = onResume,
                        modifier = Modifier.weight(1f)
                    )
                    ReplockSecondaryButton(
                        text = "End Workout",
                        accentTint = ReplockColors.Danger,
                        onClick = onEnd,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            WorkoutLifecycleState.SAVING,
            WorkoutLifecycleState.COMPLETED -> Unit
        }
    }
}

@Composable
private fun WorkoutMetricPill(
    label: String,
    value: String,
    accent: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Black,
            color = if (accent) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun CameraPermissionScreen(
    permissionRequestedOnce: Boolean,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SQUATS",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary
            )
            CircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Close",
                onClick = onClose
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(ReplockColors.PrimaryAccent.copy(alpha = 0.14f))
                    .border(1.dp, ReplockColors.PrimaryAccent.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ReplockIcons.Camera,
                    contentDescription = null,
                    tint = ReplockColors.PrimaryAccent,
                    modifier = Modifier.size(38.dp)
                )
            }

            Text(
                text = "CAMERA ACCESS\nFOR AI FORM CHECK",
                style = MaterialTheme.typography.displayMedium,
                color = ReplockColors.TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "REPLOCK tracks your squat depth entirely on-device using ML Kit Pose Detection. Video frames stay private in memory and are never recorded or uploaded.",
                style = MaterialTheme.typography.bodyLarge,
                color = ReplockColors.TextSecondary,
                textAlign = TextAlign.Center
            )

            SetupPositioningCard()
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ReplockPrimaryButton(
                text = "Allow Camera Access",
                icon = ReplockIcons.Camera,
                onClick = onRequestPermission,
                modifier = Modifier.fillMaxWidth()
            )

            if (permissionRequestedOnce) {
                ReplockSecondaryButton(
                    text = "Open Android App Settings",
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            ReplockSecondaryButton(
                text = "Back",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CameraErrorState(
    message: String,
    onRetry: () -> Unit,
    onExit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = ReplockIcons.Warning,
            contentDescription = null,
            tint = ReplockColors.Warning,
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Camera Unavailable",
            style = MaterialTheme.typography.headlineLarge,
            color = ReplockColors.TextPrimary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = ReplockColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        ReplockPrimaryButton(
            text = "Retry Camera",
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))
        ReplockSecondaryButton(
            text = "Return",
            onClick = onExit,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun SavingWorkoutOverlay() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            CircularProgressIndicator(
                color = ReplockColors.PrimaryAccent,
                strokeWidth = 3.dp
            )
            Text(
                text = "SAVING WORKOUT REWARDS...",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary
            )
        }
    }
}

@Composable
private fun WorkoutCompletionScreen(
    summary: CompletedWorkoutSummaryUi,
    returnButtonLabel: String,
    onReturn: () -> Unit,
    onWorkoutAgain: () -> Unit,
    onRetrySave: (() -> Unit)? = null
) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        revealed = true
    }

    val badgeScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.72f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 280f),
        label = "CompletionScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReplockStatusPill(
                label = if (summary.totalSquats > 0) "WORKOUT VERIFIED" else "SESSION ENDED",
                accentColor = if (summary.totalSquats > 0) ReplockColors.SecondaryAccent else ReplockColors.TextSecondary
            )
            Text(
                text = "SQUATS",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary
            )
        }

        Spacer(Modifier.height(20.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.scale(badgeScale)) {
                ReplockProgressRing(
                    progress = if (summary.totalSquats > 0) 1f else 0f,
                    centerPrimaryText = "+${summary.pointsEarned}",
                    centerSecondaryText = "PTS EARNED",
                    ringSize = 152.dp,
                    strokeWidth = 11.dp
                )
            }

            Text(
                text = if (summary.totalSquats > 0) "YOU EARNED IT." else "READY WHEN YOU ARE.",
                style = MaterialTheme.typography.displayMedium,
                color = ReplockColors.TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (summary.totalSquats > 0) {
                    "Every rep takes you closer to your screen time."
                } else {
                    "No complete squats were recorded in this session. Drop below parallel and stand straight to earn points."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = ReplockColors.TextSecondary,
                textAlign = TextAlign.Center
            )

            if (summary.capNotice != null) {
                Text(
                    text = summary.capNotice,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.Warning,
                    textAlign = TextAlign.Center
                )
            }

            if (summary.errorMessage != null) {
                Text(
                    text = summary.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.Danger,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        ReplockCard(highlightAccent = summary.totalSquats > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WorkoutMetricPill(
                    label = "VALID SQUATS",
                    value = summary.totalSquats.toString(),
                    accent = true,
                    modifier = Modifier.weight(1f)
                )
                WorkoutMetricPill(
                    label = "DURATION",
                    value = formatDuration(summary.durationSeconds),
                    accent = false,
                    modifier = Modifier.weight(1f)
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "UPDATED BALANCE",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary
                    )
                    Text(
                        text = "${summary.updatedPointsBalance} pts",
                        style = MaterialTheme.typography.headlineMedium,
                        color = ReplockColors.PrimaryAccent,
                        fontWeight = FontWeight.Black
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "UNLOCK CAPACITY",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary
                    )
                    Text(
                        text = "${summary.updatedUnlockCapacityMinutes} min",
                        style = MaterialTheme.typography.titleMedium,
                        color = ReplockColors.SecondaryAccent,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (summary.canRetrySave && onRetrySave != null) {
                ReplockPrimaryButton(
                    text = "Retry Save",
                    icon = ReplockIcons.Bolt,
                    onClick = onRetrySave,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ReplockPrimaryButton(
                text = returnButtonLabel,
                icon = ReplockIcons.Home,
                onClick = onReturn,
                modifier = Modifier.fillMaxWidth()
            )
            ReplockSecondaryButton(
                text = "Do Another Set",
                icon = ReplockIcons.ActivityPulse,
                onClick = onWorkoutAgain,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}
