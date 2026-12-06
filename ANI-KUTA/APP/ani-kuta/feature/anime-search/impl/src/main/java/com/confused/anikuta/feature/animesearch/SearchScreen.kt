package com.confused.anikuta.feature.animesearch

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SentimentDissatisfied
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.confused.anikuta.core.anilist.model.AniListAnime
import com.confused.anikuta.core.designsystem.animation.coverSharedElement  // D-320
import com.confused.anikuta.core.designsystem.animation.searchCoverKey  // D-328
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.component.bottomBarClearance // D-563
import com.confused.anikuta.core.designsystem.theme.LocalCardDescriptionColor
import com.confused.anikuta.core.designsystem.theme.LocalCardHeadingColor
import com.confused.anikuta.core.designsystem.theme.AmbientContentBinder
import com.confused.anikuta.core.designsystem.theme.Motion
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import org.koin.compose.koinInject  // D-320: prefs gate for the cover transition
import com.confused.anikuta.feature.animesearch.ExtensionAnime
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import org.koin.compose.viewmodel.koinViewModel
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.core.designsystem.theme.headerScrim

/**
 * The Search screen — a dual-source search experience.
 *
 * Layout:
 *  - SearchTopBar (collapsing — title + source toggle + search bar + filters/sort row).
 *  - Scrollable content below:
 *    - Recent searches (shown when query is blank, no filters, and recents exist).
 *    - Results grid (or loading / empty / error / not-available state).
 *  - ScrollBlurOverlay at the top edge.
 *  - FilterSheet (ModalBottomSheet, dragHandle = null, Accordion + Flat views).
 *
 * CORE_RULES §22: smooth animations (300ms FastOutSlowInEasing, scale on press).
 * CORE_RULES §23: reactive state (StateFlow from ViewModel).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    // ROUND 164 (STEP-3d): the home hand-off's staged title (null = plain entry).
    prefillQuery: String? = null,
    prefillDataSource: String? = null,
    // ROUND 165: the search-page customizability — where the result card's
    // title renders (OVERLAY = the AniList style; BELOW = under the poster).
    resultTitleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle = com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    // D-320: passes the full anime so the nav key can carry the cover/title
    // + the shared-element key (experimental cover transition).
    onNavigateToDetails: (AniListAnime) -> Unit,
    // Session 3: +sourceKey — "cloudstream:<provider>" for CloudStream results
    // (null = aniyomi; MainActivity branches the details destination on it).
    // Task 47: +year — the search-time release year (CloudStream providers
    // often set it on search responses but omit it on load(); the details
    // screen seeds SAnime.year with it as a fallback).
    onNavigateToExtensionAnime: (Long, String?, String, String, String?, Int?) -> Unit = { _, _, _, _, _, _ -> },
    // D-209: callback to open the Cloudflare WebView solver (launched from the
    // CloudflareBlocked error state). MainActivity launches CloudflareWebViewActivity.
    // Task 45: +userAgent — CloudStream providers must solve with the CS client's
    // pinned UA (clearance cookies are UA-bound); null = aniyomi default.
    onOpenCloudflareWebView: (url: String, sourceName: String, userAgent: String?) -> Unit = { _, _, _ -> },
    // Task 61 (round 21 — the category subpages): tapping a CloudStream
    // section's TITLE opens that category's own page (heading + grid +
    // infinite scroll). The provider name + the shelf's index identify the
    // category (the subpage resolves the shelf from provider.mainPage).
    onNavigateToCategory: (providerName: String, sectionTitle: String, sectionIndex: Int) -> Unit = { _, _, _ -> },
    viewModel: SearchViewModel = koinViewModel(),
) {
    // ROUND 165: the search-page customizability (read internally — the grids
    // re-derive on the Settings toggle).
    val searchPrefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
    val appPreferences = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.AppPreferences>()
    val resultTitleStyle by searchPrefs.resultTitleStyleFlow.collectAsState()
    // ROUND 168 (Phase G): the user's customization set — the rating badge,
    // the details line, the grid density, the recents strip.
    val showRating by searchPrefs.showRatingBadgeFlow.collectAsState()
    val showDetails by searchPrefs.showDetailsLineFlow.collectAsState()
    val gridColumns by searchPrefs.gridColumnsFlow.collectAsState()
    val showRecentsPref by searchPrefs.showRecentsFlow.collectAsState()
    val uiState by viewModel.uiState.collectAsState()
    // ROUND 188: the first results tint the ambient field (the CONTENT style only).
    val ambientCovers = remember(uiState) {
        when (val current = uiState) {
            is SearchUiState.Success -> current.results.take(6).map { it.coverUrl }
            is SearchUiState.ExtensionSuccess -> current.results.take(6).map { it.thumbnailUrl }
            else -> emptyList()
        }
    }
    AmbientContentBinder(ambientCovers)
    val query by viewModel.query.collectAsState()
    val source by viewModel.source.collectAsState()
    // ROUND 209 (Part C): the anime/manga mode (null contentMode hides the
    // switch row when the manga mode is disabled in preferences).
    val contentMode by viewModel.contentMode.collectAsState()
    val mangaEnabled by appPreferences.mangaEnabledFlow().collectAsState(initial = appPreferences.mangaEnabled)
    val sort by viewModel.sort.collectAsState()
    val recents by viewModel.recents.collectAsState()
    val pendingFilters by viewModel.pendingFilters.collectAsState()
    val trustedSources by viewModel.trustedSources.collectAsState()
    val selectedSourceId by viewModel.selectedSourceId.collectAsState()

    // Session 3 (CloudStream execution): the picker + top-bar label read both
    // ecosystems' selections.
    val csSources by viewModel.csSources.collectAsState()
    val selectedKind by viewModel.selectedKind.collectAsState()
    val selectedCsProvider by viewModel.selectedCsProvider.collectAsState()
    // ROUND 211: the manga-mode top-bar label + picker list (the Mihon twin).
    val mangaSources by viewModel.mangaSources.collectAsState()
    val selectedMangaSourceId by viewModel.selectedMangaSourceId.collectAsState()
    val selectedMangaSourceName by viewModel.selectedMangaSourceName.collectAsState()
    val isMangaMode = contentMode == "manga"
    val selectedExtensionSourceName = if (isMangaMode) {
        selectedMangaSourceName
    } else when (selectedKind) {
        SelectedSourceKind.CLOUDSTREAM ->
            csSources.firstOrNull { it.providerName == selectedCsProvider }?.providerName
        SelectedSourceKind.ANIYOMI ->
            trustedSources.firstOrNull { it.id == selectedSourceId }?.name
    }

    // Task 45: CloudStream providers must solve Cloudflare with the CS client's
    // pinned USER_AGENT — cf_clearance is UA-bound and the plugin HTTP client
    // pins com.lagradost.cloudstream3.USER_AGENT, so the manual WebView must use
    // the SAME one or the earned cookie won't validate on replay.
    val cloudflareWebViewUserAgent: String? = when (selectedKind) {
        SelectedSourceKind.CLOUDSTREAM -> com.lagradost.cloudstream3.USER_AGENT
        SelectedSourceKind.ANIYOMI -> null
    }

    // Task 62 (round 22 — the randomization TRIGGER rework): every fresh
    // composition of the search screen (tab return, subpage return) calls
    // onPageEntered, which re-shuffles ONLY when the user actually LEFT the
    // search tab in between (SearchTabExitSignal — marked by MainActivity's
    // bottom-nav). Subpage/details returns and app resumes keep the
    // arrangement; cold reopens restore the persisted one.
    LaunchedEffect(Unit) {
        viewModel.onPageEntered()
    }

    val scrollState = rememberScrollState()
    val gridState = rememberLazyGridState()
    // Task 44: the sectioned CloudStream browse renders a LazyColumn of rows —
    // its own scroll state drives the top-bar collapse + blur overlay.
    val browseListState = rememberLazyListState()

    // D-395 (round 27) → D-402 (round 28): the top-bar reveal LATCH — a
    // nested-scroll connection on the content Box. The round-27 version
    // replaced the old derived `collapsed` expression (which OR-ed all three
    // scroll states' offsets) but got the SIGN of Compose's nested-scroll
    // delta EXACTLY BACKWARDS: in Compose, `available.y > 0` is the FINGER
    // moving DOWN (the content dragged toward the TOP — and the material3
    // PullToRefresh grows its indicator on POSITIVE y, its own source
    // comments call it "Swiping down"), NOT "viewing content below". The
    // round-28 device report caught the inverted behavior 1:1: "If I try to
    // scroll down [finger down], then it apparently hides. If I scroll up
    // with my finger from bottom to up [finger up], then it shows. If I try
    // to scroll to the very top again from the bottom, then it gets hidden
    // again. You have reversed the working and the functionalities."
    //
    // The CORRECTED standard app-bar semantics (all delegated to the
    // unit-tested [searchBarNextCollapsed] — see its doc for the full
    // gesture table):
    //  - finger UP (dy < 0, scrolling DOWN into the content) → COLLAPSE;
    //  - finger DOWN (dy > 0, scrolling toward the top / the P2R pull)
    //    → REVEAL;
    //  - at the very top of the ACTIVE mode's scroll state → ALWAYS visible;
    //  - |dy| ≤ threshold → dead zone (horizontal rows' sideways scrolls
    //    produce dy≈0 and never trip it);
    //  - content-mode transitions re-reveal — fresh content means a fresh
    //    context.
    var collapsed by remember { mutableStateOf(false) }

    // D-402: the at-top force-reveal — derived from the ACTIVE mode's scroll
    // state (the other two states' objects SURVIVE mode switches with stale
    // offsets, so only the active one counts; static states count as "top").
    // At the very top the full bar is ALWAYS visible — the round-28 report:
    // "If I try to scroll to the very top again from the bottom, then it
    // gets hidden again."
    val contentAtTop by remember {
        derivedStateOf {
            when (uiState) {
                is SearchUiState.Idle -> scrollState.value == 0
                is SearchUiState.Success,
                is SearchUiState.ExtensionSuccess,
                // ROUND 165 (the device fix): the data-source grids ride the
                // SAME gridState — the collapse works for TMDB/TVmaze too.
                is SearchUiState.DataSourceSuccess,
                -> gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0
                is SearchUiState.ExtensionBrowseLoading,
                is SearchUiState.ExtensionBrowseSuccess,
                -> browseListState.firstVisibleItemIndex == 0 &&
                    browseListState.firstVisibleItemScrollOffset == 0
                else -> true // Loading / Empty / Error / prompt cards — static content
            }
        }
    }
    LaunchedEffect(contentAtTop) {
        if (contentAtTop) collapsed = false
    }

    val topBarRevealConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val next = searchBarNextCollapsed(
                    current = collapsed,
                    dy = available.y,
                    atTop = contentAtTop,
                )
                if (next != collapsed) collapsed = next
                return Offset.Zero // observe only — never consume
            }
        }
    }
    // Fresh content (Idle → Loading → results/browse, error → retry, …) starts
    // with the full bar — the options row is the entry point to that content's
    // filters + source picker, so it must be visible when the content lands.
    LaunchedEffect(uiState::class) { collapsed = false }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }

    // ROUND 164 (STEP-3d): the home hand-off — stage the title + auto-open
    // the provider sheet (the pick completes the playback hand-off).
    LaunchedEffect(prefillQuery) {
        if (!prefillQuery.isNullOrBlank()) {
            viewModel.applyPrefillQuery(prefillQuery)
            showSourcePicker = true
        }
    }
    // ROUND 165: the data-source prefill (the home's see-all routing).
    LaunchedEffect(prefillDataSource) {
        if (!prefillDataSource.isNullOrBlank()) {
            viewModel.applyPrefillDataSource(prefillDataSource)
        }
    }

    // ROUND 163 (STEP-3): the DATA-SOURCE picker + the metadata results state.
    var showDataSourcePicker by remember { mutableStateOf(false) }

    val dataSourceKind by viewModel.dataSource.collectAsState()
    val tmdbEnabled by viewModel.tmdbEnabled.collectAsState()
    val tvmazeEnabled by viewModel.tvmazeEnabled.collectAsState()
    // ROUND 184 (CHUNK 2): the SETTINGS toggles — a disabled current source
    // falls back to the first enabled one (the picker never shows a source
    // the user turned off, and the page never loads one either).
    val enabledSources by searchPrefs.enabledDataSourcesFlow.collectAsState()
    androidx.compose.runtime.LaunchedEffect(enabledSources) {
        if (dataSourceKind.id !in enabledSources) {
            val fallback = DataSourceKind.entries.firstOrNull { it.id in enabledSources }
            if (fallback != null && fallback != dataSourceKind) viewModel.onDataSourceChange(fallback)
        }
    }
    val selectedDataSourceName = dataSourceKind.displayName
    var handOffResult by remember { mutableStateOf<DataSourceResult?>(null) }
    var pendingHandOffTitle by remember { mutableStateOf<String?>(null) }
    val activeFilterCount = pendingFilters.activeCount

    // D-248: trending now auto-loads on first entry (SearchViewModel.init) — recents
    // are no longer Idle-exclusive (they render as the results grid's header item and
    // scroll away with the content; the top bar collapses to title + compact search
    // bar). Recents hide only when the user actually searches (query non-blank).

    // D-210: Auto-refresh when the user returns from the Cloudflare WebView.
    // The ViewModel sets pendingWebViewRefresh=true when the user taps "Open in
    // WebView". On resume (ON_RESUME lifecycle event), the ViewModel checks the
    // flag + auto-refreshes the search if true.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
    ) {
        SearchTopBar(
            collapsed = collapsed,
            query = query,
            onQueryChange = viewModel::onQueryChange,
            onClearQuery = viewModel::onClearQuery,
            source = source,
            onSourceSelect = viewModel::onSourceChange,
            onSubmit = viewModel::onSubmit,
            showFilters = source == SearchSource.ANILIST || dataSourceKind == DataSourceKind.ANILIST,
            onOpenFilters = { showFilterSheet = true },
            activeFilterCount = activeFilterCount,
            sort = sort,
            onSortChange = viewModel::onSortChange,
            // Extension source picker — opens when the extension button is tapped
            // (even if already selected, per user spec).
            onExtensionSourceClick = { showSourcePicker = true },
            selectedExtensionSourceName = selectedExtensionSourceName,
            onDataSourceClick = { showDataSourcePicker = true },
            // ROUND 211: in manga mode the data-source segment reads
            // "AniList · Manga" (only it serves manga metadata).
            selectedDataSourceName = if (isMangaMode) "AniList · Manga" else selectedDataSourceName,
            contentMode = if (mangaEnabled) contentMode else null,
            onContentModeSelect = viewModel::onContentModeChange,
        )

        // Scrollable content
        // Task 61 (round 21): PULL-TO-REFRESH — the official m3 PullToRefreshBox
        // (the same component as the Library page). The pull only activates
        // while the inner lazy list is at the top; onRefresh reloads the current
        // mode's page 1 (the CS browse cache is invalidated first — the user's
        // "old cache deleted" spec). Any settled uiState emission dismisses the
        // indicator (content landed — that IS the refresh's visible result).
        var pullRefreshing by remember { mutableStateOf(false) }
    // ── ROUND 174 (T1.2/T1.3): the refresh completion signals —
    // (a) the FAILURE notice (the VM also fires the themed AppToast — the
    // OS Toast retired) DISMISSES the spinner (the v1.1.109 bug: the
    // cache-stays failure emitted NO state change → the pull indicator
    // spun forever offline); (b) the BOUNDED WAIT — 10s with nothing
    // landing forces the dismissal + the notice (the network stacks can
    // hang well past the user's patience).
    val refreshNotice by viewModel.refreshNotice.collectAsState()
    // ROUND 182 (F — the device report): the MINIMUM JUMPING BEAT — a fast
    // completing refresh (the Simkl offline pull dismissed in one beat)
    // left the jumping dots no time to actually jump (shown but static).
    // Every dismissal path routes through [dismissRefresh]: the dots jump
    // for at least 600ms before leaving.
    var pullStartedAt by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(pullRefreshing) {
        if (pullRefreshing) pullStartedAt = System.currentTimeMillis()
    }
    suspend fun dismissRefresh() {
        val elapsed = System.currentTimeMillis() - pullStartedAt
        if (pullRefreshing && elapsed < 600) kotlinx.coroutines.delay(600 - elapsed)
        pullRefreshing = false
    }
    androidx.compose.runtime.LaunchedEffect(refreshNotice) {
        if (refreshNotice != null) {
            dismissRefresh()
            viewModel.clearRefreshNotice()
        }
    }
    // ROUND 178 (the audit — S1-B): the no-emission dismissal — a refresh
    // whose fresh data EQUALS the displayed state never emits (the StateFlow
    // dedupes), so the signals above can't fire; the job-completion epoch
    // does. The dots leave the moment the refresh finishes, and the 10s
    // fallback keeps its role for the true hangs only.
    val refreshEpoch by viewModel.refreshEpoch.collectAsState()
    androidx.compose.runtime.LaunchedEffect(refreshEpoch) {
        if (refreshEpoch > 0L) dismissRefresh()
    }
    androidx.compose.runtime.LaunchedEffect(pullRefreshing) {
        if (pullRefreshing) {
            kotlinx.coroutines.delay(10_000)
            if (pullRefreshing) {
                pullRefreshing = false
                com.confused.anikuta.core.designsystem.component.toast.AppToast.show(
                    "No response — check your connection",
                    com.confused.anikuta.core.designsystem.component.toast.AppToastTone.ERROR,
                )
            }
        }
    }

        val ptrState = rememberPullToRefreshState()
        LaunchedEffect(uiState) { dismissRefresh() }
        PullToRefreshBox(
            isRefreshing = pullRefreshing,
            onRefresh = {
                pullRefreshing = true
                viewModel.refreshCurrent()
            },
            state = ptrState,
            // ROUND 174 (T1.4): the user's animation order — the colorful
            // jumping dots replace the default indicator (one loading
            // language with the load-more footer).
            // ROUND 175 (F1+F3 — THE GATE + THE FOLLOW): the M3 default
            // indicator gates itself on isRefreshing INTERNALLY; a custom
            // lambda composes UNCONDITIONALLY — the v1.1.110 dots rendered
            // always. THE SHAPE: the lambda always composes (the drag needs
            // the live fraction), the CONTENT gates — idle renders nothing,
            // the drag previews the capsule following the finger (F3), the
            // refresh holds the resting capsule while the dots jump.
            indicator = {
                val dragFraction = ptrState.distanceFraction
                if (pullRefreshing || dragFraction > 0.01f) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        com.confused.anikuta.core.designsystem.component.RefreshCapsuleIndicator(
                            dragFraction = if (pullRefreshing) 1f else dragFraction,
                            refreshing = pullRefreshing,
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
        Box(modifier = Modifier.fillMaxSize().nestedScroll(topBarRevealConnection)) {
            // D-242-fix3: Show recents ABOVE the results (collapsed by default)
            // when results are displayed. Previously recents only showed in Idle
            // state — they disappeared as soon as results loaded.
            //
            // D-305: mode-consistent rendering. The sealed UI state is shared by
            // both modes, so an AniList state must NEVER render in Extension mode
            // and vice versa. A mismatch can only be transient (every mode/source
            // change launches a fresh load via onSourceChange), so it renders as
            // Loading until the matching state lands — previously a stale
            // cross-mode state rendered (e.g. AniList results inside the
            // Extension tab after a fast switch).
            val effectiveState = when (source) {
                SearchSource.ANILIST -> when (uiState) {
                    is SearchUiState.ExtensionSuccess,
                    is SearchUiState.ExtensionBrowseSuccess,
                    is SearchUiState.ExtensionBrowseLoading, // D-387: extension-only state
                    is SearchUiState.ExtensionError,
                    is SearchUiState.ExtensionEmpty,
                    SearchUiState.ExtensionNotAvailable,
                    is SearchUiState.ExtensionNoBrowse,
                    is SearchUiState.CloudflareBlocked -> SearchUiState.Loading
                    else -> uiState
                }
                SearchSource.EXTENSION -> when (uiState) {
                    is SearchUiState.Success,
                    SearchUiState.Empty,
                    SearchUiState.Error -> SearchUiState.Loading
                    else -> uiState
                }
            }
            when (effectiveState) {
                is SearchUiState.Idle -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(top = 0.dp, bottom = bottomBarClearance(110.dp)), // D-563: inset-aware
                    ) {
                        if (showRecentsPref && recents.isNotEmpty()) {
                            RecentSearchesCard(
                                recents = recents,
                                onPick = viewModel::onPickRecent,
                                onRemove = viewModel::onRemoveRecent,
                                onClear = viewModel::onClearRecents,
                            )
                        } else {
                            SearchPromptCard(
                                title = "Search anime",
                                description = if (source == SearchSource.EXTENSION) {
                                    "Select an extension source to browse its catalog."
                                } else {
                                    "Find series on AniList by title. Tap a result to view details."
                                },
                                icon = Icons.AutoMirrored.Filled.ManageSearch,
                            )
                        }
                    }
                }

                SearchUiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }

                SearchUiState.Empty -> SearchPromptCard(
                    title = "No results",
                    description = "Try a different title or sort option.",
                    icon = Icons.Filled.SearchOff,
                )

                SearchUiState.Error -> SearchPromptCard(
                    title = "AniList is being a tsundere",
                    description = "It won't share results right now. Try again in a moment.",
                    icon = Icons.Filled.SentimentDissatisfied,
                )

                SearchUiState.ExtensionNotAvailable -> SearchPromptCard(
                    title = "No extension source selected",
                    description = "Tap the Extension button at the top to pick a source to browse.",
                    icon = Icons.Filled.HourglassEmpty,
                )

                // Session 3 (CloudStream): the provider has no browse page — it
                // is search-only. Prompt to type, NOT an error/retry card.
                is SearchUiState.ExtensionNoBrowse -> {
                    val nb = effectiveState as SearchUiState.ExtensionNoBrowse
                    SearchPromptCard(
                        title = "${nb.sourceName} is search-only",
                        description = "This source has no browse page. Type a query above to search it.",
                        icon = Icons.Filled.HourglassEmpty,
                    )
                }

                is SearchUiState.ExtensionError -> {
                    val msg = (effectiveState as SearchUiState.ExtensionError).message
                    SearchPromptCard(
                        title = "Source error",
                        description = msg,
                        icon = Icons.Filled.SentimentDissatisfied,
                        actionLabel = "Retry",
                        onAction = { viewModel.retryExtensionSearch() },
                    )
                }

                is SearchUiState.CloudflareBlocked -> {
                    // D-209+D-212: Cloudflare blocked the request + the headless solver failed.
                    // D-212: shorter description + switched button colors (Refresh=primary,
                    // Open in WebView=tertiary — the user asked to switch them).
                    val cf = effectiveState as SearchUiState.CloudflareBlocked
                    SearchPromptCard(
                        title = "Cloudflare protection",
                        description = "${cf.sourceName} is behind Cloudflare. Solve it in " +
                            "the WebView, then come back.",
                        icon = Icons.Filled.Security,
                        actionLabel = "Refresh",
                        onAction = { viewModel.retryExtensionSearch() },
                        secondaryActionLabel = "Open in WebView",
                        onSecondaryAction = {
                            viewModel.onOpenWebView()
                            onOpenCloudflareWebView(cf.url, cf.sourceName, cloudflareWebViewUserAgent)
                        },
                    )
                }

                is SearchUiState.ExtensionEmpty -> {
                    // D-209+D-210+D-212: extension returned 0 results — shorter description +
                    // switched button colors (Refresh=primary, Open in WebView=tertiary).
                    val ee = effectiveState as SearchUiState.ExtensionEmpty
                    SearchPromptCard(
                        title = "No results from ${ee.sourceName}",
                        description = "0 results. If Cloudflare-protected, solve it in the WebView.",
                        icon = Icons.Filled.SearchOff,
                        actionLabel = "Refresh",
                        onAction = { viewModel.retryExtensionSearch() },
                        secondaryActionLabel = if (ee.sourceUrl != null) "Open in WebView" else null,
                        onSecondaryAction = if (ee.sourceUrl != null) {
                            {
                                viewModel.onOpenWebView()
                                onOpenCloudflareWebView(ee.sourceUrl, ee.sourceName, cloudflareWebViewUserAgent)
                            }
                        } else null,
                    )
                }

                is SearchUiState.Success -> {
                    val state = effectiveState as SearchUiState.Success
                    ResultsGrid(
                        results = state.results,
                        gridState = gridState,
                        onResultTap = onNavigateToDetails,
                        // Task 61 (round 21): the approach-bottom load-more.
                        loadingMore = state.loadingMore,
                        canLoadMore = state.hasMore,
                        onLoadMore = viewModel::loadMore,
                        titleStyle = resultTitleStyle,
                        showRating = showRating,
                        showDetails = showDetails,
                        // D-248: recents coexist with the default/trending results — shown as
                        // the grid's header (scrolls away with content; the top bar collapses
                        // to title + compact search bar). They hide only when the user
                        // actually searches (query non-blank → Loading).
                        recentsHeader = if (showRecentsPref && query.isBlank() && recents.isNotEmpty()) {
                            RecentsHeaderData(recents, viewModel::onPickRecent, viewModel::onRemoveRecent, viewModel::onClearRecents)
                        } else null,
                    )
                }

                is SearchUiState.DataSourceSuccess -> {
                    val state = effectiveState as SearchUiState.DataSourceSuccess
                    DataSourceResultsGrid(
                        results = state.results,
                        gridState = gridState,
                        onResultTap = { result ->
                            // ROUND 212: manga metadata results hand off to a
                            // Mihon source search (metadata carries no chapters)
                            // — the video details route below stays for TMDB/
                            // TVmaze/MAL-anime/Simkl.
                            if (result.mediaType == "manga") {
                                handOffResult = result
                                return@DataSourceResultsGrid
                            }
                            // ROUND 169 (the device order): the tap opens the
                            // DETAILS PAGE of the tapped source.
                            // ROUND 170 (THE DETAILS UNIFICATION): the tap
                            // builds the SYNTHETIC AniListAnime and rides the
                            // standard details route — the ONE details page
                            // for every source (the device order). The VM
                            // decodes the negative id and renders the DB's
                            // metadata axis.
                            // ROUND 171: the FULL result persists first (the
                            // details route reads the DB's data axis).
                            viewModel.persistMetadataContent(result)
                            val synthetic = com.confused.anikuta.core.anilist.model.AniListAnime(
                                id = result.syntheticAniListId(),
                                title = com.confused.anikuta.core.anilist.model.AnimeTitle(
                                    romaji = result.title,
                                    english = result.title,
                                ),
                                coverImage = com.confused.anikuta.core.anilist.model.CoverImage(
                                    large = result.posterUrl,
                                    extraLarge = result.posterUrl,
                                ),
                                averageScore = result.rating?.times(10)?.toInt(),
                                description = result.overview,
                                seasonYear = result.year,
                            )
                            onNavigateToDetails(synthetic)
                        },
                        loadingMore = state.loadingMore,
                        canLoadMore = state.hasMore,
                        onLoadMore = viewModel::loadMore,
                        recentsHeader = if (showRecentsPref && query.isBlank() && recents.isNotEmpty()) {
                            RecentsHeaderData(recents, viewModel::onPickRecent, viewModel::onRemoveRecent, viewModel::onClearRecents)
                        } else null,
                        titleStyle = resultTitleStyle,
                        showRating = showRating,
                        showDetails = showDetails,
                        columnsOverride = gridColumns,
                    )
                }
                is SearchUiState.ExtensionSuccess -> {
                    val state = effectiveState as SearchUiState.ExtensionSuccess
                    ExtensionResultsGrid(
                        results = state.results,
                        gridState = gridState,
                        onResultTap = { anime ->
                            onNavigateToExtensionAnime(
                                anime.sourceId,
                                anime.sourceKey,
                                anime.url,
                                anime.title,
                                anime.thumbnailUrl,
                                anime.year,
                            )
                        },
                        // Task 61 (round 21): the approach-bottom load-more.
                        loadingMore = state.loadingMore,
                        canLoadMore = state.hasMore,
                        onLoadMore = viewModel::loadMore,
                        titleStyle = resultTitleStyle,
                        showDetails = showDetails,
                        recentsHeader = if (showRecentsPref && query.isBlank() && recents.isNotEmpty()) {
                            RecentsHeaderData(recents, viewModel::onPickRecent, viewModel::onRemoveRecent, viewModel::onClearRecents)
                        } else null,
                    )
                }

                // D-387 (round 25 — the PHASED browse): the progressive loading
                // state — the category skeleton renders IMMEDIATELY (titles +
                // shimmer rows), and each row fills in the moment its shelf's
                // response lands. A small status line counts the fill progress
                // ("what it is doing"); the final result graduates to
                // ExtensionBrowseSuccess below.
                is SearchUiState.ExtensionBrowseLoading -> {
                    val browse = effectiveState as SearchUiState.ExtensionBrowseLoading
                    ExtensionBrowseProgressiveList(
                        slots = browse.slots,
                        listState = browseListState,
                        providerName = browse.sourceName,
                        onNavigateToCategory = onNavigateToCategory,
                        onResultTap = { anime ->
                            onNavigateToExtensionAnime(
                                anime.sourceId,
                                anime.sourceKey,
                                anime.url,
                                anime.title,
                                anime.thumbnailUrl,
                                anime.year,
                            )
                        },
                        recentsHeader = if (showRecentsPref && query.isBlank() && recents.isNotEmpty()) {
                            RecentsHeaderData(recents, viewModel::onPickRecent, viewModel::onRemoveRecent, viewModel::onClearRecents)
                        } else null,
                    )
                }

                // Task 44: SECTIONED CloudStream browse — every provider shelf
                // ("Latest Updated", "Most Popular", …) renders as its own titled
                // horizontal row (the device round-3 "sections in row format"
                // request); search results stay the flat grid above.
                is SearchUiState.ExtensionBrowseSuccess -> {
                    val browse = effectiveState as SearchUiState.ExtensionBrowseSuccess
                    ExtensionBrowseSections(
                        sections = browse.sections,
                        listState = browseListState,
                        // Task 61 (round 21): the provider's name + the shelf's
                        // ORIGINAL index — tapping a section TITLE opens the
                        // category subpage (heading + grid + infinite scroll).
                        providerName = browse.sourceName,
                        onNavigateToCategory = onNavigateToCategory,
                        onResultTap = { anime ->
                            onNavigateToExtensionAnime(
                                anime.sourceId,
                                anime.sourceKey,
                                anime.url,
                                anime.title,
                                anime.thumbnailUrl,
                                anime.year,
                            )
                        },
                        recentsHeader = if (showRecentsPref && query.isBlank() && recents.isNotEmpty()) {
                            RecentsHeaderData(recents, viewModel::onPickRecent, viewModel::onRemoveRecent, viewModel::onClearRecents)
                        } else null,
                    )
                }
            }

            ScrollBlurOverlay(
                scrollOffset = {
                    when (uiState) {
                        is SearchUiState.Success,
                        is SearchUiState.ExtensionSuccess,
                        is SearchUiState.DataSourceSuccess -> {
                            if (gridState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                            else gridState.firstVisibleItemScrollOffset.toFloat()
                        }
                        is SearchUiState.ExtensionBrowseSuccess,
                        is SearchUiState.ExtensionBrowseLoading -> {
                            if (browseListState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                            else browseListState.firstVisibleItemScrollOffset.toFloat()
                        }
                        else -> scrollState.value.toFloat()
                    }
                },
                backgroundColor = MaterialTheme.colorScheme.headerScrim,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
        } // Task 61: closes the PullToRefreshBox wrapper.
    }

    // ── Filter sheet ──
    FilterSheet(
        show = showFilterSheet,
        pendingFilters = pendingFilters,
        appliedSort = sort.apiValue,
        onPendingFiltersChange = viewModel::onPendingFiltersChange,
        onSortChange = { apiValue ->
            SearchSort.entries.firstOrNull { it.apiValue == apiValue }?.let(viewModel::onSortChange)
        },
        onClearAll = viewModel::onClearAllFilters,
        onApply = {
            viewModel.onApplyFilters()
            showFilterSheet = false
        },
        onDismiss = { showFilterSheet = false },
    )

    // ── ROUND 163 (STEP-3): the DATA-SOURCE picker (AniList / TMDB / TVmaze) ──
    if (showDataSourcePicker) {
        DataSourcePickerSheet(
            current = dataSourceKind,
            tmdbEnabled = tmdbEnabled,
            tvmazeEnabled = tvmazeEnabled,
            mangaMode = isMangaMode,
            userDisabled = com.confused.anikuta.core.preferences.SearchPreferences.ALL_DATA_SOURCES - enabledSources,
            onSelect = { kind ->
                showDataSourcePicker = false
                viewModel.onDataSourceChange(kind)
            },
            onDismiss = { showDataSourcePicker = false },
        )
    }

    // The metadata result's PLAYBACK HAND-OFF (the user's priority rule):
    // a data-source result carries no streams — the user picks a CloudStream
    // provider from the EXISTING extension sheet and the title becomes that
    // provider's live search (findInCloudstream on the onSelectCs intercept).
    // ROUND 212: in manga mode the same hand-off picks a MIHON source
    // (findInManga on the onSelectManga intercept) with manga copy.
    val isMangaHandOff = handOffResult?.mediaType == "manga"
    handOffResult?.let { result ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { handOffResult = null },
            title = {
                Text(
                    "Find \"${result.title}\" where?",
                    fontFamily = RobotoFamily,
                    fontWeight = FontWeight.ExtraBold,
                )
            },
            text = {
                Text(
                    if (isMangaHandOff) {
                        "Data sources carry no chapters. Pick a Mihon manga source — " +
                            "the title becomes that source's search."
                    } else {
                        "Data sources carry no streams. Pick a CloudStream provider — " +
                            "the title becomes that provider's search."
                    },
                    fontFamily = RobotoFamily,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    handOffResult = null
                    pendingHandOffTitle = result.title
                    showSourcePicker = true
                }) {
                    Text("Pick a provider", fontFamily = RobotoFamily, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { handOffResult = null }) {
                    Text("Cancel", fontFamily = RobotoFamily)
                }
            },
        )
    }

    // ── Extension source picker sheet ──
    if (showSourcePicker) {
        ExtensionSourcePickerSheet(
            sources = trustedSources,
            sourceIcons = viewModel.sourceIcons.collectAsState().value,
            // Task 46 (device round 5, the double-checkmark bug): BOTH params
            // are now kind-gated symmetrically. The aniyomi id used to be passed
            // unconditionally, so after picking a CloudStream source the sheet
            // showed checkmarks on the (stale) aniyomi row AND the CS row at
            // once. Only the ecosystem the kind flag points at can render a
            // checkmark now; the other side's remembered selection stays
            // persisted for switching back, it just isn't "selected".
            selectedSourceId = if (selectedKind == SelectedSourceKind.ANIYOMI) selectedSourceId else null,
            onSelect = { id ->
                viewModel.onSelectExtensionSource(id)
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false },
            // Session 3: the CloudStream section (hidden entirely when no CS
            // plugins are trusted + loaded — the sheet renders exactly as before).
            csSources = csSources,
            selectedCsProvider = if (selectedKind == SelectedSourceKind.CLOUDSTREAM) selectedCsProvider else null,
            onSelectCs = { name ->
                // ROUND 163 (STEP-3): a pending metadata hand-off routes the
                // provider pick into the playback search instead of a plain
                // mode switch.
                val pending = pendingHandOffTitle
                if (pending != null) {
                    pendingHandOffTitle = null
                    showSourcePicker = false
                    viewModel.findInCloudstream(pending, name)
                } else {
                    viewModel.onSelectCloudstreamSource(name)
                    showSourcePicker = false
                }
            },
            // ROUND 211: in manga mode the sheet shows Mihon sources ONLY
            // (the video ecosystems hidden — they cannot load manga). The
            // gate is the MODE itself (an empty list stays gated).
            mangaMode = isMangaMode,
            mangaSources = mangaSources,
            selectedMangaSourceId = selectedMangaSourceId,
            onSelectManga = { id ->
                // ROUND 212: a pending metadata hand-off routes the pick
                // into the Mihon live search (the manga twin).
                val pending = pendingHandOffTitle
                if (pending != null) {
                    pendingHandOffTitle = null
                    showSourcePicker = false
                    viewModel.findInManga(pending, id)
                } else {
                    viewModel.onSelectMangaSource(id)
                    showSourcePicker = false
                }
            },
        )
    }
}

// ── Results grid ──

// D-248/D-258: everything the results grids need to render the recents card as a header item.
private class RecentsHeaderData(
    val recents: List<String>,
    val onPick: (String) -> Unit,
    val onRemove: (String) -> Unit,
    val onClear: () -> Unit,
)

/**
 * D-395 (round 27): the scroll-delta threshold (px) that trips the top-bar
 * reveal latch — small enough to react to a real gesture frame, large enough
 * to ignore sub-pixel jitter from the horizontal rows' incidental dy noise.
 */
private const val SEARCH_BAR_DELTA_THRESHOLD_PX = 8f

/**
 * D-402 (round 28): the PURE top-bar reveal decision — extracted so the
 * gesture semantics are unit-tested (SearchBarRevealPolicyTest) instead of
 * only provable on a device.
 *
 * ## Compose nested-scroll sign convention (the round-27 bug)
 * `available.y` in [NestedScrollConnection.onPreScroll] is the FINGER /
 * content displacement, NOT the scroll-position delta:
 *  - `dy > 0` = finger moves DOWN = the content drags toward the TOP (and
 *    the material3 PullToRefresh indicator grows on positive y — its source
 *    comments label the branch "Swiping down");
 *  - `dy < 0` = finger moves UP = scrolling DOWN into the content.
 *
 * ## The standard app-bar semantics this encodes
 * | Finger | dy | Mode's scroll position | Result |
 * |--------|----|------------------------|--------|
 * | UP (into the content) | < -t | anywhere | COLLAPSED |
 * | DOWN (toward the top) | > +t | anywhere | VISIBLE |
 * | DOWN (the P2R pull) | > +t | at top | VISIBLE |
 * | — | — | at the very top | VISIBLE (always) |
 * | — | |dy| ≤ t | anywhere | unchanged (dead zone) |
 *
 * @param current the current collapsed state.
 * @param dy the pre-scroll delta's y component (the finger displacement).
 * @param atTop whether the ACTIVE mode's scroll state is at the very top.
 * @param threshold the dead-zone threshold in px.
 * @return the next collapsed state.
 */
internal fun searchBarNextCollapsed(
    current: Boolean,
    dy: Float,
    atTop: Boolean,
    threshold: Float = SEARCH_BAR_DELTA_THRESHOLD_PX,
): Boolean = when {
    atTop -> false // the very top ALWAYS shows the full bar (D-402)
    dy > threshold -> false // finger DOWN (toward the top / P2R pull) → reveal
    dy < -threshold -> true // finger UP (into the content) → collapse
    else -> current // dead zone — keep
}

/**
 * Task 61 (round 21): the approach-bottom threshold — the load-more fires
 * ~2 grid rows (6 items) BEFORE the end, per the user's spec ("as the user
 * scrolls… he is about to reach the bottom, then the pagination will start").
 */
private const val LOAD_MORE_THRESHOLD_ITEMS = 6

/**
 * Task 61 (round 21): the shared approach-bottom trigger for the results
 * grids. Reading [totalItemsCount] / [visibleItemsInfo] in composition
 * subscribes to item-count changes, so after EVERY append the near-bottom
 * check re-runs (the LaunchedEffect keys change) — continuous infinite scroll
 * without snapshotFlow plumbing.
 */
@Composable
private fun ApproachBottomEffect(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    canLoadMore: Boolean,
    onLoadMore: () -> Unit,
) {
    val total = gridState.layoutInfo.totalItemsCount
    val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
    val nearBottom = total > 0 && lastVisible >= total - LOAD_MORE_THRESHOLD_ITEMS
    LaunchedEffect(nearBottom, total, canLoadMore) {
        if (canLoadMore && nearBottom) onLoadMore()
    }
}

/**
 * Task 61 (round 21): the grid's load-more footer — a spinner + "Loading
 * more…" label. Rendered as the grid's last (full-span) item while a page
 * is in flight, so a user who BEATS the approach-bottom pre-fetch sees the
 * loading animation at the bottom (the user's spec).
 */
@Composable
private fun LoadingMoreFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ROUND 176: the resting capsule (the same language, always
        // refreshing).
        com.confused.anikuta.core.designsystem.component.LoadingCapsuleIndicator()
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Loading more…",
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ResultsGrid(
    results: List<AniListAnime>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onResultTap: (AniListAnime) -> Unit,
    recentsHeader: RecentsHeaderData? = null,
    // Task 61 (round 21): the approach-bottom load-more.
    loadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    // ROUND 169: the universality flags (the title style + the details line).
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle =
        com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    showRating: Boolean = true,
    showDetails: Boolean = true,
) {
    ApproachBottomEffect(gridState, canLoadMore, onLoadMore)
    val searchPrefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
    val densityOverride by searchPrefs.gridColumnsFlow.collectAsState()
    LazyVerticalGrid(
        state = gridState,
        columns = if (densityOverride in 1..5) GridCells.Fixed(densityOverride) else GridCells.Fixed(3),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 4.dp,
            bottom = bottomBarClearance(110.dp), // D-563: inset-aware
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (recentsHeader != null) {
            item(key = "recents-header", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                RecentSearchesCard(
                    recents = recentsHeader.recents,
                    onPick = recentsHeader.onPick,
                    onRemove = recentsHeader.onRemove,
                    onClear = recentsHeader.onClear,
                )
            }
        }
        items(results, key = { it.id }) { anime ->
ResultCard(anime, onResultTap, titleStyle, showRating, showDetails)
        }
        // Task 61 (round 21): the load-more footer (full span).
        if (loadingMore) {
            item(
                key = "load-more-footer",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                LoadingMoreFooter()
            }
        }
    }
}

// ════════════════════════════════════════════════════════════════════════
//  ROUND 170 (the device order): THE UNIFIED RESULT CARD — ONE base system
//  for EVERY source (the user: "the underlying base system should be the
//  exact same one — only the difference is the data received"). The three
//  source cards are thin adapters over THIS.
//
//  The placements (the user's spec):
//  - THE RATING PILL — the cover's top-right, the minimal height.
//  - THE OVERLAY style — the gradient carries the YEAR at the title's
//    top-left (a small line ABOVE the title), then the title moved DOWN
//    a bit (the gradient unchanged).
//  - THE BELOW style — the title under the poster; the YEAR sits at the
//    cover's BOTTOM-LEFT (an on-cover overlay chip).
// ════════════════════════════════════════════════════════════════════════

// ── ROUND 170 (THE DETAILS UNIFICATION): the metadata id packing —
//    -(remoteId * 8 + kindIndex) with tmdb=1, tvmaze=2, mal=3, simkl=4;
//    the details VM decodes it, reads the content_details' data axis (the
//    DB linking from the tap), and renders THE ONE details page.
fun DataSourceResult.syntheticAniListId(): Int {
    // ROUND 176 (S1): the FINE TMDB kinds — the movie and TV id sequences
    // numerically overlap; the packed id carries the media type (5 =
    // tmdb_movie, 6 = tmdb_tv) so the two contents never share a main.
    val kindIndex = when (source) {
        DataSourceKind.TMDB -> if (mediaType == "tv") 6 else 5
        DataSourceKind.TVMAZE -> 2
        DataSourceKind.MAL -> 3
        DataSourceKind.SIMKL -> 4
        else -> 7
    }
    return -(remoteId * 8 + kindIndex)
}

data class UnifiedCardModel(
    val title: String,
    val posterUrl: String?,
    val rating: Double? = null, // 0-10
    val year: Int? = null,
    val coverSharedElementKey: String? = null, // the AniList shared-element (experimental)
    val useHeadingColor: Boolean = false,   // the AniList card's LocalCardHeadingColor
)

@Composable
private fun UnifiedResultCard(
    model: UnifiedCardModel,
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle,
    showRating: Boolean,
    showDetails: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = tween(Motion.DurationShort, easing = FastOutSlowInEasing),
        label = "unifiedCardScale",
    )

    val below = titleStyle == com.confused.anikuta.core.preferences.ResultTitleStyle.BELOW

    Column(
        modifier = Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
    ) {
        // ── THE COVER (identical for both styles) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        ) {
            if (model.posterUrl != null) {
                coil3.compose.AsyncImage(
                    model = model.posterUrl,
                    contentDescription = model.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .coverSharedElement(model.coverSharedElementKey),
                )
            }
            // THE OVERLAY style: the gradient + the year + the title INSIDE the
            // cover Box — overlapping the poster (the v1.1.106 regression: the
            // overlay was a SECOND stacked box below the cover, rendering the
            // "transparent cover" artifact the device report rejected).
            if (!below) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .height(52.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                    MaterialTheme.colorScheme.surface,
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    if (showDetails && model.year != null) {
                        Text(
                            text = model.year.toString(),
                            fontFamily = RobotoFamily,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.size(1.dp))
                    Text(
                        text = model.title,
                        fontFamily = RobotoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (model.useHeadingColor) {
                            LocalCardHeadingColor.current.takeIf { it != Color.Unspecified }
                                ?: MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // THE RATING PILL — the cover's top-right (every style, every source).
            if (showRating && model.rating != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                ) {
                    Text(
                        text = "%.1f".format(model.rating),
                        fontFamily = RobotoFamily,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            // THE BELOW style: the YEAR chip at the cover's BOTTOM-LEFT.
            if (below && showDetails && model.year != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                ) {
                    Text(
                        text = model.year.toString(),
                        fontFamily = RobotoFamily,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }

        if (below) {
            // ── THE BELOW: the title under the poster (the year rides the
            //    cover's bottom-left chip above). ──
            Spacer(Modifier.size(6.dp))
            Text(
                text = model.title,
                fontFamily = RobotoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ResultCard(
    anime: AniListAnime,
    onClick: (AniListAnime) -> Unit,
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle =
        com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    showRating: Boolean = true,
    showDetails: Boolean = true,
) {
    val appPrefs = koinInject<com.confused.anikuta.core.preferences.AppPreferences>()
    val transitionKey = if (appPrefs.coverTransitionEnabled) {
        searchCoverKey(anime.coverUrl)
    } else null
    UnifiedResultCard(
        model = UnifiedCardModel(
            title = anime.displayName,
            posterUrl = anime.coverUrl,
            rating = anime.averageScore?.div(10.0),
            year = anime.seasonYear,
            coverSharedElementKey = transitionKey,
            useHeadingColor = true,
        ),
        titleStyle = titleStyle,
        showRating = showRating,
        showDetails = showDetails,
        onClick = { onClick(anime) },
    )
}

// ── ROUND 169: the shared RATING PILL - the cover's top-right corner, the
// minimal height (the user's order: "as small as possible", part of the
// cover itself). Every search card renders it when a rating exists.
@Composable
private fun RatingPill(rating: Double, modifier: Modifier = Modifier) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shadowElevation = 2.dp,
        modifier = modifier.padding(4.dp),
    ) {
        Text(
            text = "%.1f".format(rating),
            fontFamily = RobotoFamily,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

// ── Empty / error / not-available prompt card ──

@Composable
private fun SearchPromptCard(
    title: String,
    description: String,
    icon: ImageVector,
    // D-209: optional primary action button (e.g. "Open in WebView" / "Retry").
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    // D-209: optional secondary action button (e.g. "Refresh" alongside "Open in WebView").
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            fontFamily = RobotoFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            color = LocalCardHeadingColor.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            fontFamily = RobotoFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Normal,
            color = LocalCardDescriptionColor.current.takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // D-209: allow more lines for the longer Cloudflare description.
            maxLines = 8,
            overflow = TextOverflow.Ellipsis,
        )
        // D-209+D-211: action buttons row — both buttons are filled (not outlined),
        // less rounded corners (4dp), proper coloring. Primary action = primary color,
        // secondary action = tertiary color (filled, not outlined).
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(actionLabel, fontFamily = RobotoFamily, fontWeight = FontWeight.ExtraBold)
                }
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    Button(
                        onClick = onSecondaryAction,
                        shape = RoundedCornerShape(4.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.tertiary,
                            contentColor = MaterialTheme.colorScheme.onTertiary,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(secondaryActionLabel, fontFamily = RobotoFamily, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

// ── Extension results grid (browse a source's popular/latest) ──

@Composable
private fun ExtensionResultsGrid(
    results: List<ExtensionAnime>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onResultTap: (ExtensionAnime) -> Unit,
    recentsHeader: RecentsHeaderData? = null,
    // Task 61 (round 21): the approach-bottom load-more.
    loadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    // ROUND 169: the universality flags (the title style + the details line).
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle =
        com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    showRating: Boolean = true,
    showDetails: Boolean = true,
) {
    // D-304 defense-in-depth: even though the ViewModel dedupes by URL, the
    // grid keys rows by "sourceId:url" — a duplicate would CRASH LazyGrid
    // (device-reported IllegalArgumentException). Dedupe again at render time
    // so no future code path can reintroduce the crash.
    val distinctResults = remember(results) {
        // Session 3: the identity is sourceKey-first (cloudstream:<provider>) with the
        // aniyomi Long id as fallback — unique across BOTH ecosystems.
        results.distinctBy { "${it.sourceKey ?: it.sourceId}:${it.url}" }
    }
    ApproachBottomEffect(gridState, canLoadMore, onLoadMore)
    val searchPrefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
    val densityOverride by searchPrefs.gridColumnsFlow.collectAsState()
    LazyVerticalGrid(
        state = gridState,
        columns = if (densityOverride in 1..5) GridCells.Fixed(densityOverride) else GridCells.Fixed(3),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 4.dp,
            bottom = bottomBarClearance(110.dp), // D-563: inset-aware
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (recentsHeader != null) {
            item(key = "recents-header", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                RecentSearchesCard(
                    recents = recentsHeader.recents,
                    onPick = recentsHeader.onPick,
                    onRemove = recentsHeader.onRemove,
                    onClear = recentsHeader.onClear,
                )
            }
        }
        items(distinctResults, key = { "${it.sourceKey ?: it.sourceId}:${it.url}" }) { anime ->
            val prefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
            ExtensionResultCard(
                anime,
                onResultTap,
                prefs.resultTitleStyleFlow.collectAsState().value,
                prefs.showDetailsLineFlow.collectAsState().value,
            )
        }
        // Task 61 (round 21): the load-more footer (full span).
        if (loadingMore) {
            item(
                key = "load-more-footer",
                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
            ) {
                LoadingMoreFooter()
            }
        }
    }
}

// ── Sectioned CloudStream browse (Task 44: shelves as titled rows) ──────────

/**
 * The sectioned CloudStream browse view: one titled horizontal row of cards per
 * provider shelf ("Latest Updated", "Most Popular", …) — the device round-3
 * "popular, latest and other sections in row format" request. Cards reuse the
 * flat-grid [ExtensionResultCard] at a fixed row width; taps route through the
 * same extension-details navigation.
 */
/**
 * D-387 (round 25 — the PHASED browse loading list): renders the progressive
 * [SearchUiState.ExtensionBrowseLoading] state.
 *
 * Visual contract (the round-25 spec): "it will first of all load up all the
 * categories, then load up all the contents; while it is doing that it will
 * show the beautiful animation of what it is doing; after everything has been
 * loaded it will show all the results properly; after showing the results it
 * will start to load up the cover images."
 *  - the CATEGORY STRUCTURE renders immediately (titles from the pre-merged
 *    skeleton — same shape as the final result);
 *  - unfilled rows show a SHIMMER row of placeholder cards (the CORE_RULES
 *    §22 pattern: a reversed alpha pulse on surfaceVariant blocks — cheap,
 *    60fps-safe, theme-adaptive; mirrors feature/anime-browse's BrowseSkeleton);
 *  - each row FILLS IN the moment its shelf's response lands (the slowest
 *    shelf no longer gates the page);
 *  - a status line above the rows counts the progress ("Loading categories —
 *    2 of 7") — the visible "what it is doing";
 *  - covers (the spec's phase 4) load via Coil with crossfade as the real
 *    cards compose — unchanged.
 */
@Composable
private fun ExtensionBrowseProgressiveList(
    slots: List<ExtensionBrowseSlot>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onResultTap: (ExtensionAnime) -> Unit,
    recentsHeader: RecentsHeaderData? = null,
    providerName: String = "",
    onNavigateToCategory: (providerName: String, sectionTitle: String, sectionIndex: Int) -> Unit = { _, _, _ -> },
) {
    // The shimmer pulse — ONE infinite transition for the WHOLE list (the
    // alpha is read inside each placeholder's background draw; alpha-only =
    // draw-phase cheap, no per-frame recomposition).
    val transition = rememberInfiniteTransition(label = "browseShimmer")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "browseShimmerAlpha",
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomBarClearance(110.dp)), // D-563: inset-aware
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (recentsHeader != null) {
            item(key = "recents-header") {
                RecentSearchesCard(
                    recents = recentsHeader.recents,
                    onPick = recentsHeader.onPick,
                    onRemove = recentsHeader.onRemove,
                    onClear = recentsHeader.onClear,
                )
            }
        }

        slots.forEachIndexed { slotIndex, slot ->
            item(key = "slot-$slotIndex-${slot.title}") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Title row — tappable to the category subpage ONLY once the
                    // row has content (a skeleton row has nothing to paginate).
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .let { base ->
                                if (slot.results != null) {
                                    base
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onNavigateToCategory(providerName, slot.title, slot.shelfIndex)
                                        }
                                        .padding(vertical = 2.dp)
                                } else {
                                    base.padding(vertical = 2.dp)
                                }
                            },
                    ) {
                        Text(
                            text = slot.title,
                            fontFamily = RobotoFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalCardHeadingColor.current.takeIf { it != Color.Unspecified }
                                ?: MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.width(8.dp))
                        // The "what it is doing" tell: a tiny spinner while THIS
                        // row is still fetching.
                        if (slot.results == null) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (slot.results == null) {
                        // The shimmer placeholder row — 5 cards of the real card
                        // geometry (110dp wide, 2:3, 12dp corners) + a ghost title
                        // block per card, so the skeleton mirrors the real layout.
                        // (See ShimmerCardsRow — kept as its own composable.)
                        ShimmerCardsRow(pulse)
                    } else {
                        // Filled — the real row (same rendering as the success
                        // list: row-scoped dedupe is already applied upstream).
                        val distinct = remember(slot.results) {
                            slot.results.distinctBy { "${it.sourceKey ?: it.sourceId}:${it.url}" }
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            lazyRowItems(
                                distinct,
                                key = { "${it.sourceKey ?: it.sourceId}:${it.url}" },
                            ) { anime ->
                                Box(modifier = Modifier.width(110.dp)) {
                                    val prefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
                                    ExtensionResultCard(
                                        anime,
                                        onResultTap,
                                        prefs.resultTitleStyleFlow.collectAsState().value,
                                        prefs.showDetailsLineFlow.collectAsState().value,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // The overall progress status line — "what it is doing" at a glance
        // (stays while ANY row is unfilled; disappears with the last fill).
        if (slots.any { it.results == null }) {
            item(key = "browse-loading-status") {
                val filled = slots.count { it.results != null }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Loading categories — $filled of ${slots.size}",
                        fontFamily = RobotoFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * D-387: the shimmer placeholder row of the progressive browse — five cards
 * with the REAL card geometry (110dp × 2:3, 12dp corners) pulsing on
 * surfaceVariant, plus a ghost title block under each, so the skeleton
 * mirrors the layout it is about to become (CORE_RULES §22).
 */
@Composable
private fun ShimmerCardsRow(pulse: Float) {
    val block = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulse)
    val cardShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(5) {
            Column {
                Box(
                    modifier = Modifier
                        .width(110.dp)
                        .aspectRatio(2f / 3f)
                        .clip(cardShape)
                        .background(block),
                )
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(70.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(block.copy(alpha = pulse * 0.8f)),
                )
            }
        }
    }
}

@Composable
private fun ExtensionBrowseSections(
    sections: List<ExtensionBrowseSection>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onResultTap: (ExtensionAnime) -> Unit,
    recentsHeader: RecentsHeaderData? = null,
    // Task 61 (round 21): the category subpages — tapping a section's TITLE
    // opens that category's page (heading + grid + infinite scroll).
    providerName: String = "",
    onNavigateToCategory: (providerName: String, sectionTitle: String, sectionIndex: Int) -> Unit = { _, _, _ -> },
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomBarClearance(110.dp)), // D-563: inset-aware
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (recentsHeader != null) {
            item(key = "recents-header") {
                RecentSearchesCard(
                    recents = recentsHeader.recents,
                    onPick = recentsHeader.onPick,
                    onRemove = recentsHeader.onRemove,
                    onClear = recentsHeader.onClear,
                )
            }
        }

        sections.forEachIndexed { sectionIndex, section ->
            item(key = "section-$sectionIndex-${section.title}") {
                // D-304 defense-in-depth: dedupe within the row so LazyRow keys
                // stay unique even if a future code path reintroduces dupes.
                val distinct = remember(section) {
                    section.results.distinctBy { "${it.sourceKey ?: it.sourceId}:${it.url}" }
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Task 61 (round 21): the TITLE is now a touch target —
                    // tapping it opens the category's subpage (heading + grid
                    // + infinite scroll); the shelf's ORIGINAL provider index
                    // (captured before the random shuffle) identifies it.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                onNavigateToCategory(providerName, section.title, section.shelfIndex)
                            }
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            text = section.title,
                            fontFamily = RobotoFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = LocalCardHeadingColor.current.takeIf { it != Color.Unspecified }
                                ?: MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        lazyRowItems(
                            distinct,
                            key = { "${it.sourceKey ?: it.sourceId}:${it.url}" },
                        ) { anime ->
                            Box(modifier = Modifier.width(110.dp)) {
                                val rowPrefs = org.koin.compose.koinInject<com.confused.anikuta.core.preferences.SearchPreferences>()
                                ExtensionResultCard(
                                    anime,
                                    onResultTap,
                                    rowPrefs.resultTitleStyleFlow.collectAsState().value,
                                    rowPrefs.showDetailsLineFlow.collectAsState().value,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionResultCard(
    anime: ExtensionAnime,
    onClick: (ExtensionAnime) -> Unit,
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle =
        com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    showDetails: Boolean = true,
) {
    val appPrefs = koinInject<com.confused.anikuta.core.preferences.AppPreferences>()
    val transitionKey = if (appPrefs.coverTransitionEnabled) {
        searchCoverKey(anime.thumbnailUrl)
    } else null
    UnifiedResultCard(
        model = UnifiedCardModel(
            title = anime.title,
            posterUrl = anime.thumbnailUrl,
            rating = null,
            year = anime.year,
            coverSharedElementKey = transitionKey,
        ),
        titleStyle = titleStyle,
        showRating = false,
        showDetails = showDetails,
        onClick = { onClick(anime) },
    )
}


// ── ROUND 163 (STEP-3): the metadata results grid (TMDB / TVmaze) ───────────

@Composable
private fun DataSourceResultsGrid(
    results: List<DataSourceResult>,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onResultTap: (DataSourceResult) -> Unit,
    loadingMore: Boolean = false,
    canLoadMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    recentsHeader: RecentsHeaderData? = null,
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle =
        com.confused.anikuta.core.preferences.ResultTitleStyle.OVERLAY,
    // ROUND 168 (Phase G): the user's customization set.
    showRating: Boolean = true,
    showDetails: Boolean = true,
    columnsOverride: Int = 0, // 0 = the adaptive default (3); 1-5 = the fixed counts
) {
    // ROUND 165: THE SHARED SKELETON — the same LazyGridState the AniList and
    // the extension grids use, so the top bar's collapse, the recents header
    // and the approach-bottom load-more behave IDENTICALLY for the data
    // sources (the v1.1.101 device verdict: "the front end should stay
    // exactly the same regardless of anything").
    ApproachBottomEffect(gridState, canLoadMore, onLoadMore)
    LazyVerticalGrid(
        state = gridState,
        columns = if (columnsOverride in 1..5) GridCells.Fixed(columnsOverride) else GridCells.Fixed(3),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = 4.dp,
            bottom = bottomBarClearance(110.dp),
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (recentsHeader != null) {
            item(key = "recents-header", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                RecentSearchesCard(
                    recents = recentsHeader.recents,
                    onPick = recentsHeader.onPick,
                    onRemove = recentsHeader.onRemove,
                    onClear = recentsHeader.onClear,
                )
            }
        }
        items(results, key = { "${it.source.id}-${it.mediaType}-${it.remoteId}" }) { result ->
            DataSourceResultCard(result, onResultTap, titleStyle, showRating, showDetails)
        }
        if (loadingMore) {
            item(key = "ds-load-more-footer", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                LoadingMoreFooter()
            }
        }
        // ROUND 172: the honest end-cap — the one-shot sources (TVmaze/
        // Simkl) never paginate; the user sees the list is COMPLETE, not
        // broken (the device report: "scrolling to the very bottom did not
        // load any more new results").
        if (!loadingMore && !canLoadMore && results.isNotEmpty()) {
            item(key = "ds-end-cap", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text(
                    text = "That's every result",
                    fontFamily = com.confused.anikuta.core.designsystem.theme.RobotoFamily,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun DataSourceResultCard(
    result: DataSourceResult,
    onClick: (DataSourceResult) -> Unit,
    titleStyle: com.confused.anikuta.core.preferences.ResultTitleStyle,
    showRating: Boolean = true,
    showDetails: Boolean = true,
) {
    UnifiedResultCard(
        model = UnifiedCardModel(
            title = result.title,
            posterUrl = result.posterUrl,
            rating = result.rating,
            year = result.year,
        ),
        titleStyle = titleStyle,
        showRating = showRating,
        showDetails = showDetails,
        onClick = { onClick(result) },
    )
}
