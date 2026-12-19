package com.probob.ctrlphone.ui.commitment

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun CommitmentOnboardingScreen(
    viewModel: CommitmentViewModel,
    onEnrolled: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var confirmed by remember { mutableStateOf(false) }

    val restrictedSummary = if (state.selectedApps.isEmpty()) {
        "No apps selected yet. You can choose restricted apps anytime from the Apps tab."
    } else {
        val preview = state.selectedApps.take(4).joinToString(", ") { it.appName }
        val extra = (state.selectedApps.size - 4).coerceAtLeast(0)
        if (extra > 0) "$preview, and $extra more (${state.selectedApps.size} total)."
        else "$preview (${state.selectedApps.size} total)."
    }

    val expiryText = if (state.economySettings.pointExpiryDays == 0) {
        "Automatic point expiration is currently turned off."
    } else {
        "Earned points expire at 00:00 local time after ${state.economySettings.pointExpiryDays} days. Oldest points spend first (FIFO)."
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ReplockColors.PrimaryAccent.copy(alpha = 0.14f),
                            Color.Transparent,
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReplockStatusPill(
                        label = "30-DAY COMMITMENT",
                        accentColor = ReplockColors.PrimaryAccent,
                        pulsing = true,
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ReplockColors.CardBackground)
                            .border(1.dp, ReplockColors.Border, CircleShape)
                            .clickable { onBack() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ReplockIcons.Close,
                            contentDescription = "Close",
                            tint = ReplockColors.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "MAKE A 30-DAY\nPROMISE.",
                        style = MaterialTheme.typography.displayMedium,
                        color = ReplockColors.TextPrimary,
                    )
                    Text(
                        text = "Build daily movement habits over 30 calendar days with clear, transparent rules. Review every term before confirming.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ReplockColors.TextSecondary,
                    )
                }
            }

            item {
                CommitmentInfoCard(
                    badge = "01 · HOW IT WORKS",
                    title = "Show up daily for 30 days",
                    body = "Complete at least one verified squat, push-up, plank, or jumping jack session each day to mark that day complete. Missed days stay visible without erasing completed progress.",
                )
            }

            item {
                CommitmentInfoCard(
                    badge = "02 · RESTRICTED APPS",
                    title = "${state.selectedApps.size} app${if (state.selectedApps.size == 1) "" else "s"} guarded",
                    body = restrictedSummary,
                )
            }

            item {
                CommitmentInfoCard(
                    badge = "03 · POINTS & SCREEN TIME",
                    title = "${state.economySettings.pointsPerMinute} pts = 1 minute",
                    body = "Earn points only from camera-verified movement. Exchange points for timed unlocks of restricted apps.",
                )
            }

            item {
                CommitmentInfoCard(
                    badge = "04 · DAILY LIMITS & EXPIRY",
                    title = "Up to ${state.economySettings.dailyPointCap} pts / day",
                    body = "Daily earning caps reset at midnight in your local timezone. $expiryText",
                )
            }

            item {
                CommitmentInfoCard(
                    badge = "05 · AFTER 30 DAYS",
                    title = "No automatic renewal",
                    body = "When your 30-day cycle ends, REPLOCK will never auto-enroll you again. You choose whether to renew for another 30 days or take a break.",
                )
            }

            item {
                CommitmentInfoCard(
                    badge = "06 · EMERGENCY RECOVERY",
                    title = "You are never trapped",
                    body = "You can pause App Guard or use Emergency Exit anytime. As a standard Android app, REPLOCK cannot prevent uninstalling or changing permissions in Android System Settings.",
                    highlightWarning = true,
                )
            }

            item {
                ReplockCard(
                    highlightAccent = confirmed,
                    contentPadding = PaddingValues(14.dp),
                    onClick = { confirmed = !confirmed },
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = confirmed,
                            onCheckedChange = { confirmed = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ReplockColors.PrimaryAccent,
                                checkmarkColor = ReplockColors.Background,
                                uncheckedColor = ReplockColors.TextSecondary,
                            ),
                        )
                        Text(
                            text = "I understand how the 30-day commitment, point caps, expiry rules, non-renewal, and emergency exit work, and I choose to enroll.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (state.statusMessage != null && state.statusIsError) {
                item {
                    Text(
                        text = state.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.Danger,
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReplockPrimaryButton(
                        text = "Confirm & Start 30 Days",
                        icon = ReplockIcons.Bolt,
                        enabled = confirmed,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.enrollInCommitment(confirmed = true, onEnrolled = onEnrolled)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ReplockSecondaryButton(
                        text = "Not Now",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommitmentInfoCard(
    badge: String,
    title: String,
    body: String,
    highlightWarning: Boolean = false,
) {
    ReplockCard(contentPadding = PaddingValues(16.dp)) {
        Text(
            text = badge,
            style = ReplockTextStyles.MonoBadge,
            color = if (highlightWarning) ReplockColors.Warning else ReplockColors.PrimaryAccent,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = ReplockColors.TextPrimary,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary,
        )
    }
}
