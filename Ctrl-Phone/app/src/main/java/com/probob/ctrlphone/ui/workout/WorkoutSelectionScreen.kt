package com.probob.ctrlphone.ui.workout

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.exercise.ExerciseDefinition
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun WorkoutSelectionScreen(
    viewModel: WorkoutSelectionViewModel,
    targetAppName: String = "",
    onSelectExercise: (ExerciseType) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "AI MOVEMENT TRACKER",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                    Text(
                        text = "CHOOSE WORKOUT",
                        style = MaterialTheme.typography.headlineLarge,
                        color = ReplockColors.TextPrimary,
                    )
                    if (targetAppName.isNotBlank()) {
                        Text(
                            text = "Earn points to unlock $targetAppName",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary,
                        )
                    }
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

        item {
            ReplockCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "CURRENT BALANCE",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = "${state.availablePoints} pts",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ReplockColors.PrimaryAccent,
                            fontWeight = FontWeight.Black,
                        )
                    }

                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "${state.pointsPerMinute} PTS = 1 MIN",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Text(
                            text = "${state.unlockCapacityMinutes} min unlock power",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.SecondaryAccent,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "TODAY: ${state.earnedToday} / ${state.dailyPointCap} PTS",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary,
                    )
                    Text(
                        text = if (state.remainingDailyCapacity <= 0L) {
                            "DAILY CAP REACHED"
                        } else {
                            "${state.remainingDailyCapacity} PTS LEFT TODAY"
                        },
                        style = ReplockTextStyles.MonoBadge,
                        color = if (state.remainingDailyCapacity <= 0L) {
                            ReplockColors.Warning
                        } else {
                            ReplockColors.SecondaryAccent
                        },
                    )
                }
            }
        }

        items(state.availableExercises, key = { it.type.name }) { exercise ->
            val isNewPhase4 = exercise.type == ExerciseType.PLANK ||
                exercise.type == ExerciseType.JUMPING_JACK
            ExerciseSelectionCard(
                exercise = exercise,
                highlight = isNewPhase4,
                onStart = { onSelectExercise(exercise.type) },
            )
        }

        if (state.upcomingExercises.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "COMING IN FUTURE PHASES",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        state.upcomingExercises.forEach { upcoming ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ReplockColors.CardBackground)
                                    .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(16.dp))
                                    .padding(14.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = upcoming.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ReplockColors.TextSecondary,
                                    )
                                    Text(
                                        text = "COMING SOON",
                                        style = ReplockTextStyles.MonoBadge,
                                        color = ReplockColors.TextSecondary.copy(alpha = 0.7f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExerciseSelectionCard(
    exercise: ExerciseDefinition,
    highlight: Boolean,
    onStart: () -> Unit,
) {
    val pillLabel = when (exercise.type) {
        ExerciseType.PLANK -> "NEW · AI PLANK"
        ExerciseType.JUMPING_JACK -> "NEW · AI CARDIO"
        ExerciseType.PUSH_UP,
        ExerciseType.SQUAT -> "LIVE AI"
    }

    val unitSuffix = if (exercise.type == ExerciseType.PLANK) {
        "per valid second"
    } else {
        "per valid rep"
    }

    ReplockCard(
        highlightAccent = highlight,
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ReplockStatusPill(
                label = pillLabel,
                accentColor = if (highlight) ReplockColors.PrimaryAccent else ReplockColors.SecondaryAccent,
                pulsing = highlight,
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(ReplockColors.CardElevated)
                    .border(1.dp, ReplockColors.Border, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = exercise.difficulty.label,
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val artModifier = Modifier
                .width(126.dp)
                .height(92.dp)
            when (exercise.type) {
                ExerciseType.SQUAT -> SquatIllustrationArt(modifier = artModifier)
                ExerciseType.PUSH_UP -> PushUpIllustrationArt(modifier = artModifier)
                ExerciseType.PLANK -> PlankIllustrationArt(modifier = artModifier)
                ExerciseType.JUMPING_JACK -> JumpingJackIllustrationArt(modifier = artModifier)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = exercise.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = ReplockColors.TextPrimary,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "+${exercise.pointsPerUnit} PTS",
                        style = MaterialTheme.typography.titleMedium,
                        color = ReplockColors.PrimaryAccent,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = unitSuffix,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary,
                    )
                }

                Text(
                    text = exercise.cameraPlacementHint,
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.SecondaryAccent,
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = exercise.shortInstructions,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary,
        )

        Spacer(Modifier.height(14.dp))

        ReplockPrimaryButton(
            text = "Start Workout",
            icon = ReplockIcons.Play,
            onClick = onStart,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
