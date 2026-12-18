package com.probob.ctrlphone.ui.workout

import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.workout.NormalizedPoint
import com.probob.ctrlphone.domain.workout.NormalizedPoseSkeleton
import com.probob.ctrlphone.domain.workout.PoseFrame
import com.probob.ctrlphone.service.workout.SquatPoseAnalyzer
import com.probob.ctrlphone.ui.theme.ReplockColors
import java.util.concurrent.Executors
import kotlin.math.max

@Composable
fun SquatCameraViewport(
    useFrontCamera: Boolean,
    isAnalysisPaused: Boolean,
    skeleton: NormalizedPoseSkeleton?,
    frameWidth: Int,
    frameHeight: Int,
    onPoseFrame: (PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PoseCameraViewport(
        exerciseType = ExerciseType.SQUAT,
        useFrontCamera = useFrontCamera,
        isAnalysisPaused = isAnalysisPaused,
        skeleton = skeleton,
        frameWidth = frameWidth,
        frameHeight = frameHeight,
        onPoseFrame = onPoseFrame,
        onCameraError = onCameraError,
        modifier = modifier,
    )
}

@Composable
fun PoseCameraViewport(
    exerciseType: ExerciseType,
    useFrontCamera: Boolean,
    isAnalysisPaused: Boolean,
    skeleton: NormalizedPoseSkeleton?,
    frameWidth: Int,
    frameHeight: Int,
    onPoseFrame: (PoseFrame) -> Unit,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentPaused by rememberUpdatedState(isAnalysisPaused)
    val currentOnPoseFrame by rememberUpdatedState(onPoseFrame)
    val currentOnError by rememberUpdatedState(onCameraError)

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val poseAnalyzer = remember {
        SquatPoseAnalyzer(
            isPausedProvider = { currentPaused },
            onPoseFrame = { frame -> currentOnPoseFrame(frame) },
            onAnalysisError = { /* Keep stream resilient across transient single-frame failures */ },
        )
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)

        val listener = Runnable {
            val cameraProvider = runCatching { cameraProviderFuture.get() }.getOrElse { error ->
                currentOnError(error.message ?: "Unable to access device camera.")
                return@Runnable
            }

            val preferredSelector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val resolvedSelector = when {
                runCatching { cameraProvider.hasCamera(preferredSelector) }.getOrDefault(false) -> preferredSelector
                runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
                    CameraSelector.DEFAULT_BACK_CAMERA
                runCatching { cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                    CameraSelector.DEFAULT_FRONT_CAMERA
                else -> {
                    currentOnError("No usable camera was found on this device.")
                    return@Runnable
                }
            }

            val resolutionSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(resolutionSelector)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            val imageAnalysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, poseAnalyzer) }

            runCatching {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    resolvedSelector,
                    preview,
                    imageAnalysis
                )
            }.onFailure { error ->
                currentOnError(error.message ?: "Unable to bind camera preview.")
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching {
                if (cameraProviderFuture.isDone) {
                    cameraProviderFuture.get().unbindAll()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            poseAnalyzer.release()
            cameraExecutor.shutdown()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        if (skeleton != null && frameWidth > 0 && frameHeight > 0) {
            PoseSkeletonOverlay(
                exerciseType = exerciseType,
                skeleton = skeleton,
                sourceWidth = frameWidth,
                sourceHeight = frameHeight,
                mirrorHorizontally = useFrontCamera,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun PoseSkeletonOverlay(
    exerciseType: ExerciseType,
    skeleton: NormalizedPoseSkeleton,
    sourceWidth: Int,
    sourceHeight: Int,
    mirrorHorizontally: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val srcW = sourceWidth.toFloat().coerceAtLeast(1f)
        val srcH = sourceHeight.toFloat().coerceAtLeast(1f)
        val scale = max(size.width / srcW, size.height / srcH)
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val dx = (size.width - scaledW) / 2f
        val dy = (size.height - scaledH) / 2f

        fun toOffset(point: NormalizedPoint?): Offset? {
            if (point == null) return null
            val nx = if (mirrorHorizontally) 1f - point.x else point.x
            return Offset(
                x = dx + nx * scaledW,
                y = dy + point.y * scaledH
            )
        }

        val ls = toOffset(skeleton.leftShoulder)
        val rs = toOffset(skeleton.rightShoulder)
        val le = toOffset(skeleton.leftElbow)
        val re = toOffset(skeleton.rightElbow)
        val lw = toOffset(skeleton.leftWrist)
        val rw = toOffset(skeleton.rightWrist)
        val lh = toOffset(skeleton.leftHip)
        val rh = toOffset(skeleton.rightHip)
        val lk = toOffset(skeleton.leftKnee)
        val rk = toOffset(skeleton.rightKnee)
        val la = toOffset(skeleton.leftAnkle)
        val ra = toOffset(skeleton.rightAnkle)

        fun connect(a: Offset?, b: Offset?, primary: Boolean = false) {
            if (a != null && b != null) {
                drawLine(
                    color = if (primary) {
                        ReplockColors.PrimaryAccent.copy(alpha = 0.85f)
                    } else {
                        ReplockColors.SecondaryAccent.copy(alpha = 0.65f)
                    },
                    start = a,
                    end = b,
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }
        }

        val highlightArms = exerciseType == ExerciseType.PUSH_UP ||
            exerciseType == ExerciseType.JUMPING_JACK
        val highlightLegs = exerciseType == ExerciseType.SQUAT ||
            exerciseType == ExerciseType.PLANK ||
            exerciseType == ExerciseType.JUMPING_JACK
        val highlightTorsoLine = exerciseType == ExerciseType.PLANK

        // Torso & shoulders
        connect(ls, rs)
        connect(lh, rh)
        connect(ls, lh, primary = highlightTorsoLine)
        connect(rs, rh, primary = highlightTorsoLine)

        // Arms
        connect(ls, le, primary = highlightArms)
        connect(le, lw, primary = highlightArms)
        connect(rs, re, primary = highlightArms)
        connect(re, rw, primary = highlightArms)

        // Legs (if knees aren't detected in side view, draw hip->ankle alignment line for plank/push-up)
        if (lk != null) {
            connect(lh, lk, primary = highlightLegs)
            connect(lk, la, primary = highlightLegs)
        } else if (exerciseType == ExerciseType.PUSH_UP || exerciseType == ExerciseType.PLANK) {
            connect(lh, la, primary = highlightTorsoLine)
        }
        if (rk != null) {
            connect(rh, rk, primary = highlightLegs)
            connect(rk, ra, primary = highlightLegs)
        } else if (exerciseType == ExerciseType.PUSH_UP || exerciseType == ExerciseType.PLANK) {
            connect(rh, ra, primary = highlightTorsoLine)
        }

        listOfNotNull(ls, rs, le, re, lw, rw, lh, rh, lk, rk, la, ra).forEach { joint ->
            drawCircle(
                color = ReplockColors.Background,
                radius = 9f,
                center = joint
            )
            drawCircle(
                color = ReplockColors.PrimaryAccent,
                radius = 6f,
                center = joint
            )
        }
    }
}
