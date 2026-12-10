package com.prabh.ipotracker.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.core.AppConfig
import com.prabh.ipotracker.domain.repository.ThemeMode
import com.prabh.ipotracker.ui.components.HairlineDivider
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.Sizes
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
                .navigationBarsPadding()
                // Keeps the API key field above the keyboard.
                .imePadding(),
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

            // --- GMP ---
            SurfaceCard {
                Column(
                    modifier = Modifier.padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SectionHeader(
                        title = "Grey market premium",
                        subtitle = "Now from ${state.gmpProviderName}",
                    )
                    IpoGuruKeyEditor(
                        savedKey = settings.ipoGuruApiKey,
                        hasBundledKey = state.hasBundledGmpKey,
                        onSave = viewModel::setIpoGuruApiKey,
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
                        text = "GMP is an unofficial grey-market figure, not an exchange " +
                            "price. Fundamentals have no public API, so the app leaves them " +
                            "unavailable rather than estimating them.",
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

/** Each user brings their own free IPO Guru key, so no install spends anyone else's quota. */
@Composable
private fun IpoGuruKeyEditor(
    savedKey: String,
    hasBundledKey: Boolean,
    onSave: (String) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val focusManager = LocalFocusManager.current
    // Keyed on the saved value, so the field fills in once settings load and after a save.
    var draft by rememberSaveable(savedKey) { mutableStateOf(savedKey) }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val canSave = draft.isNotBlank() && draft.trim() != savedKey

    fun save() {
        if (canSave) onSave(draft)
        focusManager.clearFocus()
    }

    Text(
        text = when {
            savedKey.isNotBlank() -> "Using your IPO Guru key: GMP for every open and upcoming issue."
            hasBundledKey -> "Using the key built into this copy of the app. Paste your own to replace it."
            else -> "Paste a free IPO Guru API key to see GMP for every open and upcoming " +
                "issue. Without one, the app shows gmptoday.in's free sample, which covers " +
                "only a few issues."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    TextButton(
        onClick = { uriHandler.openUri(AppConfig.IpoGuru.KEY_URL) },
        contentPadding = PaddingValues(0.dp),
    ) {
        Text("Get a free key from IPO Guru")
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier
                .padding(start = Spacing.xs)
                .size(Sizes.iconSm),
        )
    }

    OutlinedTextField(
        value = draft,
        onValueChange = { draft = it },
        label = { Text("IPO Guru API key") },
        singleLine = true,
        visualTransformation = if (revealed) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { save() }),
        trailingIcon = {
            IconButton(onClick = { revealed = !revealed }) {
                Icon(
                    imageVector = if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (revealed) "Hide key" else "Show key",
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { save() }, enabled = canSave) { Text("Save key") }
        if (savedKey.isNotBlank()) {
            TextButton(
                onClick = {
                    draft = ""
                    onSave("")
                },
            ) { Text("Remove") }
        }
    }

    Text(
        text = "The key is stored only on this phone. IPO Guru's free plan allows 10 requests " +
            "a day; the app makes at most 8.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
