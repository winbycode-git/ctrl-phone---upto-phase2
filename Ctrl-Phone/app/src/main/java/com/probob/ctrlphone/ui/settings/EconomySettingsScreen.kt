package com.probob.ctrlphone.ui.settings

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.economy.PointEconomyCalculator
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import java.time.ZoneId

@Composable
fun EconomySettingsScreen(
    viewModel: EconomySettingsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadCurrentSettings()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val remainingPreview = PointEconomyCalculator.remainingCapacity(
        cap = state.draft.dailyPointCap,
        earnedToday = state.earnedToday
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "PHASE 5 · ECONOMY RULES",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent
                    )
                    Text(
                        text = "ECONOMY SETTINGS",
                        style = MaterialTheme.typography.headlineLarge,
                        color = ReplockColors.TextPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ReplockColors.CardBackground)
                        .border(1.dp, ReplockColors.Border, CircleShape)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ReplockIcons.Close,
                        contentDescription = "Close Economy Settings",
                        tint = ReplockColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Feedback Banner
        if (state.feedbackMessage != null) {
            item {
                val accent = if (state.feedbackIsError) ReplockColors.Danger else ReplockColors.SecondaryAccent
                ReplockCard(
                    highlightAccent = !state.feedbackIsError,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = accent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearFeedback) {
                            Text("OK", color = ReplockColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // Live Cap Snapshot Card
        item {
            ReplockCard(highlightAccent = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TODAY'S LIVE SNAPSHOT",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent
                    )
                    ReplockStatusPill(
                        label = if (state.hasChanges) "UNSAVED" else "SYNCED",
                        accentColor = if (state.hasChanges) ReplockColors.Warning else ReplockColors.SecondaryAccent
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EconomySnapshotPill(
                        label = "EARNED TODAY",
                        value = "${state.earnedToday} pts",
                        valueColor = ReplockColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    EconomySnapshotPill(
                        label = "CAPACITY LEFT",
                        value = "$remainingPreview pts",
                        valueColor = if (remainingPreview > 0L) ReplockColors.PrimaryAccent else ReplockColors.Warning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Daily Point Cap
        item {
            ReplockCard {
                Text(
                    text = "DAILY POINT CAP",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Maximum points you can earn per day across all workouts. Partial credit is awarded if a workout reaches this cap midway.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))

                StepperControlRow(
                    valueLabel = "${state.draft.dailyPointCap} pts / day",
                    onDecrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.adjustDailyPointCap(-50L)
                    },
                    onIncrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.adjustDailyPointCap(50L)
                    },
                    decrementEnabled = state.draft.dailyPointCap > EconomyConfig.MIN_DAILY_POINT_CAP,
                    incrementEnabled = state.draft.dailyPointCap < EconomyConfig.MAX_DAILY_POINT_CAP
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EconomyConfig.DAILY_CAP_PRESETS.forEach { preset ->
                        PresetChip(
                            label = "$preset",
                            selected = state.draft.dailyPointCap == preset,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setDailyPointCap(preset)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Per-Exercise Daily Earning Limits
        item {
            ReplockCard {
                Text(
                    text = "EXERCISE EARNING LIMITS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Set an optional daily limit per exercise. 0 means no separate limit beyond your global daily cap (${state.draft.dailyPointCap} pts).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExerciseType.entries.forEach { type ->
                        val exCap = state.draft.dailyCapFor(type)
                        val capText = if (exCap == 0L) "No extra limit" else "$exCap pts / day"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ReplockColors.CardElevated)
                                .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = type.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ReplockColors.TextPrimary
                                )
                                Text(
                                    text = capText,
                                    style = ReplockTextStyles.MonoBadge,
                                    color = if (exCap == 0L) ReplockColors.TextSecondary else ReplockColors.SecondaryAccent
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PresetChip(
                                    label = "Off",
                                    selected = exCap == 0L,
                                    onClick = { viewModel.setExerciseDailyCap(type, 0L) },
                                    modifier = Modifier.weight(1f)
                                )
                                MiniCircleStepButton(
                                    symbol = "-",
                                    enabled = exCap > 0L,
                                    onClick = { viewModel.adjustExerciseDailyCap(type, -25L) }
                                )
                                MiniCircleStepButton(
                                    symbol = "+",
                                    enabled = exCap < state.draft.dailyPointCap,
                                    onClick = { viewModel.adjustExerciseDailyCap(type, 25L) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Exchange Rate
        item {
            ReplockCard {
                Text(
                    text = "EXCHANGE RATE",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "How many points are required to unlock 1 minute of restricted-app screen time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))

                StepperControlRow(
                    valueLabel = "${state.draft.pointsPerMinute} pts = 1 min",
                    onDecrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.adjustPointsPerMinute(-1L)
                    },
                    onIncrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.adjustPointsPerMinute(1L)
                    },
                    decrementEnabled = state.draft.pointsPerMinute > EconomyConfig.MIN_POINTS_PER_MINUTE,
                    incrementEnabled = state.draft.pointsPerMinute < EconomyConfig.MAX_POINTS_PER_MINUTE
                )

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EconomyConfig.EXCHANGE_RATE_PRESETS.forEach { preset ->
                        PresetChip(
                            label = "$preset/m",
                            selected = state.draft.pointsPerMinute == preset,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setPointsPerMinute(preset)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Point Expiry Rules
        item {
            val activeZone = ZoneId.systemDefault().id
            ReplockCard {
                Text(
                    text = "POINT EXPIRY POLICY",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (state.draft.pointExpiryDays == 0) {
                        "Automatic expiration is disabled. Newly earned points stay available until redeemed."
                    } else {
                        "Points expire at 00:00 ($activeZone) ${state.draft.pointExpiryDays} local calendar days after they are earned. Oldest points are always spent first (FIFO)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EconomyConfig.EXPIRY_DAY_PRESETS.forEach { days ->
                        val label = if (days == 0) "Never" else "${days}d"
                        PresetChip(
                            label = label,
                            selected = state.draft.pointExpiryDays == days,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.setPointExpiryDays(days)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Note: Changes apply to newly earned points. Existing lots retain their immutable UTC expiry timestamp to prevent timezone bypasses.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary.copy(alpha = 0.85f)
                )
            }
        }

        // Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ReplockPrimaryButton(
                    text = if (state.isSaving) "Saving..." else "Save Economy Rules",
                    icon = ReplockIcons.Check,
                    enabled = state.hasChanges && !state.isSaving && state.validationError == null,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.saveSettings()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                ReplockSecondaryButton(
                    text = "Reset to Defaults",
                    onClick = viewModel::resetDraftToDefaults,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun EconomySnapshotPill(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = valueColor,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun StepperControlRow(
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementEnabled: Boolean,
    incrementEnabled: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MiniCircleStepButton(symbol = "-", enabled = decrementEnabled, onClick = onDecrement)
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.titleLarge,
            color = ReplockColors.PrimaryAccent,
            fontWeight = FontWeight.Black
        )
        MiniCircleStepButton(symbol = "+", enabled = incrementEnabled, onClick = onIncrement)
    }
}

@Composable
private fun MiniCircleStepButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (enabled) ReplockColors.CardBackground else ReplockColors.CardBackground.copy(alpha = 0.4f))
            .border(
                1.dp,
                if (enabled) ReplockColors.PrimaryAccent.copy(alpha = 0.6f) else ReplockColors.BorderSubtle,
                CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            style = MaterialTheme.typography.titleLarge,
            color = if (enabled) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary.copy(alpha = 0.4f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ReplockColors.PrimaryAccent.copy(alpha = 0.16f)
                else ReplockColors.CardElevated
            )
            .border(
                1.dp,
                if (selected) ReplockColors.PrimaryAccent else ReplockColors.Border,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary
        )
    }
}
