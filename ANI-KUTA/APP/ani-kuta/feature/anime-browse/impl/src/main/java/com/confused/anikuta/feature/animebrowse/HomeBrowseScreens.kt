package com.confused.anikuta.feature.animebrowse

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.confused.anikuta.core.anilist.api.AniListApi
import com.confused.anikuta.core.datacache.DataCacheRepository
import com.confused.anikuta.core.content.home.HomeCardCodec
import com.confused.anikuta.core.content.home.HomeSource
import com.confused.anikuta.core.anilist.model.AniListAnime
import com.confused.anikuta.core.anilist.model.AniListMediaPage
import com.confused.anikuta.core.common.Logger
import com.confused.anikuta.core.content.home.HOME_POOL_SIZE
import com.confused.anikuta.core.content.home.HomeFeed
import com.confused.anikuta.core.content.home.HomeFeedMerge
import com.confused.anikuta.core.content.home.HomePool
import com.confused.anikuta.core.designsystem.theme.DisplayFamily // ROUND 152: the handoff's display face
import com.confused.anikuta.core.designsystem.theme.LocalCardDescriptionColor
import com.confused.anikuta.core.designsystem.theme.LocalCardHeadingColor
import com.confused.anikuta.core.designsystem.theme.Motion
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.preferences.HomePreferences
import com.confused.anikuta.core.tmdb.TmdbApi
import com.confused.anikuta.feature.animedetails.AnimeDetailsKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.confused.anikuta.core.designsystem.theme.screenBackground

/**
 * ROUND 152 — the home's browse destinations (the handoff §4 screens):
 * [HomeGenresScreen] ("All genres": the 19 AniList genres, Hentai pinned
 * last, + the 30 aggregated popular tags), [HomeGenreScreen] (one category's
 * title grid, 24-per-page infinite pagination) and [HomeCatalogScreen] (the
 * same grid driven by a fixed sort constant — the trending rail's "See all").
 *
 * Visual source: components/GenresScreen.tsx + GenreScreen.tsx + BrowseHead —
 * the 44dp back circle + the 22sp/800 title + the uppercase meta line, the
 * 3-column grids, the 44dp genre tiles (12dp radius — the tile radius of the
 * one shape scale), skeletons mirroring the layout, retry on failure.
 */
private const val CATEGORY_PER_PAGE = 24

/** The poster grid's scroll-approach margin — load the next page this many items before the end. */
private const val LOAD_MORE_APPROACH = 6

// ── Shared chrome (BrowseHead.tsx) ───────────────────────────────────────────

/**
 * The browse head: the 44dp round back button (outline border, surface
 * container bg) + the 22sp/800 title + the uppercase tracked meta line.
 */
@Composable
private fun HomeBrowseHead(
    title: String,
    meta: String?,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .border(
                    BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                    CircleShape,
                )
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.ChevronLeft,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                // ROUND 152: the CSS .browse-title is a font-display spot —
                // Bricolage ExtraBold.
                fontFamily = DisplayFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.2).sp,
                lineHeight = 25.sp,
                color = LocalCardHeadingColor.current.takeIf { it != Color.Unspecified }
                    ?: MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta != null) {
                Text(
                    text = meta.uppercase(Locale.US),
                    fontFamily = RobotoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.55.sp,
                    color = LocalCardDescriptionColor.current.takeIf { it != Color.Unspecified }
                        ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** The browse-group label (globals.css .browse-group — 11px/800 uppercase). */
@Composable
private fun HomeBrowseGroup(title: String, isFirst: Boolean) {
    Text(
        text = title.uppercase(Locale.US),
        fontFamily = RobotoFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.88.sp,
        color = LocalCardDescriptionColor.current.takeIf { it != Color.Unspecified }
            ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = if (isFirst) 8.dp else 18.dp, bottom = 10.dp),
    )
}

/** The skeleton pulse (the BrowseSkeleton idiom — alpha only, theme-adaptive). */
@Composable
private fun skeletonPulse(): Float {
    val transition = rememberInfiniteTransition(label = "homeBrowseSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = Motion.EasingStandard),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "homeBrowseSkeletonAlpha",
    )
    return pulse
}

/** The soft error row with its Retry action (the design's screen-error). */
@Composable
private fun HomeBrowseErrorRow(message: String, retryLabel: String, onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = message,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = LocalCardDescriptionColor.current.takeIf { it != Color.Unspecified }
                ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = retryLabel,
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.36.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .defaultMinSize(minHeight = 44.dp)
                .clickable(onClick = onRetry)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

// ── The category index ("All genres") ────────────────────────────────────────

/**
 * ROUND 187 (the device report - "their options are not well structured... the
 * genres were still getting populated from AniList rather than the relevant
 * sources"): ONE group of the index = a titled set of genre tiles that all
 * open the SAME pools. The index lists exactly what the home selection
 * contains - "Movies - TMDB genres", "Series - TMDB genres", "Anime - AniList
 * genres" - one group per selected source and type, nothing from a source the
 * user did not pick.
 */
data class HomeGenreGroup(
    val title: String,
    val labels: List<String>,
    /** The pools a tile opens (the core/content HomeFeed names). */
    val feeds: List<String> = emptyList(),
    /** The legacy single-source route (the AniList tags): HomeGenreKey's kind. */
    val legacyKind: String? = null,
)

/** HomeGenresScreen's load state (the design's loading/error/done trio). */
sealed interface HomeGenresUiState {
    data object Loading : HomeGenresUiState
    data class Error(val message: String) : HomeGenresUiState
    data class Content(val groups: List<HomeGenreGroup>, val meta: String) : HomeGenresUiState
}

/**
 * The "All genres" index ViewModel. ROUND 152 (the "couldn't reach AniList"
 * report): the GENRES are a fixed 19-name AniList set (served instantly,
 * never fetched) and the TAGS cache PERSISTENTLY — the first successful
 * [AniListApi.fetchPopularTags] write-through to [HomePreferences]
 * (`popular_tags_json`, 7-day TTL), every entry reads the cache first, a
 * stale cache refreshes in the BACKGROUND and a failing refresh keeps the
 * served cache. The screen only errors on the very first run (no cache AND
 * no network).
 *
 * ROUND 187: with the home's POOLS the index is BUILT from the plan - one
 * group per selected source and type (see [buildGroups]); instant, no fetch.
 */
class HomeGenresViewModel(
    private val anilistApi: AniListApi,
    private val homePreferences: HomePreferences, // ROUND 152: the tags cache
) : ViewModel() {

    companion object {
        private const val TAG = "Anikuta:Feature:Browse:Genres"

        /** The index group titles (ROUND 187). */
        const val TITLE_ANIME_GENRES = "Anime - AniList genres"
        const val TITLE_ANIME_TAGS = "Anime - AniList tags"
        const val TITLE_DONGHUA_GENRES = "Donghua - AniList genres"
        const val TITLE_MOVIE_GENRES = "Movies - TMDB genres"
        const val TITLE_SERIES_GENRES = "Series - TMDB genres"
        const val TITLE_CN_DRAMA_GENRES = "Chinese dramas - TMDB genres"
        const val TITLE_KR_DRAMA_GENRES = "Korean dramas - TMDB genres"

        /**
         * ROUND 152: the 19 AniList genres are a FIXED set (Hentai pinned
         * last — the API layer's rule) — served INSTANTLY, never fetched.
         */
        internal val STATIC_GENRES = listOf(
            "Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy",
            "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery",
            "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports",
            "Supernatural", "Thriller",
            // Hentai — pinned last (the handoff's GenresScreen rule).
            "Hentai",
        )

        /**
         * ROUND 153 (the device round: the index said "couldn't reach AniList"):
         * the 30 most-common non-adult AniList tags, CURATED APP-SIDE — the
         * index NEVER fetches to render. The live fetchPopularTags stays as a
         * background freshness pass (its result swaps the list when it lands
         * and writes the cache); a failure can no longer blank or gate the
         * screen — the built-in list is always there.
         */
        private val STATIC_POPULAR_TAGS = listOf(
            "Time Travel", "Isekai", "School", "Military", "Mecha", "Space",
            "Super Power", "Supernatural", "Sword Play", "Vampire", "Demons",
            "Robots", "Post-Apocalyptic", "Magic", "Assassins", "Aliens",
            "Dragons", "Zombies", "Otaku Culture", "Idol", "Cooking",
            "Gore", "Psychological", "School Life", "Shounen Ai", "Shoujo Ai",
            "Battle Royale", "Survival", "Tragedy", "Workplace",
        )
    }

    private val _state = MutableStateFlow<HomeGenresUiState>(HomeGenresUiState.Loading)
    val state: StateFlow<HomeGenresUiState> = _state.asStateFlow()

    /** ROUND 187: the pools the index last served (null = the AniList index). */
    private var loadedPools: List<HomeFeed>? = null

    init {
        load()
    }

    /** The single-pool home's index: the AniList genres + the popular tags. */
    fun load(force: Boolean = false) {
        if (!force && _state.value is HomeGenresUiState.Content) return
        loadedPools = null
        publish(
            listOf(
                HomeGenreGroup("Genres", STATIC_GENRES, legacyKind = HomeGenreKey.KIND_GENRE),
                tagsGroup(),
            ),
        )
        if (homePreferences.isPopularTagsStale()) fetchTags()
    }

    /**
     * ROUND 187: the index for the home's POOLS - one group per selected
     * source and type, in the plan's order. The AniList tags join only while
     * an AniList pool is in the plan.
     */
    fun load(pools: List<HomeFeed>, force: Boolean = false) {
        if (!force && loadedPools == pools && _state.value is HomeGenresUiState.Content) return
        loadedPools = pools
        if (pools.size >= 2) {
            // ROUND 189 (the user's word): several pools = ONE merged list - a
            // genre opens every selected source that carries it, in one grid.
            // ROUND 190 (the user's word): the AniList tags row stays, UNDER
            // the merged list, while an AniList pool is selected.
            val hasAniList = pools.any { it.source == HomeSource.ANILIST }
            val merged = listOf(HomeGenreGroup("Genres", mergedGenreLabels(pools), feeds = pools.map { it.name }))
            publish(if (hasAniList) merged + tagsGroup() else merged)
            if (hasAniList && homePreferences.isPopularTagsStale()) fetchTags()
            return
        }
        val hasAniList = pools.any { it.source == HomeSource.ANILIST }
        // One pool: its own vocabulary (+ the AniList tags row).
        val only = pools.first()
        val groups = listOf(HomeGenreGroup("Genres", poolGenres(only), feeds = listOf(only.name)))
        val withTags = if (hasAniList) groups + tagsGroup() else groups
        publish(withTags)
        if (hasAniList && homePreferences.isPopularTagsStale()) fetchTags()
    }

    private fun tagsGroup() = HomeGenreGroup(
        title = if (loadedPools == null) "Popular tags" else TITLE_ANIME_TAGS,
        labels = homePreferences.getPopularTags() ?: STATIC_POPULAR_TAGS,
        legacyKind = HomeGenreKey.KIND_TAG,
    )

    private fun publish(groups: List<HomeGenreGroup>) {
        val meta = when (val pools = loadedPools) {
            null -> "${groups.firstOrNull()?.labels?.size ?: 0} genres · ${groups.lastOrNull()?.labels?.size ?: 0} tags · AniList"
            else -> listOf(
                groups.sumOf { it.labels.size }.let { "$it genres" },
                "${pools.map { it.source }.distinct().size} sources",
            ).joinToString(" · ")
        }
        _state.value = HomeGenresUiState.Content(groups, meta)
    }

    /** The ONE tags fetch (the genres are static) + the write-through cache. */
    private fun fetchTags() {
        viewModelScope.launch {
            runCatching { anilistApi.fetchPopularTags() }
                .onSuccess { result ->
                    Logger.i(TAG) { "browse categories: ${result.tags.size} tags fetched" }
                    // Write-through: the next entry — and every offline one —
                    // serves from the cache.
                    homePreferences.setPopularTags(result.tags)
                    val current = _state.value as? HomeGenresUiState.Content
                    if (current != null) {
                        val tagsTitle = if (loadedPools == null) "Popular tags" else TITLE_ANIME_TAGS
                        _state.value = current.copy(
                            groups = current.groups.map {
                                if (it.title == tagsTitle) it.copy(labels = result.tags) else it
                            },
                        )
                    }
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    Logger.e(TAG, e) { "browse categories failed: ${e.message}" }
                    // A served cache keeps the screen on Content (the failure
                    // logs for diagnosis); only an EMPTY cache surfaces the
                    // retry row (first-ever run, offline).
                    if (_state.value is HomeGenresUiState.Loading) {
                        _state.value = HomeGenresUiState.Error(e.message ?: "Couldn't reach AniList.")
                    }
                }
        }
    }

    fun retry() {
        val pools = loadedPools
        if (pools == null) load(force = true) else load(pools, force = true)
    }
}

/**
 * "All genres" (GenresScreen.tsx): the titled groups of 44dp genre tiles +
 * the tags group, each tap opening its title grid. Live data with skeleton +
 * retry. ROUND 187: with [pools] the groups follow the home's selection.
 */
/**
 * ROUND 189 (the v1.1.124 device report - "if they both should be combined
 * into a single one... if some stuff does not support that genre, then it
 * will not be shown from that source, but the other ones will be"): the ONE
 * genre vocabulary. [poolGenres] lists the merged names a pool can serve
 * (TMDB's combined TV buckets split: "Action & Adventure" serves Action AND
 * Adventure; "Sci-Fi & Fantasy" serves Sci-Fi AND Fantasy); a tile opens only
 * the pools that carry its genre.
 */
internal fun poolGenres(feed: HomeFeed): List<String> = when (feed) {
    HomeFeed.ANILIST_TRENDING, HomeFeed.ANILIST_DONGHUA -> HomeGenresViewModel.STATIC_GENRES
    HomeFeed.TMDB_TRENDING_ALL, HomeFeed.TMDB_TRENDING_MOVIES -> TmdbApi.MOVIE_GENRES.flatMap(::canonicalGenre)
    HomeFeed.TMDB_WESTERN_TV, HomeFeed.TMDB_DONGHUA_TV, HomeFeed.TMDB_CN_DRAMA, HomeFeed.TMDB_KR_DRAMA ->
        TmdbApi.TV_GENRES.flatMap(::canonicalGenre)
    // MAL, Simkl, TVmaze: no genre vocabulary on their home feeds.
    else -> emptyList()
}

private fun canonicalGenre(name: String): List<String> = when (name) {
    "Science Fiction" -> listOf("Sci-Fi")
    "Sci-Fi & Fantasy" -> listOf("Sci-Fi", "Fantasy")
    "Action & Adventure" -> listOf("Action", "Adventure")
    "War & Politics" -> listOf("War")
    // Not genres a viewer browses by.
    "TV Movie", "News", "Soap", "Talk" -> emptyList()
    else -> listOf(name)
}

/** The pools (by HomeFeed name) that carry [genre] - the others contribute nothing. */
private fun supportingFeeds(feedNames: List<String>, genre: String): List<String> =
    feedNames.filter { name ->
        HomeFeed.entries.firstOrNull { it.name == name }?.let { genre in poolGenres(it) } == true
    }

/**
 * The merged list: the anime vocabulary first (its order), then every genre
 * the other sources add in theirs; Hentai stays pinned last.
 */
private fun mergedGenreLabels(pools: List<HomeFeed>): List<String> {
    val order = pools.filter { it.source == HomeSource.ANILIST } + pools.filter { it.source != HomeSource.ANILIST }
    val seen = LinkedHashSet<String>()
    order.forEach { feed -> poolGenres(feed).forEach { seen += it } }
    return seen.filter { it != "Hentai" } + if ("Hentai" in seen) listOf("Hentai") else emptyList()
}

@Composable
fun HomeGenresScreen(
    onBack: () -> Unit,
    onOpen: (kind: String, name: String) -> Unit,
    viewModel: HomeGenresViewModel = koinViewModel(),
    // ROUND 186/187: the home's pools (the HomeFeed names) - the index of the
    // selected sources; empty = the AniList index (the historical screen).
    pools: List<String> = emptyList(),
    onOpenSourceGenre: (feeds: List<String>, genre: String) -> Unit = { _, _ -> },
) {
    val state by viewModel.state.collectAsState()
    val pulse = skeletonPulse()

    LaunchedEffect(pools) {
        if (pools.isNotEmpty()) {
            viewModel.load(pools.mapNotNull { name -> HomeFeed.entries.firstOrNull { it.name == name } })
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground)
            .verticalScroll(rememberScrollState()),
    ) {
        val meta = (state as? HomeGenresUiState.Content)?.meta
        HomeBrowseHead(title = "All genres", meta = meta, onBack = onBack)

        Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            when (val current = state) {
                is HomeGenresUiState.Error -> HomeBrowseErrorRow(
                    message = "Couldn't reach AniList.",
                    retryLabel = "Retry",
                    onRetry = { viewModel.retry() },
                )
                HomeGenresUiState.Loading -> {
                    HomeGenreSkeletonRows(title = "Genres", rows = 7, isFirst = true, pulse = pulse)
                    HomeGenreSkeletonRows(title = "Popular tags", rows = 5, isFirst = false, pulse = pulse)
                }
                is HomeGenresUiState.Content -> {
                    if (current.groups.isEmpty()) {
                        Text(
                            text = "Nothing to browse here - MAL and Simkl carry no genres on the home feed.",
                            fontFamily = RobotoFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    current.groups.forEachIndexed { index, group ->
                        HomeBrowseGroup(group.title, isFirst = index == 0)
                        val rows = remember(group.labels) { group.labels.chunked(3) }
                        rows.forEach { row ->
                            HomeCategoryTileRow(
                                labels = row,
                                onOpen = { label ->
                                    val kind = group.legacyKind
                                    if (kind != null) {
                                        onOpen(kind, label)
                                    } else {
                                        // ROUND 189: only the pools that carry the genre open its grid.
                                        onOpenSourceGenre(supportingFeeds(group.feeds, label), label)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The index's skeleton block: a group label + [rows] rows of 44dp tile skels. */
@Composable
private fun HomeGenreSkeletonRows(
    title: String,
    rows: Int,
    isFirst: Boolean,
    pulse: Float,
) {
    val tileShape = RoundedCornerShape(12.dp)
    HomeBrowseGroup(title, isFirst = isFirst)
    repeat(rows) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 10.dp),
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(tileShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = pulse)),
                )
            }
        }
    }
}

/** One 3-wide row of 44dp category tiles (the .genre-tile). */
@Composable
private fun HomeCategoryTileRow(
    labels: List<String>,
    onOpen: (String) -> Unit,
) {
    val tileShape = RoundedCornerShape(12.dp)
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 10.dp),
    ) {
        labels.forEach { label ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(tileShape)
                    .border(
                        BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                        tileShape,
                    )
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onOpen(label) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontFamily = RobotoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        // Fill the trailing columns so short rows keep the 3-column rhythm.
        repeat(3 - labels.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

// ── The category grids (GenreScreen.tsx + the catalog page) ──────────────────

/** Which paged feed a category grid serves. */
sealed interface HomeCategorySource {
    /** An AniList genre — the genre_in filter, popularity order. */
    data class Genre(val name: String) : HomeCategorySource

    /** An aggregated popular tag — the tag_in filter. */
    data class Tag(val name: String) : HomeCategorySource

    /** A fixed browse sort (e.g. TRENDING_DESC) — the home rail's "See all". */
    data class Catalog(val sort: String) : HomeCategorySource

    /**
     * ROUND 186 (CHUNK 3): the home data system's pools - the multi-pool
     * rail's "See all" (the SAME pools the home merged, never the search
     * page - spec H-5). Paged where the provider pages.
     */
    data class Pools(val feeds: List<HomeFeed>) : HomeCategorySource

    /**
     * ROUND 186 (3B-2): ONE genre across the home's pools - the merged
     * index's "From your sources" tiles. Only the providers with a by-genre
     * endpoint answer.
     */
    data class PoolGenre(val feeds: List<HomeFeed>, val genre: String) : HomeCategorySource
}

/** HomeGenreScreen/HomeCatalogScreen's state (the design's load + more pair). */
sealed interface HomeCategoryUiState {
    data object Loading : HomeCategoryUiState
    data class Error(val message: String) : HomeCategoryUiState
    data object Empty : HomeCategoryUiState
    data class Content(
        val titles: List<AniListAnime>,
        val page: Int,
        val hasMore: Boolean,
        val loadingMore: Boolean,
        val moreError: Boolean,
    ) : HomeCategoryUiState
}

/**
 * The paged category grid ViewModel — ONE instance shared by the genre, tag
 * and catalog pages (the custom backstack keeps one screen visible at a
 * time; [load] re-seeds per source, the CsCategory idiom). 24 per page; the
 * approach-bottom load-more dedupes by AniList id and soft-fails (the footer
 * disappears, the next trigger retries).
 */
class HomeCategoryViewModel(
    private val anilistApi: AniListApi,
    // ROUND 186 (CHUNK 3): the multi-pool catalog's provider layer.
    private val feedProvider: HomeFeedProvider,
) : ViewModel() {

    companion object {
        private const val TAG = "Anikuta:Feature:Browse:Category"
    }

    private val _state = MutableStateFlow<HomeCategoryUiState>(HomeCategoryUiState.Loading)
    val state: StateFlow<HomeCategoryUiState> = _state.asStateFlow()

    /** The loaded identity — the load() idempotence key. */
    private var loadedSource: HomeCategorySource? = null

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    /** Idempotent per successful load of the SAME source. */
    fun load(source: HomeCategorySource) {
        if (loadedSource == source && _state.value is HomeCategoryUiState.Content) return
        loadedSource = source
        loadJob?.cancel()
        _state.value = HomeCategoryUiState.Loading
        loadJob = viewModelScope.launch {
            try {
                val page = fetchPage(source, 1)
                _state.value = if (page.media.isEmpty()) {
                    HomeCategoryUiState.Empty
                } else {
                    HomeCategoryUiState.Content(
                        titles = page.media,
                        page = 1,
                        hasMore = page.hasNextPage,
                        loadingMore = false,
                        moreError = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Logger.e(TAG, e) { "category load failed for $source: ${e.message}" }
                _state.value = HomeCategoryUiState.Error(e.message ?: "Couldn't reach AniList.")
            }
        }
    }

    /** The Error state's Retry — forces the reload. */
    fun retry() {
        val source = loadedSource ?: return
        loadedSource = null
        load(source)
    }

    /** The approach-bottom load-more: appends page+1, dedupes, soft-fails. */
    fun loadMore() {
        val content = _state.value as? HomeCategoryUiState.Content ?: return
        if (content.loadingMore || !content.hasMore) return
        val source = loadedSource ?: return
        val nextPage = content.page + 1
        _state.value = content.copy(loadingMore = true, moreError = false)
        loadMoreJob?.cancel()
        loadMoreJob = viewModelScope.launch {
            try {
                val page = fetchPage(source, nextPage)
                val existing = content.titles.mapTo(HashSet()) { it.id }
                val fresh = page.media.filter { it.id !in existing }
                val current = _state.value as? HomeCategoryUiState.Content ?: return@launch
                _state.value = current.copy(
                    titles = current.titles + fresh,
                    page = nextPage,
                    hasMore = page.hasNextPage,
                    loadingMore = false,
                )
                Logger.i(TAG) { "loadMore($source page=$nextPage): +${fresh.size} titles" }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Logger.w(TAG) { "category loadMore failed — footer retries on the next trigger" }
                val current = _state.value as? HomeCategoryUiState.Content ?: return@launch
                _state.value = current.copy(loadingMore = false, moreError = true)
            }
        }
    }

    private suspend fun fetchPage(source: HomeCategorySource, page: Int) = when (source) {
        is HomeCategorySource.Genre -> anilistApi.fetchByGenre(source.name, page, CATEGORY_PER_PAGE)
        is HomeCategorySource.Tag -> anilistApi.fetchByTag(source.name, page, CATEGORY_PER_PAGE)
        is HomeCategorySource.Catalog -> {
            // fetchBrowseSection is the home_trending contract — its shape
            // stays untouched; the catalog derives hasNext from a full page.
            val media = anilistApi.fetchBrowseSection(source.sort, page, CATEGORY_PER_PAGE)
            AniListMediaPage(
                media = media,
                hasNextPage = media.size >= CATEGORY_PER_PAGE,
            )
        }
        is HomeCategorySource.Pools -> {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val loaded = source.feeds.mapNotNull { feed ->
                runCatching { feedProvider.fetch(feed, today, page) }
                    .onFailure { e ->
                        Logger.w(TAG) { "${feed.name} catalog page $page failed: ${e.message}" }
                    }
                    .getOrNull()
                    ?.let { cards -> HomePool(feed, cards) }
            }
            // One pool's failure never blanks the page; the merge ranks what landed.
            val media = HomeFeedMerge.ranked(loaded).map { it.toAniListAnime() }
            val anyPaged = source.feeds.any { it.paged }
            val fullPage = loaded.any { pool -> pool.feed.paged && pool.cards.size >= HOME_POOL_SIZE }
            AniListMediaPage(media = media, hasNextPage = anyPaged && fullPage)
        }
        is HomeCategorySource.PoolGenre -> {
            val loaded = source.feeds.mapNotNull { feed ->
                runCatching { feedProvider.byGenre(feed, source.genre, page) }
                    .onFailure { e ->
                        Logger.w(TAG) { "${feed.name} by '${source.genre}' page $page failed: ${e.message}" }
                    }
                    .getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { cards -> HomePool(feed, cards) }
            }
            // A provider without the genre contributes nothing; the merge ranks what landed.
            val media = HomeFeedMerge.ranked(loaded).map { it.toAniListAnime() }
            val anyPaged = loaded.any { it.feed.paged }
            val fullPage = loaded.any { pool -> pool.feed.paged && pool.cards.size >= HOME_POOL_SIZE }
            AniListMediaPage(media = media, hasNextPage = anyPaged && fullPage)
        }
    }
}

/**
 * One category's title grid (GenreScreen.tsx): back, title, count meta, the
 * 3-column poster grid, 24 per page, infinite pagination on the
 * scroll-approach trigger, skeletons + retry. [emptyLabel] renders when
 * AniList has no titles for the category.
 */
@Composable
private fun HomeCategoryGridScreen(
    title: String,
    source: HomeCategorySource,
    emptyLabel: String,
    // ROUND 186: the pool catalog's copy (the AniList grids keep the defaults).
    metaNote: String = "popularity",
    unreachableLabel: String = "Couldn't reach AniList.",
    onBack: () -> Unit,
    onOpenDetails: (AnimeDetailsKey) -> Unit,
    viewModel: HomeCategoryViewModel,
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(source) { viewModel.load(source) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
    ) {
        val meta = when (val s = state) {
            is HomeCategoryUiState.Content -> "${s.titles.size} titles · $metaNote"
            else -> null
        }
        HomeBrowseHead(title = title, meta = meta, onBack = onBack)

        when (val current = state) {
            is HomeCategoryUiState.Error -> Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp),
            ) {
                HomeBrowseErrorRow(unreachableLabel, "Retry") { viewModel.retry() }
            }
            HomeCategoryUiState.Loading -> HomeCategorySkeleton(
                count = 12,
                pulse = skeletonPulse(),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            HomeCategoryUiState.Empty -> Text(
                text = emptyLabel,
                fontFamily = RobotoFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = LocalCardDescriptionColor.current.takeIf { it != Color.Unspecified }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
            )
            is HomeCategoryUiState.Content -> {
                val gridState = rememberLazyGridState()
                // The scroll-approach trigger: near the grid's end → load more
                // (the VM guards re-entry; an exhausted feed no-ops).
                val nearEnd by remember {
                    derivedStateOf {
                        val info = gridState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                        lastVisible >= info.totalItemsCount - LOAD_MORE_APPROACH
                    }
                }
                LaunchedEffect(nearEnd) {
                    if (nearEnd) viewModel.loadMore()
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    state = gridState,
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(current.titles, key = { it.id }) { anime ->
                        HomeCategoryPosterCard(anime = anime) {
                            onOpenDetails(
                                AnimeDetailsKey.AniList(
                                    anime.id,
                                    coverUrl = anime.coverUrl,
                                    title = anime.displayName,
                                ),
                            )
                        }
                    }
                    if (current.loadingMore) {
                        items(3, key = { "more-skel-$it" }) {
                            HomeCategorySkeletonItem(pulse = skeletonPulse())
                        }
                    }
                    if (current.moreError) {
                        item(key = "more-error", span = { GridItemSpan(3) }) {
                            HomeBrowseErrorRow("Couldn't load more.", "Retry") { viewModel.loadMore() }
                        }
                    }
                }
            }
        }
    }
}

/** One genre/tag page (HomeGenreKey) — the VM source rides the kind string. */
@Composable
fun HomeGenreScreen(
    kind: String,
    name: String,
    onBack: () -> Unit,
    onOpenDetails: (AnimeDetailsKey) -> Unit,
    viewModel: HomeCategoryViewModel = koinViewModel(),
) {
    val source = remember(kind, name) {
        if (kind == HomeGenreKey.KIND_TAG) HomeCategorySource.Tag(name) else HomeCategorySource.Genre(name)
    }
    HomeCategoryGridScreen(
        title = name,
        source = source,
        emptyLabel = "No $name titles on AniList.",
        onBack = onBack,
        onOpenDetails = onOpenDetails,
        viewModel = viewModel,
    )
}

/**
 * The home catalog page (HomeCatalogKey): the GenreScreen grid machinery over
 * a FIXED sort constant (the key's query string — e.g. the trending rail's
 * "See all" passes TRENDING_DESC), titled from the key.
 */
@Composable
fun HomeCatalogScreen(
    query: String,
    title: String,
    feeds: List<String> = emptyList(),
    onBack: () -> Unit,
    onOpenDetails: (AnimeDetailsKey) -> Unit,
    viewModel: HomeCategoryViewModel = koinViewModel(),
) {
    // ROUND 186 (CHUNK 3): the multi-pool feed's see-all serves the SAME
    // pools the home merged (HomeCatalogKey.feeds = the HomeFeed names);
    // the plain key stays the AniList browse-sort catalog.
    val source = remember(query, feeds) {
        val pools = feeds
            .mapNotNull { name -> HomeFeed.entries.firstOrNull { it.name == name } }
            .let { HomeCategorySource.Pools(it) }
            .takeIf { it.feeds.isNotEmpty() }
        pools ?: HomeCategorySource.Catalog(query)
    }
    val pools = source as? HomeCategorySource.Pools
    HomeCategoryGridScreen(
        title = title,
        source = source,
        metaNote = if (pools != null) "across your sources, by rating" else "popularity",
        unreachableLabel = if (pools != null) "Couldn't reach your sources." else "Couldn't reach AniList.",
        emptyLabel = "Nothing here yet — try again later.",
        onBack = onBack,
        onOpenDetails = onOpenDetails,
        viewModel = viewModel,
    )
}

/**
 * ROUND 186 (3B-2): one genre ACROSS the home's pools - the merged index's
 * "From your sources" tiles ([HomePoolGenreKey]). [feeds] = the HomeFeed
 * names the home merged; the grid pages where the providers page.
 */
@Composable
fun HomePoolGenreScreen(
    feeds: List<String>,
    genre: String,
    onBack: () -> Unit,
    onOpenDetails: (AnimeDetailsKey) -> Unit,
    viewModel: HomeCategoryViewModel = koinViewModel(),
) {
    val pools = remember(feeds) {
        feeds.mapNotNull { name -> HomeFeed.entries.firstOrNull { it.name == name } }
    }
    HomeCategoryGridScreen(
        title = genre,
        source = HomeCategorySource.PoolGenre(pools, genre),
        emptyLabel = "No $genre titles on your sources.",
        metaNote = "across your sources, by rating",
        unreachableLabel = "Couldn't reach your sources.",
        onBack = onBack,
        onOpenDetails = onOpenDetails,
        viewModel = viewModel,
    )
}

// ── The grid pieces ──────────────────────────────────────────────────────────

/** One poster card (the .poster-card): 2:3 cover in a 12dp frame + 2-line title + score. */
@Composable
private fun HomeCategoryPosterCard(
    anime: AniListAnime,
    onClick: () -> Unit,
) {
    val thumbShape = RoundedCornerShape(12.dp)
    Column(
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(thumbShape)
                .border(
                    BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                    ),
                    thumbShape,
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = anime.coverUrl,
                contentDescription = anime.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Text(
            text = anime.displayName,
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            // ROUND 153: the tight line-height + the hugged score row (the
            // report: the title-rating distance "feels like a glitch").
            lineHeight = 13.sp,
            color = LocalCardHeadingColor.current.takeIf { it != Color.Unspecified }
                ?: MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
        anime.averageScore?.let { score ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 0.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(9.dp),
                )
                Text(
                    text = "$score%",
                    fontFamily = RobotoFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** One skeleton cell: the 2:3 art block + two text lines (the .rail-skel). */
@Composable
private fun HomeCategorySkeletonItem(pulse: Float) {
    val shape = RoundedCornerShape(12.dp)
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulse)),
        )
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .size(height = 10.dp, width = 60.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulse)),
        )
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth(0.55f)
                .size(height = 10.dp, width = 40.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = pulse)),
        )
    }
}

/** The first-page skeleton grid (the design's 12 rail-skels). */
@Composable
private fun HomeCategorySkeleton(
    count: Int,
    pulse: Float,
    modifier: Modifier = Modifier,
) {
    val rows = (count + 2) / 3
    Column(modifier = modifier) {
        repeat(rows) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 12.dp),
            ) {
                repeat(3) {
                    Box(modifier = Modifier.weight(1f)) {
                        HomeCategorySkeletonItem(pulse = pulse)
                    }
                }
            }
        }
    }
}
