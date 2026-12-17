package com.probob.ctrlphone.ui.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.probob.ctrlphone.domain.model.InstalledAppInfo
import com.probob.ctrlphone.ui.components.AppIconBadge
import com.probob.ctrlphone.ui.components.ReplockIcons
import com.probob.ctrlphone.ui.components.ReplockStatusPill
import com.probob.ctrlphone.ui.theme.ReplockColors
import com.probob.ctrlphone.ui.theme.ReplockTextStyles

@Composable
fun AppSelectionScreen(
    viewModel: AppSelectionViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReplockColors.Background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "APP GUARD",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.PrimaryAccent
                    )
                    Text(
                        text = "SELECT RESTRICTED APPS",
                        style = MaterialTheme.typography.headlineLarge,
                        color = ReplockColors.TextPrimary
                    )
                }

                ReplockStatusPill(
                    label = "${state.selectedCount} SELECTED",
                    accentColor = if (state.selectedCount > 0) ReplockColors.PrimaryAccent else ReplockColors.TextSecondary
                )
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = {
                    Text(
                        text = "Search ${state.totalInstalledCount} installed apps...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ReplockColors.TextSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = ReplockIcons.Search,
                        contentDescription = "Search",
                        tint = ReplockColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(
                                imageVector = ReplockIcons.Close,
                                contentDescription = "Clear search",
                                tint = ReplockColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ReplockColors.CardBackground,
                    unfocusedContainerColor = ReplockColors.CardBackground,
                    focusedBorderColor = ReplockColors.PrimaryAccent,
                    unfocusedBorderColor = ReplockColors.Border,
                    focusedTextColor = ReplockColors.TextPrimary,
                    unfocusedTextColor = ReplockColors.TextPrimary,
                    cursorColor = ReplockColors.PrimaryAccent
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (state.showSavedPill) {
                        "Changes saved automatically"
                    } else {
                        "REPLOCK itself is excluded from selection"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.showSavedPill) ReplockColors.SecondaryAccent else ReplockColors.TextSecondary
                )

                if (state.selectedCount > 0) {
                    TextButton(
                        onClick = viewModel::clearAllSelections,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Clear all",
                            style = MaterialTheme.typography.labelLarge,
                            color = ReplockColors.TextSecondary
                        )
                    }
                }
            }
        }

        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = ReplockColors.PrimaryAccent,
                        strokeWidth = 3.dp
                    )
                }
            }

            state.filteredApps.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No matching apps found",
                            style = MaterialTheme.typography.titleMedium,
                            color = ReplockColors.TextPrimary
                        )
                        Text(
                            text = "Try a different search keyword or clear your filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ReplockColors.TextSecondary
                        )
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = state.filteredApps,
                        key = { it.packageName }
                    ) { app ->
                        SelectableAppRow(
                            app = app,
                            onToggle = { viewModel.toggleApp(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectableAppRow(
    app: InstalledAppInfo,
    onToggle: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (app.isSelected) {
        ReplockColors.PrimaryAccent.copy(alpha = 0.5f)
    } else {
        ReplockColors.Border
    }
    val containerColor = if (app.isSelected) {
        ReplockColors.PrimaryAccent.copy(alpha = 0.07f)
    } else {
        ReplockColors.CardBackground
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(containerColor)
            .border(1.dp, borderColor, shape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggle()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AppIconBadge(
            packageName = app.packageName,
            appName = app.appName,
            size = 44.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleMedium,
                    color = ReplockColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (app.isSystemApp) {
                    Text(
                        text = "BUILT-IN",
                        style = ReplockTextStyles.MonoBadge,
                        color = ReplockColors.TextSecondary
                    )
                }
            }
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.bodyMedium,
                color = ReplockColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (app.isSelected) ReplockColors.PrimaryAccent else ReplockColors.CardElevated)
                .border(
                    width = 1.5.dp,
                    color = if (app.isSelected) ReplockColors.PrimaryAccent else ReplockColors.Border,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (app.isSelected) {
                Icon(
                    imageVector = ReplockIcons.Check,
                    contentDescription = "Selected",
                    tint = ReplockColors.Background,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
