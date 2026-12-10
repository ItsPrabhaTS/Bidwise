package com.prabh.ipotracker.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.domain.repository.ThemeMode
import com.prabh.ipotracker.ui.components.HairlineDivider
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.statusBars),
    ) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = { Text("Settings") },
        )

        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.screenHorizontal)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // --- Appearance ---
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(title = "Appearance")

                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size,
                                ),
                            ) {
                                Text(
                                    when (mode) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    },
                                )
                            }
                        }
                    }

                    HairlineDivider(Modifier.padding(vertical = Spacing.md))

                    SettingSwitch(
                        title = "Dynamic colour",
                        // Explains what stays fixed, so nobody expects gains to turn purple.
                        subtitle = if (state.supportsDynamicColor) {
                            "Match the app's accent to your wallpaper. Gain and loss " +
                                "colours stay fixed."
                        } else {
                            "Requires Android 12 or newer"
                        },
                        checked = settings.useDynamicColor,
                        enabled = state.supportsDynamicColor,
                        onCheckedChange = viewModel::setDynamicColor,
                    )
                }
            }

            // --- Data ---
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(
                        title = "Data & sync",
                        subtitle = "All data is fetched by this device and stored on it. " +
                            "There is no account and no server.",
                    )

                    SettingSwitch(
                        title = "Background refresh",
                        subtitle = "Refresh IPO data periodically so reminders stay accurate",
                        checked = settings.autoSyncEnabled,
                        onCheckedChange = viewModel::setAutoSync,
                    )
                    SettingSwitch(
                        title = "Wi-Fi only",
                        subtitle = "Skip background refresh on mobile data",
                        checked = settings.syncOnWifiOnly,
                        enabled = settings.autoSyncEnabled,
                        onCheckedChange = viewModel::setWifiOnly,
                    )
                    SettingSwitch(
                        title = "Show SME issues",
                        subtitle = "SME IPOs have larger lot sizes and thinner liquidity",
                        checked = settings.showSmeIssues,
                        onCheckedChange = viewModel::setShowSme,
                    )
                }
            }

            // --- Notifications ---
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(
                        title = "Reminders",
                        subtitle = "Generated on this device for watchlisted IPOs. " +
                            "No push service is involved.",
                    )

                    SettingSwitch(
                        title = "Enable reminders",
                        subtitle = if (state.hasNotificationPermission) null
                        else "Notification permission is currently denied",
                        checked = settings.notificationsEnabled,
                        onCheckedChange = viewModel::setNotificationsEnabled,
                    )

                    if (settings.notificationsEnabled) {
                        HairlineDivider(Modifier.padding(vertical = Spacing.sm))
                        SettingSwitch(
                            title = "Issue opens",
                            checked = settings.notifyOpen,
                            onCheckedChange = viewModel::setNotifyOpen,
                        )
                        SettingSwitch(
                            title = "Last day to apply",
                            checked = settings.notifyClose,
                            onCheckedChange = viewModel::setNotifyClose,
                        )
                        SettingSwitch(
                            title = "Allotment day",
                            checked = settings.notifyAllotment,
                            onCheckedChange = viewModel::setNotifyAllotment,
                        )
                        SettingSwitch(
                            title = "Listing day",
                            checked = settings.notifyListing,
                            onCheckedChange = viewModel::setNotifyListing,
                        )
                    }
                }
            }

            // --- Sources ---
            SurfaceCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SectionHeader(title = "Data sources")
                    SourceRow("IPO data, subscription, filings", "NSE India public feed", true)
                    SourceRow("Company news", state.newsProviderName, true)
                    SourceRow(
                        "Grey market premium",
                        if (state.isGmpConfigured) state.gmpProviderName else "Not configured",
                        state.isGmpConfigured,
                    )
                    SourceRow(
                        "Financial statements",
                        if (state.isFinancialsConfigured) state.financialsProviderName
                        else "Not configured",
                        state.isFinancialsConfigured,
                    )

                    Text(
                        text = "GMP and fundamentals have no official public API. The app " +
                            "leaves them unavailable rather than estimating them. See the " +
                            "README to plug in a licensed provider.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.md),
                    )
                }
            }

            Column(Modifier.padding(bottom = Spacing.xxxl)) {
                Text(
                    text = "IPO Tracker ${state.versionName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Information only. Not investment advice.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun SourceRow(label: String, value: String, isActive: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (isActive) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
