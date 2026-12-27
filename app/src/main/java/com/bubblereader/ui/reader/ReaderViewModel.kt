package com.bubblereader.ui.reader

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bubblereader.BubbleReaderApplication
import com.bubblereader.comic.PageDimensions
import com.bubblereader.data.db.ChapterEntity
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.ComicInfoParser
import com.bubblereader.data.model.ComicMetadata
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.repository.ComicRepository
import com.bubblereader.detection.ChapterDetector
import com.bubblereader.detection.ComicPanel
import com.bubblereader.detection.ComicPanelDetector
import com.bubblereader.ui.FoldLayoutPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LoadedPageBitmap(
    val pageIndex: Int,
    val bitmap: Bitmap,
)

data class ChapterScanProgress(
    val scanned: Int,
    val total: Int,
)

class ReaderViewModel(
    application: Application,
    private val comicId: Long,
) : AndroidViewModel(application) {
    private val app: BubbleReaderApplication = application as BubbleReaderApplication
    private val comicRepository: ComicRepository = app.comicRepository
    private val prefs = app.getSharedPreferences(READER_PREFS, Context.MODE_PRIVATE)

    val comic: StateFlow<ComicEntity?> = comicRepository.observeComic(comicId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val chapters: StateFlow<List<ChapterEntity>> = comicRepository.observeChaptersForComic(comicId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _chapterScanProgress = MutableStateFlow<ChapterScanProgress?>(null)
    val chapterScanProgress: StateFlow<ChapterScanProgress?> = _chapterScanProgress.asStateFlow()

    private val _metadata = MutableStateFlow<ComicMetadata?>(null)
    val metadata: StateFlow<ComicMetadata?> = _metadata.asStateFlow()

    private val _metadataLoaded = MutableStateFlow(false)
    val metadataLoaded: StateFlow<Boolean> = _metadataLoaded.asStateFlow()

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _readingMode = MutableStateFlow(ReadingMode.PAGED)
    val readingMode: StateFlow<ReadingMode> = _readingMode.asStateFlow()

    private val _readingDirection = MutableStateFlow(ReadingDirection.LTR)

    private val _webtoonSidePaddingFraction = MutableStateFlow(0f)
    val webtoonSidePaddingFraction: StateFlow<Float> = _webtoonSidePaddingFraction.asStateFlow()

    private val _webtoonPageGapEnabled = MutableStateFlow(false)
    val webtoonPageGapEnabled: StateFlow<Boolean> = _webtoonPageGapEnabled.asStateFlow()

    private val _pageDimensionsByPage = MutableStateFlow<Map<Int, PageDimensions>>(emptyMap())
    val pageDimensionsByPage: StateFlow<Map<Int, PageDimensions>> = _pageDimensionsByPage.asStateFlow()

    private val _webtoonJumpRequest = MutableStateFlow(WebtoonJumpRequest(0, 0))
    val webtoonJumpRequest: StateFlow<WebtoonJumpRequest> = _webtoonJumpRequest.asStateFlow()

    private val _verticalJumpRequest = MutableStateFlow(WebtoonJumpRequest(0, 0))
    val verticalJumpRequest: StateFlow<WebtoonJumpRequest> = _verticalJumpRequest.asStateFlow()

    private val _twoPageSpreadEnabled = MutableStateFlow(prefs.getBoolean(KEY_TWO_PAGE_SPREAD, true))
    val twoPageSpreadEnabled: StateFlow<Boolean> = _twoPageSpreadEnabled.asStateFlow()

    private val _spreadActive = MutableStateFlow(false)
    val spreadActive: StateFlow<Boolean> = _spreadActive.asStateFlow()

    private val _guidedViewEnabled = MutableStateFlow(prefs.getBoolean(KEY_GUIDED_VIEW, false))
    val guidedViewEnabled: StateFlow<Boolean> = _guidedViewEnabled.asStateFlow()

    private val _panels = MutableStateFlow<List<ComicPanel>>(emptyList())
    val panels: StateFlow<List<ComicPanel>> = _panels.asStateFlow()

    private val _activePanelIndex = MutableStateFlow(0)
    val activePanelIndex: StateFlow<Int> = _activePanelIndex.asStateFlow()

    private val _trimBordersEnabled = MutableStateFlow(prefs.getBoolean(KEY_TRIM_BORDERS, false))
    val trimBordersEnabled: StateFlow<Boolean> = _trimBordersEnabled.asStateFlow()

    private val _hudVisible = MutableStateFlow(false)
    val hudVisible: StateFlow<Boolean> = _hudVisible.asStateFlow()

    private val _loadedPageBitmap = MutableStateFlow<LoadedPageBitmap?>(null)
    val loadedPageBitmap: StateFlow<LoadedPageBitmap?> = _loadedPageBitmap.asStateFlow()

    private val _secondaryPageBitmap = MutableStateFlow<LoadedPageBitmap?>(null)
    val secondaryPageBitmap: StateFlow<LoadedPageBitmap?> = _secondaryPageBitmap.asStateFlow()

    private val _primaryTrimRect = MutableStateFlow<PageCropRect?>(null)
    val primaryTrimRect: StateFlow<PageCropRect?> = _primaryTrimRect.asStateFlow()

    private val _secondaryTrimRect = MutableStateFlow<PageCropRect?>(null)
    val secondaryTrimRect: StateFlow<PageCropRect?> = _secondaryTrimRect.asStateFlow()

    private val _pageEdgeColors = MutableStateFlow<PageEdgeColors?>(null)
    val pageEdgeColors: StateFlow<PageEdgeColors?> = _pageEdgeColors.asStateFlow()

    private val _isPageLoading = MutableStateFlow(true)
    val isPageLoading: StateFlow<Boolean> = _isPageLoading.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private var pageCache: PageBitmapCache? = null
    private var initializedFromComic: Boolean = false
    private var loadPageJob: Job? = null
    private var persistPageJob: Job? = null
    private var chapterScanJob: Job? = null
    private var pendingPanelAtEnd: Boolean = false

    init {
        viewModelScope.launch {
            comic.collect { entity ->
                if (entity != null && !initializedFromComic) {
                    initializedFromComic = true
                    _readingDirection.value = entity.readingDirection
                    _loadError.value = null
                    pageCache?.close()
                    pageCache = null
                    val cacheResult = withContext(Dispatchers.IO) {
                        runCatching { PageBitmapCache(entity.localFilePath, entity.format, app.cacheDir) }
                    }
                    cacheResult.exceptionOrNull()?.let { err ->
                        if (err is CancellationException) throw err
                    }
                    val cache = cacheResult.getOrElse { err ->
                        _isPageLoading.value = false
                        _loadError.value = err.message?.takeIf { it.isNotBlank() }
                            ?: "Не удалось открыть файл комикса."
                        return@collect
                    }
                    pageCache = cache
                    val totalPages = cache.pageCount.coerceAtLeast(entity.pageCount)
                    val rawStartPage = entity.lastReadPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                    _readingMode.value = entity.readingMode
                    if (_readingMode.value != ReadingMode.PAGED) {
                        _spreadActive.value = false
                    }
                    val startPage = if (_spreadActive.value && !_guidedViewEnabled.value) {
                        FoldLayoutPolicy.spreadBasePage(rawStartPage)
                    } else {
                        rawStartPage
                    }
                    _currentPage.value = startPage
                    _webtoonJumpRequest.value = WebtoonJumpRequest(startPage, _webtoonJumpRequest.value.nonce + 1)
                    _verticalJumpRequest.value = WebtoonJumpRequest(startPage, _verticalJumpRequest.value.nonce + 1)
                    loadPage(startPage)
                    viewModelScope.launch { comicRepository.recordReadingEvent(comicId, startPage) }
                    viewModelScope.launch {
                        val allDims = cache.loadAllPageDimensions()
                        if (allDims.isNotEmpty()) _pageDimensionsByPage.value = allDims
                    }
                    viewModelScope.launch {
                        val xml = comicRepository.readComicInfoXml(entity)
                        _metadata.value = ComicInfoParser.parse(xml)
                        _metadataLoaded.value = true
                    }
                    // Auto-scan chapter boundaries only for thick volumes/omnibuses; shorter
                    // issues can be scanned manually from the reader HUD.
                    if (totalPages >= 30) {
                        val scannedVersion = readChapterDetectorVersion(comicId)
                        val needsAutoScan = !entity.chaptersScanned ||
                            scannedVersion < ChapterDetector.CURRENT_DETECTOR_VERSION
                        if (needsAutoScan) {
                            val existingChapters = comicRepository.observeChaptersForComic(comicId).first()
                            val hasManualOrExact = existingChapters.any {
                                it.source == ChapterEntity.SOURCE_MANUAL ||
                                    it.source == ChapterEntity.SOURCE_METADATA ||
                                    it.source == ChapterEntity.SOURCE_FILENAME
                            }
                            if (hasManualOrExact) {
                                saveChapterDetectorVersion(comicId, ChapterDetector.CURRENT_DETECTOR_VERSION)
                            } else {
                                scanChapters()
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Navigation
    // ---------------------------------------------------------------------------------------

    fun stepForward() {
        when {
            _readingMode.value != ReadingMode.PAGED -> Unit
            _guidedViewEnabled.value -> stepGuidedForward()
            _spreadActive.value -> stepForwardInSpread()
            else -> stepForwardSingle()
        }
    }

    fun stepBackward() {
        when {
            _readingMode.value != ReadingMode.PAGED -> Unit
            _guidedViewEnabled.value -> stepGuidedBackward()
            _spreadActive.value -> stepBackwardInSpread()
            else -> stepBackwardSingle()
        }
    }

    private fun stepForwardSingle() {
        val total = totalPageCount()
        if (total <= 0) return
        val current = _currentPage.value
        if (current + 1 < total) {
            navigateToPage(current + 1)
        } else {
            markCompleted()
        }
    }

    private fun stepBackwardSingle() {
        val current = _currentPage.value
        if (current > 0) navigateToPage(current - 1)
    }

    private fun stepForwardInSpread() {
        val total = totalPageCount()
        if (total <= 0) return
        val base = FoldLayoutPolicy.spreadBasePage(_currentPage.value).coerceAtMost(total - 1)
        val nextBase = base + 2
        if (nextBase < total) navigateToPage(nextBase) else markCompleted()
    }

    private fun stepBackwardInSpread() {
        val base = FoldLayoutPolicy.spreadBasePage(_currentPage.value)
        if (base > 0) navigateToPage((base - 2).coerceAtLeast(0))
    }

    private fun stepGuidedForward() {
        val total = totalPageCount()
        if (total <= 0 || _isPageLoading.value) return
        if (_loadedPageBitmap.value?.pageIndex != _currentPage.value) return
        val panels = _panels.value
        if (panels.isEmpty()) return
        val active = _activePanelIndex.value
        if (active + 1 < panels.size) {
            _activePanelIndex.value = active + 1
            return
        }
        if (_currentPage.value + 1 < total) {
            navigateToPage(_currentPage.value + 1, panelAtEnd = false)
        } else {
            markCompleted()
        }
    }

    private fun stepGuidedBackward() {
        if (_isPageLoading.value) return
        if (_loadedPageBitmap.value?.pageIndex != _currentPage.value) return
        val panels = _panels.value
        val active = _activePanelIndex.value
        if (panels.isNotEmpty() && active > 0) {
            _activePanelIndex.value = active - 1
            return
        }
        if (_currentPage.value > 0) {
            navigateToPage(_currentPage.value - 1, panelAtEnd = true)
        }
    }

    fun jumpToPage(pageIndex: Int) {
        val total = totalPageCount()
        if (total <= 0) return
        val target = pageIndex.coerceIn(0, total - 1)
        when (_readingMode.value) {
            ReadingMode.WEBTOON -> {
                _currentPage.value = target
                _webtoonJumpRequest.value = WebtoonJumpRequest(target, _webtoonJumpRequest.value.nonce + 1)
                pageCache?.getCachedEdgeColors(target)?.let { _pageEdgeColors.value = it }
                persistVisiblePage(target, recordEvent = true)
            }
            ReadingMode.VERTICAL -> {
                _currentPage.value = target
                _verticalJumpRequest.value = WebtoonJumpRequest(target, _verticalJumpRequest.value.nonce + 1)
                pageCache?.getCachedEdgeColors(target)?.let { _pageEdgeColors.value = it }
                persistVisiblePage(target, recordEvent = true)
            }
            ReadingMode.PAGED -> {
                val resolvedTarget = if (_spreadActive.value && !_guidedViewEnabled.value) {
                    FoldLayoutPolicy.spreadBasePage(target)
                } else {
                    target
                }
                if (resolvedTarget == _currentPage.value) {
                    if (_guidedViewEnabled.value) {
                        pendingPanelAtEnd = false
                        loadPage(resolvedTarget)
                    }
                } else {
                    navigateToPage(resolvedTarget)
                }
            }
        }
    }

    fun toggleHud() {
        _hudVisible.value = !_hudVisible.value
    }

    fun hideHud() {
        if (_hudVisible.value) _hudVisible.value = false
    }

    // ---------------------------------------------------------------------------------------
    // Reading modes & display preferences
    // ---------------------------------------------------------------------------------------

    fun setReadingMode(mode: ReadingMode) {
        if (_readingMode.value == mode) return
        if (mode != ReadingMode.PAGED) {
            _spreadActive.value = false
            _secondaryPageBitmap.value = null
            _secondaryTrimRect.value = null
            _panels.value = emptyList()
            _activePanelIndex.value = 0
        }
        _readingMode.value = mode
        viewModelScope.launch { comicRepository.updateReadingMode(comicId, mode) }
        val page = _currentPage.value
        when (mode) {
            ReadingMode.WEBTOON -> {
                _webtoonJumpRequest.value = WebtoonJumpRequest(page, _webtoonJumpRequest.value.nonce + 1)
            }
            ReadingMode.VERTICAL -> {
                _verticalJumpRequest.value = WebtoonJumpRequest(page, _verticalJumpRequest.value.nonce + 1)
                loadPage(page)
            }
            ReadingMode.PAGED -> loadPage(page)
        }
    }

    fun setTwoPageSpreadEnabled(enabled: Boolean) {
        if (_twoPageSpreadEnabled.value == enabled) return
        _twoPageSpreadEnabled.value = enabled
        prefs.edit().putBoolean(KEY_TWO_PAGE_SPREAD, enabled).apply()
    }

    /**
     * Called by the reader UI when the window is wide enough and both the preference and
     * Guided View allow a two-page spread. Keeps currentPage anchored to the even spread base.
     */
    fun setSpreadActive(active: Boolean) {
        val shouldBeActive = active &&
            _readingMode.value == ReadingMode.PAGED &&
            !_guidedViewEnabled.value &&
            totalPageCount() > 1
        if (_spreadActive.value == shouldBeActive) return
        val total = totalPageCount()
        if (total <= 0) return
        _spreadActive.value = shouldBeActive
        val oldPage = _currentPage.value.coerceIn(0, total - 1)
        if (shouldBeActive) {
            val base = FoldLayoutPolicy.spreadBasePage(oldPage)
            _currentPage.value = base
            _secondaryPageBitmap.value = null
            _secondaryTrimRect.value = null
            loadPage(base)
            if (base != oldPage) persistVisiblePage(base, recordEvent = false)
        } else {
            loadPage(oldPage)
        }
    }

    fun setGuidedViewEnabled(enabled: Boolean) {
        if (_guidedViewEnabled.value == enabled) return
        _guidedViewEnabled.value = enabled
        prefs.edit().putBoolean(KEY_GUIDED_VIEW, enabled).apply()
        if (enabled) {
            if (_readingMode.value != ReadingMode.PAGED) {
                setReadingMode(ReadingMode.PAGED)
            }
            if (_spreadActive.value) {
                _spreadActive.value = false
                _secondaryPageBitmap.value = null
                _secondaryTrimRect.value = null
            }
            pendingPanelAtEnd = false
            _panels.value = emptyList()
            _activePanelIndex.value = 0
            loadPage(_currentPage.value)
        } else {
            _activePanelIndex.value = 0
            _panels.value = emptyList()
            // Let the UI re-request a spread if the window is wide enough.
            loadPage(_currentPage.value)
        }
    }

    fun setTrimBordersEnabled(enabled: Boolean) {
        if (_trimBordersEnabled.value == enabled) return
        _trimBordersEnabled.value = enabled
        prefs.edit().putBoolean(KEY_TRIM_BORDERS, enabled).apply()
        viewModelScope.launch {
            val primary = _loadedPageBitmap.value
            val secondary = _secondaryPageBitmap.value
            val primaryRect = if (enabled && primary != null) computeTrimRect(primary.bitmap) else null
            val secondaryRect = if (enabled && secondary != null) computeTrimRect(secondary.bitmap) else null
            _primaryTrimRect.value = primaryRect
            _secondaryTrimRect.value = secondaryRect
        }
    }

    fun setWebtoonSidePadding(fraction: Float) {
        _webtoonSidePaddingFraction.value = fraction.coerceIn(0f, MAX_WEBTOON_SIDE_PADDING)
    }

    fun toggleWebtoonPageGap() {
        _webtoonPageGapEnabled.value = !_webtoonPageGapEnabled.value
    }

    fun toggleReadingDirection() {
        val next = if (_readingDirection.value == ReadingDirection.LTR) {
            ReadingDirection.RTL
        } else {
            ReadingDirection.LTR
        }
        _readingDirection.value = next
        viewModelScope.launch {
            comicRepository.updateReadingDirection(comicId, next)
            if (_guidedViewEnabled.value && _readingMode.value == ReadingMode.PAGED) {
                refreshGuidedPanels()
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Visible page tracking for Webtoon / Vertical modes
    // ---------------------------------------------------------------------------------------

    fun onWebtoonVisiblePageChanged(
        pageIndex: Int,
        slicesByPage: Map<Int, List<WebtoonSlice>>,
    ) {
        val total = totalPageCount()
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        val cache = pageCache
        if (_currentPage.value != clamped) {
            _currentPage.value = clamped
            persistVisiblePage(clamped, recordEvent = true)
        }
        cache?.prefetchWebtoonWindow(clamped, slicesByPage)
        updateEdgeColorsForPage(clamped)
    }

    fun onVerticalVisiblePageChanged(pageIndex: Int) {
        val total = totalPageCount()
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        if (_currentPage.value != clamped) {
            _currentPage.value = clamped
            persistVisiblePage(clamped, recordEvent = true)
        }
        updateEdgeColorsForPage(clamped)
    }

    private fun updateEdgeColorsForPage(pageIndex: Int) {
        val cache = pageCache ?: return
        val cached = cache.getCachedEdgeColors(pageIndex)
        if (cached != null) {
            if (_currentPage.value == pageIndex) _pageEdgeColors.value = cached
            return
        }
        viewModelScope.launch {
            val bitmap = cache.getOrLoadPage(pageIndex)
            if (bitmap != null && !bitmap.isRecycled && _currentPage.value == pageIndex) {
                _pageEdgeColors.value = cache.getOrExtractEdgeColors(pageIndex, bitmap)
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Page loading
    // ---------------------------------------------------------------------------------------

    private fun navigateToPage(targetPage: Int, panelAtEnd: Boolean = false) {
        _currentPage.value = targetPage
        pendingPanelAtEnd = panelAtEnd
        pageCache?.getCachedEdgeColors(targetPage)?.let { _pageEdgeColors.value = it }
        loadPage(targetPage)
        persistVisiblePage(targetPage, recordEvent = true)
    }

    private fun loadPage(pageIndex: Int) {
        val cache = pageCache ?: return
        loadPageJob?.cancel()
        _isPageLoading.value = true
        _loadError.value = null
        loadPageJob = viewModelScope.launch {
            val total = cache.pageCount
            val spreadAllowed = _readingMode.value == ReadingMode.PAGED &&
                _spreadActive.value &&
                !_guidedViewEnabled.value
            val base = if (spreadAllowed) FoldLayoutPolicy.spreadBasePage(pageIndex) else pageIndex
            val secondaryPage = if (spreadAllowed && base + 1 < total) base + 1 else null

            val (primary, secondary) = coroutineScope {
                val primaryDeferred = async { cache.getOrLoadPage(base) }
                val secondaryDeferred = secondaryPage?.let { page -> async { cache.getOrLoadPage(page) } }
                primaryDeferred.await() to secondaryDeferred?.await()
            }
            val edgeColors = if (primary != null && !primary.isRecycled) {
                cache.getOrExtractEdgeColors(base, primary)
            } else {
                null
            }
            val guided = _guidedViewEnabled.value && _readingMode.value == ReadingMode.PAGED
            val computedPanels = if (guided && primary != null && !primary.isRecycled) {
                detectPanelsSafe(primary, _readingDirection.value)
            } else {
                emptyList()
            }
            val primaryRect = if (_trimBordersEnabled.value && primary != null) computeTrimRect(primary) else null
            val secondaryRect = if (_trimBordersEnabled.value && secondary != null) computeTrimRect(secondary) else null

            if (_currentPage.value == pageIndex) {
                _loadedPageBitmap.value = if (primary != null && !primary.isRecycled) {
                    LoadedPageBitmap(base, primary)
                } else {
                    null
                }
                _secondaryPageBitmap.value = if (
                    secondary != null && !secondary.isRecycled && secondaryPage != null
                ) {
                    LoadedPageBitmap(secondaryPage, secondary)
                } else {
                    null
                }
                _primaryTrimRect.value = primaryRect
                _secondaryTrimRect.value = secondaryRect
                if (edgeColors != null) _pageEdgeColors.value = edgeColors
                if (primary == null || primary.isRecycled) {
                    _panels.value = emptyList()
                    _activePanelIndex.value = 0
                } else if (guided) {
                    val finalPanels = computedPanels.ifEmpty { listOf(FULL_PAGE_PANEL) }
                    _panels.value = finalPanels
                    _activePanelIndex.value = if (pendingPanelAtEnd) finalPanels.lastIndex else 0
                    pendingPanelAtEnd = false
                } else {
                    _panels.value = emptyList()
                    _activePanelIndex.value = 0
                }
                _isPageLoading.value = false
                cache.prefetchAdjacent(secondaryPage ?: base)
            }
        }
    }

    private suspend fun detectPanelsSafe(bitmap: Bitmap, direction: ReadingDirection): List<ComicPanel> {
        return withContext(Dispatchers.Default) {
            runCatching {
                ComicPanelDetector.detectPanels(bitmap, direction, emptyList())
            }.getOrDefault(emptyList())
        }
    }

    private suspend fun computeTrimRect(bitmap: Bitmap): PageCropRect? {
        return withContext(Dispatchers.Default) {
            runCatching { PageBorderTrimmer.compute(bitmap) }.getOrNull()
        }
    }

    private suspend fun refreshGuidedPanels() {
        val page = _currentPage.value
        val primary = _loadedPageBitmap.value
            ?.takeIf { it.pageIndex == page }
            ?.bitmap
            ?.takeIf { !it.isRecycled }
            ?: return
        val computed = detectPanelsSafe(primary, _readingDirection.value)
        if (_currentPage.value == page && _guidedViewEnabled.value) {
            _panels.value = computed.ifEmpty { listOf(FULL_PAGE_PANEL) }
            _activePanelIndex.value = 0
        }
    }

    // ---------------------------------------------------------------------------------------
    // Persistence, stats, chapters
    // ---------------------------------------------------------------------------------------

    private fun persistVisiblePage(pageIndex: Int, recordEvent: Boolean) {
        if (recordEvent) {
            viewModelScope.launch { comicRepository.recordReadingEvent(comicId, pageIndex) }
        }
        persistPageJob?.cancel()
        persistPageJob = viewModelScope.launch {
            delay(350L)
            comicRepository.updateLastReadPage(comicId, pageIndex)
            val total = totalPageCount()
            if (total > 1 && pageIndex >= total - 1 && comic.value?.isCompleted != true) {
                comicRepository.setComicCompleted(comicId, isCompleted = true)
            }
        }
    }

    fun markCompleted() {
        if (comic.value?.isCompleted == true) return
        viewModelScope.launch { comicRepository.setComicCompleted(comicId, isCompleted = true) }
    }

    fun totalPageCount(): Int = pageCache?.pageCount ?: comic.value?.pageCount ?: 0

    fun getCachedPage(pageIndex: Int): Bitmap? = pageCache?.getCachedPage(pageIndex)

    suspend fun getOrLoadPage(pageIndex: Int): Bitmap? = pageCache?.getOrLoadPage(pageIndex)

    fun getCachedSlice(slice: WebtoonSlice): Bitmap? = pageCache?.getCachedSlice(slice)

    suspend fun getOrLoadSlice(slice: WebtoonSlice): Bitmap? = pageCache?.getOrLoadSlice(slice)

    fun scanChapters() {
        if (chapterScanJob?.isActive == true) return
        chapterScanJob = viewModelScope.launch {
            _chapterScanProgress.value = ChapterScanProgress(0, totalPageCount().coerceAtLeast(1))
            try {
                val result = comicRepository.scanChaptersForComic(comicId) { scanned, total ->
                    _chapterScanProgress.value = ChapterScanProgress(scanned, total.coerceAtLeast(1))
                }
                if (result.isSuccess) {
                    saveChapterDetectorVersion(comicId, ChapterDetector.CURRENT_DETECTOR_VERSION)
                }
            } finally {
                _chapterScanProgress.value = null
            }
        }
    }

    private fun readChapterDetectorVersion(id: Long): Int {
        val prefs = app.getSharedPreferences(CHAPTER_SCAN_PREFS, Context.MODE_PRIVATE)
        return prefs.getInt("comic_$id", 0)
    }

    private fun saveChapterDetectorVersion(id: Long, version: Int) {
        val prefs = app.getSharedPreferences(CHAPTER_SCAN_PREFS, Context.MODE_PRIVATE)
        prefs.edit().putInt("comic_$id", version).apply()
    }

    fun toggleChapterStartAtCurrentPage() {
        val total = totalPageCount()
        val page = _currentPage.value
        if (total <= 1 || page !in 1 until total) return
        viewModelScope.launch {
            comicRepository.toggleChapterStartAtPage(comicId, page, total)
        }
    }

    override fun onCleared() {
        loadPageJob?.cancel()
        persistPageJob?.cancel()
        chapterScanJob?.cancel()
        pageCache?.close()
        pageCache = null
        super.onCleared()
    }

    class Factory(
        private val application: Application,
        private val comicId: Long,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(application, comicId) as T
        }
    }

    companion object {
        private const val CHAPTER_SCAN_PREFS = "chapter_scan_versions"
        private const val READER_PREFS = "reader_display_prefs"
        private const val KEY_TWO_PAGE_SPREAD = "two_page_spread_enabled"
        private const val KEY_GUIDED_VIEW = "guided_view_enabled"
        private const val KEY_TRIM_BORDERS = "trim_borders_enabled"
        const val MAX_WEBTOON_SIDE_PADDING: Float = 0.24f
        val FULL_PAGE_PANEL = ComicPanel(0f, 0f, 1f, 1f)
    }
}
