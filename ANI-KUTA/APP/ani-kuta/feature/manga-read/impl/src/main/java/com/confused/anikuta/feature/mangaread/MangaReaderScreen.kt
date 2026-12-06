package com.confused.anikuta.feature.mangaread

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.confused.anikuta.core.designsystem.theme.RobotoFamily
import com.confused.anikuta.core.providerapi.SourcePage
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * The manga reader (ROUND 209, Part E) — Compose-native, reskinned in our
 * design language (the plan's decision: no RecyclerView/WebGPU port).
 *
 * Three modes (the mode pill in the top chrome):
 * - **pager** (LTR): [HorizontalPager], tap right/left edge = next/prev.
 * - **pagerRtl**: the pager reversed (Mihon's right-to-left).
 * - **vertical**: the webtoon strip (LazyColumn; the current page is the
 *   first visible item).
 *
 * Chrome: back + title + mode pill on top; page indicator + progress bar
 * at the bottom. Keep-screen-on while reading (the WatchScreen precedent).
 */
@Composable
fun MangaReaderScreen(
    readerKey: MangaReaderKey,
    onBack: () -> Unit,
    viewModel: MangaReaderViewModel = koinViewModel(),
) {
    BackHandler(enabled = true) {
        viewModel.onDispose()
        onBack()
    }
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    DisposableEffect(Unit) {
        activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            viewModel.onDispose()
        }
    }
    LaunchedEffect(readerKey) { viewModel.load(readerKey) }

    val state by viewModel.state.collectAsState()
    val mode by viewModel.mode.collectAsState()
    var chromeVisible by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when (val current = state) {
            is MangaReaderViewModel.UiState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            is MangaReaderViewModel.UiState.Failed -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Text(
                    text = "Couldn't open this chapter",
                    fontFamily = RobotoFamily,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = current.message,
                    fontFamily = RobotoFamily,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                )
            }

            is MangaReaderViewModel.UiState.Ready -> {
                when (mode) {
                    "vertical" -> VerticalReader(
                        pages = current.pages,
                        startPage = current.currentPage,
                        onPageChanged = viewModel::onPageChanged,
                        onToggleChrome = { chromeVisible = !chromeVisible },
                    )
                    "pagerRtl" -> PagerReader(
                        pages = current.pages,
                        startPage = current.currentPage,
                        reverseLayout = true,
                        onPageChanged = viewModel::onPageChanged,
                        onToggleChrome = { chromeVisible = !chromeVisible },
                    )
                    else -> PagerReader(
                        pages = current.pages,
                        startPage = current.currentPage,
                        reverseLayout = false,
                        onPageChanged = viewModel::onPageChanged,
                        onToggleChrome = { chromeVisible = !chromeVisible },
                    )
                }
                if (chromeVisible) {
                    ReaderChrome(
                        title = readerKey.title ?: "",
                        chapterName = current.chapterName,
                        currentPage = current.currentPage,
                        pageCount = current.pages.size,
                        mode = mode,
                        onModeSelect = viewModel::setMode,
                        onBack = {
                            viewModel.onDispose()
                            onBack()
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                    ReaderFooter(
                        currentPage = current.currentPage,
                        pageCount = current.pages.size,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderChrome(
    title: String,
    chapterName: String,
    currentPage: Int,
    pageCount: Int,
    mode: String,
    onModeSelect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.55f))
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.5f),
                shape = androidx.compose.foundation.shape.CircleShape,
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
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = RobotoFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                )
                if (chapterName.isNotBlank()) {
                    Text(
                        text = chapterName,
                        fontFamily = RobotoFamily,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
            }
            ReaderModePill(mode = mode, onSelect = onModeSelect)
        }
    }
}

@Composable
private fun ReaderModePill(
    mode: String,
    onSelect: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(3.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp),
    ) {
        ModePillSegment("Page", mode == "pager") { onSelect("pager") }
        ModePillSegment("RTL", mode == "pagerRtl") { onSelect("pagerRtl") }
        ModePillSegment("Strip", mode == "vertical") { onSelect("vertical") }
    }
}

@Composable
private fun ModePillSegment(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        shape = RoundedCornerShape(17.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White.copy(alpha = 0.8f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ReaderFooter(
    currentPage: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "${currentPage + 1} / $pageCount",
            fontFamily = RobotoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { if (pageCount > 0) (currentPage + 1).toFloat() / pageCount else 0f },
            color = MaterialTheme.colorScheme.primary,
            trackColor = Color.White.copy(alpha = 0.25f),
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp)),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagerReader(
    pages: List<SourcePage>,
    startPage: Int,
    reverseLayout: Boolean,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = startPage.coerceIn(0, pages.lastIndex),
        pageCount = { pages.size },
    )
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { page ->
            onPageChanged(page)
        }
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = reverseLayout,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(pages.size, reverseLayout) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat()
                    val forward = if (reverseLayout) offset.x < width / 2 else offset.x >= width / 2
                    val target = if (forward) {
                        (pagerState.currentPage + 1).coerceAtMost(pages.lastIndex)
                    } else {
                        (pagerState.currentPage - 1).coerceAtLeast(0)
                    }
                    if (target != pagerState.currentPage) {
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                }
            },
    ) { page ->
        ReaderPageImage(page = pages[page], onTap = onToggleChrome)
    }
}

@Composable
private fun VerticalReader(
    pages: List<SourcePage>,
    startPage: Int,
    onPageChanged: (Int) -> Unit,
    onToggleChrome: () -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = startPage.coerceIn(0, pages.lastIndex),
    )
    val firstVisible by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    LaunchedEffect(firstVisible) {
        onPageChanged(firstVisible)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(pages, key = { index, _ -> index }) { _, page ->
            ReaderPageImage(page = page, onTap = onToggleChrome, fullWidth = true)
        }
    }
}

@Composable
private fun ReaderPageImage(
    page: SourcePage,
    onTap: () -> Unit,
    fullWidth: Boolean = false,
) {
    val context = LocalContext.current
    val model = remember(page.imageUrl, page.url) {
        ImageRequest.Builder(context)
            .data(page.imageUrl ?: page.url)
            .crossfade(true)
            .build()
    }
    Box(
        modifier = Modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            .pointerInput(page.index) {
                detectTapGestures { onTap() }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = model,
            contentDescription = "Page ${page.index + 1}",
            contentScale = if (fullWidth) ContentScale.FillWidth else ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
