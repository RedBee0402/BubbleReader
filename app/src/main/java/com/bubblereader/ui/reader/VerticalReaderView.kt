package com.bubblereader.ui.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.bubblereader.comic.PageDimensions
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Continuous vertical page scrolling ("Vertical" mode): whole pages stacked top to bottom,
 * decoded lazily per visible item and cached by PageBitmapCache.
 */
@Composable
fun VerticalReaderView(
    totalPages: Int,
    pageDimensionsByPage: Map<Int, PageDimensions>,
    currentPage: Int,
    jumpRequest: WebtoonJumpRequest,
    beatCommands: SharedFlow<WebtoonBeatCommand>,
    backgroundColor: Color,
    onVisiblePageChanged: (Int) -> Unit,
    onToggleHud: () -> Unit,
    getCachedPage: (Int) -> Bitmap?,
    loadPage: suspend (Int) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    if (totalPages <= 0) return
    val initialIndex = jumpRequest.pageIndex.coerceIn(0, totalPages - 1)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    var lastHandledNonce by rememberSaveable { mutableStateOf(jumpRequest.nonce) }
    var programmaticScrollCount by remember { mutableStateOf(0) }
    val latestOnVisiblePageChanged by rememberUpdatedState(onVisiblePageChanged)

    LaunchedEffect(jumpRequest.nonce) {
        if (jumpRequest.nonce != lastHandledNonce) {
            lastHandledNonce = jumpRequest.nonce
            val target = jumpRequest.pageIndex.coerceIn(0, totalPages - 1)
            programmaticScrollCount++
            try {
                listState.scrollToItem(target)
            } finally {
                programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
            }
        }
    }

    LaunchedEffect(listState, totalPages) {
        snapshotFlow {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) {
                currentPage.coerceIn(0, totalPages - 1)
            } else {
                val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
                val best = visible.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
                }
                best?.index?.coerceIn(0, totalPages - 1) ?: 0
            }
        }.distinctUntilChanged().collect { page ->
            latestOnVisiblePageChanged(page)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        val viewportHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        LaunchedEffect(beatCommands) {
            beatCommands.collect { command ->
                programmaticScrollCount++
                try {
                    when (command) {
                        WebtoonBeatCommand.SCROLL_DOWN -> listState.animateScrollBy(0.85f * viewportHeightPx)
                        WebtoonBeatCommand.SCROLL_UP -> listState.animateScrollBy(-0.85f * viewportHeightPx)
                        WebtoonBeatCommand.RESET_ZOOM -> Unit
                    }
                } finally {
                    programmaticScrollCount = (programmaticScrollCount - 1).coerceAtLeast(0)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(totalPages) { pageIndex ->
                VerticalPageItem(
                    pageIndex = pageIndex,
                    totalPages = totalPages,
                    dimensions = pageDimensionsByPage[pageIndex],
                    fallbackDimensions = pageDimensionsByPage.values.firstOrNull(),
                    getCachedPage = getCachedPage,
                    loadPage = loadPage,
                    onToggleHud = onToggleHud,
                )
            }
        }
    }
}

@Composable
private fun VerticalPageItem(
    pageIndex: Int,
    totalPages: Int,
    dimensions: PageDimensions?,
    fallbackDimensions: PageDimensions?,
    getCachedPage: (Int) -> Bitmap?,
    loadPage: suspend (Int) -> Bitmap?,
    onToggleHud: () -> Unit,
) {
    var bitmap by remember(pageIndex) { mutableStateOf(getCachedPage(pageIndex)?.takeIf { !it.isRecycled }) }
    LaunchedEffect(pageIndex) {
        if (bitmap == null || bitmap?.isRecycled == true) {
            bitmap = loadPage(pageIndex)?.takeIf { !it.isRecycled }
        }
    }
    val dims = dimensions ?: fallbackDimensions
    val pageAspect = if (dims != null && dims.width > 0 && dims.height > 0) {
        dims.width.toFloat() / dims.height.toFloat()
    } else {
        0.7f
    }
    val currentBitmap = bitmap
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleHud() })
            },
        contentAlignment = Alignment.Center,
    ) {
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            val image = remember(currentBitmap) { currentBitmap.asImageBitmap() }
            Image(
                bitmap = image,
                contentDescription = "Страница ${pageIndex + 1} из $totalPages",
                contentScale = ContentScale.FillWidth,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        (currentBitmap.width.toFloat() / currentBitmap.height.toFloat()).coerceIn(0.05f, 20f),
                    ),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(pageAspect.coerceIn(0.05f, 20f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}
