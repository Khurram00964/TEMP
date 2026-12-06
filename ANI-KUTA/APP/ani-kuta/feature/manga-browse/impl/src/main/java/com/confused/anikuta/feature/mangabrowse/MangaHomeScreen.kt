package com.confused.anikuta.feature.mangabrowse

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.MenuBook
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.confused.anikuta.core.designsystem.component.CollapsingHeader
import com.confused.anikuta.core.designsystem.component.ScrollBlurOverlay
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.designsystem.theme.headerScrim
import com.confused.anikuta.core.designsystem.theme.screenBackground
import com.confused.anikuta.core.providerapi.ImageExtensionProvider
import com.confused.anikuta.core.providerapi.Source
import com.confused.anikuta.core.providerapi.SourceContent
import com.confused.anikuta.feature.mangadetails.MangaDetailsKey
import kotlinx.coroutines.flow.catch
import org.koin.compose.koinInject

/**
 * The manga home (ROUND 209, Part C) — the image-mode root.
 *
 * Deliberately THIN (the plan's §8 discipline: no parallel home system):
 * one shelf per enabled Mihon source (the source's popular page), poster
 * cards in the home's own anatomy, and an honest empty/no-sources state
 * that routes the user to the Extensions page's Mihon tab. Tapping a cover
 * opens the manga details (Part D).
 */
@Composable
fun MangaHomeScreen(
    onOpenManga: (MangaDetailsKey) -> Unit,
    onOpenExtensions: () -> Unit = {},
    provider: ImageExtensionProvider = koinInject(),
) {
    val sources by provider.observeInstalledSources().collectAsState(initial = emptyList())
    val listState = rememberLazyListState()
    val collapsed by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.screenBackground),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ROUND 211: "Browse" — the same home heading the video home
            // carries (the screen IS the home; only its content is manga).
            CollapsingHeader(
                title = "Browse",
                collapsed = collapsed,
                modifier = Modifier.fillMaxWidth(),
            )
            if (sources.isEmpty()) {
                MangaHomeEmptyState(onOpenExtensions = onOpenExtensions)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(sources, key = { it.key }) { source ->
                        SourceShelf(
                            source = source,
                            provider = provider,
                            onOpenManga = onOpenManga,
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
// ROUND 211: the empty state explains BOTH setup steps (add a repository,
// then install a source) — previously it read as if nothing was configured
// even when a repo existed.
private fun MangaHomeEmptyState(onOpenExtensions: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "No manga sources yet",
            fontFamily = RobotoFamily,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "1. Add a Mihon repository (Extensions → Mihon tab → repositories).\n" +
                "2. Install a manga source from it — its popular titles appear here.",
            fontFamily = RobotoFamily,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onOpenExtensions),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "Open Extensions",
                    fontFamily = RobotoFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun SourceShelf(
    source: Source,
    provider: ImageExtensionProvider,
    onOpenManga: (MangaDetailsKey) -> Unit,
) {
    var items by remember(source.key) { mutableStateOf<List<SourceContent>?>(null) }
    var failed by remember(source.key) { mutableStateOf(false) }
    // ROUND 212: the retry counter lets the failed shelf reload in place
    // (the previous copy pointed at a Search pull-refresh that never
    // existed on this screen).
    var retryCount by remember(source.key) { mutableStateOf(0) }
    LaunchedEffect(source.key, retryCount) {
        items = null
        failed = false
        provider.fetchContentList(source, 1)
            .catch { failed = true }
            .collect { items = it }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = source.name,
                fontFamily = RobotoFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = source.lang.uppercase(),
                fontFamily = RobotoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val shelfItems = items
        when {
            failed -> Row(
                modifier = Modifier.padding(start = 20.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Couldn't load this source.",
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Retry",
                    fontFamily = RobotoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { retryCount++ },
                )
            }
            shelfItems == null -> Box(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                )
            }
            shelfItems.isEmpty() -> Text(
                text = "No popular titles right now.",
                fontFamily = RobotoFamily,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, top = 6.dp),
            )
            else -> LazyRow(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(shelfItems, key = { it.contentKey }) { content ->
                    MangaPosterCard(
                        content = content,
                        onClick = {
                            onOpenManga(
                                MangaDetailsKey(
                                    sourceId = source.sourceId.toLongOrNull() ?: 0L,
                                    mangaUrl = content.url ?: content.externalId,
                                    title = content.title,
                                    thumbnailUrl = content.thumbnailUrl,
                                )
                            )
                        },
                    )
                }
            }
        }
    }
}

private val MangaThumbShape = RoundedCornerShape(12.dp)

@Composable
private fun MangaPosterCard(
    content: SourceContent,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(104.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(MangaThumbShape)
                .border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    MangaThumbShape,
                )
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            content.thumbnailUrl?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = content.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(
            text = content.title,
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
