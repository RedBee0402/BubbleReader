@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.bubblereader.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bubblereader.LocalVolumeKeyController
import com.bubblereader.VolumeKeyListener
import com.bubblereader.data.db.ChapterEntity
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ComicMetadata
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.detection.ComicPanel
import com.bubblereader.ui.FoldLayoutPolicy
import com.bubblereader.ui.theme.Spacing
import com.bubblereader.ui.theme.monoLabelStyle
import com.bubblereader.ui.theme.monoSmallStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

private val WEBTOON_PADDING_OPTIONS: List<Pair<Float, String>> = listOf(
    0.0f to "0%",
    0.08f to "8%",
    0.16f to "16%",
    0.24f to "24%",
)

private val READER_MODES = listOf(ReadingMode.PAGED, ReadingMode.VERTICAL, ReadingMode.WEBTOON)

private const val MAX_PAGED_ZOOM = 5f
private const val DOUBLE_TAP_PAGED_ZOOM = 2.6f

private fun ReadingMode.modeLabel(): String = when (this) {
    ReadingMode.PAGED -> "Постранично"
    ReadingMode.VERTICAL -> "Вертикально"
    ReadingMode.WEBTOON -> "Вебтун"
}

private fun ReadingMode.shortLabel(): String = when (this) {
    ReadingMode.PAGED -> "Страницы"
    ReadingMode.VERTICAL -> "Вертикально"
    ReadingMode.WEBTOON -> "Вебтун"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onNavigateBack: () -> Unit,
) {
    val comic by viewModel.comic.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val chapterScanProgress by viewModel.chapterScanProgress.collectAsStateWithLifecycle()
    val metadata by viewModel.metadata.collectAsStateWithLifecycle()
    val metadataLoaded by viewModel.metadataLoaded.collectAsStateWithLifecycle()
    val currentPage by viewModel.currentPage.collectAsStateWithLifecycle()
    val readingMode by viewModel.readingMode.collectAsStateWithLifecycle()
    val webtoonSidePadding by viewModel.webtoonSidePaddingFraction.collectAsStateWithLifecycle()
    val webtoonPageGapEnabled by viewModel.webtoonPageGapEnabled.collectAsStateWithLifecycle()
    val pageDimensionsByPage by viewModel.pageDimensionsByPage.collectAsStateWithLifecycle()
    val webtoonJumpRequest by viewModel.webtoonJumpRequest.collectAsStateWithLifecycle()
    val verticalJumpRequest by viewModel.verticalJumpRequest.collectAsStateWithLifecycle()
    val twoPageSpreadEnabled by viewModel.twoPageSpreadEnabled.collectAsStateWithLifecycle()
    val spreadActiveFromViewModel by viewModel.spreadActive.collectAsStateWithLifecycle()
    val guidedViewEnabled by viewModel.guidedViewEnabled.collectAsStateWithLifecycle()
    val panels by viewModel.panels.collectAsStateWithLifecycle()
    val activePanelIndex by viewModel.activePanelIndex.collectAsStateWithLifecycle()
    val trimBordersEnabled by viewModel.trimBordersEnabled.collectAsStateWithLifecycle()
    val hudVisible by viewModel.hudVisible.collectAsStateWithLifecycle()
    val loadedPageBitmap by viewModel.loadedPageBitmap.collectAsStateWithLifecycle()
    val secondaryPageBitmap by viewModel.secondaryPageBitmap.collectAsStateWithLifecycle()
    val primaryTrimRect by viewModel.primaryTrimRect.collectAsStateWithLifecycle()
    val secondaryTrimRect by viewModel.secondaryTrimRect.collectAsStateWithLifecycle()
    val pageEdgeColors by viewModel.pageEdgeColors.collectAsStateWithLifecycle()
    val isPageLoading by viewModel.isPageLoading.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()

    var showChaptersSheet by rememberSaveable { mutableStateOf(false) }
    var showMetadataDialog by rememberSaveable { mutableStateOf(false) }

    val configuration = LocalConfiguration.current
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val containerSize = windowInfo.containerSize
    val windowWidthDp = if (containerSize.width > 0 && containerSize.height > 0) {
        with(density) { containerSize.width.toDp() }
    } else {
        configuration.screenWidthDp.dp
    }
    val windowHeightDp = if (containerSize.width > 0 && containerSize.height > 0) {
        with(density) { containerSize.height.toDp() }
    } else {
        configuration.screenHeightDp.dp
    }
    val wideLandscape = FoldLayoutPolicy.isWideLandscape(windowWidthDp.value, windowHeightDp.value)
    val totalPagesForLayout = maxOf(
        viewModel.totalPageCount(),
        comic?.pageCount ?: 0,
        pageDimensionsByPage.size,
    )
    val shouldUseSpread = readingMode == ReadingMode.PAGED &&
        twoPageSpreadEnabled &&
        wideLandscape &&
        !guidedViewEnabled &&
        totalPagesForLayout > 1
    LaunchedEffect(shouldUseSpread) {
        viewModel.setSpreadActive(shouldUseSpread)
    }
    val spreadActive = spreadActiveFromViewModel &&
        readingMode == ReadingMode.PAGED &&
        !guidedViewEnabled

    val readingDirection = comic?.readingDirection ?: ReadingDirection.LTR
    val hasOrganizationInfo = comic?.let { entity ->
        entity.storyArc.isNotBlank() || entity.seriesName.isNotBlank() ||
            entity.chronologyYear > 0 || entity.metadataStatus != MetadataStatus.LOCAL ||
            entity.sourceFolderPath.isNotBlank()
    } == true
    val hasLocalInfo = metadata != null || hasOrganizationInfo
    val activeChapter = remember(chapters, currentPage) {
        if (chapters.size < 2) {
            null
        } else {
            chapters.lastOrNull { currentPage >= it.startPage && currentPage <= it.endPage }
                ?: chapters.lastOrNull { currentPage >= it.startPage }
                ?: chapters.firstOrNull()
        }
    }

    val webtoonBeatCommands = remember { MutableSharedFlow<WebtoonBeatCommand>(extraBufferCapacity = 4) }
    val verticalBeatCommands = remember { MutableSharedFlow<WebtoonBeatCommand>(extraBufferCapacity = 4) }
    var webtoonZoomScale by remember { mutableFloatStateOf(1f) }
    var pagedZoomScale by remember { mutableFloatStateOf(1f) }
    var pagedZoomResetNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(readingMode, guidedViewEnabled) {
        if (readingMode != ReadingMode.PAGED || guidedViewEnabled) {
            pagedZoomScale = 1f
        }
    }

    val motionScheme = MaterialTheme.motionScheme
    val fallbackBgColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val targetTopColor = remember(pageEdgeColors, fallbackBgColor) {
        pageEdgeColors?.let { Color(it.topColorArgb) } ?: fallbackBgColor
    }
    val targetBottomColor = remember(pageEdgeColors, fallbackBgColor) {
        pageEdgeColors?.let { Color(it.bottomColorArgb) } ?: fallbackBgColor
    }
    val animatedTopColor by animateColorAsState(
        targetValue = targetTopColor,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "pageTopEdgeColor",
    )
    val animatedBottomColor by animateColorAsState(
        targetValue = targetBottomColor,
        animationSpec = motionScheme.defaultEffectsSpec(),
        label = "pageBottomEdgeColor",
    )

    val view = LocalView.current
    val isSystemDark = isSystemInDarkTheme()
    val lightStatusBars = targetTopColor.luminance() > 0.5f
    val lightNavigationBars = targetTopColor.luminance() > 0.5f
    LaunchedEffect(view, lightStatusBars, lightNavigationBars) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = lightStatusBars
        controller.isAppearanceLightNavigationBars = lightNavigationBars
    }
    DisposableEffect(view, isSystemDark) {
        onDispose {
            val window = view.context.findActivity()?.window ?: return@onDispose
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isSystemDark
            controller.isAppearanceLightNavigationBars = !isSystemDark
        }
    }

    val latestReadingMode by rememberUpdatedState(readingMode)
    val latestHudVisible by rememberUpdatedState(hudVisible)

    fun handleStepForward() {
        when (latestReadingMode) {
            ReadingMode.WEBTOON -> webtoonBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_DOWN)
            ReadingMode.VERTICAL -> verticalBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_DOWN)
            ReadingMode.PAGED -> viewModel.stepForward()
        }
    }

    fun handleStepBackward() {
        when (latestReadingMode) {
            ReadingMode.WEBTOON -> webtoonBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_UP)
            ReadingMode.VERTICAL -> verticalBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_UP)
            ReadingMode.PAGED -> viewModel.stepBackward()
        }
    }

    val volumeKeyController = LocalVolumeKeyController.current
    DisposableEffect(volumeKeyController, viewModel) {
        val listener = object : VolumeKeyListener {
            override fun onVolumeUp(): Boolean {
                handleStepBackward()
                return true
            }

            override fun onVolumeDown(): Boolean {
                handleStepForward()
                return true
            }
        }
        volumeKeyController?.registerListener(listener)
        onDispose { volumeKeyController?.unregisterListener(listener) }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.VolumeDown || event.key == Key.VolumeUp) {
                    if (event.type == KeyEventType.KeyDown) {
                        if (event.key == Key.VolumeDown) handleStepForward() else handleStepBackward()
                    }
                    return@onPreviewKeyEvent true
                }
                if (event.type == KeyEventType.KeyDown) {
                    val isRtl = readingDirection == ReadingDirection.RTL
                    when (event.key) {
                        Key.DirectionRight -> {
                            if (isRtl) handleStepBackward() else handleStepForward()
                            true
                        }
                        Key.DirectionLeft -> {
                            if (isRtl) handleStepForward() else handleStepBackward()
                            true
                        }
                        Key.DirectionDown, Key.PageDown, Key.Spacebar -> {
                            handleStepForward()
                            true
                        }
                        Key.DirectionUp, Key.PageUp -> {
                            handleStepBackward()
                            true
                        }
                        Key.Escape -> {
                            if (latestHudVisible) {
                                viewModel.hideHud()
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
    ) {
        val rootMaxHeight = maxHeight
        val hudMaxWidth = if (wideLandscape) {
            ((maxWidth - Spacing.xl * 2f) / 2f).coerceIn(300.dp, 600.dp)
        } else {
            600.dp
        }

        if (loadError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(fallbackBgColor)
                    .padding(Spacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.m),
                    modifier = Modifier.widthIn(max = 420.dp),
                ) {
                    Text(
                        text = "Не удалось открыть комикс",
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = loadError ?: "Файл недоступен.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    FilledTonalButton(
                        onClick = onNavigateBack,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(Spacing.s))
                        Text("В библиотеку")
                    }
                }
            }
        } else {
            when (readingMode) {
                ReadingMode.WEBTOON -> {
                    val totalPages = totalPagesForLayout.coerceAtLeast(1)
                    WebtoonReaderView(
                        totalPages = totalPages,
                        pageDimensionsByPage = pageDimensionsByPage,
                        bubblesByPage = emptyMap(),
                        currentPage = currentPage,
                        activeBubble = null,
                        bubbleZoomEnabled = false,
                        preferredMagnification = 1f,
                        sidePaddingFraction = webtoonSidePadding,
                        pageGapEnabled = webtoonPageGapEnabled,
                        backgroundColor = animatedTopColor,
                        jumpRequest = webtoonJumpRequest,
                        beatCommands = webtoonBeatCommands,
                        onVisiblePageChanged = { pageIdx, slicesByPage ->
                            viewModel.onWebtoonVisiblePageChanged(pageIdx, slicesByPage)
                        },
                        onZoomScaleChanged = { scale -> webtoonZoomScale = scale },
                        onTapBubble = { _, _ -> },
                        onStepBubble = { forward ->
                            if (forward) webtoonBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_DOWN)
                            else webtoonBeatCommands.tryEmit(WebtoonBeatCommand.SCROLL_UP)
                        },
                        onDismissBubble = {},
                        onToggleHud = { viewModel.toggleHud() },
                        onHideHud = { viewModel.hideHud() },
                        onNavigateBack = {
                            viewModel.markCompleted()
                            onNavigateBack()
                        },
                        getCachedSlice = { slice -> viewModel.getCachedSlice(slice) },
                        loadSlice = { slice -> viewModel.getOrLoadSlice(slice) },
                        getCachedPage = { pageIdx -> viewModel.getCachedPage(pageIdx) },
                        loadPage = { pageIdx -> viewModel.getOrLoadPage(pageIdx) },
                        getCachedCutout = { null },
                        extractCutout = { _, _ -> null },
                        readingDirection = readingDirection,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                ReadingMode.VERTICAL -> {
                    val totalPages = totalPagesForLayout.coerceAtLeast(1)
                    VerticalReaderView(
                        totalPages = totalPages,
                        pageDimensionsByPage = pageDimensionsByPage,
                        currentPage = currentPage,
                        jumpRequest = verticalJumpRequest,
                        beatCommands = verticalBeatCommands,
                        backgroundColor = animatedTopColor,
                        onVisiblePageChanged = { pageIdx -> viewModel.onVerticalVisiblePageChanged(pageIdx) },
                        onToggleHud = { viewModel.toggleHud() },
                        getCachedPage = { pageIdx -> viewModel.getCachedPage(pageIdx) },
                        loadPage = { pageIdx -> viewModel.getOrLoadPage(pageIdx) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                ReadingMode.PAGED -> {
                    if (guidedViewEnabled) {
                        GuidedReaderContent(
                            viewModel = viewModel,
                            loadedPrimary = loadedPageBitmap,
                            panels = panels,
                            activePanelIndex = activePanelIndex,
                            currentPage = currentPage,
                            readingDirection = readingDirection,
                            topColor = animatedTopColor,
                            bottomColor = animatedBottomColor,
                            isPageLoading = isPageLoading,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        PagedReaderContent(
                            viewModel = viewModel,
                            loadedPrimary = loadedPageBitmap,
                            loadedSecondary = secondaryPageBitmap,
                            primaryTrimRect = primaryTrimRect,
                            secondaryTrimRect = secondaryTrimRect,
                            currentPage = currentPage,
                            totalPages = totalPagesForLayout.coerceAtLeast(1),
                            spreadActive = spreadActive,
                            readingDirection = readingDirection,
                            topColor = animatedTopColor,
                            bottomColor = animatedBottomColor,
                            isPageLoading = isPageLoading,
                            onZoomScaleChanged = { scale -> pagedZoomScale = scale },
                            resetZoomNonce = pagedZoomResetNonce,
                            pageTurnEffect = wideLandscape,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // -----------------------------------------------------------------------------------
        // Top HUD
        // -----------------------------------------------------------------------------------
        AnimatedVisibility(
            visible = hudVisible && loadError == null,
            enter = fadeIn(motionScheme.fastEffectsSpec()) +
                slideInVertically(motionScheme.defaultSpatialSpec()) { -it },
            exit = fadeOut(motionScheme.fastEffectsSpec()) +
                slideOutVertically(motionScheme.defaultSpatialSpec()) { -it },
            modifier = Modifier
                .align(if (wideLandscape) Alignment.TopEnd else Alignment.TopCenter)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
        ) {
            val totalPages = totalPagesForLayout.coerceAtLeast(1)
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = hudMaxWidth)
                    .fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "В библиотеку")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = comic?.title ?: "Загрузка…",
                            style = MaterialTheme.typography.titleMediumEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val chapterTag = activeChapter?.let { "${it.title} • " } ?: ""
                        val pageInfo = when {
                            guidedViewEnabled && readingMode == ReadingMode.PAGED -> {
                                val panelTotal = panels.size.coerceAtLeast(1)
                                "Стр. ${currentPage + 1}/$totalPages • Панель ${activePanelIndex.coerceIn(0, panelTotal - 1) + 1}/$panelTotal"
                            }
                            spreadActive && currentPage + 1 < totalPages -> {
                                "Стр. ${currentPage + 1}–${currentPage + 2}/$totalPages"
                            }
                            else -> "Стр. ${currentPage + 1}/$totalPages"
                        }
                        Text(
                            text = "$chapterTag$pageInfo • ${readingMode.modeLabel()}",
                            style = monoSmallStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (metadataLoaded && hasLocalInfo) {
                        IconButton(
                            onClick = {
                                viewModel.hideHud()
                                showMetadataDialog = true
                            },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = "О комиксе")
                        }
                    }
                    if (readingMode == ReadingMode.PAGED && !guidedViewEnabled && pagedZoomScale > 1.05f) {
                        FilledTonalButton(
                            onClick = { pagedZoomResetNonce++ },
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FitScreen,
                                contentDescription = "Сбросить масштаб",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(
                                text = String.format(Locale.US, "%.1fx", pagedZoomScale),
                                style = MaterialTheme.typography.labelMediumEmphasized,
                            )
                        }
                    } else if (comic != null) {
                        FilledTonalButton(
                            onClick = { viewModel.toggleReadingDirection() },
                            shapes = ButtonDefaults.shapes(),
                            contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Направление чтения",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text(
                                text = if (readingDirection == ReadingDirection.RTL) "Манга" else "Запад",
                                style = MaterialTheme.typography.labelMediumEmphasized,
                            )
                        }
                    }
                }
            }
        }

        // -----------------------------------------------------------------------------------
        // Bottom HUD
        // -----------------------------------------------------------------------------------
        AnimatedVisibility(
            visible = hudVisible && loadError == null,
            enter = fadeIn(motionScheme.fastEffectsSpec()) +
                slideInVertically(motionScheme.defaultSpatialSpec()) { it },
            exit = fadeOut(motionScheme.fastEffectsSpec()) +
                slideOutVertically(motionScheme.defaultSpatialSpec()) { it },
            modifier = Modifier
                .align(if (wideLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
        ) {
            val totalPages = totalPagesForLayout.coerceAtLeast(1)
            val maxSettingsCardHeight = (rootMaxHeight - 210.dp).coerceIn(112.dp, 360.dp)
            var sliderPage by remember(currentPage, totalPages) {
                mutableFloatStateOf(currentPage.coerceIn(0, totalPages - 1).toFloat())
            }

            Column(
                modifier = Modifier
                    .widthIn(max = hudMaxWidth)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = maxSettingsCardHeight)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = Spacing.l, vertical = Spacing.m),
                        verticalArrangement = Arrangement.spacedBy(Spacing.m),
                    ) {
                        // Reading mode selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            READER_MODES.forEachIndexed { index, mode ->
                                val shapes = when (index) {
                                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    READER_MODES.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                }
                                ToggleButton(
                                    checked = readingMode == mode,
                                    onCheckedChange = { checked ->
                                        if (checked) viewModel.setReadingMode(mode)
                                    },
                                    shapes = shapes,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { role = Role.RadioButton },
                                ) {
                                    Text(
                                        text = mode.shortLabel(),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        if (readingMode == ReadingMode.PAGED) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                ToggleButton(
                                    checked = guidedViewEnabled,
                                    onCheckedChange = { checked -> viewModel.setGuidedViewEnabled(checked) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = if (wideLandscape) "Панели" else "По панелям",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                                if (wideLandscape) {
                                    ToggleButton(
                                        checked = twoPageSpreadEnabled,
                                        onCheckedChange = { checked -> viewModel.setTwoPageSpreadEnabled(checked) },
                                        enabled = !guidedViewEnabled,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "Разворот",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                ToggleButton(
                                    checked = trimBordersEnabled,
                                    onCheckedChange = { checked -> viewModel.setTrimBordersEnabled(checked) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = if (wideLandscape) "Поля" else "Обрезать поля",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (!guidedViewEnabled) {
                                Text(
                                    text = "Два пальца — масштаб, двойной тап — 2,6×, перетаскивание — сдвиг увеличенной страницы.",
                                    style = monoSmallStyle(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        // Chapters
                        val scanProgress = chapterScanProgress
                        if (scanProgress != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Поиск глав…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${scanProgress.scanned} / ${scanProgress.total}",
                                        style = monoLabelStyle(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = {
                                        (scanProgress.scanned.toFloat() / scanProgress.total.coerceAtLeast(1).toFloat())
                                            .coerceIn(0f, 1f)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else if (activeChapter != null && chapters.size >= 2) {
                            val chapStart = activeChapter.startPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                            val chapEnd = activeChapter.endPage.coerceIn(chapStart, (totalPages - 1).coerceAtLeast(chapStart))
                            val chapPageCount = (chapEnd - chapStart + 1).coerceAtLeast(1)
                            var chapterSliderPage by remember(currentPage, activeChapter.id, chapStart, chapEnd) {
                                mutableFloatStateOf(currentPage.coerceIn(chapStart, chapEnd).toFloat())
                            }
                            val relativePage = (chapterSliderPage.roundToInt() - chapStart + 1).coerceIn(1, chapPageCount)
                            val chapterPercent = ((relativePage.toFloat() / chapPageCount.toFloat()) * 100f).roundToInt()
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { showChaptersSheet = true }
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                            contentDescription = "Список глав",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = activeChapter.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(Spacing.s))
                                    Text(
                                        text = "$relativePage / $chapPageCount ($chapterPercent%)",
                                        style = monoLabelStyle(),
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                    )
                                }
                                if (chapPageCount > 1) {
                                    Slider(
                                        value = chapterSliderPage,
                                        onValueChange = { chapterSliderPage = it },
                                        valueRange = chapStart.toFloat()..chapEnd.toFloat(),
                                        onValueChangeFinished = {
                                            viewModel.jumpToPage(chapterSliderPage.roundToInt())
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.secondary,
                                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                                        ),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        progress = { 1f },
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = Spacing.s),
                                    )
                                }
                            }
                        } else if (totalPages >= 12) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Главы",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (currentPage > 0) {
                                        TextButton(
                                            onClick = { viewModel.toggleChapterStartAtCurrentPage() },
                                            contentPadding = PaddingValues(horizontal = Spacing.s, vertical = 2.dp),
                                        ) {
                                            Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(Spacing.xs))
                                            Text("Разметить начало", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    TextButton(
                                        onClick = { viewModel.scanChapters() },
                                        contentPadding = PaddingValues(horizontal = Spacing.s, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(Spacing.xs))
                                        Text("Найти", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        if (totalPages > 1) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Страница",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "${sliderPage.roundToInt().coerceIn(0, totalPages - 1) + 1} / $totalPages",
                                        style = monoLabelStyle(),
                                    )
                                }
                                Slider(
                                    value = sliderPage,
                                    onValueChange = { sliderPage = it },
                                    valueRange = 0f..(totalPages - 1).toFloat(),
                                    onValueChangeFinished = { viewModel.jumpToPage(sliderPage.roundToInt()) },
                                )
                            }
                        }

                        if (readingMode == ReadingMode.WEBTOON) {
                            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (webtoonZoomScale > 1.05f) {
                                            String.format(Locale.US, "Масштаб %.1fx", webtoonZoomScale)
                                        } else {
                                            "Боковые поля"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (webtoonPageGapEnabled) "С промежутками" else "Сплошная лента",
                                        style = monoSmallStyle(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(
                                            ButtonGroupDefaults.ConnectedSpaceBetween,
                                        ),
                                    ) {
                                        WEBTOON_PADDING_OPTIONS.forEachIndexed { idx, (fraction, label) ->
                                            val selected = abs(webtoonSidePadding - fraction) < 0.01f
                                            val shapes = when (idx) {
                                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                                WEBTOON_PADDING_OPTIONS.lastIndex ->
                                                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                            }
                                            ToggleButton(
                                                checked = selected,
                                                onCheckedChange = { checked ->
                                                    if (checked) viewModel.setWebtoonSidePadding(fraction)
                                                },
                                                shapes = shapes,
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .semantics { role = Role.RadioButton },
                                            ) {
                                                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                            }
                                        }
                                    }
                                    ToggleButton(
                                        checked = webtoonPageGapEnabled,
                                        onCheckedChange = { viewModel.toggleWebtoonPageGap() },
                                        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = 6.dp),
                                    ) {
                                        Text("Промежутки", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }
                                if (webtoonZoomScale > 1.05f) {
                                    TextButton(
                                        onClick = { webtoonBeatCommands.tryEmit(WebtoonBeatCommand.RESET_ZOOM) },
                                        contentPadding = PaddingValues(horizontal = Spacing.s, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Rounded.FitScreen, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(Spacing.xs))
                                        Text("Сбросить масштаб", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                ) {
                    IconButton(
                        onClick = { handleStepBackward() },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Назад")
                    }
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    IconButton(
                        onClick = { showChaptersSheet = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Главы")
                    }
                    Spacer(modifier = Modifier.width(Spacing.xs))
                    if (readingMode == ReadingMode.PAGED) {
                        FilledTonalIconToggleButton(
                            checked = guidedViewEnabled,
                            onCheckedChange = { checked -> viewModel.setGuidedViewEnabled(checked) },
                            shapes = IconButtonDefaults.toggleableShapes(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ViewAgenda,
                                contentDescription = if (guidedViewEnabled) "Обычный режим" else "Режим по панелям",
                            )
                        }
                        Spacer(modifier = Modifier.width(Spacing.xs))
                    }
                    IconButton(
                        onClick = { handleStepForward() },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Вперёд")
                    }
                }
            }
        }

        // Subtle page/panel indicator while the HUD is hidden in Guided View.
        if (guidedViewEnabled && readingMode == ReadingMode.PAGED && !hudVisible && panels.isNotEmpty() && loadError == null) {
            val panelTotal = panels.size
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = Spacing.l),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = "Стр. ${currentPage + 1} • Панель ${activePanelIndex.coerceIn(0, panelTotal - 1) + 1}/$panelTotal",
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    style = monoSmallStyle(),
                )
            }
        }

        // When the HUD is hidden while zoomed, a tap on this pill resets zoom to fit.
        if (readingMode == ReadingMode.PAGED && !guidedViewEnabled && !hudVisible &&
            pagedZoomScale > 1.05f && loadError == null
        ) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = Spacing.l)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .clickable { pagedZoomResetNonce++ },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = "Масштаб ${String.format(Locale.US, "%.1fx", pagedZoomScale)} • нажмите, чтобы сбросить",
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    style = monoSmallStyle(),
                )
            }
        }

        if (showChaptersSheet) {
            ChaptersSheet(
                chapters = chapters,
                activeChapter = activeChapter,
                currentPage = currentPage,
                totalPages = totalPagesForLayout.coerceAtLeast(1),
                scanning = chapterScanProgress != null,
                onDismiss = { showChaptersSheet = false },
                onRescan = {
                    showChaptersSheet = false
                    viewModel.scanChapters()
                },
                onToggleChapterStart = { viewModel.toggleChapterStartAtCurrentPage() },
                onSelectChapter = { chapter ->
                    viewModel.jumpToPage(chapter.startPage)
                    showChaptersSheet = false
                },
            )
        }

        if (showMetadataDialog && (metadata != null || hasOrganizationInfo)) {
            ComicInfoDialog(
                metadata = metadata,
                comic = comic,
                onDismiss = { showMetadataDialog = false },
            )
        }
    }
}

// -------------------------------------------------------------------------------------------
// Paged / spread content
// -------------------------------------------------------------------------------------------

@Composable
private fun PagedReaderContent(
    viewModel: ReaderViewModel,
    loadedPrimary: LoadedPageBitmap?,
    loadedSecondary: LoadedPageBitmap?,
    primaryTrimRect: PageCropRect?,
    secondaryTrimRect: PageCropRect?,
    currentPage: Int,
    totalPages: Int,
    spreadActive: Boolean,
    readingDirection: ReadingDirection,
    topColor: Color,
    bottomColor: Color,
    isPageLoading: Boolean,
    onZoomScaleChanged: (Float) -> Unit = {},
    resetZoomNonce: Int = 0,
    pageTurnEffect: Boolean = false,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val hingeGapPx = with(density) { 10.dp.toPx() }
        val pageTurnCameraDistance = 14f * density.density
        val motionScheme = MaterialTheme.motionScheme
        val coroutineScope = rememberCoroutineScope()

        fun fitPageInRect(
            pageIndex: Int,
            bitmap: Bitmap,
            crop: PageCropRect,
            rectLeft: Float,
            rectTop: Float,
            rectWidth: Float,
            rectHeight: Float,
        ): PagedPageLayout {
            val contentW = (bitmap.width * crop.width).coerceAtLeast(1f)
            val contentH = (bitmap.height * crop.height).coerceAtLeast(1f)
            val fit = min(
                rectWidth.coerceAtLeast(1f) / contentW,
                rectHeight.coerceAtLeast(1f) / contentH,
            )
            val drawnWidth = contentW * fit
            val drawnHeight = contentH * fit
            return PagedPageLayout(
                pageIndex = pageIndex,
                bitmap = bitmap,
                crop = crop,
                left = rectLeft + (rectWidth - drawnWidth) / 2f,
                top = rectTop + (rectHeight - drawnHeight) / 2f,
                width = drawnWidth,
                height = drawnHeight,
            )
        }

        val expectSecondaryPage = spreadActive && currentPage + 1 < totalPages
        val primaryBmp = loadedPrimary
            ?.takeIf { it.pageIndex == currentPage && it.bitmap.isUsablePageBitmap() }
            ?.bitmap
        val secondaryBmp = if (expectSecondaryPage) {
            loadedSecondary
                ?.takeIf { it.pageIndex == currentPage + 1 && it.bitmap.isUsablePageBitmap() }
                ?.bitmap
        } else {
            null
        }
        val pagesReady = primaryBmp != null &&
            (!expectSecondaryPage || secondaryBmp != null || !isPageLoading)
        val showSpreadLayout = pagesReady && expectSecondaryPage && secondaryBmp != null
        val primaryCrop = primaryTrimRect ?: FULL_CROP
        val secondaryCrop = secondaryTrimRect ?: FULL_CROP

        val pageLayouts = when {
            !pagesReady -> emptyList()
            showSpreadLayout -> {
                val splitX = viewportW / 2f
                val leftRectWidth = (splitX - hingeGapPx / 2f).coerceAtLeast(1f)
                val rightRectLeft = splitX + hingeGapPx / 2f
                val rightRectWidth = (viewportW - rightRectLeft).coerceAtLeast(1f)
                val firstPageOnRight = readingDirection == ReadingDirection.RTL
                val primaryLeft = if (firstPageOnRight) rightRectLeft else 0f
                val primaryWidth = if (firstPageOnRight) rightRectWidth else leftRectWidth
                val secondaryLeft = if (firstPageOnRight) 0f else rightRectLeft
                val secondaryWidth = if (firstPageOnRight) leftRectWidth else rightRectWidth
                buildList {
                    add(fitPageInRect(currentPage, primaryBmp, primaryCrop, primaryLeft, 0f, primaryWidth, viewportH))
                    add(fitPageInRect(currentPage + 1, secondaryBmp, secondaryCrop, secondaryLeft, 0f, secondaryWidth, viewportH))
                }
            }
            else -> listOf(
                fitPageInRect(currentPage, primaryBmp, primaryCrop, 0f, 0f, viewportW, viewportH)
            )
        }
        val primaryLayout = pageLayouts.firstOrNull { it.pageIndex == currentPage } ?: pageLayouts.firstOrNull()
        val topStop = if (primaryLayout == null || primaryLayout.top <= 1f) {
            0f
        } else {
            (primaryLayout.top / viewportH + 0.01f).coerceIn(0.01f, 0.49f)
        }
        val bottomStop = if (primaryLayout == null || primaryLayout.top + primaryLayout.height >= viewportH - 1f) {
            1f
        } else {
            ((primaryLayout.top + primaryLayout.height) / viewportH - 0.01f).coerceIn(0.51f, 0.99f)
        }

        val latestShowSpreadLayout by rememberUpdatedState(showSpreadLayout)
        val latestReadingDirection by rememberUpdatedState(readingDirection)

        // Pinch / drag / double-tap zoom for paged and two-page spread reading.
        var zoomScale by remember { mutableFloatStateOf(1f) }
        var panX by remember { mutableFloatStateOf(0f) }
        var panY by remember { mutableFloatStateOf(0f) }
        var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
        var pendingTapJob by remember { mutableStateOf<Job?>(null) }
        var lastTapTimeMs by remember { mutableLongStateOf(0L) }
        var lastTapOffset by remember { mutableStateOf(Offset.Zero) }

        fun clampPanX(value: Float, scale: Float): Float {
            val limit = viewportW * (scale - 1f) / 2f
            return if (limit <= 0.5f) 0f else value.coerceIn(-limit, limit)
        }

        fun clampPanY(value: Float, scale: Float): Float {
            val limit = viewportH * (scale - 1f) / 2f
            return if (limit <= 0.5f) 0f else value.coerceIn(-limit, limit)
        }

        fun animatePageZoom(targetScale: Float, targetPanX: Float, targetPanY: Float) {
            zoomAnimJob?.cancel()
            val safeTargetScale = targetScale.coerceIn(1f, MAX_PAGED_ZOOM)
            val safeTargetPanX = if (safeTargetScale <= 1.001f) 0f else clampPanX(targetPanX, safeTargetScale)
            val safeTargetPanY = if (safeTargetScale <= 1.001f) 0f else clampPanY(targetPanY, safeTargetScale)
            zoomAnimJob = coroutineScope.launch {
                val startScale = zoomScale
                val startPanX = panX
                val startPanY = panY
                Animatable(0f).animateTo(
                    targetValue = 1f,
                    animationSpec = motionScheme.defaultSpatialSpec(),
                ) {
                    val f = value
                    val s = startScale + (safeTargetScale - startScale) * f
                    zoomScale = s
                    panX = clampPanX(startPanX + (safeTargetPanX - startPanX) * f, s)
                    panY = clampPanY(startPanY + (safeTargetPanY - startPanY) * f, s)
                }
                zoomScale = safeTargetScale
                panX = safeTargetPanX
                panY = safeTargetPanY
            }
        }

        val roundedZoomForHud = if (zoomScale < 1.05f) 1f else (zoomScale * 10f).roundToInt() / 10f
        LaunchedEffect(roundedZoomForHud) {
            onZoomScaleChanged(roundedZoomForHud)
        }

        LaunchedEffect(currentPage, spreadActive, viewportW, viewportH) {
            zoomAnimJob?.cancel()
            pendingTapJob?.cancel()
            zoomScale = 1f
            panX = 0f
            panY = 0f
            lastTapTimeMs = 0L
        }

        LaunchedEffect(resetZoomNonce) {
            if (resetZoomNonce > 0) animatePageZoom(1f, 0f, 0f)
        }

        // Comic page-turn animation for wide landscape windows (e.g. unfolded Fold 8).
        val pageKey = currentPage to spreadActive
        var stablePageKey by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
        var stableLayouts by remember { mutableStateOf<List<PagedPageLayout>>(emptyList()) }
        var outgoingLayouts by remember { mutableStateOf<List<PagedPageLayout>>(emptyList()) }
        var outgoingFlipSign by remember { mutableFloatStateOf(-1f) }
        var wasTurnEffectEnabled by remember { mutableStateOf(pageTurnEffect) }
        val turnProgress = remember { Animatable(0f) }

        LaunchedEffect(pageKey, pageLayouts.isNotEmpty(), viewportW, viewportH, pageTurnEffect, readingDirection) {
            if (pageLayouts.isEmpty()) return@LaunchedEffect
            val justEnabled = pageTurnEffect && !wasTurnEffectEnabled
            wasTurnEffectEnabled = pageTurnEffect
            val oldKey = stablePageKey
            if (oldKey == null) {
                stablePageKey = pageKey
                stableLayouts = pageLayouts
                return@LaunchedEffect
            }
            if (oldKey.first == pageKey.first) {
                // Same page (spread toggle, layout/direction change): keep the snapshot in sync.
                outgoingLayouts = emptyList()
                turnProgress.snapTo(0f)
                stablePageKey = pageKey
                stableLayouts = pageLayouts
                return@LaunchedEffect
            }
            val forward = pageKey.first > oldKey.first
            val rtl = readingDirection == ReadingDirection.RTL
            val flipSign = when {
                forward && rtl -> 1f
                forward && !rtl -> -1f
                !forward && rtl -> -1f
                else -> 1f
            }
            val previousLayouts = stableLayouts
            stablePageKey = pageKey
            stableLayouts = pageLayouts
            if (!pageTurnEffect || justEnabled || previousLayouts.isEmpty() ||
                previousLayouts.any { it.bitmap.isRecycled }
            ) {
                outgoingLayouts = emptyList()
                turnProgress.snapTo(0f)
                return@LaunchedEffect
            }
            outgoingLayouts = previousLayouts
            outgoingFlipSign = flipSign
            turnProgress.snapTo(0f)
            turnProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
            )
            outgoingLayouts = emptyList()
            turnProgress.snapTo(0f)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to topColor,
                            topStop to topColor,
                            bottomStop to bottomColor,
                            1f to bottomColor,
                        ),
                    ),
                )
                .pointerInput(viewportW, viewportH) {
                    val touchSlop = viewConfiguration.touchSlop
                    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
                    val doubleTapSlop = touchSlop * 3f
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val downPos = down.position
                        // A second tap inside the double-tap window may still become a double tap:
                        // hold the first tap's delayed single-tap action until this gesture resolves.
                        if (System.currentTimeMillis() - lastTapTimeMs <= doubleTapTimeout &&
                            (downPos - lastTapOffset).getDistance() <= doubleTapSlop
                        ) {
                            pendingTapJob?.cancel()
                            pendingTapJob = null
                        }
                        var movedPastSlop = false
                        var hadMultiTouch = false
                        var wasMultiTouch = false
                        var pinchPastSlop = false
                        var zoomChangeAccum = 1f
                        var lastSinglePointerId: PointerId? = down.id
                        var lastSinglePointerPos = downPos

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                if (!hadMultiTouch) {
                                    pendingTapJob?.cancel()
                                    lastTapTimeMs = 0L
                                }
                                hadMultiTouch = true
                                wasMultiTouch = true
                                lastSinglePointerId = null
                                zoomAnimJob?.cancel()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                if (!pinchPastSlop) {
                                    zoomChangeAccum *= zoomChange
                                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                    val zoomMotion = abs(1f - zoomChangeAccum) * centroidSize
                                    if (zoomMotion > touchSlop || panChange.getDistance() > touchSlop) {
                                        pinchPastSlop = true
                                    }
                                }
                                if (pinchPastSlop) {
                                    val oldScale = zoomScale
                                    val newScale = (oldScale * zoomChange).coerceIn(1f, MAX_PAGED_ZOOM)
                                    val effectiveZoom = newScale / oldScale
                                    val centroid = event.calculateCentroid(useCurrent = true)
                                    val centeredX = centroid.x - viewportW * 0.5f
                                    val centeredY = centroid.y - viewportH * 0.5f
                                    val nextPanX = centeredX * (1f - effectiveZoom) +
                                        (panX + panChange.x) * effectiveZoom
                                    val nextPanY = centeredY * (1f - effectiveZoom) +
                                        (panY + panChange.y) * effectiveZoom
                                    zoomScale = newScale
                                    if (newScale <= 1.001f) {
                                        panX = 0f
                                        panY = 0f
                                    } else {
                                        panX = clampPanX(nextPanX, newScale)
                                        panY = clampPanY(nextPanY, newScale)
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } else {
                                val change = pressed.first()
                                if (wasMultiTouch || lastSinglePointerId != change.id) {
                                    wasMultiTouch = false
                                    lastSinglePointerId = change.id
                                    lastSinglePointerPos = change.position
                                    if (zoomScale > 1.01f && change.positionChanged()) change.consume()
                                } else {
                                    val delta = change.position - lastSinglePointerPos
                                    lastSinglePointerPos = change.position
                                    if (!hadMultiTouch && (change.position - downPos).getDistance() > touchSlop) {
                                        if (!movedPastSlop) {
                                            pendingTapJob?.cancel()
                                            lastTapTimeMs = 0L
                                        }
                                        movedPastSlop = true
                                    }
                                    if (zoomScale > 1.01f && (movedPastSlop || hadMultiTouch)) {
                                        zoomAnimJob?.cancel()
                                        if (delta != Offset.Zero) {
                                            panX = clampPanX(panX + delta.x, zoomScale)
                                            panY = clampPanY(panY + delta.y, zoomScale)
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }

                        if (!movedPastSlop && !hadMultiTouch && !pinchPastSlop) {
                            val now = System.currentTimeMillis()
                            val isDoubleTap = (now - lastTapTimeMs) <= doubleTapTimeout &&
                                (downPos - lastTapOffset).getDistance() <= doubleTapSlop
                            if (isDoubleTap) {
                                pendingTapJob?.cancel()
                                lastTapTimeMs = 0L
                                if (zoomScale > 1.05f) {
                                    animatePageZoom(1f, 0f, 0f)
                                } else {
                                    val targetScale = DOUBLE_TAP_PAGED_ZOOM
                                    val targetPanX = (downPos.x - viewportW * 0.5f) * (1f - targetScale)
                                    val targetPanY = (downPos.y - viewportH * 0.5f) * (1f - targetScale)
                                    animatePageZoom(targetScale, targetPanX, targetPanY)
                                }
                            } else {
                                lastTapTimeMs = now
                                lastTapOffset = downPos
                                pendingTapJob?.cancel()
                                pendingTapJob = coroutineScope.launch {
                                    delay(doubleTapTimeout)
                                    if (zoomScale > 1.05f) {
                                        // While inspecting a zoomed region a tap only toggles the HUD.
                                        viewModel.toggleHud()
                                        return@launch
                                    }
                                    val fractionX = downPos.x / viewportW
                                    val isRtl = latestReadingDirection == ReadingDirection.RTL
                                    if (latestShowSpreadLayout) {
                                        when {
                                            fractionX < 0.46f -> if (isRtl) viewModel.stepForward() else viewModel.stepBackward()
                                            fractionX > 0.54f -> if (isRtl) viewModel.stepBackward() else viewModel.stepForward()
                                            else -> viewModel.toggleHud()
                                        }
                                    } else {
                                        when {
                                            fractionX < 0.35f -> if (isRtl) viewModel.stepForward() else viewModel.stepBackward()
                                            fractionX > 0.65f -> if (isRtl) viewModel.stepBackward() else viewModel.stepForward()
                                            else -> viewModel.toggleHud()
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        )

        if (pageLayouts.isNotEmpty()) {
            val description = pageLayouts.joinToString(", ") { "Страница ${it.pageIndex + 1}" }
            val outgoing = outgoingLayouts
            if (outgoing.isNotEmpty()) {
                val p = turnProgress.value.coerceIn(0f, 1f)
                val shade = (p * (1f - p) * 4f).coerceIn(0f, 1f)
                // Incoming spread sits underneath, slightly settling from 0.972x to 1x.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val incomingScale = 0.972f + 0.028f * p
                            scaleX = incomingScale
                            scaleY = incomingScale
                        },
                ) {
                    PageLayoutsCanvas(
                        layouts = pageLayouts,
                        zoomScale = zoomScale,
                        panX = panX,
                        panY = panY,
                        viewportW = viewportW,
                        viewportH = viewportH,
                        description = description,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.18f * (1f - p))),
                    )
                }
                // Outgoing page becomes translucent in the last 18% of the turn.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationY = outgoingFlipSign * 104f * p
                            cameraDistance = pageTurnCameraDistance
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            alpha = if (p > 0.82f) ((1f - p) / 0.18f).coerceIn(0f, 1f) else 1f
                        },
                ) {
                    PageLayoutsCanvas(
                        layouts = outgoing,
                        zoomScale = 1f,
                        panX = 0f,
                        panY = 0f,
                        viewportW = viewportW,
                        viewportH = viewportH,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Spine crease / paper-bend shading that peaks mid-turn.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0f to Color.Transparent,
                                        0.40f to Color.Black.copy(alpha = 0.10f * shade),
                                        0.50f to Color.Black.copy(alpha = 0.34f * shade),
                                        0.60f to Color.Black.copy(alpha = 0.10f * shade),
                                        1f to Color.Transparent,
                                    ),
                                ),
                            ),
                    )
                }
            } else {
                PageLayoutsCanvas(
                    layouts = pageLayouts,
                    zoomScale = zoomScale,
                    panX = panX,
                    panY = panY,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    description = description,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (isPageLoading && pageLayouts.isEmpty()) {
            ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
        } else if (!isPageLoading && pageLayouts.isEmpty()) {
            Text(
                text = "Не удалось загрузить страницу",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

@Composable
private fun PageLayoutsCanvas(
    layouts: List<PagedPageLayout>,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    viewportW: Float,
    viewportH: Float,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Canvas(
        modifier = modifier.semantics {
            if (description != null) contentDescription = description
        },
    ) {
        withTransform({
            translate(panX, panY)
            scale(zoomScale, zoomScale, pivot = Offset(viewportW * 0.5f, viewportH * 0.5f))
        }) {
            layouts.forEach { layout ->
                val bmp = layout.bitmap
                val srcLeft = (layout.crop.left * bmp.width).roundToInt().coerceIn(0, bmp.width - 1)
                val srcTop = (layout.crop.top * bmp.height).roundToInt().coerceIn(0, bmp.height - 1)
                val srcW = ((layout.crop.right - layout.crop.left) * bmp.width)
                    .roundToInt().coerceIn(1, bmp.width - srcLeft)
                val srcH = ((layout.crop.bottom - layout.crop.top) * bmp.height)
                    .roundToInt().coerceIn(1, bmp.height - srcTop)
                drawImage(
                    image = bmp.asImageBitmap(),
                    srcOffset = IntOffset(srcLeft, srcTop),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset(layout.left.roundToInt(), layout.top.roundToInt()),
                    dstSize = IntSize(
                        layout.width.roundToInt().coerceAtLeast(1),
                        layout.height.roundToInt().coerceAtLeast(1),
                    ),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------
// Guided View (panel by panel)
// -------------------------------------------------------------------------------------------

@Composable
private fun GuidedReaderContent(
    viewModel: ReaderViewModel,
    loadedPrimary: LoadedPageBitmap?,
    panels: List<ComicPanel>,
    activePanelIndex: Int,
    currentPage: Int,
    readingDirection: ReadingDirection,
    topColor: Color,
    bottomColor: Color,
    isPageLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.background(Brush.verticalGradient(listOf(topColor, bottomColor))),
    ) {
        val density = LocalDensity.current
        val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current
        val padPx = with(density) { 14.dp.toPx() }
        val safeLeft = with(density) { safe.calculateLeftPadding(layoutDirection).toPx() }
        val safeRight = with(density) { safe.calculateRightPadding(layoutDirection).toPx() }
        val safeTop = with(density) { safe.calculateTopPadding().toPx() }
        val safeBottom = with(density) { safe.calculateBottomPadding().toPx() }
        val availW = (viewportW - safeLeft - safeRight - padPx * 2f).coerceAtLeast(1f)
        val availH = (viewportH - safeTop - safeBottom - padPx * 2f).coerceAtLeast(1f)
        val availLeft = safeLeft + padPx
        val availTop = safeTop + padPx

        val bitmap = loadedPrimary
            ?.takeIf { it.pageIndex == currentPage && it.bitmap.isUsablePageBitmap() }
            ?.bitmap
        val panel = panels.getOrNull(activePanelIndex.coerceIn(0, (panels.size - 1).coerceAtLeast(0)))
        val hasContent = bitmap != null && panel != null && panels.isNotEmpty()

        val latestReadingDirection by rememberUpdatedState(readingDirection)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val fractionX = offset.x / size.width.toFloat().coerceAtLeast(1f)
                        val isRtl = latestReadingDirection == ReadingDirection.RTL
                        when {
                            fractionX < 0.35f -> if (isRtl) viewModel.stepForward() else viewModel.stepBackward()
                            fractionX > 0.65f -> if (isRtl) viewModel.stepBackward() else viewModel.stepForward()
                            else -> viewModel.toggleHud()
                        }
                    }
                },
        ) {
            if (hasContent) {
                val srcLeft = (panel!!.normLeft * bitmap!!.width).roundToInt().coerceIn(0, bitmap.width - 1)
                val srcTop = (panel.normTop * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
                val srcW = (panel.width * bitmap.width).roundToInt().coerceIn(1, bitmap.width - srcLeft)
                val srcH = (panel.height * bitmap.height).roundToInt().coerceIn(1, bitmap.height - srcTop)
                val fit = min(availW / srcW.toFloat(), availH / srcH.toFloat())
                val dstW = srcW * fit
                val dstH = srcH * fit
                val dstLeft = availLeft + (availW - dstW) / 2f
                val dstTop = availTop + (availH - dstH) / 2f
                val panelDesc = "Страница ${currentPage + 1}, панель ${activePanelIndex + 1} из ${panels.size}"
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = panelDesc },
                ) {
                    drawImage(
                        image = bitmap.asImageBitmap(),
                        srcOffset = IntOffset(srcLeft, srcTop),
                        srcSize = IntSize(srcW, srcH),
                        dstOffset = IntOffset(dstLeft.roundToInt(), dstTop.roundToInt()),
                        dstSize = IntSize(
                            dstW.roundToInt().coerceAtLeast(1),
                            dstH.roundToInt().coerceAtLeast(1),
                        ),
                        filterQuality = FilterQuality.High,
                    )
                }
            } else if (isPageLoading) {
                ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                Text(
                    text = "Не удалось загрузить страницу",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

// -------------------------------------------------------------------------------------------
// Chapters sheet & local metadata dialog
// -------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChaptersSheet(
    chapters: List<ChapterEntity>,
    activeChapter: ChapterEntity?,
    currentPage: Int,
    totalPages: Int,
    scanning: Boolean,
    onDismiss: () -> Unit,
    onRescan: () -> Unit,
    onToggleChapterStart: () -> Unit,
    onSelectChapter: (ChapterEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeListIndex = chapters.indexOfFirst { it.id == activeChapter?.id }.coerceAtLeast(0)
    val chapterListState = rememberLazyListState(initialFirstVisibleItemIndex = activeListIndex)
    val isCurrentPageChapterStart = currentPage > 0 && chapters.any { it.startPage == currentPage }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = Spacing.l)
                .padding(bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Главы", style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        text = "${chapters.size} глав • $totalPages стр.",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onRescan,
                    enabled = !scanning,
                    shapes = ButtonDefaults.shapes(),
                    contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Найти заново", style = MaterialTheme.typography.labelMediumEmphasized)
                }
            }

            if (currentPage > 0) {
                OutlinedButton(
                    onClick = onToggleChapterStart,
                    modifier = Modifier.fillMaxWidth(),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(
                        imageVector = if (isCurrentPageChapterStart) Icons.Rounded.BookmarkRemove else Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        text = if (isCurrentPageChapterStart) {
                            "Убрать начало главы на стр. ${currentPage + 1}"
                        } else {
                            "Сделать стр. ${currentPage + 1} началом главы"
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            HorizontalDivider()

            if (chapters.isEmpty()) {
                Text(
                    text = "Главы пока не найдены. Нажмите «Найти заново» или разметьте начало главы вручную на нужной странице.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    state = chapterListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    items(items = chapters, key = { chapter -> "${chapter.id}_${chapter.startPage}" }) { chapter ->
                        val isSelected = chapter.id == activeChapter?.id
                        val containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                        val titleColor = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val subColor = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = containerColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectChapter(chapter) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.m, vertical = Spacing.s),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chapter.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = titleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val rangeText = "Стр. ${chapter.startPage + 1}–${chapter.endPage + 1} • ${chapter.pageCount} стр."
                                    Text(
                                        text = if (isSelected) {
                                            val rel = (currentPage - chapter.startPage + 1).coerceIn(1, chapter.pageCount)
                                            "$rangeText • читается $rel/${chapter.pageCount}"
                                        } else {
                                            rangeText
                                        },
                                        style = monoSmallStyle(),
                                        color = subColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Текущая глава",
                                        tint = titleColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicInfoDialog(metadata: ComicMetadata?, comic: ComicEntity?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Закрыть") }
        },
        title = { Text("О комиксе") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(
                    text = "ComicInfo.xml внутри архива и сверка с открытыми источниками (Википедия, OpenLibrary).",
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (comic != null && (comic.storyArc.isNotBlank() || comic.metadataStatus != MetadataStatus.LOCAL || comic.seriesName.isNotBlank() || comic.sourceFolderPath.isNotBlank())) {
                    val statusLabel = when (comic.metadataStatus) {
                        MetadataStatus.LOCAL -> "ожидает проверки"
                        MetadataStatus.VERIFIED -> "подтверждено"
                        MetadataStatus.PARTIAL -> "проверено частично"
                        MetadataStatus.NOT_FOUND -> "совпадений не найдено"
                        MetadataStatus.ERROR -> "нет связи с источником"
                    }
                    InfoRow(
                        "История",
                        comic.storyArc.ifBlank { "сюжетная арка не определена" } +
                            if (comic.arcStartYear > 0) " (${comic.arcStartYear})" else "",
                    )
                    if (comic.arcIssueRangeStart > 0 && comic.arcIssueRangeEnd >= comic.arcIssueRangeStart) {
                        val range = if (comic.arcIssueRangeStart == comic.arcIssueRangeEnd) {
                            "#${comic.arcIssueRangeStart}"
                        } else {
                            "#${comic.arcIssueRangeStart}–#${comic.arcIssueRangeEnd}"
                        }
                        InfoRow(
                            "Выпуски арки",
                            "$range • если каких-то выпусков нет в библиотеке, подсказка появится на карточке истории; чтение доступно",
                        )
                    }
                    val issue = if (comic.issueNumber > 0.0) {
                        val n = if (comic.issueNumber % 1.0 == 0.0) comic.issueNumber.toInt().toString() else comic.issueNumber.toString()
                        " #$n"
                    } else ""
                    InfoRow("Серия и выпуск", comic.seriesName.ifBlank { "—" } + issue)
                    if (comic.sourceFolderPath.isNotBlank()) {
                        InfoRow("Папка импорта", comic.sourceFolderPath)
                    }
                    val chrono = when {
                        comic.chronologyYear <= 0 -> "не определена"
                        comic.chronologyMonth in 1..12 -> {
                            val months = arrayOf(
                                "январь", "февраль", "март", "апрель", "май", "июнь",
                                "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
                            )
                            "${comic.chronologyYear}, ${months[comic.chronologyMonth - 1]}"
                        }
                        else -> comic.chronologyYear.toString()
                    }
                    InfoRow("Хронология", chrono)
                    InfoRow("Проверка", statusLabel + if (comic.metadataSource.isNotBlank()) " • ${comic.metadataSource}" else "")
                    if (comic.metadataNote.isNotBlank()) InfoRow("Примечание", comic.metadataNote)
                }
                if (metadata != null) {
                    if (metadata.series.isNotBlank() || metadata.number.isNotBlank()) {
                        InfoRow("ComicInfo: серия", listOf(metadata.series, metadata.number).filter { it.isNotBlank() }.joinToString(" №"))
                    }
                    if (metadata.storyArc.isNotBlank()) InfoRow("ComicInfo: арка", metadata.storyArc)
                    if (metadata.title.isNotBlank()) InfoRow("Название", metadata.title)
                    if (metadata.authorsLabel.isNotBlank()) InfoRow("Авторы", metadata.authorsLabel)
                    if (metadata.publisher.isNotBlank()) {
                        InfoRow("Издатель", listOf(metadata.publisher, metadata.year).filter { it.isNotBlank() }.joinToString(", "))
                    }
                    if (metadata.genre.isNotBlank()) InfoRow("Жанр", metadata.genre)
                    if (metadata.characters.isNotEmpty()) InfoRow("Персонажи", metadata.characters.joinToString(" • "))
                    if (metadata.summary.isNotBlank()) InfoRow("Описание", metadata.summary)
                    if (metadata.notes.isNotBlank()) InfoRow("Заметки", metadata.notes)
                } else if (comic == null || !hasComicOrgFields(comic)) {
                    Text("ComicInfo.xml не найден.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
    )
}

private fun hasComicOrgFields(comic: ComicEntity): Boolean {
    return comic.storyArc.isNotBlank() || comic.seriesName.isNotBlank() ||
        comic.metadataStatus != MetadataStatus.LOCAL || comic.chronologyYear > 0 ||
        comic.sourceFolderPath.isNotBlank()
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMediumEmphasized,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

private data class PagedPageLayout(
    val pageIndex: Int,
    val bitmap: Bitmap,
    val crop: PageCropRect,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

private val FULL_CROP = PageCropRect(0f, 0f, 1f, 1f)

private fun Bitmap.isUsablePageBitmap(): Boolean {
    return !isRecycled && width > 0 && height > 0
}
