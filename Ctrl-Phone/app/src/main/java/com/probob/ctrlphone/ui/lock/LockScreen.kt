package com.probob.ctrlphone.ui.lock

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.ui.components.AppIconBadge
import com.probob.ctrlphone.ui.components.EmergencyRecoveryDialog
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun LockScreen(
    viewModel: LockViewModel,
    isPreviewMode: Boolean = false,
    onStartWorkout: () -> Unit,
    onReturnHome: () -> Unit,
    onUnlocked: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var showEmergencyDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        ReplockColors.PrimaryAccent.copy(alpha = 0.12f),
                        Color.Transparent
                    )
                ),
                radius = size.minDimension * 0.6f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ReplockIcons.Lock,
                        contentDescription = null,
                        tint = ReplockColors.PrimaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "REPLOCK GUARD",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextPrimary
                    )
                }

                ReplockStatusPill(
                    label = if (isPreviewMode) "PREVIEW" else "LOCKED",
                    accentColor = ReplockColors.Danger,
                    pulsing = true
                )
            }

            Spacer(Modifier.height(24.dp))

            // Blocked app badge & Hero statement
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppIconBadge(
                    packageName = state.targetPackageName,
                    appName = state.targetAppName,
                    size = 72.dp
                )

                Text(
                    text = state.targetAppName.uppercase(),
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.SecondaryAccent
                )

                Text(
                    text = "THIS TIME\nMUST BE EARNED.",
                    style = MaterialTheme.typography.displayMedium,
                    color = ReplockColors.TextPrimary,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Your screen time is waiting. Move first.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = ReplockColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.height(24.dp))

            // Balance & Unlock Panel
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ReplockCard(
                    highlightAccent = true,
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LockStatBox(
                            label = "AVAILABLE POINTS",
                            value = "${state.availablePoints}",
                            sublabel = "pts",
                            modifier = Modifier.weight(1f)
                        )
                        LockStatBox(
                            label = "SCREEN TIME",
                            value = "${state.unlockCapacityMinutes}m",
                            sublabel = "${state.availableScreenTimeMinutes}m wallet",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "UNLOCK DURATION (1 MIN = ${EconomyConfig.POINTS_PER_MINUTE} PTS)",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EconomyConfig.UNLOCK_PRESET_MINUTES.forEach { minutes ->
                            val selected = state.selectedDurationMinutes == minutes
                            Box(
                                modifier = Modifier
                                    .weight(1f)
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
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectDuration(minutes)
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${minutes}m",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary
                                )
                            }
                        }
                    }

                    if (state.feedbackMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = state.feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.Warning
                        )
                    }
                }

                // Primary Action: Start Workout
                ReplockPrimaryButton(
                    text = "Start Workout",
                    icon = ReplockIcons.ActivityPulse,
                    onClick = onStartWorkout,
                    modifier = Modifier.fillMaxWidth()
                )

                // Conditional Balance Unlock (enabled ONLY if user actually has earned balance!)
                val unlockLabel = if (state.canUnlockSelectedDuration) {
                    "Unlock ${state.targetAppName} (${state.selectedDurationMinutes}m)"
                } else {
                    "Earn ${state.selectedDurationMinutes * EconomyConfig.POINTS_PER_MINUTE} pts to unlock ${state.selectedDurationMinutes}m"
                }

                ReplockSecondaryButton(
                    text = unlockLabel,
                    icon = ReplockIcons.Bolt,
                    enabled = state.canUnlockSelectedDuration && !isPreviewMode,
                    accentTint = ReplockColors.PrimaryAccent,
                    onClick = {
                        viewModel.unlockWithEarnedBalance(onUnlocked = onUnlocked)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(20.dp))

            // Safe navigation & Emergency recovery footer
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReplockSecondaryButton(
                    text = if (isPreviewMode) "Back to Settings" else "Return to Home",
                    onClick = onReturnHome,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!isPreviewMode) {
                    TextButton(onClick = { showEmergencyDialog = true }) {
                        Text(
                            text = "Emergency Recovery",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (showEmergencyDialog) {
        EmergencyRecoveryDialog(
            onPauseBlocking = {
                showEmergencyDialog = false
                viewModel.activateEmergencyPause(onComplete = { onUnlocked(state.targetPackageName) })
            },
            onDisableBlocking = {
                showEmergencyDialog = false
                viewModel.disableGuard(onComplete = { onUnlocked(state.targetPackageName) })
            },
            onDismiss = { showEmergencyDialog = false }
        )
    }
}

@Composable
private fun LockStatBox(
    label: String,
    value: String,
    sublabel: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(14.dp))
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
            style = ReplockTextStyles.CardMetric,
            color = ReplockColors.PrimaryAccent,
            fontWeight = FontWeight.Black
        )
        Text(
            text = sublabel,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary
        )
    }
}
