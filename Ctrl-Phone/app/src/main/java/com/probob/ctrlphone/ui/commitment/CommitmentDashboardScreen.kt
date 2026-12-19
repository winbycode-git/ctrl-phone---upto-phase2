package com.probob.ctrlphone.ui.commitment

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.commitment.CommitmentDayCell
import com.probob.ctrlphone.domain.commitment.CommitmentDayState
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockProgressRing
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun CommitmentDashboardScreen(
    viewModel: CommitmentViewModel,
    onStartEnrollment: () -> Unit,
    onStartWorkout: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snap = state.snapshot
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showEmergencyExitDialog by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<CommitmentDayCell?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = snap.progressRatio,
        animationSpec = tween(durationMillis = 700),
        label = "CommitmentRingProgress",
    )
    val pct = (animatedProgress * 100f).roundToInt()

    val statusColor = when (snap.status) {
        CommitmentStatus.ACTIVE -> ReplockColors.SecondaryAccent
        CommitmentStatus.COMPLETED -> ReplockColors.PrimaryAccent
        CommitmentStatus.PAUSED -> ReplockColors.Warning
        CommitmentStatus.EXITED -> ReplockColors.Warning
        CommitmentStatus.NOT_STARTED -> ReplockColors.TextSecondary
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy") }
    fun formatDayKey(key: String?): String {
        if (key.isNullOrBlank()) return "—"
        return runCatching { LocalDate.parse(key).format(dateFormatter) }.getOrDefault(key)
    }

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
                        text = if (snap.cycleNumber > 0) "CYCLE #${snap.cycleNumber}" else "ACCOUNTABILITY",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent,
                    )
                    Text(
                        text = "30-DAY COMMITMENT",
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
                        .clickable { onBack() },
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

        if (state.statusMessage != null) {
            item {
                ReplockCard(
                    highlightAccent = !state.statusIsError,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.statusIsError) ReplockColors.Danger else ReplockColors.PrimaryAccent,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = viewModel::clearFeedback) {
                            Text("OK", color = ReplockColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // Hero Progress Card
        item {
            ReplockCard(highlightAccent = snap.status == CommitmentStatus.ACTIVE || snap.status == CommitmentStatus.COMPLETED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReplockStatusPill(
                            label = snap.status.label.uppercase(),
                            accentColor = statusColor,
                            pulsing = snap.status == CommitmentStatus.ACTIVE,
                        )
                        Text(
                            text = "${snap.completedDays} / ${snap.targetDays} Days",
                            style = ReplockTextStyles.HeroMetric,
                            color = ReplockColors.TextPrimary,
                        )
                        Text(
                            text = when (snap.status) {
                                CommitmentStatus.ACTIVE -> if (snap.isActiveToday) {
                                    "Today's activity complete!"
                                } else {
                                    "Complete a verified workout today."
                                }
                                CommitmentStatus.COMPLETED -> "Cycle finished. Choose whether to renew below."
                                CommitmentStatus.EXITED -> "Ended via emergency exit. Re-enroll anytime."
                                CommitmentStatus.PAUSED -> "Commitment paused."
                                CommitmentStatus.NOT_STARTED -> "Ready when you are."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (snap.isActiveToday) ReplockColors.SecondaryAccent else ReplockColors.TextSecondary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ReplockProgressRing(
                        progress = animatedProgress,
                        centerPrimaryText = "$pct%",
                        centerSecondaryText = "DONE",
                        ringSize = 112.dp,
                        strokeWidth = 9.dp,
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CommitmentMetricBox("START", formatDayKey(snap.startDayKey), Modifier.weight(1f))
                    CommitmentMetricBox("END", formatDayKey(snap.endDayKey), Modifier.weight(1f))
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CommitmentMetricBox("REMAINING", "${snap.daysRemaining}d", Modifier.weight(1f), ReplockColors.PrimaryAccent)
                    CommitmentMetricBox("MISSED", "${snap.missedDays}d", Modifier.weight(1f), if (snap.missedDays > 0) ReplockColors.Warning else ReplockColors.TextPrimary)
                    CommitmentMetricBox(
                        "MILESTONE",
                        snap.nextMilestoneDay?.let { "Day $it" } ?: "All Done",
                        Modifier.weight(1f),
                        ReplockColors.SecondaryAccent,
                    )
                }
            }
        }

        // State-specific primary CTA panel
        when (snap.status) {
            CommitmentStatus.NOT_STARTED,
            CommitmentStatus.EXITED -> {
                item {
                    ReplockCard(highlightAccent = true) {
                        Text(
                            text = if (snap.status == CommitmentStatus.EXITED) "START A NEW CYCLE" else "READY TO COMMIT?",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.PrimaryAccent,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Review all rules, restricted apps, point caps, expiry, and emergency recovery before explicitly confirming enrollment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        ReplockPrimaryButton(
                            text = "Review & Start 30-Day Commitment",
                            icon = ReplockIcons.Bolt,
                            onClick = onStartEnrollment,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            CommitmentStatus.COMPLETED -> {
                item {
                    ReplockCard(highlightAccent = true) {
                        Text(
                            text = "CYCLE COMPLETE · YOUR CHOICE",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.PrimaryAccent,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "You finished ${snap.completedDays} of ${snap.targetDays} days. REPLOCK never auto-renews commitments. What would you like to do next?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary,
                        )
                        Spacer(Modifier.height(14.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ReplockPrimaryButton(
                                text = "Renew for Another 30 Days",
                                icon = ReplockIcons.Bolt,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.renewCommitment(confirmed = true)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            ReplockSecondaryButton(
                                text = "Do Not Renew",
                                onClick = viewModel::declineRenewal,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            CommitmentStatus.ACTIVE -> {
                if (!snap.isActiveToday) {
                    item {
                        ReplockPrimaryButton(
                            text = "Complete Today's Workout",
                            icon = ReplockIcons.ActivityPulse,
                            onClick = onStartWorkout,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            CommitmentStatus.PAUSED -> Unit
        }

        // 30-Day Interactive Tile Matrix
        item {
            ReplockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "30-DAY ACTIVITY MAP",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary,
                    )
                    Text(
                        text = if (snap.isCycleWindowEnded) "WINDOW ENDED" else "DAY ${snap.calendarDaysElapsed.coerceAtLeast(1)} OF ${snap.targetDays}",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.SecondaryAccent,
                    )
                }

                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snap.dayCells.chunked(6).forEach { rowCells ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowCells.forEach { cell ->
                                DayTile(
                                    cell = cell,
                                    selected = selectedDay?.dayNumber == cell.dayNumber,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedDay = cell
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                selectedDay?.let { cell ->
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(ReplockColors.CardElevated)
                            .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Day ${cell.dayNumber} · ${formatDayKey(cell.dayKey)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = ReplockColors.TextPrimary,
                            )
                            Text(
                                text = when (cell.state) {
                                    CommitmentDayState.COMPLETED -> "Active · ${cell.earnedPoints} pts earned"
                                    CommitmentDayState.TODAY_PENDING -> "Today · No workout yet"
                                    CommitmentDayState.MISSED -> "Missed day"
                                    CommitmentDayState.UPCOMING -> "Upcoming day"
                                } + if (cell.isMilestone) " · Milestone" else "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ReplockColors.TextSecondary,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LegendDot("Done", ReplockColors.SecondaryAccent)
                    LegendDot("Today", ReplockColors.PrimaryAccent)
                    LegendDot("Missed", ReplockColors.Warning.copy(alpha = 0.65f))
                    LegendDot("Upcoming", ReplockColors.Border)
                }
            }
        }

        // Notification Preferences
        item {
            val prefs = state.preferences
            ReplockCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "OPTIONAL REMINDERS",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.TextSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Commitment notifications",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.TextPrimary,
                        )
                    }
                    Switch(
                        checked = prefs.commitmentRemindersEnabled && state.hasNotificationPermission,
                        onCheckedChange = { enabled ->
                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.hasNotificationPermission) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.setRemindersEnabled(enabled)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ReplockColors.Background,
                            checkedTrackColor = ReplockColors.PrimaryAccent,
                            uncheckedThumbColor = ReplockColors.TextSecondary,
                            uncheckedTrackColor = ReplockColors.CardElevated,
                        ),
                    )
                }

                if (prefs.commitmentRemindersEnabled) {
                    Spacer(Modifier.height(12.dp))
                    ReminderToggleRow("Daily progress check-in", prefs.commitmentDailyReminderEnabled, viewModel::setDailyReminderEnabled)
                    ReminderToggleRow("Milestone celebrations (Day 7/14/21)", prefs.commitmentMilestoneReminderEnabled, viewModel::setMilestoneReminderEnabled)
                    ReminderToggleRow("Completion alert (Day 30)", prefs.commitmentCompletionReminderEnabled, viewModel::setCompletionReminderEnabled)
                    ReminderToggleRow("Renewal decision prompt", prefs.commitmentRenewalReminderEnabled, viewModel::setRenewalReminderEnabled)

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "REMINDER TIME",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(8, 12, 18, 20, 21).forEach { hour ->
                            val selected = prefs.commitmentReminderHour == hour
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) ReplockColors.PrimaryAccent.copy(alpha = 0.16f) else ReplockColors.CardElevated)
                                    .border(1.dp, if (selected) ReplockColors.PrimaryAccent else ReplockColors.Border, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.setReminderHour(hour) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "${hour.toString().padStart(2, '0')}:00",
                                    style = ReplockTextStyles.MonoBadge,
                                    color = if (selected) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Cycle History
        if (state.history.isNotEmpty()) {
            item {
                ReplockCard {
                    Text(
                        text = "PAST COMMITMENT CYCLES",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.history.forEach { cycle ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ReplockColors.CardElevated)
                                    .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        text = "Cycle #${cycle.cycleNumber} · ${cycle.outcome}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ReplockColors.TextPrimary,
                                    )
                                    Text(
                                        text = "${formatDayKey(cycle.startDayKey)} – ${formatDayKey(cycle.endDayKey)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ReplockColors.TextSecondary,
                                    )
                                }
                                Text(
                                    text = "${cycle.completedDays}/${cycle.targetDays}d",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ReplockColors.PrimaryAccent,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Transparent Emergency Exit
        if (snap.status == CommitmentStatus.ACTIVE || snap.status == CommitmentStatus.PAUSED) {
            item {
                ReplockCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = ReplockIcons.Warning,
                            contentDescription = null,
                            tint = ReplockColors.Warning,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "EMERGENCY EXIT & PLATFORM LIMITS",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.Warning,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "You are never trapped in a commitment. Exiting ends the active cycle immediately without deleting earned points. As a standard Android app, REPLOCK cannot prevent uninstalling or changing permissions in System Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    ReplockSecondaryButton(
                        text = "Emergency Exit Commitment",
                        icon = ReplockIcons.Shield,
                        accentTint = ReplockColors.Warning,
                        onClick = { showEmergencyExitDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (showEmergencyExitDialog) {
        var disableGuard by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showEmergencyExitDialog = false },
            containerColor = ReplockColors.CardBackground,
            titleContentColor = ReplockColors.TextPrimary,
            textContentColor = ReplockColors.TextSecondary,
            title = {
                Text(
                    text = "Exit 30-Day Commitment?",
                    style = MaterialTheme.typography.headlineMedium,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Exiting ends your current cycle (${snap.completedDays}/${snap.targetDays} days completed) and archives it in history as Emergency Exit. Your earned points and workout records remain intact under your normal expiry rules.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { disableGuard = !disableGuard },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = disableGuard,
                            onCheckedChange = { disableGuard = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = ReplockColors.Warning,
                                checkmarkColor = ReplockColors.Background,
                            ),
                        )
                        Text(
                            text = "Also pause App Guard protection right now",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextPrimary,
                        )
                    }
                    Text(
                        text = "You can also revoke permissions or uninstall REPLOCK anytime in Android System Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary.copy(alpha = 0.85f),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showEmergencyExitDialog = false
                        viewModel.emergencyExit(confirmed = true, disableAppGuard = disableGuard)
                    },
                ) {
                    Text(
                        text = "Confirm Exit",
                        color = ReplockColors.Danger,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyExitDialog = false }) {
                    Text("Stay Committed", color = ReplockColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun CommitmentMetricBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = ReplockColors.TextPrimary,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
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
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun DayTile(
    cell: CommitmentDayCell,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when (cell.state) {
        CommitmentDayState.COMPLETED -> ReplockColors.SecondaryAccent.copy(alpha = 0.24f)
        CommitmentDayState.TODAY_PENDING -> ReplockColors.PrimaryAccent.copy(alpha = 0.16f)
        CommitmentDayState.MISSED -> ReplockColors.Warning.copy(alpha = 0.10f)
        CommitmentDayState.UPCOMING -> ReplockColors.CardElevated
    }
    val borderColor = when {
        selected -> ReplockColors.TextPrimary
        cell.state == CommitmentDayState.COMPLETED -> ReplockColors.SecondaryAccent
        cell.state == CommitmentDayState.TODAY_PENDING -> ReplockColors.PrimaryAccent
        cell.state == CommitmentDayState.MISSED -> ReplockColors.Warning.copy(alpha = 0.55f)
        cell.isMilestone -> ReplockColors.PrimaryAccent.copy(alpha = 0.45f)
        else -> ReplockColors.Border
    }
    val textColor = when (cell.state) {
        CommitmentDayState.COMPLETED -> ReplockColors.SecondaryAccent
        CommitmentDayState.TODAY_PENDING -> ReplockColors.PrimaryAccent
        CommitmentDayState.MISSED -> ReplockColors.Warning
        CommitmentDayState.UPCOMING -> ReplockColors.TextSecondary
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(if (selected || cell.isMilestone) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = cell.dayNumber.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (cell.isMilestone || cell.state == CommitmentDayState.COMPLETED) FontWeight.ExtraBold else FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            if (cell.isMilestone) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(if (cell.state == CommitmentDayState.COMPLETED) ReplockColors.SecondaryAccent else ReplockColors.PrimaryAccent)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
        )
    }
}

@Composable
private fun ReminderToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ReplockColors.Background,
                checkedTrackColor = ReplockColors.SecondaryAccent,
                uncheckedThumbColor = ReplockColors.TextSecondary,
                uncheckedTrackColor = ReplockColors.CardElevated,
            ),
        )
    }
}
