package com.probob.ctrlphone.domain.workout

/**
 * Tunable biomechanical thresholds for ML Kit pose-based push-up detection.
 * Calibrated for side-profile, 3/4 diagonal, and front-floor camera setups.
 */
data class PushUpDetectionConfig(
    val minLandmarkLikelihood: Float = 0.35f,
    val readyElbowAngleMinDeg: Float = 145f,
    val descendingElbowAngleMaxDeg: Float = 137f,
    val bottomElbowAngleMaxDeg: Float = 115f,
    val ascendingElbowAngleMinDeg: Float = 122f,
    val completionElbowAngleMinDeg: Float = 144f,
    val minBodyAlignmentAngleDeg: Float = 128f,
    val maxBodyHorizontalAngleDeg: Float = 62f,
    val minShoulderDropNormalized: Float = 0.08f,
    val emaSmoothingAlpha: Float = 0.45f,
    val minReadyFrames: Int = 1,
    val minBottomFrames: Int = 1,
    val maxMisalignedFrames: Int = 5,
    val minPushUpDurationMs: Long = 350L,
    val minInterRepCooldownMs: Long = 300L,
    val landmarkGracePeriodMs: Long = 500L,
    val landmarkResetTimeoutMs: Long = 1_600L,
    val minFramingSpanRatio: Float = 0.16f,
    val maxFramingWidthRatio: Float = 0.98f,
    val maxFramingHeightRatio: Float = 0.98f,
)
