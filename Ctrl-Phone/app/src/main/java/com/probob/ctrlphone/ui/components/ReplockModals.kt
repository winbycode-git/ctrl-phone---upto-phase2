package com.probob.ctrlphone.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.probob.ctrlphone.data.local.db.entity.DailyProgressEntity
import com.probob.ctrlphone.data.local.db.entity.PointTransactionEntity
import com.probob.ctrlphone.domain.economy.EconomyConfig
import com.probob.ctrlphone.domain.exercise.ExerciseType
import com.probob.ctrlphone.domain.model.TransactionType
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutPhase2Sheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ReplockColors.CardBackground,
        contentColor = ReplockColors.TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ReplockColors.Border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReplockStatusPill(
                    label = "PHASE 2 ROADMAP",
                    accentColor = ReplockColors.PrimaryAccent
                )
                Text(
                    text = "${EconomyConfig.POINTS_PER_MINUTE} PTS = 1 MIN",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
            }

            Text(
                text = "MOVEMENT VERIFICATION",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary
            )

            Text(
                text = "Live camera-verified rep counting is scheduled for Phase 2. Phase 1 establishes the blocking engine and point economy without synthetic or fake workout credits.",
                style = MaterialTheme.typography.bodyMedium,
                color = ReplockColors.TextSecondary
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExerciseType.entries.forEach { exercise ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ReplockColors.CardElevated,
                        border = BorderStroke(1.dp, ReplockColors.Border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ReplockColors.PrimaryAccent.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ReplockIcons.ActivityPulse,
                                        contentDescription = null,
                                        tint = ReplockColors.PrimaryAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = exercise.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ReplockColors.TextPrimary
                                    )
                                    Text(
                                        text = "Tracked by ${exercise.unitLabel}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ReplockColors.TextSecondary
                                    )
                                }
                            }
                            Text(
                                text = exercise.phaseLabel.uppercase(),
                                style = ReplockTextStyles.MonoBadge,
                                color = ReplockColors.TextSecondary
                            )
                        }
                    }
                }
            }

            ReplockPrimaryButton(
                text = "Understood",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsLedgerSheet(
    todayProgress: DailyProgressEntity,
    transactions: List<PointTransactionEntity>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { DateTimeFormatter.ofPattern("MMM d · HH:mm") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ReplockColors.CardBackground,
        contentColor = ReplockColors.TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(ReplockColors.Border)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReplockStatusPill(
                    label = "ECONOMY LEDGER",
                    accentColor = ReplockColors.SecondaryAccent
                )
                Text(
                    text = todayProgress.dayKey,
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
            }

            Text(
                text = "DAILY LEDGER",
                style = MaterialTheme.typography.headlineLarge,
                color = ReplockColors.TextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LedgerMiniStat(
                    label = "EARNED TODAY",
                    value = "${todayProgress.earnedPoints} pts",
                    modifier = Modifier.weight(1f)
                )
                LedgerMiniStat(
                    label = "SPENT TODAY",
                    value = "${todayProgress.spentPoints} pts",
                    modifier = Modifier.weight(1f)
                )
                LedgerMiniStat(
                    label = "EXPIRED",
                    value = "${todayProgress.expiredPoints} pts",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "RECENT TRANSACTIONS",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary
            )

            if (transactions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ReplockColors.CardElevated)
                        .border(1.dp, ReplockColors.Border, RoundedCornerShape(16.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No point transactions yet. Verified movement and unlock exchanges will appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 4.dp)
                ) {
                    items(transactions, key = { it.id }) { tx ->
                        val timestamp = Instant.ofEpochMilli(tx.createdAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(timeFormatter)
                        val deltaColor = when {
                            tx.type == TransactionType.EXPIRE_POINTS -> ReplockColors.Warning
                            tx.pointsDelta >= 0L -> ReplockColors.SecondaryAccent
                            else -> ReplockColors.TextPrimary
                        }
                        val deltaLabel = when {
                            tx.type == TransactionType.EXPIRE_POINTS -> "${tx.pointsDelta} exp"
                            tx.pointsDelta > 0L -> "+${tx.pointsDelta} pts"
                            tx.pointsDelta < 0L -> "${tx.pointsDelta} pts"
                            tx.minutesDelta < 0 -> "${tx.minutesDelta} min"
                            tx.minutesDelta > 0 -> "+${tx.minutesDelta} min"
                            else -> "0"
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ReplockColors.CardElevated,
                            border = BorderStroke(1.dp, ReplockColors.Border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = tx.description,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = ReplockColors.TextPrimary
                                    )
                                    Text(
                                        text = timestamp,
                                        style = ReplockTextStyles.MonoBadge,
                                        color = ReplockColors.TextSecondary
                                    )
                                }
                                Text(
                                    text = deltaLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = deltaColor
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            ReplockSecondaryButton(
                text = "Close",
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun LedgerMiniStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = ReplockColors.TextPrimary,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun EmergencyRecoveryDialog(
    onPauseBlocking: () -> Unit,
    onDisableBlocking: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ReplockColors.CardBackground,
        titleContentColor = ReplockColors.TextPrimary,
        textContentColor = ReplockColors.TextSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = ReplockIcons.Warning,
                    contentDescription = null,
                    tint = ReplockColors.Warning,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Emergency Recovery",
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        },
        text = {
            Text(
                text = "Need immediate access without waiting? You can pause REPLOCK Guard for ${EconomyConfig.EMERGENCY_PAUSE_MINUTES} minutes or disable blocking completely until you turn it back on in Settings.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onPauseBlocking) {
                Text(
                    text = "Pause ${EconomyConfig.EMERGENCY_PAUSE_MINUTES}m",
                    color = ReplockColors.PrimaryAccent,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDisableBlocking) {
                    Text(
                        text = "Disable Guard",
                        color = ReplockColors.Danger,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "Cancel",
                        color = ReplockColors.TextSecondary
                    )
                }
            }
        }
    )
}
