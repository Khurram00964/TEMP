package com.confused.anikuta.feature.extensionssettings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveModerator
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.confused.anikuta.core.common.HapticHelper
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.headerScrim
import com.confused.anikuta.core.preferences.NsfwFilterMode
import com.confused.anikuta.core.providerapi.InstallStep
import com.confused.anikuta.data.mihon.manager.MihonExtensionManager
import com.confused.anikuta.data.mihon.model.MihonExtension
import com.confused.anikuta.data.mihon.repo.MihonRepoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The Mihon tab of the unified Extensions screen (ROUND 209, Part B).
 *
 * Built from the SAME shared pieces as the other two tabs
 * ([ExtensionListChrome.kt]): the four-section anatomy (Trusted Sources /
 * Failed to Load / Untrusted / Available Extensions), the drag-selection
 * multi-select with the bottom action bar, and the D-580 delete-exit
 * choreography. The divergences from the CloudStream tab, by design:
 * - Mihon extensions are APKs: install runs the SHARED install service (the
 *   system prompt is the confirmation — the aniyomi doctrine), and uninstall
 *   goes through the system uninstaller. Delete here therefore fires the
 *   uninstall intent directly (no in-app dialog on the single-row path —
 *   the system prompt IS the confirmation, D-571); the batch path keeps the
 *   single in-app confirmation because the system prompts are per-package.
 * - No testing-verdict dots (the testing suite's MIHON ecosystem lands with
 *   its own round; the rows carry the slot shape but nothing renders yet).
 *
 * Search / language / NSFW flow in from the ONE shared filters bar.
 */
@Composable
internal fun MihonExtensionsSection(
    // ROUND 211: row taps open the detail page (the section previously
    // declared onSurfaceClick but never passed a handler — taps were dead).
    onOpenDetail: (String) -> Unit = {},
    mihonManager: MihonExtensionManager = koinInject(),
    mihonRepoRepository: MihonRepoRepository = koinInject(),
    searchQuery: String = "",
    langFilter: String? = null,
    nsfwMode: NsfwFilterMode = NsfwFilterMode.OFF,
    onClearFilters: () -> Unit = {},
) {
    val installed by mihonManager.installedExtensions.collectAsState()
    val untrusted by mihonManager.untrustedExtensions.collectAsState()
    val errored by mihonManager.erroredExtensions.collectAsState()
    val available by mihonManager.availableExtensions.collectAsState()
    val installStates by mihonManager.installStates.collectAsState()
    val updateCheckState by mihonManager.updateCheckState.collectAsState()
    val mihonRepos by mihonRepoRepository.repos.collectAsState()
    // ROUND 211: per-repo fetch failures (shown in the Available section).
    val repoFetchErrors by mihonManager.repoFetchErrors.collectAsState()
    // ROUND 212: the unsupported-lib skip count (the honesty note).
    val unsupportedLibCount by mihonManager.unsupportedLibCount.collectAsState()

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var selectionAnchor by remember { mutableStateOf<String?>(null) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var exitingNames by remember { mutableStateOf(setOf<String>()) }

    fun toggleSelected(key: String) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        if (selectedKeys.isEmpty()) selectionMode = false
    }
    fun enterSelection(key: String) {
        selectedKeys = setOf(key)
        selectionAnchor = key
        selectionMode = true
        HapticHelper.lightTick(context)
    }
    fun exitSelection() {
        selectionMode = false
        selectedKeys = emptySet()
        selectionAnchor = null
    }

    val listState = rememberLazyListState()
    val isChecking = updateCheckState == MihonExtensionManager.UpdateCheckState.Checking

    // Untrusted rows enriched from the repo catalog (the shared pattern):
    // a sideloaded APK whose lang parse missed still facts from its listing.
    val catalogByPkg = remember(available) { available.associateBy { it.pkgName } }
    val enrichedUntrusted = remember(untrusted, catalogByPkg) {
        untrusted.map { ext ->
            val catalog = catalogByPkg[ext.pkgName]
            if (catalog != null && (catalog.lang != null || catalog.contentWarning == MihonExtension.WARNING_NSFW)) {
                ext.copy(
                    lang = catalog.lang ?: ext.lang,
                    contentWarning = if (catalog.contentWarning == MihonExtension.WARNING_NSFW) {
                        MihonExtension.WARNING_NSFW
                    } else {
                        ext.contentWarning
                    },
                )
            } else {
                ext
            }
        }
    }

    fun isNsfw(ext: MihonExtension): Boolean = ext.contentWarning == MihonExtension.WARNING_NSFW

    val filteredInstalled = remember(installed, searchQuery, nsfwMode, langFilter) {
        installed
            .filter {
                matchesExtensionSearch(searchQuery, it.name, it.lang, it.versionName) &&
                    nsfwMode.passes(isNsfw(it)) &&
                    (langFilter == null || it.lang == langFilter)
            }
            .sortedWith(
                compareByDescending<MihonExtension.Installed> { it.hasUpdate }
                    .thenBy { it.name.lowercase() },
            )
    }
    val filteredUntrusted = remember(enrichedUntrusted, searchQuery, nsfwMode, langFilter) {
        enrichedUntrusted
            .filter {
                matchesExtensionSearch(searchQuery, it.name, it.lang, it.versionName) &&
                    nsfwMode.passes(isNsfw(it)) &&
                    (langFilter == null || it.lang == langFilter)
            }
            .sortedBy { it.name.lowercase() }
    }
    val filteredErrored = remember(errored, searchQuery, nsfwMode, langFilter) {
        errored
            .filter {
                matchesExtensionSearch(searchQuery, it.name, it.lang, it.versionName) &&
                    nsfwMode.passes(isNsfw(it)) &&
                    (langFilter == null || it.lang == langFilter)
            }
            .sortedBy { it.name.lowercase() }
    }
    val visibleRepoUrls = remember(mihonRepos) {
        mihonRepos.filter { !it.hidden }.map { it.baseUrl }.toSet()
    }
    val filteredAvailable = remember(available, searchQuery, nsfwMode, langFilter, visibleRepoUrls) {
        available
            .filter { nsfwMode.passes(isNsfw(it)) }
            .filter { it.repoUrl in visibleRepoUrls }
            .filter {
                matchesExtensionSearch(searchQuery, it.name, it.lang, it.versionName) &&
                    (langFilter == null || it.lang == langFilter)
            }
            .sortedBy { it.name.lowercase() }
    }

    // ROUND 212: the honesty counts — rows the current filters hide (NSFW
    // tri-state + language/search) and rows the lib gate skipped at parse.
    // Rendered as notes so "not all of them" explains itself (the v1.1.137
    // report) instead of reading as broken.
    val nsfwHiddenCount = remember(available, nsfwMode, visibleRepoUrls) {
        available.count { it.repoUrl in visibleRepoUrls && !nsfwMode.passes(isNsfw(it)) }
    }

    fun installedKeyOf(pkg: String) = "mihon-installed-$pkg"
    fun erroredKeyOf(pkg: String) = "mihon-errored-$pkg"
    fun untrustedKeyOf(pkg: String) = "mihon-untrusted-$pkg"
    fun availableKeyOf(pkg: String) = "mihon-available-$pkg"
    val orderedSelectableKeys = remember(
        filteredInstalled, filteredErrored, filteredUntrusted, filteredAvailable,
    ) {
        filteredInstalled.map { installedKeyOf(it.pkgName) } +
            filteredErrored.map { erroredKeyOf(it.pkgName) } +
            filteredUntrusted.map { untrustedKeyOf(it.pkgName) } +
            filteredAvailable.map { availableKeyOf(it.pkgName) }
    }
    val selectableKeySet = remember(orderedSelectableKeys) { orderedSelectableKeys.toSet() }

    fun selectRange(fromKey: String, toKey: String) {
        val keys = orderedSelectableKeys
        val from = keys.indexOf(fromKey)
        val to = keys.indexOf(toKey)
        if (from < 0 || to < 0) return
        val range = if (from <= to) keys.subList(from, to + 1) else keys.subList(to, from + 1)
        selectedKeys = selectedKeys + range.toSet()
        if (selectedKeys.isNotEmpty()) selectionMode = true
    }
    fun dragSelectStart(key: String) {
        if (!selectionMode) {
            enterSelection(key)
            return
        }
        val anchor = selectionAnchor
        if (anchor != null && anchor != key) {
            selectRange(anchor, key)
        } else if (anchor == null) {
            selectedKeys = selectedKeys + key
        }
        selectionAnchor = key
        HapticHelper.lightTick(context)
    }
    val dragSession = rememberDragSelectionSessionState()
    val dragSelectionModifier = rememberDragSelectionModifier(
        listState = listState,
        selectableKeys = selectableKeySet,
        onLongPressSelect = { key -> dragSelectStart(key) },
        onRangeSelect = { from, to -> selectRange(from, to) },
        session = dragSession,
    )

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(dragSelectionModifier),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp, top = 4.dp,
                bottom = if (selectionMode) 210.dp else 110.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val filtersActive = searchQuery.isNotBlank() || langFilter != null || nsfwMode != NsfwFilterMode.OFF
            val allFilteredEmpty = filteredInstalled.isEmpty() &&
                filteredErrored.isEmpty() &&
                filteredUntrusted.isEmpty() &&
                filteredAvailable.isEmpty()
            if (filtersActive && allFilteredEmpty && !isChecking) {
                item(key = "mihon-filtered-empty", contentType = "mihonFilteredEmpty") {
                    FilteredEmptyState(onClearFilters = onClearFilters)
                }
            } else {
                item(key = "mihon-header-installed", contentType = "mihonSectionHeader") {
                    SectionHeader(
                        title = "Trusted Sources",
                        count = filteredInstalled.size,
                        isEmpty = filteredInstalled.isEmpty(),
                        emptyMessage = "No trusted Mihon manga sources. Add a repository and install an extension to get started.",
                    )
                }
                items(
                    filteredInstalled,
                    key = { "mihon-installed-${it.pkgName}" },
                    contentType = { "mihonInstalledRow" },
                ) { ext ->
                    MihonInstalledRow(
                        modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                        extension = ext,
                        installStep = installStates[ext.pkgName],
                        dragSessionActive = dragSession.active,
                        selectionMode = selectionMode,
                        selected = installedKeyOf(ext.pkgName) in selectedKeys,
                        onToggleSelected = { toggleSelected(installedKeyOf(ext.pkgName)) },
                        onSurfaceClick = { onOpenDetail(ext.pkgName) },
                        forcedExit = ext.pkgName in exitingNames,
                        onUpdate = if (ext.hasUpdate) {
                            {
                                available.firstOrNull { it.pkgName == ext.pkgName }?.let { target ->
                                    scope.launch {
                                        mihonManager.installExtension(target).collect { }
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        onUninstall = { mihonManager.uninstallExtension(ext) },
                        onUntrust = { mihonManager.untrustExtension(ext) },
                    )
                }

                if (filteredErrored.isNotEmpty()) {
                    item(key = "mihon-header-errored", contentType = "mihonSectionHeader") {
                        SectionHeader(title = "Failed to Load", count = filteredErrored.size, isEmpty = false)
                    }
                    items(
                        filteredErrored,
                        key = { "mihon-errored-${it.pkgName}" },
                        contentType = { "mihonErroredRow" },
                    ) { ext ->
                        MihonErroredRow(
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                            extension = ext,
                            dragSessionActive = dragSession.active,
                            selectionMode = selectionMode,
                            selected = erroredKeyOf(ext.pkgName) in selectedKeys,
                            onToggleSelected = { toggleSelected(erroredKeyOf(ext.pkgName)) },
                            onSurfaceClick = { onOpenDetail(ext.pkgName) },
                            forcedExit = ext.pkgName in exitingNames,
                            onRetry = { mihonManager.retryExtension(ext) },
                            onUninstall = { mihonManager.uninstallExtension(ext) },
                        )
                    }
                }

                if (filteredUntrusted.isNotEmpty()) {
                    item(key = "mihon-header-untrusted", contentType = "mihonSectionHeader") {
                        SectionHeader(title = "Untrusted", count = filteredUntrusted.size, isEmpty = false)
                    }
                    items(
                        filteredUntrusted,
                        key = { "mihon-untrusted-${it.pkgName}" },
                        contentType = { "mihonUntrustedRow" },
                    ) { ext ->
                        MihonUntrustedRow(
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                            extension = ext,
                            dragSessionActive = dragSession.active,
                            selectionMode = selectionMode,
                            selected = untrustedKeyOf(ext.pkgName) in selectedKeys,
                            onToggleSelected = { toggleSelected(untrustedKeyOf(ext.pkgName)) },
                            onSurfaceClick = { onOpenDetail(ext.pkgName) },
                            forcedExit = ext.pkgName in exitingNames,
                            onTrust = { mihonManager.trustExtension(ext) },
                            onUninstall = { mihonManager.uninstallExtension(ext) },
                        )
                    }
                }

                item(key = "mihon-header-available", contentType = "mihonSectionHeader") {
                    SectionHeader(title = "Available Extensions", count = filteredAvailable.size, isEmpty = false)
                }
                when {
                    mihonRepos.isEmpty() -> item(key = "mihon-available-empty-repos", contentType = "mihonSectionBody") {
                        EmptySectionBody("No repositories configured. Tap the settings icon to add one.")
                    }
                    isChecking && filteredAvailable.isEmpty() -> item(key = "mihon-available-loading", contentType = "mihonSectionBody") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
                    }
                    filteredAvailable.isEmpty() -> item(key = "mihon-available-empty", contentType = "mihonSectionBody") {
                        // ROUND 211: a repo that failed to fetch says so (naming
                        // the repo + the reason) instead of a bare empty list.
                        // ROUND 212: the filtered/unsupported reasons append —
                        // the empty state explains WHY (NSFW filter hiding
                        // rows, lib gate skips) instead of reading as broken.
                        val hiddenNotes = buildString {
                            if (nsfwHiddenCount > 0) {
                                append("$nsfwHiddenCount hidden by the NSFW filter (tap the filter pill to show). ")
                            }
                            if (unsupportedLibCount > 0) {
                                append("$unsupportedLibCount skipped (only lib 1.4/1.6 extensions can load).")
                            }
                        }.trim()
                        if (repoFetchErrors.isNotEmpty()) {
                            val firstError = repoFetchErrors.entries.first()
                            val repoName = mihonRepos.firstOrNull { it.baseUrl == firstError.key }
                                ?.let { it.name.ifEmpty { it.baseUrl } } ?: firstError.key
                            EmptySectionBody(
                                "$repoName — ${firstError.value}. Check the repository in Extensions settings." +
                                    if (hiddenNotes.isNotEmpty()) " $hiddenNotes" else ""
                            )
                        } else {
                            EmptySectionBody(
                                "No manga extensions found in your repositories." +
                                    if (hiddenNotes.isNotEmpty()) " $hiddenNotes" else ""
                            )
                        }
                    }
                    else -> {
                        // ROUND 212: the honesty notes ride above the rows
                        // when anything is hidden/skipped (only then).
                        if (nsfwHiddenCount > 0 || unsupportedLibCount > 0) {
                            item(key = "mihon-available-notes", contentType = "mihonSectionBody") {
                                val notes = buildString {
                                    if (nsfwHiddenCount > 0) {
                                        append("$nsfwHiddenCount hidden by the NSFW filter. ")
                                    }
                                    if (unsupportedLibCount > 0) {
                                        append("$unsupportedLibCount skipped — only lib 1.4/1.6 extensions can load.")
                                    }
                                }.trim()
                                EmptySectionBody(notes)
                            }
                        }
                        items(
                            filteredAvailable,
                            key = { "mihon-available-${it.pkgName}" },
                            contentType = { "mihonAvailableRow" },
                        ) { ext ->
                        MihonAvailableRow(
                            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                            extension = ext,
                            installStep = installStates[ext.pkgName],
                            dragSessionActive = dragSession.active,
                            selectionMode = selectionMode,
                            selected = availableKeyOf(ext.pkgName) in selectedKeys,
                            onToggleSelected = { toggleSelected(availableKeyOf(ext.pkgName)) },
                            onSurfaceClick = { onOpenDetail(ext.pkgName) },
                            onInstall = {
                                scope.launch { mihonManager.installExtension(ext).collect { } }
                            },
                        )
                        }
                    }
                }
            }
        }

        ScrollBlurOverlay(
            scrollOffset = {
                if (listState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                else listState.firstVisibleItemScrollOffset.toFloat()
            },
            backgroundColor = MaterialTheme.colorScheme.headerScrim,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        val selInstalled = filteredInstalled.filter { installedKeyOf(it.pkgName) in selectedKeys }
        val selErrored = filteredErrored.filter { erroredKeyOf(it.pkgName) in selectedKeys }
        val selUntrusted = filteredUntrusted.filter { untrustedKeyOf(it.pkgName) in selectedKeys }
        val selAvailable = filteredAvailable.filter {
            availableKeyOf(it.pkgName) in selectedKeys
        }
        ExtensionSelectionBar(
            visible = selectionMode,
            label = "${selectedKeys.size} selected",
            onClose = { exitSelection() },
            onSelectAll = if (selectionMode) {
                { selectedKeys = selectableKeySet }
            } else {
                null
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (selAvailable.isNotEmpty()) {
                SelectionBarAction(
                    icon = Icons.Filled.Download,
                    label = "Install",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val targets = selAvailable.toList()
                        exitSelection()
                        scope.launch {
                            mihonManager.installExtensionsBatch(targets).collect { }
                        }
                    },
                )
            }
            if (selUntrusted.isNotEmpty()) {
                SelectionBarAction(
                    icon = Icons.Filled.VerifiedUser,
                    label = "Trust",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val targets = selUntrusted.toList()
                        exitSelection()
                        targets.forEach { mihonManager.trustExtension(it) }
                    },
                )
            }
            if (selInstalled.isNotEmpty()) {
                SelectionBarAction(
                    icon = Icons.Filled.RemoveModerator,
                    label = "Untrust",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val targets = selInstalled.toList()
                        exitSelection()
                        scope.launch {
                            for (ext in targets) {
                                mihonManager.untrustExtension(ext)
                                delay(250)
                            }
                        }
                    },
                )
            }
            if (selInstalled.isNotEmpty() || selErrored.isNotEmpty() || selUntrusted.isNotEmpty()) {
                SelectionBarAction(
                    icon = Icons.Filled.Delete,
                    label = "Delete",
                    destructive = true,
                    modifier = Modifier.weight(1f),
                    onClick = { showBatchDeleteConfirm = true },
                )
            }
        }

        val deletableCount = selInstalled.size + selErrored.size + selUntrusted.size
        if (showBatchDeleteConfirm && deletableCount > 0) {
            AlertDialog(
                onDismissRequest = { showBatchDeleteConfirm = false },
                title = {
                    Text(
                        "Uninstall ${if (deletableCount == 1) "extension" else "$deletableCount extensions"}?",
                        fontFamily = RobotoFamily,
                        fontWeight = FontWeight.ExtraBold,
                    )
                },
                text = {
                    Text(
                        "This will remove $deletableCount Mihon ${if (deletableCount == 1) "extension" else "extensions"} from your device. Each system uninstall prompt confirms its own package.",
                        fontFamily = RobotoFamily,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showBatchDeleteConfirm = false
                            val targets =
                                selInstalled.map { it.pkgName to it } +
                                    selErrored.map { it.pkgName to it } +
                                    selUntrusted.map { it.pkgName to it }
                            exitSelection()
                            scope.launch {
                                for ((name, ext) in targets) {
                                    exitingNames = exitingNames + name
                                    delay(370)
                                    mihonManager.uninstallExtension(ext)
                                    delay(140)
                                    exitingNames = exitingNames - name
                                }
                            }
                        },
                    ) {
                        Text(
                            "Uninstall",
                            color = MaterialTheme.colorScheme.error,
                            fontFamily = RobotoFamily,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBatchDeleteConfirm = false }) {
                        Text("Cancel", fontFamily = RobotoFamily)
                    }
                },
            )
        }
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  Rows — the same card anatomy as the other ecosystems' rows: 40dp icon,
//  ExtraBold name, one metadata line, action icon buttons on the trailing
//  edge. Built from the shared ExtensionListChrome pieces.
// ════════════════════════════════════════════════════════════════════════════

@Composable
private fun MihonInstalledRow(
    modifier: Modifier = Modifier,
    extension: MihonExtension.Installed,
    installStep: InstallStep?,
    dragSessionActive: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSurfaceClick: () -> Unit = {},
    onToggleSelected: () -> Unit = {},
    forcedExit: Boolean = false,
    onUpdate: (() -> Unit)?,
    onUninstall: () -> Unit,
    onUntrust: () -> Unit,
) {
    var removing by remember { mutableStateOf(false) }
    val deleteExit = rememberDeleteExitState()
    LaunchedEffect(removing) {
        if (!removing) return@LaunchedEffect
        deleteExit.runExitChoreography()
        onUninstall()
        delay(2500)
        deleteExit.restoreFromExit()
        removing = false
    }
    LaunchedEffect(forcedExit) {
        if (!forcedExit) return@LaunchedEffect
        deleteExit.runExitChoreography()
    }
    var exitingForUntrust by remember { mutableStateOf(false) }
    LaunchedEffect(exitingForUntrust) {
        if (!exitingForUntrust) return@LaunchedEffect
        deleteExit.runExitChoreography()
        onUntrust()
    }

    Surface(
        color = if (selectionMode && selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        },
        border = if (selectionMode && selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .deleteExitLayer(deleteExit)
            .fillMaxWidth()
            .clickable(
                enabled = !dragSessionActive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = if (selectionMode) onToggleSelected else onSurfaceClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                SelectionCheckBubble(selected = selected)
                Spacer(Modifier.width(9.dp))
            }
            ExtensionIcon(icon = extension.icon, fallbackName = extension.name)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = extension.name,
                    fontFamily = RobotoFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("v${extension.versionName}")
                        extension.lang?.let { append(" · $it") }
                        if (extension.contentWarning == MihonExtension.WARNING_NSFW) append(" · NSFW")
                        if (extension.hasUpdate) append(" · Update available")
                    },
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!selectionMode) {
                ExtensionUpdateControl(
                    installStep = installStep,
                    onUpdate = onUpdate,
                )
                ActionIconButton(
                    icon = Icons.Filled.RemoveModerator,
                    contentDescription = "Untrust extension (keep installed)",
                    onClick = { if (!exitingForUntrust) exitingForUntrust = true },
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ActionIconButton(
                    icon = Icons.Filled.Delete,
                    contentDescription = "Uninstall extension",
                    onClick = { if (!removing) removing = true },
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MihonErroredRow(
    modifier: Modifier = Modifier,
    extension: MihonExtension.Errored,
    dragSessionActive: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSurfaceClick: () -> Unit = {},
    onToggleSelected: () -> Unit = {},
    forcedExit: Boolean = false,
    onRetry: () -> Unit,
    onUninstall: () -> Unit,
) {
    var removing by remember { mutableStateOf(false) }
    val deleteExit = rememberDeleteExitState()
    LaunchedEffect(removing) {
        if (!removing) return@LaunchedEffect
        deleteExit.runExitChoreography()
        onUninstall()
        delay(2500)
        deleteExit.restoreFromExit()
        removing = false
    }
    LaunchedEffect(forcedExit) {
        if (!forcedExit) return@LaunchedEffect
        deleteExit.runExitChoreography()
    }

    Surface(
        color = if (selectionMode && selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        },
        border = if (selectionMode && selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .deleteExitLayer(deleteExit)
            .fillMaxWidth()
            .clickable(
                enabled = !dragSessionActive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = if (selectionMode) onToggleSelected else onSurfaceClick,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode) {
                    SelectionCheckBubble(selected = selected)
                    Spacer(Modifier.width(9.dp))
                }
                ExtensionIcon(icon = extension.icon, fallbackName = extension.name)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = extension.name,
                        fontFamily = RobotoFamily,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Failed to load · v${extension.versionName}",
                        fontFamily = RobotoFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (!selectionMode) {
                    ActionIconButton(
                        icon = Icons.Filled.Refresh,
                        contentDescription = "Retry loading extension",
                        onClick = onRetry,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    ActionIconButton(
                        icon = Icons.Filled.Delete,
                        contentDescription = "Uninstall extension",
                        onClick = { if (!removing) removing = true },
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text(
                text = extension.message,
                fontFamily = RobotoFamily,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 52.dp, top = 4.dp),
            )
        }
    }
}

@Composable
private fun MihonUntrustedRow(
    modifier: Modifier = Modifier,
    extension: MihonExtension.Untrusted,
    dragSessionActive: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSurfaceClick: () -> Unit = {},
    onToggleSelected: () -> Unit = {},
    forcedExit: Boolean = false,
    onTrust: () -> Unit,
    onUninstall: () -> Unit,
) {
    var removing by remember { mutableStateOf(false) }
    val deleteExit = rememberDeleteExitState()
    LaunchedEffect(removing) {
        if (!removing) return@LaunchedEffect
        deleteExit.runExitChoreography()
        onUninstall()
        delay(2500)
        deleteExit.restoreFromExit()
        removing = false
    }
    LaunchedEffect(forcedExit) {
        if (!forcedExit) return@LaunchedEffect
        deleteExit.runExitChoreography()
    }
    var exitingForTrust by remember { mutableStateOf(false) }
    LaunchedEffect(exitingForTrust) {
        if (!exitingForTrust) return@LaunchedEffect
        deleteExit.runExitChoreography()
        onTrust()
    }

    Surface(
        color = if (selectionMode && selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        },
        border = if (selectionMode && selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .deleteExitLayer(deleteExit)
            .fillMaxWidth()
            .clickable(
                enabled = !dragSessionActive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = if (selectionMode) onToggleSelected else onSurfaceClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                SelectionCheckBubble(selected = selected)
                Spacer(Modifier.width(9.dp))
            }
            ExtensionIcon(icon = extension.icon, fallbackName = extension.name)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = extension.name,
                    fontFamily = RobotoFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("Untrusted · v${extension.versionName}")
                        extension.lang?.let { append(" · $it") }
                        if (extension.contentWarning == MihonExtension.WARNING_NSFW) append(" · NSFW")
                    },
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!selectionMode) {
                ActionIconButton(
                    icon = Icons.Filled.VerifiedUser,
                    contentDescription = "Trust extension",
                    onClick = { if (!exitingForTrust) exitingForTrust = true },
                    tint = MaterialTheme.colorScheme.primary,
                )
                ActionIconButton(
                    icon = Icons.Filled.Delete,
                    contentDescription = "Uninstall extension",
                    onClick = { if (!removing) removing = true },
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun MihonAvailableRow(
    modifier: Modifier = Modifier,
    extension: MihonExtension.Available,
    installStep: InstallStep?,
    dragSessionActive: Boolean = false,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onSurfaceClick: () -> Unit = {},
    onToggleSelected: () -> Unit = {},
    onInstall: () -> Unit,
) {
    val deleteExit = rememberDeleteExitState()
    LaunchedEffect(installStep) {
        if (installStep is InstallStep.Installed) {
            delay(320)
            deleteExit.runExitChoreography()
        }
    }
    Surface(
        color = if (selectionMode && selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        },
        border = if (selectionMode && selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .deleteExitLayer(deleteExit)
            .fillMaxWidth()
            .clickable(
                enabled = !dragSessionActive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = if (selectionMode) onToggleSelected else onSurfaceClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selectionMode) {
                SelectionCheckBubble(selected = selected)
                Spacer(Modifier.width(9.dp))
            }
            CsPluginIcon(iconUrl = extension.iconUrl.ifBlank { null }, name = extension.name)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = extension.name,
                    fontFamily = RobotoFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append("v${extension.versionName}")
                        extension.lang?.let { append(" · $it") }
                        if (extension.contentWarning == MihonExtension.WARNING_NSFW) append(" · NSFW")
                    },
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (!selectionMode) {
                AvailableInstallControl(
                    installStep = installStep,
                    onInstall = onInstall,
                )
            }
        }
    }
}

