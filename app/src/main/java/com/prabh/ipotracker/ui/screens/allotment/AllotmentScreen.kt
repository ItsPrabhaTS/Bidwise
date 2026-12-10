package com.prabh.ipotracker.ui.screens.allotment

import android.content.ClipData
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prabh.ipotracker.core.result.AppError
import com.prabh.ipotracker.core.util.DateUtils
import com.prabh.ipotracker.core.util.Formatters
import com.prabh.ipotracker.domain.model.AllotmentLookup
import com.prabh.ipotracker.domain.model.AllotmentResult
import com.prabh.ipotracker.domain.model.Ipo
import com.prabh.ipotracker.domain.model.IpoStatus
import com.prabh.ipotracker.domain.model.IpoTimeline
import com.prabh.ipotracker.domain.model.PanNumber
import com.prabh.ipotracker.domain.model.Registrar
import com.prabh.ipotracker.domain.model.SavedPan
import com.prabh.ipotracker.domain.model.TimelineStage
import com.prabh.ipotracker.ui.components.EmptyState
import com.prabh.ipotracker.ui.components.MetricTile
import com.prabh.ipotracker.ui.components.ProgressRing
import com.prabh.ipotracker.ui.components.RecessedWell
import com.prabh.ipotracker.ui.components.SectionHeader
import com.prabh.ipotracker.ui.components.StatusPill
import com.prabh.ipotracker.ui.components.SurfaceCard
import com.prabh.ipotracker.ui.theme.AppTheme
import com.prabh.ipotracker.ui.theme.Sizes
import com.prabh.ipotracker.ui.theme.Spacing
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

/** Allotment status for every saved PAN, for one issue. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllotmentScreen(
    preselectedSymbol: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AllotmentViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val copyPan = rememberPanCopier()

    var editing by remember { mutableStateOf<PanEditorTarget?>(null) }
    var removing by remember { mutableStateOf<SavedPan?>(null) }

    LaunchedEffect(preselectedSymbol) {
        preselectedSymbol?.let(viewModel::selectIpo)
    }

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            },
            title = { Text("Allotment status") },
        )

        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // A background run: the registrar's page loads at full size so it lays out as in a
            // browser, but invisible and underneath the list, which takes every touch.
            state.pageSession?.takeIf { !it.visible }?.let { page ->
                BackgroundRegistrarPage(
                    session = page,
                    onEvent = viewModel::onPageEvent,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0f),
                )
            }

            LazyColumn(
                modifier = Modifier
                    .widthIn(max = Sizes.maxContentWidth)
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = Spacing.screenHorizontal,
                    end = Spacing.screenHorizontal,
                    bottom = Spacing.xxl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                item(key = "picker") {
                    IssuePicker(
                        ipos = state.ipos,
                        selected = state.selected,
                        onSelect = viewModel::selectIpo,
                    )
                }

                val selected = state.selected
                if (selected != null) {
                    item(key = "lookup") {
                        LookupCard(
                            ipo = selected,
                            state = state,
                            onCheckAgain = viewModel::checkAgain,
                            onStartPageChecks = viewModel::startPageChecks,
                            onOpenPortal = { uriHandler.openUri(it) },
                        )
                    }
                }

                item(key = "pans-header") {
                    SectionHeader(
                        title = "Your PANs",
                        subtitle = "Stored only on this device",
                        modifier = Modifier.padding(top = Spacing.sm),
                        trailing = {
                            TextButton(onClick = { editing = PanEditorTarget.New }) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(Sizes.iconMd),
                                )
                                Text("Add", modifier = Modifier.padding(start = Spacing.xs))
                            }
                        },
                    )
                }

                if (state.pans.isEmpty()) {
                    item(key = "pans-empty") {
                        EmptyState(
                            icon = Icons.Rounded.Badge,
                            title = "No PANs saved",
                            message = "Add the PANs you applied with — yours and your family's — " +
                                "and check them all against an issue in one go.",
                        )
                    }
                }

                // Rows show a status when the app can check the issue; otherwise they are there to
                // be copied into the registrar's page.
                val tracked = state.tracksPans
                // Opening a registrar's page for one PAN waits until a background run has finished.
                val canOpenPage = state.inAppLookup != null && state.pageSession == null
                val captchaPage = state.inAppLookup?.page?.needsCaptcha == true
                items(state.pans, key = { it.pan }) { saved ->
                    PanRow(
                        saved = saved,
                        check = if (tracked) state.checks[saved.pan] else null,
                        showCopyAction = selected != null && !tracked,
                        lotSize = selected?.lotSize,
                        registrarName = state.automaticIssue?.registrar?.displayName
                            ?: state.inAppLookup?.registrar?.displayName,
                        onRetry = { viewModel.retry(saved.pan) },
                        // Unchecked rows get a "Check" button only where the user types a CAPTCHA;
                        // elsewhere every PAN is checked automatically.
                        onCheck = if (canOpenPage) { { viewModel.checkOnPage(saved.pan) } } else null,
                        offerCheck = captchaPage,
                        onCopy = { copyPan(saved.pan) },
                        onRename = { editing = PanEditorTarget.Rename(saved) },
                        onRemove = { removing = saved },
                    )
                }

                item(key = "privacy") {
                    Text(
                        text = "A PAN is sent only to the registrar of the issue you check, " +
                            "the same way its own status page would send it. It is never " +
                            "included in cloud backups.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.sm),
                    )
                }
            }
        }
    }

    state.pageSession?.takeIf { it.visible }?.let { page ->
        RegistrarPageDialog(
            session = page,
            onEvent = viewModel::onPageEvent,
            onNext = viewModel::nextPan,
            onClose = viewModel::closePage,
        )
    }

    editing?.let { target ->
        PanEditorDialog(
            target = target,
            savedPans = state.pans,
            onSave = viewModel::savePan,
            onDismiss = { editing = null },
        )
    }

    removing?.let { saved ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${saved.displayName}?") },
            text = { Text("${saved.masked} will be deleted from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removePan(saved.pan)
                        removing = null
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { removing = null }) { Text("Cancel") }
            },
        )
    }
}

// --- Issue picker -------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IssuePicker(
    ipos: List<Ipo>,
    selected: Ipo?,
    onSelect: (String) -> Unit,
) {
    if (ipos.isEmpty()) {
        SurfaceCard(modifier = Modifier.fillMaxWidth(), contentPadding = true) {
            Text(
                text = "No issue has closed in the last 30 days. Issues appear here once " +
                    "bidding ends — refresh the IPO list if one is missing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    var open by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
            OutlinedTextField(
                value = selected?.companyName ?: "Select an IPO",
                onValueChange = {},
                readOnly = true,
                label = { Text("IPO") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                ipos.forEach { ipo ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = ipo.companyName,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Closed ${DateUtils.format(ipo.closeDate)} · ${ipo.status.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            onSelect(ipo.symbol)
                            open = false
                        },
                    )
                }
            }
        }
        if (selected == null) {
            Text(
                text = "Pick an issue and every saved PAN is checked against it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// --- Lookup / summary -----------------------------------------------------------------

@Composable
private fun LookupCard(
    ipo: Ipo,
    state: AllotmentUiState,
    onCheckAgain: () -> Unit,
    onStartPageChecks: () -> Unit,
    onOpenPortal: (String) -> Unit,
) {
    val registrarHint = Registrar.identify(ipo.registrarName)

    when (val lookup = state.lookup) {
        LookupState.Idle, LookupState.Resolving -> SurfaceCard(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(Spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(Sizes.iconMd), strokeWidth = 2.dp)
                Text(
                    text = "Finding this issue on the registrar's status page…",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        is LookupState.Failed -> if (lookup.fromExchange) {
            NoticeCard(
                title = "Couldn't load this issue from NSE",
                message = "The app reads which registrar handles an issue from NSE's issue " +
                    "page, and that failed: ${lookup.error.exchangeMessage()}",
                primaryLabel = "Try again",
                onPrimary = onCheckAgain,
            )
        } else {
            NoticeCard(
                title = "Couldn't reach the registrar",
                message = lookup.error.registrarMessage(registrarHint?.displayName ?: "The registrar"),
                primaryLabel = "Try again",
                onPrimary = onCheckAgain,
                secondaryLabel = registrarHint?.let { "Open ${it.displayName}" },
                onSecondary = registrarHint?.let { registrar -> { onOpenPortal(registrar.portalUrl) } },
            )
        }

        is LookupState.Ready -> when (val resolved = lookup.lookup) {
            is AllotmentLookup.Automatic -> SummaryCard(
                ipo = ipo,
                state = state,
                registrarName = resolved.issue.registrar.displayName,
                subtitle = "Listed as ${resolved.issue.name}",
                onCheckAgain = onCheckAgain,
            )

            is AllotmentLookup.InApp -> if (resolved.page.needsCaptcha) {
                PageCheckCard(
                    ipo = ipo,
                    state = state,
                    lookup = resolved,
                    onStart = onStartPageChecks,
                    onOpenPortal = onOpenPortal,
                )
            } else {
                // Checked on the registrar's page out of sight; it reads like a direct check.
                SummaryCard(
                    ipo = ipo,
                    state = state,
                    registrarName = resolved.registrar.displayName,
                    subtitle = state.listedAs?.let { "Listed as $it" }
                        ?: "Checked on ${resolved.registrar.displayName}'s page",
                    onCheckAgain = onCheckAgain,
                )
            }

            is AllotmentLookup.NotYetPublished -> NoticeCard(
                title = if (allotmentLongPast(ipo)) "No longer listed" else "Allotment not out yet",
                message = notYetPublishedMessage(ipo, resolved.registrar),
                primaryLabel = "Check again",
                onPrimary = onCheckAgain,
                secondaryLabel = "Open ${resolved.registrar.displayName}",
                onSecondary = { onOpenPortal(resolved.registrar.portalUrl) },
            )

            is AllotmentLookup.PortalOnly -> {
                val registrar = resolved.registrar
                // The exchange's own spelling, for a registrar the app has no entry for.
                val unknownName = ipo.registrarName?.trim()?.takeIf { it.isNotEmpty() }
                when {
                    registrar != null -> NoticeCard(
                        title = "Check on ${registrar.displayName}'s site",
                        message = "${registrar.displayName} only offers allotment status through " +
                            "its own page, which the app can't query for you. Copy each PAN " +
                            "below and paste it there.",
                        primaryLabel = "Open ${registrar.displayName}",
                        onPrimary = { onOpenPortal(registrar.portalUrl) },
                    )

                    unknownName != null -> NoticeCard(
                        title = "Check on the registrar's site",
                        message = "The registrar for this issue is $unknownName. The app doesn't " +
                            "know its status page yet, so it can't check for you. Find the page, " +
                            "then copy each PAN below and paste it there.",
                        primaryLabel = "Find its status page",
                        onPrimary = { onOpenPortal(registrarSearchUrl(unknownName)) },
                    )

                    else -> NoticeCard(
                        title = "Registrar not identified",
                        message = "The app couldn't find which registrar handles this issue, and " +
                            "none of the registrars it can query lists it. The exchange names " +
                            "the registrar on the issue's detail page, usually once bidding opens.",
                        primaryLabel = "Check again",
                        onPrimary = onCheckAgain,
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    ipo: Ipo,
    state: AllotmentUiState,
    registrarName: String,
    subtitle: String,
    onCheckAgain: () -> Unit,
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.lg)) {
            SectionHeader(
                title = registrarName,
                // Shown so a wrong name match is visible rather than silently trusted.
                subtitle = subtitle,
                trailing = {
                    TextButton(onClick = onCheckAgain, enabled = !state.isChecking) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.iconMd),
                        )
                        Text("Check again", modifier = Modifier.padding(start = Spacing.xs))
                    }
                },
            )

            val total = state.pans.size
            if (state.isChecking && total > 0) {
                LinearProgressIndicator(
                    progress = { state.checkedCount.toFloat() / total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = Spacing.md),
                )
            }

            if (state.checkedCount > 0) {
                ResultMetrics(ipo, state)
            } else if (total == 0) {
                Text(
                    text = "Add a PAN below and it is checked straight away.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** For registrars checked on their own page in the app, one PAN at a time. */
@Composable
private fun PageCheckCard(
    ipo: Ipo,
    state: AllotmentUiState,
    lookup: AllotmentLookup.InApp,
    onStart: () -> Unit,
    onOpenPortal: (String) -> Unit,
) {
    val name = lookup.registrar.displayName
    val pending = state.pans.count { state.checks[it.pan] !is PanCheck.Done }
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SectionHeader(title = name, subtitle = "Checked on $name's page, inside the app")
            Text(
                text = if (lookup.page.needsCaptcha) {
                    "For each PAN the app opens $name's page with this issue and the PAN filled in. " +
                        "You type the CAPTCHA and tap Submit, and the result is recorded below."
                } else {
                    "The app opens $name's page, fills in each PAN for you and records the result " +
                        "below. Nothing to type."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.checkedCount > 0) ResultMetrics(ipo, state)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(onClick = onStart, enabled = state.pans.isNotEmpty()) {
                    Text(
                        when {
                            state.pans.isEmpty() -> "Add a PAN first"
                            pending == 0 -> "Check all again"
                            pending < state.pans.size -> "Check remaining $pending"
                            else -> "Check all PANs"
                        },
                    )
                }
                TextButton(onClick = { onOpenPortal(lookup.registrar.portalUrl) }) {
                    Text("Open site", maxLines = 1)
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = Spacing.xs)
                            .size(Sizes.iconSm),
                    )
                }
            }
        }
    }
}

/** A ring for allotted-of-checked beside a tray with what the allotment is worth. */
@Composable
private fun ResultMetrics(ipo: Ipo, state: AllotmentUiState) {
    val allotted = state.allottedCount
    val checked = state.checkedCount
    val accent = if (allotted > 0) AppTheme.semantic.gain else MaterialTheme.colorScheme.primary

    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ProgressRing(
                progress = if (checked > 0) allotted.toFloat() / checked else 0f,
                color = accent,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = "Allotted $allotted of $checked"
                },
            ) {
                Text(
                    text = "$allotted/$checked",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (allotted > 0) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            Text(
                text = "Allotted",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }

        RecessedWell(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                MetricTile(
                    label = "Shares",
                    value = Formatters.shares(state.sharesAllotted),
                    modifier = Modifier.weight(1f),
                )
                val price = ipo.issuePrice ?: ipo.priceBand.upper
                MetricTile(
                    label = "At issue price",
                    value = price?.let { Formatters.rupees(it * state.sharesAllotted) } ?: "—",
                    modifier = Modifier.weight(1.2f),
                )
            }
        }
    }
}

@Composable
private fun NoticeCard(
    title: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = onPrimary) { Text(primaryLabel) }
                if (secondaryLabel != null && onSecondary != null) {
                    TextButton(onClick = onSecondary) {
                        Text(secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(start = Spacing.xs)
                                .size(Sizes.iconSm),
                        )
                    }
                }
            }
        }
    }
}

// --- PAN rows -------------------------------------------------------------------------

@Composable
private fun PanRow(
    saved: SavedPan,
    check: PanCheck?,
    showCopyAction: Boolean,
    lotSize: Int?,
    registrarName: String?,
    onRetry: () -> Unit,
    onCheck: (() -> Unit)?,
    offerCheck: Boolean,
    onCopy: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    SurfaceCard(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(start = Spacing.lg, top = Spacing.md, bottom = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Text(
                    text = saved.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The masked PAN is already the title when the PAN has no name.
                val identity = listOfNotNull(
                    saved.masked.takeIf { saved.label.isNotBlank() },
                    applicantOf(check),
                ).joinToString(" · ")
                if (identity.isNotEmpty()) {
                    Text(
                        text = identity,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                detailOf(check, lotSize, registrarName)?.let { (text, isError) ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isError) AppTheme.semantic.loss
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            CheckStatus(check = check, onRetry = onRetry, onCheck = onCheck, offerCheck = offerCheck)

            if (showCopyAction) {
                IconButton(onClick = onCopy) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy PAN")
                }
            }

            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "More options for ${saved.displayName}",
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Copy PAN") },
                        onClick = {
                            menuOpen = false
                            onCopy()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        onClick = {
                            menuOpen = false
                            onRename()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove") },
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
    }
}

/** Every status pairs its colour with an icon and words; colour alone is never the signal. */
@Composable
private fun CheckStatus(
    check: PanCheck?,
    onRetry: () -> Unit,
    onCheck: (() -> Unit)?,
    offerCheck: Boolean,
) {
    val semantic = AppTheme.semantic
    val scheme = MaterialTheme.colorScheme

    // Where the user types a CAPTCHA, an unchecked PAN can be checked on its own.
    if (check == null && offerCheck && onCheck != null) {
        TextButton(onClick = onCheck) { Text("Check", style = MaterialTheme.typography.labelMedium) }
        return
    }

    when (check) {
        null -> Unit

        PanCheck.Queued -> Text(
            text = "Waiting",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )

        is PanCheck.Checking -> Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(Sizes.iconSm), strokeWidth = 2.dp)
            Text(
                text = if (check.retrying) "Retrying" else "Checking",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }

        is PanCheck.Failed -> TextButton(onClick = onRetry) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                tint = semantic.loss,
                modifier = Modifier.size(Sizes.iconSm),
            )
            Text(
                text = "Retry",
                style = MaterialTheme.typography.labelMedium,
                color = semantic.loss,
                modifier = Modifier.padding(start = Spacing.xs),
            )
        }

        // Opens the registrar's page for this PAN, once the rest have been checked.
        is PanCheck.NeedsYou -> TextButton(onClick = onRetry, enabled = onCheck != null) {
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(Sizes.iconSm),
            )
            Text(
                text = "Open page",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = Spacing.xs),
            )
        }

        is PanCheck.Done -> when (val result = check.result) {
            AllotmentResult.NoApplication -> StatusPill(
                text = "No application",
                containerColor = scheme.surfaceVariant,
                contentColor = scheme.onSurfaceVariant,
            )

            is AllotmentResult.Applied -> when {
                result.isAllotted -> StatusPill(
                    text = "Allotted",
                    containerColor = semantic.gainContainer,
                    contentColor = semantic.gain,
                    icon = Icons.Rounded.CheckCircle,
                )
                result.isUnclear -> StatusPill(
                    text = "Unclear",
                    containerColor = semantic.warningContainer,
                    contentColor = semantic.warning,
                    icon = Icons.Rounded.ErrorOutline,
                )
                else -> StatusPill(
                    text = "Not allotted",
                    containerColor = semantic.lossContainer,
                    contentColor = semantic.loss,
                    icon = Icons.Rounded.Cancel,
                )
            }
        }
    }
}

private fun applicantOf(check: PanCheck?): String? =
    ((check as? PanCheck.Done)?.result as? AllotmentResult.Applied)
        ?.applications
        ?.firstNotNullOfOrNull { it.applicantName }

/** The line under a PAN that explains its status: share counts, or what went wrong. */
private fun detailOf(check: PanCheck?, lotSize: Int?, registrarName: String?): Pair<String, Boolean>? {
    return when (check) {
        is PanCheck.Failed ->
            check.error.registrarMessage(registrarName ?: "The registrar") to true

        is PanCheck.NeedsYou -> check.reason to false

        is PanCheck.Done -> when (val result = check.result) {
            AllotmentResult.NoApplication ->
                "The registrar has no bid under this PAN for this issue." to false

            is AllotmentResult.Applied -> {
                val applied = result.applications.mapNotNull { it.sharesApplied }
                    .takeIf { it.isNotEmpty() }?.sum()
                val parts = buildList {
                    applied?.let { add("Applied ${Formatters.shares(it)}") }
                    if (result.isUnclear) {
                        result.applications.firstNotNullOfOrNull { it.remark }
                            ?.let { add("Registrar says \"$it\"") }
                    } else {
                        add("Allotted ${Formatters.shares(result.sharesAllotted)}${lotsSuffix(result.sharesAllotted, lotSize)}")
                    }
                }
                parts.joinToString(" · ").takeIf { it.isNotEmpty() }?.let { it to false }
            }
        }

        else -> null
    }
}

private fun lotsSuffix(shares: Long, lotSize: Int?): String {
    if (shares <= 0 || lotSize == null || lotSize <= 0 || shares % lotSize != 0L) return ""
    val lots = shares / lotSize
    return if (lots == 1L) " (1 lot)" else " ($lots lots)"
}

// --- Add / rename dialog ----------------------------------------------------------------

private sealed interface PanEditorTarget {
    data object New : PanEditorTarget
    data class Rename(val saved: SavedPan) : PanEditorTarget
}

@Composable
private fun PanEditorDialog(
    target: PanEditorTarget,
    savedPans: List<SavedPan>,
    onSave: (pan: String, label: String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val existing = (target as? PanEditorTarget.Rename)?.saved
    var pan by remember { mutableStateOf(existing?.pan.orEmpty()) }
    var label by remember { mutableStateOf(existing?.label.orEmpty()) }

    val duplicate = savedPans.firstOrNull { it.pan == pan }.takeIf { existing == null }
    val isComplete = pan.length == PanNumber.LENGTH
    // Only complain once all ten characters are in; flagging a half-typed PAN is noise.
    val error = when {
        !isComplete -> null
        !PanNumber.isValid(pan) -> "Not a valid PAN — it should be 5 letters, 4 digits, 1 letter."
        duplicate != null -> "Already saved as ${duplicate.displayName}."
        else -> null
    }
    val canSave = isComplete && error == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add PAN" else "Rename") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedTextField(
                    value = pan,
                    onValueChange = { input ->
                        pan = input
                            .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }
                            .uppercase()
                            .take(PanNumber.LENGTH)
                    },
                    label = { Text("PAN") },
                    enabled = existing == null,
                    isError = error != null,
                    supportingText = if (error != null) {
                        { Text(error) }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("e.g. Self, Mom") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Saved only on this device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (onSave(pan, label)) onDismiss() },
                enabled = canSave,
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

// --- Helpers ---------------------------------------------------------------------------

/** Copies a PAN, flagged as sensitive so Android 13+ keeps it out of the clipboard preview. */
@Composable
private fun rememberPanCopier(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, context, scope) {
        { pan: String ->
            val clip = ClipData.newPlainText("PAN", pan).apply {
                // ClipDescription.EXTRA_IS_SENSITIVE; spelled out so it compiles below API 33,
                // where it is simply ignored.
                description.extras = PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
            }
            scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, "PAN copied", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/** Registrars keep an issue on their status page for a few weeks after listing at most. */
private fun allotmentLongPast(ipo: Ipo): Boolean {
    val due = allotmentEvent(ipo)?.date ?: return false
    return ipo.status == IpoStatus.LISTED && due.isBefore(DateUtils.today().minusDays(7))
}

private fun notYetPublishedMessage(ipo: Ipo, registrar: Registrar): String {
    val name = registrar.displayName
    if (allotmentLongPast(ipo)) {
        return "$name no longer lists this issue. Registrars take an issue off their " +
            "status page a few weeks after it lists."
    }
    val event = allotmentEvent(ipo)
    val date = event?.date
    val timing = when {
        event == null || date == null -> ""
        date.isAfter(DateUtils.today()) -> {
            val verb = if (event.isEstimated) "is expected" else "is due"
            " Allotment $verb on ${DateUtils.format(date)}."
        }
        else -> " Allotment was due on ${DateUtils.format(date)}; registrars sometimes " +
            "publish a few hours late."
    }
    return "$name adds an issue to its status page once the basis of allotment is final, " +
        "and hasn't added this one yet.$timing"
}

/** A web search for a registrar the app has no portal for. */
private fun registrarSearchUrl(registrarName: String): String =
    "https://www.google.com/search?q=" + Uri.encode("$registrarName IPO allotment status")

private fun allotmentEvent(ipo: Ipo) =
    IpoTimeline.build(ipo).firstOrNull { it.stage == TimelineStage.ALLOTMENT }

/** Why NSE's issue page could not be read. */
private fun AppError.exchangeMessage(): String = when (this) {
    is AppError.Offline -> "you're offline."
    is AppError.Timeout -> "NSE took too long to respond."
    is AppError.RateLimited -> "NSE asked the app to slow down. Try again in a minute."
    is AppError.Http -> "NSE returned an error (HTTP $code)."
    is AppError.Parse -> "NSE returned data the app couldn't read."
    is AppError.NoData -> "NSE returned an empty response."
    is AppError.ProviderUnavailable -> reason
    is AppError.Unknown -> detail ?: "something went wrong."
}

/** Failure copy that names the registrar, where the shared messages talk about "the exchange". */
private fun AppError.registrarMessage(registrar: String): String = when (this) {
    is AppError.Offline -> "You're offline."
    is AppError.Timeout -> "$registrar took too long to respond."
    is AppError.RateLimited -> "$registrar asked the app to slow down. Try again in a minute."
    is AppError.Http -> "$registrar returned an error (HTTP $code)."
    is AppError.Parse -> "$registrar's page has changed and the app couldn't read it. " +
        "Use the registrar's own site for now."
    is AppError.ProviderUnavailable -> reason
    is AppError.NoData -> "This issue isn't in the local cache. Refresh the IPO list and try again."
    is AppError.Unknown -> detail ?: "Something went wrong."
}
