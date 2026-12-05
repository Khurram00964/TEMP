package com.confused.anikuta.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.confused.anikuta.core.common.HapticHelper
import com.confused.anikuta.core.content.home.HomeAvailability
import com.confused.anikuta.core.content.home.HomeFeedMode
import com.confused.anikuta.core.content.home.HomeFeedPlanner
import com.confused.anikuta.core.content.home.HomeSource
import com.confused.anikuta.core.content.home.HomeType
import com.confused.anikuta.core.designsystem.component.CollapsingHeader
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.component.toast.AppToast
import com.confused.anikuta.core.designsystem.component.toast.AppToastTone
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.preferences.HomeAirsSource
import com.confused.anikuta.core.preferences.HomePreferences
import com.confused.anikuta.core.preferences.SearchPreferences
import com.confused.anikuta.core.trackerapi.TrackerKeys
import com.confused.anikuta.core.trackersimkl.SimklPreferences
import com.confused.anikuta.settings.search.SettingsHighlightTarget
import com.confused.anikuta.settings.search.rememberSettingsAnchorScroll
import org.koin.compose.koinInject
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.core.designsystem.theme.headerScrim
import androidx.compose.material3.Switch

/**
 * ROUND 186 (CHUNK 3 - the home data system): Settings -> Home page.
 *
 * The user's order: the Home page gets a Data subcategory with the
 * SOURCE-or-TYPE picker. The selection rows are the LIST FORMAT the user
 * approved in the round-164 device round ("it was shown properly there. It
 * was perfect") - the icon tile, the bold name, the check, the accent border
 * on the selected row. Recovered from release/1.1.103 and animated.
 *
 * - BY TYPE (the default): what the home shows - the six types.
 * - BY SOURCE: where it comes from - the five providers.
 * Both apply INSTANTLY (the home re-derives its feed on the flow).
 *
 * THE HONESTY RULE: an item that cannot contribute right now (its source is
 * off in the Search settings, Simkl is not linked, the TMDB key is blank)
 * shows WHY, in the same words the home will show - never a silent no-op.
 */
@Composable
fun HomePageSettingsScreen(
    onBack: () -> Unit,
    homePreferences: HomePreferences,
    searchPreferences: SearchPreferences,
    highlightAnchor: String? = null,
    onOpenSearchDataSources: () -> Unit = {},
) {
    val modeId by homePreferences.feedModeFlow.collectAsState()
    val types by homePreferences.selectedTypesFlow.collectAsState()
    val sources by homePreferences.selectedSourcesFlow.collectAsState()
    val enabledSources by searchPreferences.enabledDataSourcesFlow.collectAsState()
    val airsSource by homePreferences.airsSource.collectAsState()
    val airsTodayEnabled by homePreferences.airsTodayEnabled.collectAsState()
    val simklPreferences = koinInject<SimklPreferences>()
    val context = LocalContext.current

    val bySource = modeId == HomePreferences.FEED_MODE_SOURCE
    val selection = if (bySource) sources else types
    val availability = HomeAvailability(
        enabledSources = enabledSources,
        tmdbConfigured = TrackerKeys.TMDB_API_KEY.isNotBlank(),
        simklLinked = simklPreferences.isLinked,
    )
    // The SAME plan the home runs - the screen and the home never disagree
    // about what is selected and what can contribute.
    val plan = remember(modeId, selection, availability) {
        HomeFeedPlanner.plan(
            if (bySource) HomeFeedMode.BY_SOURCE else HomeFeedMode.BY_TYPE,
            selection,
            availability,
        )
    }

    // The at-least-one guard's answer (the last selected item refuses OFF).
    var refusedTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(refusedTick) {
        if (refusedTick > 0) AppToast.show("At least one stays on.", AppToastTone.NEUTRAL)
    }

    val toggle: (String, Boolean) -> Unit = { id, on ->
        val before = if (bySource) sources else types
        val after = homePreferences.updateFeedSelection(modeId, id, on)
        HapticHelper.lightTick(context)
        if (after == before && !on) refusedTick++
    }

    val lazyListState = rememberLazyListState()
    val collapsed = lazyListState.firstVisibleItemScrollOffset > 20 ||
        lazyListState.firstVisibleItemIndex > 0

    // D-558: the settings-search landing - the Data card / the Airs card.
    val anchorIndex = remember {
        mapOf(ANCHOR_DATA to 1, ANCHOR_AIRS to 3)
    }
    rememberSettingsAnchorScroll(highlightAnchor, { anchorIndex[it] }, lazyListState)

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.screenBackground)) {
        Column(modifier = Modifier.fillMaxSize()) {
            CollapsingHeader(
                title = "Home page",
                collapsed = collapsed,
                onBack = onBack,
            )

            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // ── SECTION: Data (the SOURCE-or-TYPE picker) ──
                    item { SettingsSectionLabel("Data") }
                    item {
                        SettingsHighlightTarget(anchorId = ANCHOR_DATA, activeAnchor = highlightAnchor) {
                            SettingsCard {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(
                                        text = "What the home shows",
                                        fontFamily = RobotoFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Pick what to see, or where it comes from. Applied instantly.",
                                        fontFamily = RobotoFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.size(10.dp))
                                    SegmentedToggle(
                                        options = listOf("By type", "By source"),
                                        selectedIndex = if (bySource) 1 else 0,
                                        onSelect = { index ->
                                            HapticHelper.lightTick(context)
                                            homePreferences.setFeedMode(
                                                if (index == 1) HomePreferences.FEED_MODE_SOURCE
                                                else HomePreferences.FEED_MODE_TYPE,
                                            )
                                        },
                                    )
                                    Spacer(Modifier.size(12.dp))

                                    // The list cross-fades between the two vocabularies.
                                    Crossfade(targetState = bySource, label = "home_data_mode") { sourceMode ->
                                        val rows = if (sourceMode) SOURCE_ROWS else TYPE_ROWS
                                        val current = if (sourceMode) sources else types
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            rows.forEach { row ->
                                                val blocked = blockedReasonFor(row, sourceMode, availability)
                                                HomePickRowView(
                                                    row = row,
                                                    selected = row.id in current,
                                                    blockedReason = blocked,
                                                    onClick = {
                                                        if (blocked == null) {
                                                            toggle(row.id, row.id !in current)
                                                        } else if (blocked.isSourceOff) {
                                                            // The one place the switch lives: jump there.
                                                            HapticHelper.lightTick(context)
                                                            onOpenSearchDataSources()
                                                        } else {
                                                            AppToast.show(blocked.text, AppToastTone.NEUTRAL)
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    // The honest notes: the SAME lines the home shows.
                                    if (plan.issues.isNotEmpty()) {
                                        Spacer(Modifier.size(10.dp))
                                    }
                                    plan.issues.forEach { issue ->
                                        Text(
                                            text = "${issue.source.label} ${issue.message}",
                                            fontFamily = RobotoFamily,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    if (plan.issues.any { it.message == HomeFeedPlanner.MESSAGE_SOURCE_OFF }) {
                                        Text(
                                            text = "Open Search settings",
                                            fontFamily = RobotoFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .clickable { onOpenSearchDataSources() },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // ── SECTION: Airs today (the round-151 hub row, moved here) ──
                    item { SettingsSectionLabel("Airs today") }
                    item {
                        SettingsHighlightTarget(anchorId = ANCHOR_AIRS, activeAnchor = highlightAnchor) {
                            SettingsCard {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(
                                        text = "Airs today source",
                                        fontFamily = RobotoFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Where the timeline's rows come from.",
                                        fontFamily = RobotoFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.size(10.dp))
                                    listOf(
                                        HomeAirsSource.LIBRARY to "Episodes scheduled for your library",
                                        HomeAirsSource.GLOBAL to "AniList's airing schedule",
                                    ).forEach { (candidate, subtitle) ->
                                        val selected = airsSource == candidate
                                        HomePickRowView(
                                            row = HomePickRow(candidate.displayName, candidate.displayName, subtitle),
                                            selected = selected,
                                            blockedReason = null,
                                            onClick = {
                                                HapticHelper.lightTick(context)
                                                homePreferences.setAirsSource(candidate)
                                            },
                                            iconless = true,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // ROUND 190 (the user's order): the section's own switch.
                    item {
                        SettingsCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Show Airs today",
                                        fontFamily = RobotoFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "The airing timeline on the home page.",
                                        fontFamily = RobotoFamily,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = airsTodayEnabled,
                                    onCheckedChange = { homePreferences.setAirsTodayEnabled(it) },
                                )
                            }
                        }
                    }
                }

                ScrollBlurOverlay(
                    scrollOffset = {
                        if (lazyListState.firstVisibleItemIndex > 0) Float.MAX_VALUE
                        else lazyListState.firstVisibleItemScrollOffset.toFloat()
                    },
                    backgroundColor = MaterialTheme.colorScheme.headerScrim,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }
}

// ── The anchors ────────────────────────────────────────────────────────────

private const val ANCHOR_DATA = "home_data"
private const val ANCHOR_AIRS = "home_airs"

// ── The two vocabularies ───────────────────────────────────────────────────

/** One selectable row - a type (an icon) or a source (its real logo). */
private data class HomePickRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector? = null,
    val logoRes: Int? = null,
)

private val TYPE_ROWS = listOf(
    HomePickRow(HomeType.ANIME.id, "Anime", "AniList trending + MAL's popular", Icons.Filled.AutoAwesome),
    HomePickRow(HomeType.MOVIES.id, "Movies", "TMDB trending films (+ Simkl once linked)", Icons.Filled.Theaters),
    HomePickRow(
        HomeType.WESTERN_SERIES.id, "Western series",
        "TMDB shows + today's TV lineup on TVmaze", Icons.Filled.Tv,
    ),
    HomePickRow(HomeType.DONGHUA.id, "Donghua", "Chinese animation - AniList + TMDB", Icons.Filled.Language),
    HomePickRow(HomeType.CHINESE_DRAMA.id, "Chinese dramas", "TMDB - origin China", Icons.Filled.LocalMovies),
    HomePickRow(HomeType.KOREAN_DRAMA.id, "Korean dramas", "TMDB - origin Korea", Icons.Filled.LiveTv),
)

private val SOURCE_ROWS = listOf(
    HomePickRow(
        HomeSource.ANILIST.id, "AniList", "Anime trending",
        logoRes = com.confused.anikuta.feature.animesearch.R.drawable.ic_source_anilist,
    ),
    HomePickRow(
        HomeSource.TMDB.id, "TMDB", "Movies + series trending",
        logoRes = com.confused.anikuta.feature.animesearch.R.drawable.ic_source_tmdb,
    ),
    HomePickRow(
        HomeSource.TVMAZE.id, "TVMaze", "Today's TV lineup",
        logoRes = com.confused.anikuta.feature.animesearch.R.drawable.ic_source_tvmaze,
    ),
    HomePickRow(
        HomeSource.MAL.id, "MAL", "Popular anime",
        logoRes = com.confused.anikuta.feature.animesearch.R.drawable.ic_source_mal,
    ),
    HomePickRow(
        HomeSource.SIMKL.id, "Simkl", "Trending movies + TV (needs a link)",
        logoRes = com.confused.anikuta.feature.animesearch.R.drawable.ic_source_simkl,
    ),
)

/** Why the row cannot contribute right now (null = it can). */
private fun blockedReasonFor(
    row: HomePickRow,
    bySource: Boolean,
    availability: HomeAvailability,
): HomeBlocked? {
    val sources: List<HomeSource> = if (bySource) {
        listOfNotNull(HomeSource.fromId(row.id))
    } else {
        HomeFeedPlanner.TYPE_FEEDS[HomeType.fromId(row.id)].orEmpty().map { it.source }
    }
    if (sources.isEmpty()) return null
    val reasons = sources.mapNotNull { source ->
        HomeFeedPlanner.blockReason(source, availability)?.let { source to it }
    }
    if (reasons.isEmpty()) return null
    // BY_TYPE: only a type whose EVERY provider is blocked is unwritable.
    if (!bySource && reasons.size < sources.size) return null
    val (source, message) = reasons.first()
    return HomeBlocked(
        text = if (bySource) "${source.label} $message" else "Unavailable - ${source.label} $message",
        isSourceOff = message == HomeFeedPlanner.MESSAGE_SOURCE_OFF,
    )
}

private data class HomeBlocked(val text: String, val isSourceOff: Boolean)

// ── The row (the approved list format, animated) ───────────────────────────

/**
 * The list-format row the user approved: the 44dp icon tile, the bold name,
 * the check disc, the accent border on the selected row. The selection
 * ANIMATES - the container and the border tint, the check springs in, a
 * blocked row dims and states its reason.
 */
@Composable
private fun HomePickRowView(
    row: HomePickRow,
    selected: Boolean,
    blockedReason: HomeBlocked?,
    onClick: () -> Unit,
    iconless: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        label = "home_pick_container",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) primary else container,
        label = "home_pick_border",
    )
    val checkScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "home_pick_check",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (blockedReason == null) 1f else 0.6f }
            .then(Modifier.border(2.dp, borderColor, RoundedCornerShape(16.dp)))
            .background(container, RoundedCornerShape(16.dp))
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!iconless) {
            val tile = row.logoRes
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(primary.copy(alpha = if (selected) 0.22f else 0.12f), RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (tile != null) {
                    Image(
                        painter = painterResource(tile),
                        contentDescription = row.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = row.icon ?: Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (blockedReason == null) Modifier else Modifier.animateContentSize()),
        ) {
            Text(
                text = row.title,
                fontFamily = RobotoFamily,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = blockedReason?.text ?: row.subtitle,
                fontFamily = RobotoFamily,
                fontSize = if (blockedReason == null) 11.sp else 12.sp,
                color = if (blockedReason == null) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.error,
                maxLines = 2,
            )
        }
        // The trailing slot keeps its width whether or not the check shows.
        Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            if (checkScale > 0.01f) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .background(primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = if (selected) "Selected" else null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// ── The local card (the per-file private pattern) ──────────────────────────

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                RoundedCornerShape(16.dp),
            ),
    ) {
        content()
    }
}
