package com.probob.ctrlphone.ui.workout

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.probob.ctrlphone.ui.theme.ReplockColors

@Composable
fun PushUpIllustrationArt(
    modifier: Modifier = Modifier,
    animateMotion: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "PushUpArt")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "PushUpDepth",
    )
    val t = if (animateMotion) phase else 0.2f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(16.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle ambient glow under chest/arms
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.34f, h * 0.58f),
                    radius = w * 0.45f,
                ),
                radius = w * 0.45f,
                center = Offset(w * 0.34f, h * 0.58f),
            )

            // Floor line
            val floorY = h * 0.80f
            drawLine(
                color = ReplockColors.Border,
                start = Offset(w * 0.08f, floorY),
                end = Offset(w * 0.92f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )

            // Key joints interpolating between high plank (t=0) and bottom push-up (t=1)
            val wrist = Offset(w * 0.30f, floorY)
            val ankle = Offset(w * 0.83f, floorY)
            val shoulder = Offset(w * 0.29f, h * (0.36f + 0.24f * t))
            val elbow = Offset(w * (0.30f + 0.08f * t), h * (0.58f + 0.05f * t))
            val hip = Offset(
                x = shoulder.x + (ankle.x - shoulder.x) * 0.52f,
                y = shoulder.y + (ankle.y - shoulder.y) * 0.50f,
            )
            val head = Offset(shoulder.x - w * 0.08f, shoulder.y - h * 0.08f)

            // Alignment guide line (dashed)
            drawLine(
                color = ReplockColors.SecondaryAccent.copy(alpha = 0.35f),
                start = shoulder,
                end = ankle,
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )

            // Body segment (ankle -> hip -> shoulder)
            drawLine(
                color = ReplockColors.TextPrimary,
                start = ankle,
                end = hip,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.TextPrimary,
                start = hip,
                end = shoulder,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )

            // Arm segment (shoulder -> elbow -> wrist) in neon accent
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = shoulder,
                end = elbow,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = elbow,
                end = wrist,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )

            // Head
            drawCircle(
                color = ReplockColors.TextPrimary,
                radius = h * 0.075f,
                center = head,
            )

            // Tracked joint markers
            listOf(shoulder, elbow, wrist, hip, ankle).forEachIndexed { index, pt ->
                val ringColor = if (index <= 2) ReplockColors.PrimaryAccent else ReplockColors.SecondaryAccent
                drawCircle(color = ReplockColors.Background, radius = 6.5f, center = pt)
                drawCircle(color = ringColor, radius = 4.2f, center = pt)
            }
        }
    }
}

@Composable
fun SquatIllustrationArt(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(16.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.SecondaryAccent.copy(alpha = 0.14f),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.50f, h * 0.55f),
                    radius = w * 0.44f,
                ),
                radius = w * 0.44f,
                center = Offset(w * 0.50f, h * 0.55f),
            )

            val floorY = h * 0.84f
            drawLine(
                color = ReplockColors.Border,
                start = Offset(w * 0.16f, floorY),
                end = Offset(w * 0.84f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )

            val ankle = Offset(w * 0.48f, floorY)
            val knee = Offset(w * 0.64f, h * 0.62f)
            val hip = Offset(w * 0.36f, h * 0.56f)
            val shoulder = Offset(w * 0.48f, h * 0.31f)
            val wrist = Offset(w * 0.69f, h * 0.33f)
            val head = Offset(w * 0.52f, h * 0.20f)

            drawLine(
                color = ReplockColors.TextPrimary,
                start = shoulder,
                end = hip,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.TextPrimary.copy(alpha = 0.85f),
                start = shoulder,
                end = wrist,
                strokeWidth = 5f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = hip,
                end = knee,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = knee,
                end = ankle,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )

            drawCircle(
                color = ReplockColors.TextPrimary,
                radius = h * 0.07f,
                center = head,
            )

            listOf(shoulder, hip, knee, ankle).forEach { pt ->
                drawCircle(color = ReplockColors.Background, radius = 6.5f, center = pt)
                drawCircle(color = ReplockColors.PrimaryAccent, radius = 4.2f, center = pt)
            }
        }
    }
}

@Composable
fun PushUpSetupPlacementDiagram(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.PrimaryAccent.copy(alpha = 0.3f), RoundedCornerShape(20.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.78f

            // Floor line
            drawLine(
                color = ReplockColors.Border,
                start = Offset(w * 0.06f, floorY),
                end = Offset(w * 0.94f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )

            // Phone propped on left side
            val phoneX = w * 0.11f
            val phoneW = w * 0.045f
            val phoneH = h * 0.24f
            val phoneTop = floorY - phoneH

            // Camera field-of-view cone spanning across the side-profile push-up area
            val lensOrigin = Offset(phoneX + phoneW, phoneTop + phoneH * 0.26f)
            val fovPath = Path().apply {
                moveTo(lensOrigin.x, lensOrigin.y)
                lineTo(w * 0.91f, h * 0.18f)
                lineTo(w * 0.91f, floorY)
                close()
            }
            drawPath(
                path = fovPath,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.20f),
                        ReplockColors.PrimaryAccent.copy(alpha = 0.03f),
                    )
                ),
            )
            drawLine(
                color = ReplockColors.PrimaryAccent.copy(alpha = 0.45f),
                start = lensOrigin,
                end = Offset(w * 0.91f, h * 0.18f),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )

            drawRoundRect(
                color = ReplockColors.CardBackground,
                topLeft = Offset(phoneX, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(8f, 8f),
            )
            drawRoundRect(
                color = ReplockColors.PrimaryAccent,
                topLeft = Offset(phoneX, phoneTop),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 2.5f, join = StrokeJoin.Round),
            )

            // Side-profile athlete facing toward the left/phone or perpendicular
            val wrist = Offset(w * 0.39f, floorY)
            val shoulder = Offset(w * 0.38f, h * 0.37f)
            val elbow = Offset(w * 0.39f, h * 0.58f)
            val ankle = Offset(w * 0.85f, floorY)
            val hip = Offset(w * 0.62f, h * 0.58f)
            val head = Offset(w * 0.32f, h * 0.29f)

            drawLine(
                color = ReplockColors.TextPrimary,
                start = ankle,
                end = hip,
                strokeWidth = 7f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.TextPrimary,
                start = hip,
                end = shoulder,
                strokeWidth = 7f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = shoulder,
                end = elbow,
                strokeWidth = 7f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = elbow,
                end = wrist,
                strokeWidth = 7f,
                cap = StrokeCap.Round,
            )

            drawCircle(
                color = ReplockColors.TextPrimary,
                radius = h * 0.075f,
                center = head,
            )

            listOf(shoulder, elbow, wrist, hip, ankle).forEach { pt ->
                drawCircle(color = ReplockColors.Background, radius = 7f, center = pt)
                drawCircle(color = ReplockColors.PrimaryAccent, radius = 4.6f, center = pt)
            }
        }
    }
}

@Composable
fun PlankIllustrationArt(
    modifier: Modifier = Modifier,
    animatePulse: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "PlankArt")
    val glowPulse by transition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "PlankGlow",
    )
    val glowAlpha = if (animatePulse) glowPulse else 0.16f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(16.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val floorY = h * 0.78f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = glowAlpha),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.50f, h * 0.58f),
                    radius = w * 0.45f,
                ),
                radius = w * 0.45f,
                center = Offset(w * 0.50f, h * 0.58f),
            )

            drawLine(
                color = ReplockColors.Border,
                start = Offset(w * 0.08f, floorY),
                end = Offset(w * 0.92f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )

            val shoulder = Offset(w * 0.28f, h * 0.48f)
            val elbow = Offset(w * 0.27f, floorY - 3f)
            val wrist = Offset(w * 0.16f, floorY - 3f)
            val ankle = Offset(w * 0.84f, floorY - 3f)
            val knee = Offset(w * 0.68f, h * 0.69f)
            val hip = Offset(w * 0.52f, h * 0.59f)
            val head = Offset(w * 0.20f, h * 0.41f)

            // Straight plank alignment guide
            drawLine(
                color = ReplockColors.SecondaryAccent.copy(alpha = 0.4f),
                start = shoulder,
                end = ankle,
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )

            // Forearm support
            drawLine(
                color = ReplockColors.TextPrimary,
                start = shoulder,
                end = elbow,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.TextPrimary,
                start = elbow,
                end = wrist,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )

            // Highlighted straight body chain: shoulder -> hip -> knee -> ankle
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = shoulder,
                end = hip,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = hip,
                end = knee,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = ReplockColors.PrimaryAccent,
                start = knee,
                end = ankle,
                strokeWidth = 6f,
                cap = StrokeCap.Round,
            )

            drawCircle(
                color = ReplockColors.TextPrimary,
                radius = h * 0.075f,
                center = head,
            )

            listOf(shoulder, hip, knee, ankle).forEach { pt ->
                drawCircle(color = ReplockColors.Background, radius = 6.5f, center = pt)
                drawCircle(color = ReplockColors.PrimaryAccent, radius = 4.2f, center = pt)
            }
        }
    }
}

@Composable
fun JumpingJackIllustrationArt(
    modifier: Modifier = Modifier,
    animateMotion: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "JumpingJackArt")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "JackPhase",
    )
    val t = if (animateMotion) phase else 0.85f

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(16.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val floorY = h * 0.86f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = Offset(cx, h * 0.44f),
                    radius = w * 0.44f,
                ),
                radius = w * 0.44f,
                center = Offset(cx, h * 0.44f),
            )

            drawLine(
                color = ReplockColors.Border,
                start = Offset(w * 0.14f, floorY),
                end = Offset(w * 0.86f, floorY),
                strokeWidth = 3f,
                cap = StrokeCap.Round,
            )

            val jumpLift = h * 0.04f * t
            val head = Offset(cx, h * 0.21f - jumpLift)
            val lShoulder = Offset(cx - w * 0.08f, h * 0.34f - jumpLift)
            val rShoulder = Offset(cx + w * 0.08f, h * 0.34f - jumpLift)
            val lHip = Offset(cx - w * 0.06f, h * 0.57f - jumpLift)
            val rHip = Offset(cx + w * 0.06f, h * 0.57f - jumpLift)

            val lWrist = Offset(
                x = cx - w * (0.14f + 0.10f * (1f - t) + 0.04f * t),
                y = h * (0.55f - 0.39f * t) - jumpLift,
            )
            val rWrist = Offset(
                x = cx + w * (0.14f + 0.10f * (1f - t) + 0.04f * t),
                y = h * (0.55f - 0.39f * t) - jumpLift,
            )
            val lAnkle = Offset(
                x = cx - w * (0.06f + 0.16f * t),
                y = floorY - jumpLift * 0.6f,
            )
            val rAnkle = Offset(
                x = cx + w * (0.06f + 0.16f * t),
                y = floorY - jumpLift * 0.6f,
            )

            // Torso & pelvis
            drawLine(color = ReplockColors.TextPrimary, start = lShoulder, end = rShoulder, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.TextPrimary, start = lHip, end = rHip, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.TextPrimary, start = lShoulder, end = lHip, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.TextPrimary, start = rShoulder, end = rHip, strokeWidth = 5.5f, cap = StrokeCap.Round)

            // Highlighted arms & legs
            drawLine(color = ReplockColors.PrimaryAccent, start = lShoulder, end = lWrist, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.PrimaryAccent, start = rShoulder, end = rWrist, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.PrimaryAccent, start = lHip, end = lAnkle, strokeWidth = 5.5f, cap = StrokeCap.Round)
            drawLine(color = ReplockColors.PrimaryAccent, start = rHip, end = rAnkle, strokeWidth = 5.5f, cap = StrokeCap.Round)

            drawCircle(color = ReplockColors.TextPrimary, radius = h * 0.07f, center = head)

            listOf(lShoulder, rShoulder, lWrist, rWrist, lHip, rHip, lAnkle, rAnkle).forEach { pt ->
                drawCircle(color = ReplockColors.Background, radius = 5.5f, center = pt)
                drawCircle(color = ReplockColors.PrimaryAccent, radius = 3.5f, center = pt)
            }
        }
    }
}
