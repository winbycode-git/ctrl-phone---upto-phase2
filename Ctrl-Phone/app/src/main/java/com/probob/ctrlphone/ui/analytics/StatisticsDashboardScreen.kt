package com.probob.ctrlphone.ui.analytics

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun StatisticsDashboardScreen(
    viewModel: AnalyticsViewModel,
    onOpenHistory: () -> Unit,
    onBack: () -> Unit,
) {
    val stats by viewModel.dashboardState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        text = "PROGRESS & INSIGHTS",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                    Text(
                        text = "STATISTICS",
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

        // Hero KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatKpiCard(
                        label = "TOTAL WORKOUTS",
                        value = stats.totalWorkouts.toString(),
                        sublabel = stats.totalDurationLabel(),
                        accentColor = ReplockColors.PrimaryAccent,
                        modifier = Modifier.weight(1f),
                    )
                    StatKpiCard(
                        label = "TOTAL REPS",
                        value = stats.totalRepetitions.toString(),
                        sublabel = "+${stats.totalPlankSeconds}s plank",
                        accentColor = ReplockColors.SecondaryAccent,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatKpiCard(
                        label = "POINTS EARNED",
                        value = stats.totalPointsEarned.toString(),
                        sublabel = "${stats.todayPointsEarned} today",
                        accentColor = ReplockColors.PrimaryAccent,
                        modifier = Modifier.weight(1f),
                    )
                    StatKpiCard(
                        label = "UNLOCKED TIME",
                        value = "${stats.totalScreenTimeUnlockedMinutes}m",
                        sublabel = "earned access",
                        accentColor = ReplockColors.SecondaryAccent,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Streak & Favorite Exercise
        item {
            ReplockCard(highlightAccent = stats.streaks.currentStreakDays > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ACTIVITY STREAKS",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                    ReplockStatusPill(
                        label = if (stats.streaks.isActiveToday) "ACTIVE TODAY" else "NEEDS WORKOUT",
                        accentColor = if (stats.streaks.isActiveToday) ReplockColors.SecondaryAccent else ReplockColors.Warning,
                        pulsing = stats.streaks.isActiveToday,
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatInlineMetric("CURRENT", "${stats.streaks.currentStreakDays}d", ReplockColors.PrimaryAccent, Modifier.weight(1f))
                    StatInlineMetric("BEST STREAK", "${stats.streaks.bestStreakDays}d", ReplockColors.SecondaryAccent, Modifier.weight(1f))
                    StatInlineMetric("ACTIVE DAYS", "${stats.streaks.totalActiveDays}", ReplockColors.TextPrimary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "A day qualifies when at least one validated workout earns > 0 pts. Missing yesterday resets your current streak.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary,
                )
            }
        }

        // Period Summary + Most Frequent Exercise
        item {
            ReplockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "MOST FREQUENT EXERCISE",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = stats.mostFrequentExercise?.displayName ?: "No workouts yet",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ReplockColors.PrimaryAccent,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "7D / 30D PTS",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = "${stats.weeklyPointsEarned} / ${stats.monthlyPointsEarned}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Weekly Activity Chart
        item {
            ReplockCard {
                ChartSectionHeader("WEEKLY ACTIVITY", "Points earned · Last 7 days")
                Spacer(Modifier.height(12.dp))
                BarSeriesChart(
                    points = stats.weeklyActivitySeries,
                    barColor = ReplockColors.PrimaryAccent,
                    unitSuffix = "pts",
                )
            }
        }

        // Points Over Time Line Chart
        item {
            ReplockCard {
                ChartSectionHeader("POINTS OVER TIME", "Daily trend · Last 14 days")
                Spacer(Modifier.height(12.dp))
                PointsTrendLineChart(points = stats.pointsOverTimeSeries)
            }
        }

        // Exercise Distribution Donut
        item {
            ReplockCard {
                ChartSectionHeader("EXERCISE DISTRIBUTION", "Share of validated sessions")
                Spacer(Modifier.height(12.dp))
                ExerciseDistributionDonut(
                    slices = stats.exerciseDistribution,
                    totalWorkouts = stats.totalWorkouts,
                )
            }
        }

        // Screen Time Earned Chart
        item {
            ReplockCard {
                ChartSectionHeader("SCREEN TIME EARNED", "Minutes converted · Last 7 days")
                Spacer(Modifier.height(12.dp))
                BarSeriesChart(
                    points = stats.screenTimeEarnedSeries,
                    barColor = ReplockColors.SecondaryAccent,
                    unitSuffix = "min",
                )
            }
        }

        // Monthly Consistency Heatmap
        item {
            ReplockCard {
                ChartSectionHeader("MONTHLY CONSISTENCY", "Last 30 days intensity map")
                Spacer(Modifier.height(12.dp))
                MonthlyConsistencyHeatmap(cells = stats.monthlyConsistency)
            }
        }

        // Personal Records
        item {
            val pr = stats.personalRecords
            ReplockCard(highlightAccent = true) {
                Text(
                    text = "PERSONAL RECORDS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.PrimaryAccent,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Computed strictly from validated workout sessions.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary,
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecordRow("Highest Daily Points", "${pr.highestDailyPoints} pts", ReplockColors.PrimaryAccent)
                    RecordRow("Most Squats (Single Set)", "${pr.mostSquatsInSession} reps", ReplockColors.SecondaryAccent)
                    RecordRow("Most Push-ups (Single Set)", "${pr.mostPushUpsInSession} reps", ReplockColors.SecondaryAccent)
                    RecordRow("Longest Valid Plank", "${pr.longestPlankSeconds}s", ReplockColors.PrimaryAccent)
                    RecordRow("Most Jumping Jacks (Single Set)", "${pr.mostJumpingJacksInSession} reps", ReplockColors.SecondaryAccent)
                }
            }
        }

        // Workout History CTA
        item {
            ReplockPrimaryButton(
                text = "View Workout History",
                icon = ReplockIcons.Clock,
                onClick = onOpenHistory,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun com.probob.ctrlphone.domain.analytics.AnalyticsDashboardSnapshot.totalDurationLabel(): String {
    val mins = totalWorkoutDurationSeconds / 60L
    return if (mins >= 60L) "${mins / 60L}h ${mins % 60L}m active" else "${mins}m active"
}

@Composable
private fun ChartSectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.PrimaryAccent,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun StatKpiCard(
    label: String,
    value: String,
    sublabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    ReplockCard(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.displayMedium,
            color = accentColor,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = sublabel,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StatInlineMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = color,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecordRow(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextPrimary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.ExtraBold,
        )
    }
}
