package com.probob.ctrlphone.domain.economy

/**
 * Single source of truth for REPLOCK Phase 1 economy rates, limits, and challenge targets.
 *
 * NOTE: Because PHASE_1.md was not present in the workspace, these defaults are centralized here
 * so future phases or configuration updates only need to edit one file.
 */
object EconomyConfig {
    /** Points required to exchange for 1 minute of restricted-app screen time. */
    const val POINTS_PER_MINUTE: Long = 10L

    /** Daily point earning target rendered in the Home progress ring. */
    const val DAILY_POINT_GOAL: Long = 300L

    /** Target duration of the REPLOCK commitment challenge in days. */
    const val COMMITMENT_TARGET_DAYS: Int = 30

    /** Minimum selectable exchange/unlock duration in minutes. */
    const val MIN_EXCHANGE_MINUTES: Int = 1

    /** Maximum single unlock duration in minutes to preserve session discipline. */
    const val MAX_SINGLE_UNLOCK_MINUTES: Int = 60

    /** Standard unlock duration options presented when a user has sufficient balance. */
    val UNLOCK_PRESET_MINUTES: List<Int> = listOf(5, 10, 15, 30)

    /** Temporary emergency recovery pause window in minutes. */
    const val EMERGENCY_PAUSE_MINUTES: Int = 15

    /** Maximum allowed forward clock skew when validating persisted timestamps. */
    const val MAX_CLOCK_SKEW_MS: Long = 5 * 60 * 1000L

    /** Points earned per verified valid squat repetition (2 squats = 10 pts = 1 min). */
    const val POINTS_PER_SQUAT_REP: Long = 5L

    /** Visual progress target per squat set in the workout HUD. */
    const val SQUAT_SESSION_TARGET_REPS: Int = 10

    /** Points earned per verified valid push-up repetition (1 push-up = 10 pts = 1 min). */
    const val POINTS_PER_PUSH_UP_REP: Long = 10L

    /** Visual progress target per push-up set in the workout HUD. */
    const val PUSH_UP_SESSION_TARGET_REPS: Int = 10

    /** Points earned per verified valid plank hold second (10s = 10 pts = 1 min). */
    const val POINTS_PER_PLANK_SECOND: Long = 1L

    /** Visual progress target per plank hold in seconds. */
    const val PLANK_SESSION_TARGET_SECONDS: Int = 60

    /** Points earned per verified valid jumping jack repetition (5 jacks = 10 pts = 1 min). */
    const val POINTS_PER_JUMPING_JACK_REP: Long = 2L

    /** Visual progress target per jumping jack set in the workout HUD. */
    const val JUMPING_JACK_SESSION_TARGET_REPS: Int = 20

    /** Realistic Phase 1 empty-state starter values. */
    const val INITIAL_POINTS: Long = 0L
    const val INITIAL_SCREEN_TIME_MINUTES: Int = 0
}
