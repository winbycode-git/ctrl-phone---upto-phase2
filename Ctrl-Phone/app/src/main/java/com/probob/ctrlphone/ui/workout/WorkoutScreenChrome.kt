package com.probob.ctrlphone.ui.workout

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.probob.ctrlphone.domain.workout.PoseTrackingStatus
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockProgressRing
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
internal fun WorkoutHeaderBar(
    title: String,
    lifecycleState: WorkoutLifecycleState,
    trackingStatus: PoseTrackingStatus,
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
                text = title,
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
            WorkoutCircleIconButton(
                icon = ReplockIcons.FlipCamera,
                contentDescription = "Flip Camera",
                onClick = onFlipCamera,
            )
            WorkoutCircleIconButton(
                icon = ReplockIcons.Close,
                contentDescription = "Exit Workout",
                onClick = onClose,
            )
        }
    }
}

@Composable
internal fun WorkoutCircleIconButton(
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
internal fun WorkoutMetricCell(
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
internal fun WorkoutControlsCard(
    lifecycleState: WorkoutLifecycleState,
    progressRatio: Float,
    metricsRow: @Composable () -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressRatio.coerceIn(0f, 1f),
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "WorkoutSetProgress",
    )

    ReplockCard(
        highlightAccent = lifecycleState == WorkoutLifecycleState.ACTIVE,
        contentPadding = PaddingValues(16.dp),
    ) {
        metricsRow()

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

        when (lifecycleState) {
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
internal fun WorkoutCameraPermissionView(
    title: String,
    headline: String,
    explanation: String,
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
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary,
            )
            WorkoutCircleIconButton(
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
                text = headline,
                style = MaterialTheme.typography.displayMedium,
                color = ReplockColors.TextPrimary,
                textAlign = TextAlign.Center,
            )

            Text(
                text = explanation,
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
internal fun WorkoutCameraErrorView(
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
internal fun WorkoutLoadingView(label: String) {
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
internal fun WorkoutCompletionView(
    summary: ExerciseCompletionSummaryUi,
    verifiedBadgeLabel: String,
    primaryMetricLabel: String,
    primaryMetricValue: String,
    successHeadline: String,
    successSubtitle: String,
    emptyHeadline: String,
    emptySubtitle: String,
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
        label = "CompletionScale",
    )

    val pulseTransition = rememberInfiniteTransition(label = "CompletionGlow")
    val glowAlpha by pulseTransition.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "GlowAlpha",
    )

    val hasEarned = summary.verifiedUnits > 0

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
                label = if (hasEarned) verifiedBadgeLabel else "SESSION ENDED",
                accentColor = if (hasEarned) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary,
                pulsing = hasEarned,
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Box(modifier = Modifier.scale(badgeScale)) {
                    ReplockProgressRing(
                        progress = if (hasEarned) 1f else 0f,
                        centerPrimaryText = "+${summary.pointsEarned}",
                        centerSecondaryText = "PTS EARNED",
                        ringSize = 154.dp,
                        strokeWidth = 11.dp,
                    )
                }

                Text(
                    text = if (hasEarned) successHeadline else emptyHeadline,
                    style = MaterialTheme.typography.displayMedium,
                    color = ReplockColors.TextPrimary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = if (hasEarned) successSubtitle else emptySubtitle,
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

            ReplockCard(highlightAccent = hasEarned) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    WorkoutMetricCell(
                        label = primaryMetricLabel,
                        value = primaryMetricValue,
                        accent = true,
                        modifier = Modifier.weight(1f),
                    )
                    WorkoutMetricCell(
                        label = "DURATION",
                        value = formatWorkoutDuration(summary.durationSeconds),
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

internal fun formatWorkoutDuration(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}
