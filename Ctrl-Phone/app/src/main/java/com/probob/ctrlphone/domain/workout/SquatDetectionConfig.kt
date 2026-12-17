package com.probob.ctrlphone.domain.workout

/**
 * Tunable biomechanical thresholds for ML Kit 2D/3D pose-based squat counting.
 * Isolated here so detection sensitivity can be refined without modifying UI or state machine code.
 */
data class SquatDetectionConfig(
    val minLandmarkLikelihood: Float = 0.60f,
    val standingKneeAngleMinDeg: Float = 160f,
    val descendingKneeAngleMaxDeg: Float = 148f,
    val bottomKneeAngleMaxDeg: Float = 108f,
    val ascendingKneeAngleMinDeg: Float = 116f,
    val completionKneeAngleMinDeg: Float = 158f,
    val minHipDropNormalized: Float = 0.075f,
    val maxTorsoLeanAngleDeg: Float = 62f,
    val emaSmoothingAlpha: Float = 0.38f,
    val minBottomFrames: Int = 2,
    val minSquatDurationMs: Long = 600L,
    val minInterRepCooldownMs: Long = 450L,
    val landmarkGracePeriodMs: Long = 500L,
    val landmarkResetTimeoutMs: Long = 1_600L,
    val minFramingHeightRatio: Float = 0.24f,
    val maxFramingHeightRatio: Float = 0.93f
)
