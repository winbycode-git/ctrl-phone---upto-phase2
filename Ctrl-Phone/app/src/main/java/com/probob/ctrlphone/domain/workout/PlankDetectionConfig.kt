package com.probob.ctrlphone.domain.workout

/**
 * Tunable alignment and timing thresholds for camera-based Plank Hold verification.
 * Designed with perspective tolerance for side, 3/4 diagonal, and front-floor camera setups.
 */
data class PlankDetectionConfig(
    val minLandmarkLikelihood: Float = 0.35f,
    val minBodyAlignmentAngleDeg: Float = 132f,
    val minKneeAlignmentAngleDeg: Float = 138f,
    val maxBodyHorizontalAngleDeg: Float = 62f,
    val emaSmoothingAlpha: Float = 0.45f,
    val minEntryFrames: Int = 2,
    val minRecoveryFrames: Int = 2,
    val maxInvalidGraceFrames: Int = 3,
    val maxFrameDeltaMs: Long = 1_000L,
    val landmarkGracePeriodMs: Long = 500L,
    val landmarkResetTimeoutMs: Long = 1_600L,
    val minFramingSpanRatio: Float = 0.16f,
    val maxFramingWidthRatio: Float = 0.98f,
    val maxFramingHeightRatio: Float = 0.98f,
)
