package com.probob.ctrlphone.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.model.BlockingMethod
import com.probob.ctrlphone.domain.model.CommitmentStatus
import com.probob.ctrlphone.domain.model.GuardHealth
import com.probob.ctrlphone.ui.components.EmergencyRecoveryDialog
import com.probob.ctrlphone.ui.components.ReplockCard
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockPrimaryButton
import com.probob.ctrlphone.ui.components.ReplockSecondaryButton
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onPreviewLockScreen: () -> Unit,
    onOpenEconomySettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    var showEmergencyDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "PROFILE & GUARD",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.PrimaryAccent
                )
                Text(
                    text = "SYSTEM CONTROLS",
                    style = MaterialTheme.typography.headlineLarge,
                    color = ReplockColors.TextPrimary
                )
            }
        }

        // Master Blocking Control
        item {
            val statusColor = when (state.guardHealth) {
                GuardHealth.READY_ACCESSIBILITY,
                GuardHealth.READY_USAGE_FALLBACK -> ReplockColors.SecondaryAccent
                GuardHealth.EMERGENCY_PAUSED,
                GuardHealth.PERMISSIONS_MISSING -> ReplockColors.Warning
                GuardHealth.NO_APPS_SELECTED -> ReplockColors.TextSecondary
                GuardHealth.DISABLED -> ReplockColors.Danger
            }

            ReplockCard(highlightAccent = true) {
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
                            text = "App Blocking Guard",
                            style = MaterialTheme.typography.headlineMedium,
                            color = ReplockColors.TextPrimary
                        )
                        Text(
                            text = "${state.selectedAppsCount} app${if (state.selectedAppsCount == 1) "" else "s"} selected for restriction",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary
                        )
                    }

                    Switch(
                        checked = state.preferences.blockingEnabled,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.setBlockingEnabled(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ReplockColors.Background,
                            checkedTrackColor = ReplockColors.PrimaryAccent,
                            uncheckedThumbColor = ReplockColors.TextSecondary,
                            uncheckedTrackColor = ReplockColors.CardElevated
                        )
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ReplockStatusPill(
                        label = state.guardHealth.name.replace('_', ' '),
                        accentColor = statusColor,
                        pulsing = state.guardHealth == GuardHealth.READY_ACCESSIBILITY ||
                            state.guardHealth == GuardHealth.READY_USAGE_FALLBACK
                    )

                    if (state.isEmergencyPaused) {
                        TextButton(onClick = viewModel::clearEmergencyPause) {
                            Text(
                                text = "Resume Now",
                                color = ReplockColors.PrimaryAccent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Permissions Setup & Privacy Transparency
        item {
            ReplockCard {
                Text(
                    text = "ANDROID PERMISSIONS",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "REPLOCK only requests permissions strictly needed to detect restricted app launches. You grant and revoke them directly in Android Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )

                Spacer(Modifier.height(14.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PermissionRowCard(
                        title = "Accessibility Guard (Primary)",
                        purpose = "Detects foreground app package names immediately with zero polling. Never reads screen text, passwords, or keystrokes.",
                        granted = state.permissions.accessibilityEnabled,
                        onConfigure = {
                            runCatching { context.startActivity(viewModel.openAccessibilitySettings()) }
                        }
                    )

                    PermissionRowCard(
                        title = "Usage Access (Fallback)",
                        purpose = "Used only if Accessibility is turned off to check foreground app transitions while the screen is awake.",
                        granted = state.permissions.usageStatsGranted,
                        onConfigure = {
                            runCatching { context.startActivity(viewModel.openUsageAccessSettings()) }
                        }
                    )

                    PermissionRowCard(
                        title = "Display Over Other Apps",
                        purpose = "Helps launch the REPLOCK lock screen reliably in Usage Access fallback mode on Android 10+.",
                        granted = state.permissions.overlayGranted,
                        onConfigure = {
                            runCatching { context.startActivity(viewModel.openOverlaySettings()) }
                        }
                    )

                    PermissionRowCard(
                        title = "Notifications",
                        purpose = "Shows persistent guard status and live unlock session timers.",
                        granted = state.permissions.notificationsGranted,
                        onConfigure = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !state.permissions.notificationsGranted
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                runCatching { context.startActivity(viewModel.openNotificationSettings()) }
                            }
                        }
                    )
                }
            }
        }

        // Blocking Mode Preference
        item {
            ReplockCard {
                Text(
                    text = "DETECTION STRATEGY",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BlockingMethod.entries.forEach { method ->
                        val selected = state.preferences.preferredBlockingMethod == method
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) ReplockColors.PrimaryAccent.copy(alpha = 0.08f)
                                    else ReplockColors.CardElevated
                                )
                                .border(
                                    1.dp,
                                    if (selected) ReplockColors.PrimaryAccent.copy(alpha = 0.5f) else ReplockColors.Border,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.setBlockingMethod(method)
                                }
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = method.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ReplockColors.TextPrimary
                                )
                                Text(
                                    text = method.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ReplockColors.TextSecondary
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = ReplockIcons.Check,
                                    contentDescription = "Selected",
                                    tint = ReplockColors.PrimaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Economy & Commitment Info
        item {
            ReplockCard {
                Text(
                    text = "ECONOMY & COMMITMENT",
                    style = ReplockTextStyles.MonoBadge,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(12.dp))

                val expiryLabel = if (state.economySettings.pointExpiryDays == 0) {
                    "Never expire"
                } else {
                    "${state.economySettings.pointExpiryDays} local days"
                }
                EconomySpecRow("Exchange Rate", "${state.economySettings.pointsPerMinute} pts = 1 minute")
                EconomySpecRow("Daily Point Cap", "${state.economySettings.dailyPointCap} pts / day")
                EconomySpecRow("Point Expiry", expiryLabel)
                EconomySpecRow(
                    "30-Day Challenge",
                    "${state.commitment.completedDays}/${state.commitment.targetDays} days · ${state.commitment.status.label}"
                )

                Spacer(Modifier.height(12.dp))

                ReplockPrimaryButton(
                    text = "Configure Economy Rules",
                    icon = ReplockIcons.Sliders,
                    onClick = onOpenEconomySettings,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.commitment.status == CommitmentStatus.NOT_STARTED) {
                        ReplockSecondaryButton(
                            text = "Start 30-Day Challenge",
                            accentTint = ReplockColors.PrimaryAccent,
                            onClick = viewModel::startCommitment,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        ReplockSecondaryButton(
                            text = "Reset Challenge",
                            onClick = viewModel::resetCommitment,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ReplockSecondaryButton(
                        text = "Preview Lock",
                        onClick = onPreviewLockScreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Emergency Recovery & Android Platform Limitations
        item {
            ReplockCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ReplockIcons.Warning,
                        contentDescription = null,
                        tint = ReplockColors.Warning,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "EMERGENCY RECOVERY & PLATFORM LIMITS",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.Warning
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "If blocking ever interferes with an urgent call or task, use Emergency Recovery to pause or disable protection immediately. Standard Android apps respect user control and can also be disabled in System Settings or uninstalled.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ReplockColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))
                ReplockSecondaryButton(
                    text = "Open Emergency Recovery",
                    icon = ReplockIcons.Shield,
                    accentTint = ReplockColors.Warning,
                    onClick = { showEmergencyDialog = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showEmergencyDialog) {
        EmergencyRecoveryDialog(
            onPauseBlocking = {
                showEmergencyDialog = false
                viewModel.activateEmergencyPause()
            },
            onDisableBlocking = {
                showEmergencyDialog = false
                viewModel.setBlockingEnabled(false)
            },
            onDismiss = { showEmergencyDialog = false }
        )
    }
}

@Composable
private fun PermissionRowCard(
    title: String,
    purpose: String,
    granted: Boolean,
    onConfigure: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ReplockColors.CardElevated)
            .border(1.dp, ReplockColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = ReplockColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            ReplockStatusPill(
                label = if (granted) "GRANTED" else "OFF",
                accentColor = if (granted) ReplockColors.SecondaryAccent else ReplockColors.TextSecondary
            )
        }
        Text(
            text = purpose,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary
        )
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            TextButton(
                onClick = onConfigure,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (granted) "Review in Settings" else "Enable in Settings",
                    style = MaterialTheme.typography.labelLarge,
                    color = ReplockColors.PrimaryAccent
                )
            }
        }
    }
}

@Composable
private fun EconomySpecRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = ReplockColors.TextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = ReplockColors.TextPrimary
        )
    }
}
