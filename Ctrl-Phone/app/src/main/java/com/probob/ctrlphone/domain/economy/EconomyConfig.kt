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

    // --- Phase 5: Daily Caps, Expiry Policy & Configurable Economy Rules ---

    /** Default configurable daily earning cap across all exercises (matches DAILY_POINT_GOAL). */
    const val DEFAULT_DAILY_POINT_CAP: Long = DAILY_POINT_GOAL
    const val MIN_DAILY_POINT_CAP: Long = 50L
    const val MAX_DAILY_POINT_CAP: Long = 2_000L
    val DAILY_CAP_PRESETS: List<Long> = listOf(150L, 300L, 500L, 750L, 1_000L)

    /**
     * Default per-exercise daily cap.
     * A value of 0 means "no separate per-exercise cap; follow the global daily point cap".
     */
    const val DEFAULT_EXERCISE_DAILY_CAP: Long = 0L
    const val MAX_EXERCISE_DAILY_CAP: Long = 2_000L

    /** Configurable exchange rate bounds (points per 1 minute of unlock screen time). */
    const val DEFAULT_POINTS_PER_MINUTE: Long = POINTS_PER_MINUTE
    const val MIN_POINTS_PER_MINUTE: Long = 1L
    const val MAX_POINTS_PER_MINUTE: Long = 100L
    val EXCHANGE_RATE_PRESETS: List<Long> = listOf(5L, 10L, 15L, 20L)

    /**
     * Default point expiry window in local calendar days.
     * Points minted on day D expire at 00:00 (start of day) on day D + expiryDays in the active timezone.
     * A value of 0 disables automatic expiration.
     */
    const val DEFAULT_POINT_EXPIRY_DAYS: Int = 7
    const val MIN_POINT_EXPIRY_DAYS: Int = 0
    const val MAX_POINT_EXPIRY_DAYS: Int = 30
    val EXPIRY_DAY_PRESETS: List<Int> = listOf(3, 7, 14, 30, 0)

    /** Window used by the dashboard to highlight points expiring soon (24 hours). */
    const val EXPIRING_SOON_WINDOW_MS: Long = 24L * 60L * 60L * 1_000L

    /** Safe sentinel timestamp for non-expiring point lots (well below Long.MAX_VALUE). */
    const val NEVER_EXPIRE_EPOCH_MS: Long = Long.MAX_VALUE / 2
}
