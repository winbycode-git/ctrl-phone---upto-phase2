package com.probob.ctrlphone.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.data.local.db.entity.SelectedAppEntity
import com.probob.ctrlphone.data.local.db.entity.UnlockSessionEntity
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.ui.components.AppIconBadge
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockProgressRing
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.components.StatsLedgerSheet
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToWorkout: () -> Unit,
    onOpenCommitment: () -> Unit = {},
    onOpenStatistics: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showStatsSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            HomeHeader(
                greeting = state.greeting,
                guardHealth = state.guardHealth
            )
        }

        // Guard Setup / Emergency Pause Action Banner
        if (state.guardHealth == GuardHealth.PERMISSIONS_MISSING ||
            state.guardHealth == GuardHealth.EMERGENCY_PAUSED ||
            state.guardHealth == GuardHealth.DISABLED
        ) {
            item {
                GuardStatusBanner(
                    guardHealth = state.guardHealth,
                    pauseRemainingMs = state.emergencyPauseRemainingMs,
                    onOpenSettings = onNavigateToSettings,
                    onResumeGuard = viewModel::resumeGuardFromPause
                )
            }
        }

        if (state.statusBannerMessage != null) {
            item {
                ReplockCard(
                    highlightAccent = true,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.statusBannerMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.PrimaryAccent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::clearStatusMessage) {
                            Text("OK", color = ReplockColors.TextPrimary)
                        }
                    }
                }
            }
        }

        if (state.balanceIntegrityWarning != null) {
            item {
                ReplockCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = ReplockIcons.Warning,
                            contentDescription = null,
                            tint = ReplockColors.Warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = state.balanceIntegrityWarning.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.Warning,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        val recoverable = state.recoverableWorkout
        if (recoverable != null) {
            item {
                ReplockCard(
                    highlightAccent = true,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INTERRUPTED WORKOUT RECOVERED",
                            style = ReplockTextStyles.MonoBadge,
                            color = ReplockColors.PrimaryAccent
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${recoverable.validReps} ${recoverable.exerciseType.unitLabel} of ${recoverable.exerciseType.displayName} were saved before the session closed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReplockPrimaryButton(
                            text = "Claim Points",
                            icon = ReplockIcons.Bolt,
                            onClick = { viewModel.claimRecoverableWorkout(recoverable.sessionKey) },
                            modifier = Modifier.weight(1f)
                        )
                        ReplockSecondaryButton(
                            text = "Dismiss",
                            onClick = { viewModel.dismissRecoverableWorkout(recoverable.sessionKey) },
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                }
            }
        }

        // Points Card
        item {
            PointsOverviewCard(
                availablePoints = state.availablePoints,
                pointsEarnedToday = state.pointsEarnedToday,
                dailyPointCap = state.dailyPointCap,
                remainingDailyCapacity = state.remainingDailyCapacity,
                expiringSoonPoints = state.expiringSoonPoints,
                nextExpiryEpochMs = state.nextExpiryEpochMs,
                progressRatio = state.dailyProgressRatio
            )
        }

        // Screen-time Card
        item {
            ScreenTimeCard(
                availableMinutes = state.availableScreenTimeMinutes,
                totalEarnedMinutes = state.totalEarnedScreenTimeMinutes,
                unlockBalanceMinutes = state.unlockBalanceMinutes,
                availablePoints = state.availablePoints,
                pointsPerMinute = state.pointsPerMinute,
                onExchangeFiveMin = { viewModel.exchangePointsForMinutes(5) }
            )
        }

        // Locked Applications Section
        item {
            LockedAppsSection(
                selectedApps = state.selectedApps,
                activeSessions = state.activeSessionsByPackage,
                nowMs = state.nowMs,
                onManageApps = onNavigateToApps
            )
        }

        // Quick Actions
        item {
            QuickActionsSection(
                onSelectApps = onNavigateToApps,
                onOpenWorkout = onNavigateToWorkout,
                onOpenStats = onOpenStatistics,
                onOpenLedger = { showStatsSheet = true }
            )
        }

        // Commitment Card
        item {
            CommitmentCard(
                completedDays = state.commitment.completedDays,
                targetDays = state.commitment.targetDays,
                status = state.commitment.status,
                onOpenCommitment = onOpenCommitment
            )
        }
    }

    if (showStatsSheet) {
        StatsLedgerSheet(
            todayProgress = state.todayProgress,
            transactions = state.recentTransactions,
            onDismiss = { showStatsSheet = false }
        )
    }
}

@Composable
private fun HomeHeader(
    greeting: String,
    guardHealth: GuardHealth
) {
    val (pillLabel, pillColor, pulsing) = when (guardHealth) {
        GuardHealth.READY_ACCESSIBILITY -> Triple("GUARD ACTIVE", ReplockColors.SecondaryAccent, true)
        GuardHealth.READY_USAGE_FALLBACK -> Triple("FALLBACK ACTIVE", ReplockColors.PrimaryAccent, true)
        GuardHealth.EMERGENCY_PAUSED -> Triple("PAUSED", ReplockColors.Warning, true)
        GuardHealth.PERMISSIONS_MISSING -> Triple("SETUP REQUIRED", ReplockColors.Warning, false)
        GuardHealth.NO_APPS_SELECTED -> Triple("NO APPS LOCKED", ReplockColors.TextSecondary, false)
        GuardHealth.DISABLED -> Triple("GUARD OFF", ReplockColors.Danger, false)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ReplockColors.PrimaryAccent.copy(alpha = 0.14f))
                        .border(1.dp, ReplockColors.PrimaryAccent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ReplockIcons.Bolt,
                        contentDescription = "REPLOCK Logo",
                        tint = ReplockColors.PrimaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "REPLOCK",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = ReplockColors.TextPrimary
                    )
                    Text(
                        text = greeting,
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary
                    )
                }
            }

            ReplockStatusPill(
                label = pillLabel,
                accentColor = pillColor,
                pulsing = pulsing
            )
        }

        Text(
            text = "YOUR TIME.\nYOUR RULES.",
            style = MaterialTheme.typography.displayMedium,
            color = ReplockColors.TextPrimary
        )
    }
}

@Composable
private fun GuardStatusBanner(
    guardHealth: GuardHealth,
    pauseRemainingMs: Long,
    onOpenSettings: () -> Unit,
    onResumeGuard: () -> Unit
) {
    ReplockCard(
        highlightAccent = false,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = ReplockIcons.Shield,
                    contentDescription = null,
                    tint = ReplockColors.Warning,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val title = when (guardHealth) {
                        GuardHealth.EMERGENCY_PAUSED -> {
                            val mins = ((pauseRemainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
                            "Emergency pause active (${mins}m left)"
                        }
                        GuardHealth.DISABLED -> "App Guard is currently disabled"
                        else -> "Permissions needed to guard apps"
                    }
                    val subtitle = when (guardHealth) {
                        GuardHealth.EMERGENCY_PAUSED -> "Restricted apps are temporarily accessible."
                        GuardHealth.DISABLED -> "Re-enable blocking in Settings when ready."
                        else -> "Enable Accessibility or Usage Access in Settings."
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = ReplockColors.TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary
                    )
                }
            }

            Spacer(Modifier.width(10.dp))
            if (guardHealth == GuardHealth.EMERGENCY_PAUSED) {
                TextButton(onClick = onResumeGuard) {
                    Text(
                        text = "Resume",
                        style = MaterialTheme.typography.labelLarge,
                        color = ReplockColors.PrimaryAccent
                    )
                }
            } else {
                TextButton(onClick = onOpenSettings) {
                    Text(
                        text = "Setup",
                        style = MaterialTheme.typography.labelLarge,
                        color = ReplockColors.PrimaryAccent
                    )
                }
            }
        }
    }
}

@Composable
private fun PointsOverviewCard(
    availablePoints: Long,
    pointsEarnedToday: Long,
    dailyPointCap: Long,
    remainingDailyCapacity: Long,
    expiringSoonPoints: Long,
    nextExpiryEpochMs: Long?,
    progressRatio: Float
) {
    val pct = (progressRatio * 100f).roundToInt()
    val expiryFormatter = remember { DateTimeFormatter.ofPattern("MMM d · HH:mm") }
    val nextExpiryLabel = nextExpiryEpochMs?.let {
        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(expiryFormatter)
    }

    ReplockCard(highlightAccent = true) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "AVAILABLE BALANCE",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.PrimaryAccent
                )

                Text(
                    text = availablePoints.toString(),
                    style = ReplockTextStyles.HeroMetric,
                    color = ReplockColors.TextPrimary
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$pointsEarnedToday / $dailyPointCap pts today",
                        style = MaterialTheme.typography.bodyLarge,
                        color = ReplockColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (remainingDailyCapacity <= 0L) {
                            "Daily cap reached · resets at midnight"
                        } else {
                            "$remainingDailyCapacity pts remaining today"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (remainingDailyCapacity <= 0L) {
                            ReplockColors.Warning
                        } else {
                            ReplockColors.SecondaryAccent
                        }
                    )
                }
            }

            Spacer(Modifier.width(16.dp))

            ReplockProgressRing(
                progress = progressRatio,
                centerPrimaryText = "$pct%",
                centerSecondaryText = "DAILY CAP",
                ringSize = 114.dp,
                strokeWidth = 9.dp
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EconomySummaryBadge(
                label = "TODAY'S POINTS",
                value = "+$pointsEarnedToday",
                valueColor = ReplockColors.PrimaryAccent,
                modifier = Modifier.weight(1f)
            )
            EconomySummaryBadge(
                label = "REMAINING",
                value = "$remainingDailyCapacity pts",
                valueColor = if (remainingDailyCapacity > 0L) ReplockColors.SecondaryAccent else ReplockColors.Warning,
                modifier = Modifier.weight(1f)
            )
            EconomySummaryBadge(
                label = "EXPIRING 24H",
                value = "$expiringSoonPoints pts",
                valueColor = if (expiringSoonPoints > 0L) ReplockColors.Warning else ReplockColors.TextSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        if (expiringSoonPoints > 0L && nextExpiryLabel != null) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ReplockColors.Warning.copy(alpha = 0.12f))
                    .border(1.dp, ReplockColors.Warning.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = ReplockIcons.Warning,
                    contentDescription = null,
                    tint = ReplockColors.Warning,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "$expiringSoonPoints pts expiring soon · next at $nextExpiryLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.Warning,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EconomySummaryBadge(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScreenTimeCard(
    availableMinutes: Int,
    totalEarnedMinutes: Int,
    unlockBalanceMinutes: Int,
    availablePoints: Long,
    pointsPerMinute: Long,
    onExchangeFiveMin: () -> Unit
) {
    val fiveMinCost = pointsPerMinute * 5L
    val canExchange5Min = availablePoints >= fiveMinCost

    ReplockCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SCREEN-TIME WALLET",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary
            )
            Text(
                text = "$pointsPerMinute PTS = 1 MIN",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.SecondaryAccent
            )
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ScreenTimeMetricCell(
                label = "AVAILABLE",
                value = "${availableMinutes}m",
                highlight = true,
                modifier = Modifier.weight(1f)
            )
            ScreenTimeMetricCell(
                label = "TOTAL EARNED",
                value = "${totalEarnedMinutes}m",
                highlight = false,
                modifier = Modifier.weight(1f)
            )
            ScreenTimeMetricCell(
                label = "UNLOCK BAL.",
                value = "${unlockBalanceMinutes}m",
                highlight = false,
                modifier = Modifier.weight(1f)
            )
        }

        if (canExchange5Min) {
            Spacer(Modifier.height(14.dp))
            ReplockSecondaryButton(
                text = "Exchange $fiveMinCost pts -> +5 min",
                onClick = onExchangeFiveMin,
                accentTint = ReplockColors.PrimaryAccent,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ScreenTimeMetricCell(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = ReplockTextStyles.MonoBadge,
            color = ReplockColors.TextSecondary,
            maxLines = 1
        )
        Text(
            text = value,
            style = ReplockTextStyles.CardMetric,
            color = if (highlight) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary
        )
    }
}

@Composable
private fun LockedAppsSection(
    selectedApps: List<SelectedAppEntity>,
    activeSessions: Map<String, UnlockSessionEntity>,
    nowMs: Long,
    onManageApps: () -> Unit
) {
    ReplockCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "LOCKED APPLICATIONS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Text(
                    text = if (selectedApps.isEmpty()) {
                        "No apps restricted"
                    } else {
                        "${selectedApps.size} app${if (selectedApps.size == 1) "" else "s"} guarded"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary
                )
            }

            TextButton(onClick = onManageApps) {
                Text(
                    text = if (selectedApps.isEmpty()) "Add Apps" else "Edit",
                    style = MaterialTheme.typography.labelLarge,
                    color = ReplockColors.PrimaryAccent
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        if (selectedApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ReplockColors.CardElevated)
                    .border(1.dp, ReplockColors.Border, RoundedCornerShape(16.dp))
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Pick the social, video, or gaming apps that pull you off track. REPLOCK will lock them until you earn time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary
                    )
                    ReplockPrimaryButton(
                        text = "Select Applications",
                        icon = ReplockIcons.AppsGrid,
                        onClick = onManageApps,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(selectedApps, key = { it.packageName }) { app ->
                    val session = activeSessions[app.packageName]
                    LockedAppChipCard(
                        app = app,
                        session = session,
                        nowMs = nowMs
                    )
                }
            }
        }
    }
}

@Composable
private fun LockedAppChipCard(
    app: SelectedAppEntity,
    session: UnlockSessionEntity?,
    nowMs: Long
) {
    val isUnlocked = session != null && session.expiresAtEpochMs > nowMs
    val remainingSec = if (isUnlocked) ((session!!.expiresAtEpochMs - nowMs) / 1000L).coerceAtLeast(0L) else 0L
    val badgeText = if (isUnlocked) {
        val m = remainingSec / 60L
        val s = remainingSec % 60L
        "${m}m ${s.toString().padStart(2, '0')}s"
    } else {
        "LOCKED"
    }

    Column(
        modifier = Modifier
            .width(108.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ReplockColors.CardElevated)
            .border(
                1.dp,
                if (isUnlocked) ReplockColors.SecondaryAccent.copy(alpha = 0.45f) else ReplockColors.Border,
                RoundedCornerShape(16.dp)
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppIconBadge(
            packageName = app.packageName,
            appName = app.appName,
            size = 44.dp
        )
        Text(
            text = app.appName,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = badgeText,
            style = ReplockTextStyles.MonoBadge,
            color = if (isUnlocked) ReplockColors.SecondaryAccent else ReplockColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickActionsSection(
    onSelectApps: () -> Unit,
    onOpenWorkout: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLedger: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "QUICK ACTIONS",
                style = ReplockTextStyles.MonoBadge,
                color = ReplockColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            TextButton(
                onClick = onOpenLedger,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    text = "Daily Ledger",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.SecondaryAccent
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                title = "Apps",
                subtitle = "Restrict",
                icon = ReplockIcons.AppsGrid,
                highlight = false,
                onClick = onSelectApps,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                title = "Workout",
                subtitle = "AI Reps",
                icon = ReplockIcons.ActivityPulse,
                highlight = true,
                onClick = onOpenWorkout,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                title = "Stats",
                subtitle = "Insights",
                icon = ReplockIcons.Clock,
                highlight = false,
                onClick = onOpenStats,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    highlight: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ReplockCard(
        modifier = modifier,
        highlightAccent = highlight,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (highlight) ReplockColors.PrimaryAccent else ReplockColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = ReplockColors.TextPrimary
        )
        Text(
            text = subtitle.uppercase(),
            style = ReplockTextStyles.MonoBadge,
            color = if (highlight) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary
        )
    }
}

@Composable
private fun CommitmentCard(
    completedDays: Int,
    targetDays: Int,
    status: CommitmentStatus,
    onOpenCommitment: () -> Unit
) {
    val safeTarget = targetDays.coerceAtLeast(1)
    val statusColor = when (status) {
        CommitmentStatus.ACTIVE -> ReplockColors.SecondaryAccent
        CommitmentStatus.COMPLETED -> ReplockColors.PrimaryAccent
        CommitmentStatus.PAUSED -> ReplockColors.Warning
        CommitmentStatus.EXITED -> ReplockColors.Warning
        CommitmentStatus.NOT_STARTED -> ReplockColors.TextSecondary
    }

    ReplockCard(onClick = onOpenCommitment) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "30-DAY COMMITMENT",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Text(
                    text = "Day $completedDays of $safeTarget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ReplockColors.TextPrimary
                )
            }
            ReplockStatusPill(
                label = status.label,
                accentColor = statusColor
            )
        }

        Spacer(Modifier.height(14.dp))

        // 30-day dot matrix (3 rows x 10 dots)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in 0 until 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (col in 0 until 10) {
                        val dayIdx = row * 10 + col
                        val done = dayIdx < completedDays
                        val current = dayIdx == completedDays && status == CommitmentStatus.ACTIVE
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        done -> ReplockColors.SecondaryAccent
                                        current -> ReplockColors.PrimaryAccent.copy(alpha = 0.25f)
                                        else -> ReplockColors.CardElevated
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        done -> ReplockColors.SecondaryAccent
                                        current -> ReplockColors.PrimaryAccent
                                        else -> ReplockColors.Border
                                    },
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (status == CommitmentStatus.NOT_STARTED || status == CommitmentStatus.EXITED) {
            ReplockPrimaryButton(
                text = "Start 30-Day Commitment",
                icon = ReplockIcons.Bolt,
                onClick = onOpenCommitment,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (status == CommitmentStatus.COMPLETED) {
            ReplockPrimaryButton(
                text = "Review & Choose Next Step",
                icon = ReplockIcons.Bolt,
                onClick = onOpenCommitment,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            ReplockSecondaryButton(
                text = "Open Commitment Dashboard",
                accentTint = ReplockColors.SecondaryAccent,
                onClick = onOpenCommitment,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
