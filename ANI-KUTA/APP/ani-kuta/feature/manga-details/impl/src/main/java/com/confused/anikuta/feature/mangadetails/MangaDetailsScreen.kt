package com.confused.anikuta.feature.mangadetails

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.component.episodelist.EpisodeClassicRow
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.headerScrim
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.feature.mangaread.MangaReaderKey
import org.koin.compose.viewmodel.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The manga details page (ROUND 209, Part D) — the anime details shell
 * reskinned for chapters:
 * - the SAME banner anatomy (blurred art + tint + gradient, top action row,
 *   cover + title block) — read straight from DetailsScreen's DetailBanner;
 * - genres row, synopsis, info grid — the same sections, fed by the
 *   provider facade instead of UnifiedAnime;
 * - the chapter list rides the design system's [EpisodeClassicRow] slot
 *   anatomy (the shared row), typed for chapters: number/name/date/scanlator
 *   + read state (dimmed + progress bar), no audio pills (empty list),
 *   no video download control (Part F adds chapter downloads).
 *
 * The overflow menu and library save are Part G/H polish (trackers + the
 * settings shell); the back button and chapter taps are live now.
 */
@Composable
fun MangaDetailsScreen(
    detailsKey: MangaDetailsKey,
    onBack: () -> Unit,
    onOpenReader: (MangaReaderKey) -> Unit,
    viewModel: MangaDetailsViewModel = koinViewModel(),
) {
    BackHandler(enabled = true) { onBack() }
    val state by viewModel.state.collectAsState()
    val chapterDownloads by viewModel.chapterDownloads.collectAsState()
    val tracker by viewModel.tracker.collectAsState()
    // ROUND 211: the minted identity + bookmark state (the banner toggle).
    val inLibrary by viewModel.inLibrary.collectAsState()
    val mintedMainId by viewModel.mainId.collectAsState()
    LaunchedEffect(detailsKey) { viewModel.load(detailsKey) }

    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
    ) {
        when (val current = state) {
            is MangaDetailsViewModel.UiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            is MangaDetailsViewModel.UiState.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Couldn't load this manga",
                    fontFamily = RobotoFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current.message,
                    fontFamily = RobotoFamily,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            is MangaDetailsViewModel.UiState.Loaded -> {
                val details = current.details
                val chapters = current.chapters
                val continueChapter = chapters.firstOrNull { !it.isRead && it.lastPage > 0 }
                    ?: chapters.firstOrNull { !it.isRead }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "manga-banner", contentType = "mangaBanner") {
                        MangaBanner(
                            title = details.title,
                            coverUrl = details.thumbnailUrl ?: detailsKey.thumbnailUrl,
                            onBack = onBack,
                            inLibrary = inLibrary,
                            onToggleLibrary = { viewModel.toggleLibrary() },
                        )
                    }
                    if (!details.genres.isNullOrEmpty()) {
                        item(key = "manga-genres", contentType = "mangaGenres") {
                            MangaGenresRow(details.genres!!)
                        }
                    }
                    if (!details.description.isNullOrBlank()) {
                        item(key = "manga-synopsis", contentType = "mangaSynopsis") {
                            MangaSynopsis(details.description!!)
                        }
                    }
                    item(key = "manga-info", contentType = "mangaInfo") {
                        MangaInfoSection(
                            author = details.author,
                            artist = details.artist,
                            status = details.status,
                            sourceName = current.sourceName,
                            chapterCount = chapters.size,
                            tracker = tracker,
                            onToggleTracker = { viewModel.toggleTracker() },
                        )
                    }
                    if (continueChapter != null) {
                        item(key = "manga-continue", contentType = "mangaContinue") {
                            ContinueReadingCard(
                                chapterName = continueChapter.chapter.name,
                                isResume = continueChapter.lastPage > 0,
                                onClick = {
                                    onOpenReader(
                                        MangaReaderKey(
                                            sourceId = detailsKey.sourceId,
                                            mangaUrl = detailsKey.mangaUrl,
                                            chapterUrl = continueChapter.chapter.url
                                                ?: continueChapter.chapter.externalId,
                                            chapterNumber = continueChapter.chapter.number.toFloat(),
                                            mainId = mintedMainId ?: detailsKey.mainId,
                                            startPage = continueChapter.lastPage,
                                            title = details.title,
                                            chapterName = continueChapter.chapter.name,
                                        )
                                    )
                                },
                            )
                        }
                    }
                    item(key = "manga-chapters-head", contentType = "mangaChaptersHead") {
                        Text(
                            text = "Chapters (${chapters.size})",
                            fontFamily = RobotoFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                        )
                    }
                    items(
                        chapters,
                        key = { "manga-ch-${it.chapter.url ?: it.chapter.externalId}" },
                        contentType = { "mangaChapterRow" },
                    ) { chapterUi ->
                        ChapterRow(
                            chapter = chapterUi,
                            downloadState = chapterDownloads[
                                chapterUi.chapter.url ?: chapterUi.chapter.externalId
                            ],
                            onDownload = { viewModel.downloadChapter(chapterUi.chapter) },
                            onClick = {
                                onOpenReader(
                                    MangaReaderKey(
                                        sourceId = detailsKey.sourceId,
                                        mangaUrl = detailsKey.mangaUrl,
                                        chapterUrl = chapterUi.chapter.url ?: chapterUi.chapter.externalId,
                                        chapterNumber = chapterUi.chapter.number.toFloat(),
                                        mainId = mintedMainId ?: detailsKey.mainId,
                                        startPage = chapterUi.lastPage,
                                        title = details.title,
                                        chapterName = chapterUi.chapter.name,
                                    )
                                )
                            },
                        )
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
    }
}

@Composable
private fun MangaBanner(
    title: String,
    coverUrl: String?,
    onBack: () -> Unit,
    // ROUND 211: the library bookmark toggle (in the top action row).
    inLibrary: Boolean = false,
    onToggleLibrary: () -> Unit = {},
) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp),
        ) {
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.2f),
                                Color.Transparent,
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    ),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp).clickable(onClick = onBack),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            // ROUND 211: the library bookmark (filled = in the library).
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp).clickable(onClick = onToggleLibrary),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (inLibrary) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription = if (inLibrary) "Remove from library" else "Add to library",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            if (coverUrl != null) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = title,
                    modifier = Modifier
                        .size(width = 100.dp, height = 150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            RoundedCornerShape(12.dp),
                        ),
                    contentScale = ContentScale.Crop,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = RobotoFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MangaGenresRow(genres: List<String>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        genres.forEach { genre ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = genre,
                    fontFamily = RobotoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MangaSynopsis(description: String) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = description,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (expanded) "Show less" else "Show more",
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { expanded = !expanded },
        )
    }
}

@Composable
private fun MangaInfoSection(
    author: String?,
    artist: String?,
    status: String?,
    sourceName: String?,
    chapterCount: Int,
    tracker: MangaDetailsViewModel.TrackerUi?,
    onToggleTracker: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(
            text = "Information",
            fontFamily = RobotoFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        author?.takeIf { it.isNotBlank() }?.let { MangaInfoRow("Author", it) }
        artist?.takeIf { it.isNotBlank() }?.let { MangaInfoRow("Artist", it) }
        status?.takeIf { it.isNotBlank() }?.let { MangaInfoRow("Status", it.replaceFirstChar { c -> c.uppercase() }) }
        MangaInfoRow("Chapters", chapterCount.toString())
        sourceName?.takeIf { it.isNotBlank() }?.let { MangaInfoRow("Source", it) }
        // ROUND 209 (Part G): the tracker link — the auto-linked AniList title
        // + the user's tracking opt-in (the read bridge relays only TRACKED
        // manga). Null = no confident AniList match yet (never a silent write).
        if (tracker != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Track on AniList",
                            fontFamily = RobotoFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = tracker.linkedTitle,
                            fontFamily = RobotoFamily,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    androidx.compose.material3.Switch(
                        checked = tracker.isTracked,
                        onCheckedChange = { onToggleTracker() },
                    )
                }
            }
        }
    }
}

@Composable
private fun MangaInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun ContinueReadingCard(
    chapterName: String,
    isResume: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isResume) "Continue reading" else "Start reading",
                    fontFamily = RobotoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = chapterName,
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * One chapter row on the shared [EpisodeClassicRow] anatomy: the number
 * label slot carries the chapter number, the title slot the chapter name,
 * audio pills empty (chapters have scanlators, not audio variants — the
 * scanlator rides the date line), watched = read (dimmed), progress =
 * pages read. The download slot stays empty until Part F.
 */
@Composable
private fun ChapterRow(
    chapter: MangaDetailsViewModel.ChapterUi,
    downloadState: String?,
    onDownload: () -> Unit,
    onClick: () -> Unit,
) {
    val number = chapter.chapter.number
    val numberText = if (number % 1.0 == 0.0) number.toInt().toString() else number.toString()
    val dateText = chapter.chapter.dateUpload?.let { ts ->
        if (ts > 0L) SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(ts)) else null
    }
    EpisodeClassicRow(
        thumbnailUrl = null,
        fallbackNumberText = numberText,
        numberLabel = {
            Text(
                text = numberText,
                fontFamily = RobotoFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        displayTitle = chapter.chapter.name,
        dateText = dateText,
        audioTags = emptyList(),
        synopsis = null,
        pillsRowVisible = false,
        showWatchProgress = chapter.pageCount > 0 && !chapter.isRead,
        progressFraction = if (chapter.pageCount > 0) {
            chapter.lastPage.toFloat() / chapter.pageCount.toFloat()
        } else {
            0f
        },
        downloadControl = {
            ChapterDownloadButton(state = downloadState, onDownload = onDownload)
        },
        showDownloadControl = true,
        downloadProgress = null,
        isWatched = chapter.isRead,
        dimWatched = true,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

/**
 * ROUND 209 (Part F): the chapter download control — idle (arrow) /
 * downloading (spinner) / downloaded (check). Deliberately minimal: the
 * chapter path has no pause/resume UI yet (the engine supports it; the
 * controls land with the downloads-page parity round).
 */
@Composable
private fun ChapterDownloadButton(
    state: String?,
    onDownload: () -> Unit,
) {
    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            "downloading" -> CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            "downloaded" -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Chapter downloaded",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            else -> Surface(
                color = Color.Transparent,
                shape = CircleShape,
                modifier = Modifier.size(36.dp).clickable(onClick = onDownload),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download chapter",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
