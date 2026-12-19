package com.probob.ctrlphone.ui.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.data.local.db.entity.WorkoutSessionEntity
import com.probob.ctrlphone.domain.analytics.AnalyticsCalculator
import com.probob.ctrlphone.domain.analytics.HistoryDateFilter
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun WorkoutHistoryScreen(
    viewModel: AnalyticsViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.historyState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "VALIDATED SESSIONS",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                    Text(
                        text = "WORKOUT HISTORY",
                        style = MaterialTheme.typography.headlineLarge,
                        color = ReplockColors.TextPrimary,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(ReplockColors.CardBackground)
                        .border(1.dp, ReplockColors.Border, CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ReplockIcons.Close,
                        contentDescription = "Back",
                        tint = ReplockColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Exercise Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "FILTER BY EXERCISE",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChipItem(
                        label = "All",
                        selected = state.selectedExercise == null,
                        onClick = { viewModel.selectExerciseFilter(null) },
                    )
                    ExerciseType.entries.forEach { type ->
                        FilterChipItem(
                            label = type.displayName,
                            selected = state.selectedExercise == type,
                            onClick = { viewModel.selectExerciseFilter(type) },
                        )
                    }
                }
            }
        }

        // Date Range Filters
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "FILTER BY DATE",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HistoryDateFilter.entries.forEach { filter ->
                        FilterChipItem(
                            label = filter.label,
                            selected = state.selectedDateFilter == filter,
                            onClick = { viewModel.selectDateFilter(filter) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        if (state.workouts.isEmpty()) {
            item {
                ReplockCard(contentPadding = PaddingValues(vertical = 36.dp, horizontal = 20.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = ReplockIcons.ActivityPulse,
                            contentDescription = null,
                            tint = ReplockColors.TextSecondary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No matching workouts yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.TextPrimary,
                        )
                        Text(
                            text = "Complete a verified workout or broaden your filters to see your history.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            items(state.workouts, key = { it.id }) { workout ->
                WorkoutHistoryRow(workout)
            }
        }
    }
}

@Composable
private fun WorkoutHistoryRow(workout: WorkoutSessionEntity) {
    val accent = exerciseChartColor(workout.exerciseType)
    val unitLabel = if (workout.exerciseType == ExerciseType.PLANK) {
        "${workout.validReps}s hold"
    } else {
        "${workout.validReps} ${workout.exerciseType.unitLabel}"
    }
    val durationFormatted = formatHistoryDuration(workout.durationSeconds)

    ReplockCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ReplockIcons.ActivityPulse,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = workout.exerciseType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = ReplockColors.TextPrimary,
                    )
                    Text(
                        text = "$unitLabel · $durationFormatted",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary,
                    )
                    Text(
                        text = AnalyticsCalculator.formatEpochDate(workout.completedAtEpochMs),
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary.copy(alpha = 0.8f),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "+${workout.pointsEarned}",
                    style = MaterialTheme.typography.titleLarge,
                    color = ReplockColors.PrimaryAccent,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "PTS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) ReplockColors.PrimaryAccent.copy(alpha = 0.16f)
                else ReplockColors.CardBackground
            )
            .border(
                1.dp,
                if (selected) ReplockColors.PrimaryAccent else ReplockColors.Border,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            maxLines = 1,
        )
    }
}

private fun formatHistoryDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return if (mins > 0) "${mins}m ${secs}s" else "${secs}s"
}
