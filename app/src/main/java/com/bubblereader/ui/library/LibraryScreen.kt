@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.bubblereader.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bubblereader.data.db.ComicEntity
import com.bubblereader.data.model.MetadataStatus
import com.bubblereader.data.model.ProcessingStatus
import com.bubblereader.data.model.ReadingDirection
import com.bubblereader.data.model.ReadingMode
import com.bubblereader.data.organization.EnrichmentProgress
import com.bubblereader.data.update.UpdateInfo
import com.bubblereader.ui.FoldLayoutPolicy
import com.bubblereader.ui.theme.Spacing
import com.bubblereader.ui.theme.monoLabelStyle
import com.bubblereader.ui.theme.monoSmallStyle
import com.bubblereader.worker.ComicQueuePlanner
import com.bubblereader.worker.QueueSummary
import java.util.Locale
import kotlin.math.roundToInt

private val StringSetSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)

private val CompletedCoverColorFilter: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(0f)
        timesAssign(
            ColorMatrix(
                floatArrayOf(
                    0.72f, 0f, 0f, 0f, 18f,
                    0f, 0.72f, 0f, 0f, 18f,
                    0f, 0f, 0.72f, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
)

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenComic: (Long) -> Unit,
) {
    val comics by viewModel.comics.collectAsStateWithLifecycle()
    val pendingImports by viewModel.pendingImports.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val enrichmentProgress by viewModel.enrichmentProgress.collectAsStateWithLifecycle()
    val unlockedAchievements by viewModel.unlockedAchievements.collectAsStateWithLifecycle()
    val achievementInput by viewModel.achievementInput.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val backgroundOrganizationEnabled by viewModel.backgroundOrganizationEnabled.collectAsStateWithLifecycle()

    var selectedFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var expandedRunKeys by rememberSaveable(stateSaver = StringSetSaver) { mutableStateOf(emptySet()) }
    var selectedComicIdForDetail by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedComicIdForSheet by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedRunKeyForSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var comicIdPendingDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    var showStatsDialog by rememberSaveable { mutableStateOf(false) }
    var showAchievementsDialog by rememberSaveable { mutableStateOf(false) }
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val unlockedAchievementCount = remember(unlockedAchievements) {
        val unlockedIds = unlockedAchievements.map { it.id }.toSet()
        com.bubblereader.data.achievements.Achievements.all.count { it.id in unlockedIds }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val gridState = rememberLazyGridState()
    val fabExpanded by remember { derivedStateOf { gridState.firstVisibleItemIndex == 0 } }

    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)
    val queryFiltered = remember(comics, normalizedQuery) {
        if (normalizedQuery.isBlank()) {
            comics
        } else {
            comics.filter { comic ->
                comic.title.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                    comic.format.lowercase(Locale.ROOT).contains(normalizedQuery)
            }
        }
    }
    val filteredComics = remember(queryFiltered, selectedFilter) {
        when (selectedFilter) {
            LibraryFilter.ALL -> queryFiltered
            LibraryFilter.STORY_ARCS -> queryFiltered.filter { it.storyArc.isNotBlank() }
            LibraryFilter.IN_PROGRESS -> queryFiltered.filter { !it.isCompleted && it.lastReadPage > 0 }
            LibraryFilter.FAVORITES -> queryFiltered.filter { it.isFavorite }
            LibraryFilter.COMPLETED -> queryFiltered.filter { it.isCompleted }
            LibraryFilter.WESTERN -> queryFiltered.filter { it.readingDirection == ReadingDirection.LTR }
            LibraryFilter.MANGA -> queryFiltered.filter { it.readingDirection == ReadingDirection.RTL }
        }
    }
    val shelfEntries = remember(filteredComics) { StoryArcGrouper.organize(filteredComics) }
    val queuePositions = remember(comics) { ComicQueuePlanner.computeQueuePositions(comics) }
    val queueSummary = remember(comics) { ComicQueuePlanner.computeQueueSummary(comics) }
    val continueReadingComic = remember(shelfEntries) { ComicRunGrouper.pickContinueReading(shelfEntries) }

    val selectedDetailComic = remember(filteredComics, shelfEntries, selectedComicIdForDetail, continueReadingComic) {
        filteredComics.firstOrNull { it.id == selectedComicIdForDetail }
            ?: continueReadingComic
            ?: when (val entry = shelfEntries.firstOrNull()) {
                null -> null
                is LibraryShelfEntry.Single -> entry.comic
                is LibraryShelfEntry.Run -> entry.nextUnreadIssue?.comic ?: entry.coverComic
                is LibraryShelfEntry.Arc -> entry.nextUnreadIssue?.comic ?: entry.coverComic
            }
    }
    val selectedComicForSheet = remember(comics, selectedComicIdForSheet) {
        selectedComicIdForSheet?.let { id -> comics.firstOrNull { it.id == id } }
    }
    val selectedCollectionForSheet = remember(shelfEntries, selectedRunKeyForSheet) {
        selectedRunKeyForSheet?.let { key -> shelfEntries.firstOrNull { it.stableKey == key } }
    }
    val comicPendingDelete = remember(comics, comicIdPendingDelete) {
        comicIdPendingDelete?.let { id -> comics.firstOrNull { it.id == id } }
    }

    LaunchedEffect(viewModel) {
        viewModel.userMessages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    val comicPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.onComicFilesPicked(uris) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> if (uri != null) viewModel.onFolderPicked(uri) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) viewModel.exportBackup(uri) }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.importBackup(uri) }

    val launchComicPicker: () -> Unit = remember(comicPickerLauncher) {
        {
            comicPickerLauncher.launch(
                arrayOf(
                    "application/pdf", "application/zip", "application/x-cbz", "application/vnd.comicbook+zip",
                    "application/x-cbr", "application/vnd.comicbook-rar", "application/x-rar-compressed",
                    "application/vnd.rar", "application/rar", "application/octet-stream", "*/*"
                )
            )
        }
    }
    val launchFolderPicker: () -> Unit = remember(folderPickerLauncher) {
        { folderPickerLauncher.launch(null) }
    }
    val launchExportBackup: () -> Unit = remember(exportBackupLauncher) {
        { exportBackupLauncher.launch("panel-backup-${System.currentTimeMillis() / 1000}.json") }
    }
    val launchImportBackup: () -> Unit = remember(importBackupLauncher) {
        { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Панель") },
                subtitle = {
                    val arcCount = comics.count { it.storyArc.isNotBlank() }
                    val label = when {
                        comics.isEmpty() -> "Офлайн-библиотека комиксов"
                        arcCount > 0 -> "${comics.size} комиксов • историй: $arcCount"
                        comics.size == 1 -> "1 комикс • всё локально"
                        else -> "${comics.size} комиксов • всё локально"
                    }
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                actions = {
                    IconButton(
                        onClick = { showAchievementsDialog = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = "Достижения")
                    }
                    IconButton(
                        onClick = { showStatsDialog = true },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = "Статистика чтения")
                    }
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            shapes = IconButtonDefaults.shapes(),
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Ещё")
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Импорт из папки (включая облачные)") },
                                onClick = {
                                    showOverflowMenu = false
                                    launchFolderPicker()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Достижения ($unlockedAchievementCount/${com.bubblereader.data.achievements.Achievements.TOTAL_COUNT})") },
                                onClick = {
                                    showOverflowMenu = false
                                    showAchievementsDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Фоновая автоорганизация: ${if (backgroundOrganizationEnabled) "вкл" else "выкл"}") },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.setBackgroundOrganizationEnabled(!backgroundOrganizationEnabled)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Проверить обновления") },
                                onClick = {
                                    showOverflowMenu = false
                                    showUpdateDialog = true
                                    viewModel.checkForUpdate(manual = true)
                                },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Создать резервную копию") },
                                onClick = {
                                    showOverflowMenu = false
                                    launchExportBackup()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Восстановить из копии") },
                                onClick = {
                                    showOverflowMenu = false
                                    launchImportBackup()
                                },
                            )
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (comics.isNotEmpty()) {
                MediumExtendedFloatingActionButton(
                    text = { Text("Импортировать") },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    onClick = launchComicPicker,
                    expanded = fabExpanded,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        val layoutDirection = LocalLayoutDirection.current
        val bottomInset = innerPadding.calculateBottomPadding()
        val scrollableBottomPadding = bottomInset + 104.dp

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                ),
        ) {
            val isTwoPane = FoldLayoutPolicy.isTwoPaneLibrary(maxWidth.value, maxHeight.value)
            val paneMargin = if (maxWidth >= 1100.dp) Spacing.xl else Spacing.l
            val singlePaneMargin = if (maxWidth >= 600.dp) Spacing.xl else Spacing.l
            val gridColumns = if (isTwoPane) {
                FoldLayoutPolicy.libraryGridColumns((maxWidth / 2f - paneMargin * 2f).value)
            } else {
                FoldLayoutPolicy.libraryGridColumns((maxWidth - singlePaneMargin * 2f).value)
            }
            val compactDetailPane = isTwoPane && FoldLayoutPolicy.shouldUseCompactDetailPane(maxHeight.value)

            if (comics.isEmpty()) {
                EmptyLibraryPlaceholder(
                    onPickFiles = launchComicPicker,
                    onPickFolder = launchFolderPicker,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (isTwoPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    ComicShelfGrid(
                        entries = shelfEntries,
                        libraryComics = comics,
                        totalComicsCount = comics.size,
                        queryFilteredEmpty = queryFiltered.isEmpty(),
                        expandedRunKeys = expandedRunKeys,
                        heroComic = continueReadingComic,
                        queueSummary = queueSummary,
                        queuePositions = queuePositions,
                        selectedFilter = selectedFilter,
                        searchQuery = searchQuery,
                        enrichmentProgress = enrichmentProgress,
                        updateInfo = updateState.info,
                        backgroundOrganizationEnabled = backgroundOrganizationEnabled,
                        onUpdateClick = { showUpdateDialog = true },
                        onSearchQueryChange = { searchQuery = it },
                        onSelectFilter = { selectedFilter = it },
                        onOrganize = { viewModel.runEnrichment(force = false) },
                        onRecheckAll = { viewModel.runEnrichment(force = true) },
                        columns = gridColumns,
                        sideMargin = paneMargin,
                        bottomContentPadding = scrollableBottomPadding,
                        gridState = gridState,
                        selectedComicId = selectedComicIdForDetail,
                        onComicClick = { comic -> selectedComicIdForDetail = comic.id },
                        onToggleRunExpanded = { runKey ->
                            expandedRunKeys = if (runKey in expandedRunKeys) expandedRunKeys - runKey else expandedRunKeys + runKey
                        },
                        onRunLongClick = { entry -> selectedRunKeyForSheet = entry.stableKey },
                        onToggleCompleted = { comic -> viewModel.toggleComicCompleted(comic) },
                        onToggleFavorite = { comic -> viewModel.toggleFavorite(comic) },
                        onHeroReadClick = { comic -> onOpenComic(comic.id) },
                        onComicLongClick = { comic -> selectedComicIdForSheet = comic.id },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                    ExpandedComicDetailPane(
                        comic = selectedDetailComic,
                        queuePosition = selectedDetailComic?.let { queuePositions[it.id] },
                        bottomContentPadding = scrollableBottomPadding,
                        compact = compactDetailPane,
                        onRead = { comic -> onOpenComic(comic.id) },
                        onToggleFavorite = { comic -> viewModel.toggleFavorite(comic) },
                        onToggleCompleted = { comic -> viewModel.toggleComicCompleted(comic) },
                        onToggleReadingMode = { comic -> viewModel.toggleReadingMode(comic) },
                        onToggleDirection = { comic -> viewModel.toggleReadingDirection(comic) },
                        onReindex = { comic -> viewModel.reindexComic(comic.id) },
                        onDelete = { comic -> comicIdPendingDelete = comic.id },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(top = Spacing.m, start = paneMargin, end = paneMargin),
                    )
                }
            } else {
                ComicShelfGrid(
                    entries = shelfEntries,
                    libraryComics = comics,
                    totalComicsCount = comics.size,
                    queryFilteredEmpty = queryFiltered.isEmpty(),
                    expandedRunKeys = expandedRunKeys,
                    heroComic = continueReadingComic,
                    queueSummary = queueSummary,
                    queuePositions = queuePositions,
                    selectedFilter = selectedFilter,
                    searchQuery = searchQuery,
                    enrichmentProgress = enrichmentProgress,
                    updateInfo = updateState.info,
                    backgroundOrganizationEnabled = backgroundOrganizationEnabled,
                    onUpdateClick = { showUpdateDialog = true },
                    onSearchQueryChange = { searchQuery = it },
                    onSelectFilter = { selectedFilter = it },
                    onOrganize = { viewModel.runEnrichment(force = false) },
                    onRecheckAll = { viewModel.runEnrichment(force = true) },
                    columns = gridColumns,
                    sideMargin = singlePaneMargin,
                    bottomContentPadding = scrollableBottomPadding,
                    gridState = gridState,
                    selectedComicId = null,
                    onComicClick = { comic ->
                        when (comic.processingStatus) {
                            ProcessingStatus.READY -> onOpenComic(comic.id)
                            ProcessingStatus.PROCESSING -> viewModel.showMessage("Сканирование «${comic.title}»…")
                            ProcessingStatus.QUEUED -> {
                                val position = queuePositions[comic.id] ?: 1
                                viewModel.showMessage("«${comic.title}» в очереди (#$position) — скоро начнётся.")
                            }
                            ProcessingStatus.FAILED -> viewModel.showMessage("Не удалось открыть файл. Удерживайте карточку, чтобы повторить.")
                        }
                    },
                    onToggleRunExpanded = { runKey ->
                        expandedRunKeys = if (runKey in expandedRunKeys) expandedRunKeys - runKey else expandedRunKeys + runKey
                    },
                    onRunLongClick = { entry -> selectedRunKeyForSheet = entry.stableKey },
                    onToggleCompleted = { comic -> viewModel.toggleComicCompleted(comic) },
                    onToggleFavorite = { comic -> viewModel.toggleFavorite(comic) },
                    onHeroReadClick = { comic -> onOpenComic(comic.id) },
                    onComicLongClick = { comic -> selectedComicIdForSheet = comic.id },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (pendingImports.isNotEmpty()) {
        ImportComicDialog(
            pendingItems = pendingImports,
            importProgress = importProgress,
            onConfirm = { singleTitle, direction, readingMode ->
                viewModel.confirmBatchImport(singleTitle, direction, readingMode)
            },
            onRemoveItem = { item -> viewModel.removePendingImport(item) },
            onDismiss = { viewModel.dismissImportDialog() },
        )
    }

    if (showStatsDialog) {
        ReadingStatsDialog(stats = stats, onDismiss = { showStatsDialog = false })
    }

    if (showAchievementsDialog) {
        AchievementsDialog(
            input = achievementInput,
            unlocked = unlockedAchievements,
            onDismiss = { showAchievementsDialog = false },
        )
    }

    if (showUpdateDialog) {
        UpdateDialog(
            state = updateState,
            onDismiss = { if (!updateState.downloading) showUpdateDialog = false },
            onDownload = { viewModel.downloadUpdate() },
            onInstall = { viewModel.installUpdate() },
            onOpenReleasePage = { viewModel.openUpdatePage() },
            onRetryCheck = { viewModel.checkForUpdate(manual = true) },
        )
    }

    selectedComicForSheet?.let { comic ->
        ModalBottomSheet(
            onDismissRequest = { selectedComicIdForSheet = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.l)
                    .padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                Text(
                    text = comic.title,
                    modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.s),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
                SegmentedListItem(
                    onClick = {
                        viewModel.toggleFavorite(comic)
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 0, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = {
                        Icon(if (comic.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, contentDescription = null)
                    },
                    supportingContent = { Text(if (comic.isFavorite) "Убрать из избранного" else "Добавить в избранное") },
                ) { Text(if (comic.isFavorite) "В избранном" else "Избранное") }

                SegmentedListItem(
                    onClick = {
                        viewModel.toggleComicCompleted(comic)
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 1, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = {
                        Icon(
                            if (comic.isCompleted) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                        )
                    },
                    supportingContent = {
                        Text(if (comic.isCompleted) "Вернуть в процесс чтения" else "Скрыть из «Читаю», если выпуск последний")
                    },
                ) { Text(if (comic.isCompleted) "Отметить непрочитанным" else "Отметить прочитанным") }

                SegmentedListItem(
                    onClick = {
                        viewModel.toggleReadingMode(comic)
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 2, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null) },
                    supportingContent = { Text("Текущий режим: ${comic.readingMode.label()}") },
                ) { Text("Сменить режим чтения") }

                SegmentedListItem(
                    onClick = {
                        viewModel.toggleReadingDirection(comic)
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 3, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = { Icon(Icons.Rounded.SwapHoriz, contentDescription = null) },
                    supportingContent = { Text("Сейчас: ${comic.readingDirection.label()}") },
                ) { Text(if (comic.readingDirection == ReadingDirection.LTR) "Переключить на мангу (RTL)" else "Переключить на западные (LTR)") }

                SegmentedListItem(
                    onClick = {
                        viewModel.reindexComic(comic.id)
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 4, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    supportingContent = { Text("Перепроверить архив и пересчитать число страниц") },
                ) { Text("Пересканировать") }

                SegmentedListItem(
                    onClick = {
                        comicIdPendingDelete = comic.id
                        selectedComicIdForSheet = null
                    },
                    shapes = ListItemDefaults.segmentedShapes(index = 5, count = 6),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    leadingContent = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                    supportingContent = { Text("Файл копии будет удалён из памяти приложения") },
                ) { Text("Удалить из библиотеки") }
            }
        }
    }

    selectedCollectionForSheet?.let { collection ->
        val sheetTitle: String
        val sheetComics: List<ComicEntity>
        val sheetSubtitle: String
        val sheetMissing: List<String>
        val isArc: Boolean
        when (collection) {
            is LibraryShelfEntry.Run -> {
                sheetTitle = collection.title
                sheetComics = collection.issues.map { it.comic }
                sheetSubtitle = "${collection.issueRangeLabel} • выпусков: ${collection.totalCount} • прочитано: ${collection.completedCount}"
                sheetMissing = collection.missingIssues
                isArc = false
            }
            is LibraryShelfEntry.Arc -> {
                sheetTitle = collection.title
                sheetComics = collection.issues.map { it.comic }
                val yearTag = if (collection.startYear > 0) " • ${collection.startYear}" else ""
                val rangeTag = if (collection.issueRangeLabel.isNotBlank()) " • ${collection.issueRangeLabel}" else ""
                sheetSubtitle = "История${yearTag} • ${collection.seriesLabel.ifBlank { "серия не указана" }}$rangeTag • выпусков: ${collection.totalCount} • прочитано: ${collection.completedCount}"
                sheetMissing = collection.missingIssues
                isArc = true
            }
            else -> {
                sheetTitle = ""
                sheetComics = emptyList()
                sheetSubtitle = ""
                sheetMissing = emptyList()
                isArc = false
            }
        }
        ModalBottomSheet(
            onDismissRequest = { selectedRunKeyForSheet = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.l)
                    .padding(bottom = Spacing.xxl),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Text(sheetTitle, style = MaterialTheme.typography.titleLargeEmphasized)
                Text(
                    text = sheetSubtitle,
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sheetMissing.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isArc) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
                        contentColor = if (isArc) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isArc) {
                                        "Для полноты истории не хватает: ${StoryArcGrouper.formatMissingIssues(sheetMissing)}"
                                    } else {
                                        "Пропущены выпуски: ${sheetMissing.joinToString(", ")}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                if (isArc) {
                                    Text(
                                        text = "Это не мешает читать доступные выпуски — просто подсказка для коллекции.",
                                        style = monoSmallStyle(),
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        viewModel.setRunCompleted(sheetTitle, sheetComics, isCompleted = true)
                        selectedRunKeyForSheet = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (isArc) "Отметить всю историю прочитанной" else "Отметить все выпуски прочитанными") }
                FilledTonalButton(
                    onClick = {
                        viewModel.setRunCompleted(sheetTitle, sheetComics, isCompleted = false)
                        selectedRunKeyForSheet = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (isArc) "Отметить всю историю непрочитанной" else "Отметить все выпуски непрочитанными") }
                OutlinedButton(
                    onClick = {
                        val key = collection.stableKey
                        expandedRunKeys = if (key in expandedRunKeys) expandedRunKeys - key else expandedRunKeys + key
                        selectedRunKeyForSheet = null
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            isArc && collection.stableKey in expandedRunKeys -> "Свернуть историю"
                            isArc -> "Показать все выпуски истории"
                            collection.stableKey in expandedRunKeys -> "Свернуть серию"
                            else -> "Показать все выпуски"
                        }
                    )
                }
            }
        }
    }

    comicPendingDelete?.let { comic ->
        AlertDialog(
            onDismissRequest = { comicIdPendingDelete = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteComic(comic)
                        if (selectedComicIdForDetail == comic.id) selectedComicIdForDetail = null
                        comicIdPendingDelete = null
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { comicIdPendingDelete = null }, shapes = ButtonDefaults.shapes()) { Text("Отмена") }
            },
            title = { Text("Удалить комикс?") },
            text = { Text("Файл «${comic.title}» будет удалён с устройства. Прогресс и факт чтения сохранятся: если загрузить этот комикс снова, приложение узнает его и восстановит прогресс.") },
        )
    }
}

// -------------------------------------------------------------------------------------------
// Shelf grid
// -------------------------------------------------------------------------------------------

@Composable
private fun ComicShelfGrid(
    entries: List<LibraryShelfEntry>,
    libraryComics: List<ComicEntity>,
    totalComicsCount: Int,
    queryFilteredEmpty: Boolean,
    expandedRunKeys: Set<String>,
    heroComic: ComicEntity?,
    queueSummary: QueueSummary?,
    queuePositions: Map<Long, Int>,
    selectedFilter: LibraryFilter,
    searchQuery: String,
    enrichmentProgress: EnrichmentProgress,
    updateInfo: UpdateInfo?,
    backgroundOrganizationEnabled: Boolean,
    onUpdateClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onOrganize: () -> Unit,
    onRecheckAll: () -> Unit,
    columns: Int,
    sideMargin: Dp,
    bottomContentPadding: Dp,
    gridState: LazyGridState,
    selectedComicId: Long?,
    onComicClick: (ComicEntity) -> Unit,
    onToggleRunExpanded: (String) -> Unit,
    onRunLongClick: (LibraryShelfEntry) -> Unit,
    onToggleCompleted: (ComicEntity) -> Unit,
    onToggleFavorite: (ComicEntity) -> Unit,
    onHeroReadClick: (ComicEntity) -> Unit,
    onComicLongClick: (ComicEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier,
        state = gridState,
        contentPadding = PaddingValues(
            start = sideMargin,
            top = Spacing.m,
            end = sideMargin,
            bottom = bottomContentPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        item(key = "search_field", span = { GridItemSpan(maxLineSpan) }, contentType = "search") {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Поиск по библиотеке") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск")
                        }
                    }
                },
                shape = MaterialTheme.shapes.extraLarge,
            )
        }

        item(key = "filter_row", span = { GridItemSpan(maxLineSpan) }, contentType = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                LibraryFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label, maxLines = 1) },
                    )
                }
            }
        }

        if (updateInfo != null) {
            item(key = "update_banner", span = { GridItemSpan(maxLineSpan) }, contentType = "update") {
                UpdateAvailableBanner(info = updateInfo, onClick = onUpdateClick)
            }
        }

        item(key = "organization_banner", span = { GridItemSpan(maxLineSpan) }, contentType = "organization") {
            OrganizationStatusBanner(
                comics = libraryComics,
                progress = enrichmentProgress,
                backgroundOrganizationEnabled = backgroundOrganizationEnabled,
                onOrganize = onOrganize,
                onRecheckAll = onRecheckAll,
            )
        }

        if (heroComic != null && selectedComicId == null) {
            item(key = "hero_continue_reading", span = { GridItemSpan(maxLineSpan) }, contentType = "hero") {
                ContinueReadingHeroCard(comic = heroComic, onReadClick = { onHeroReadClick(heroComic) })
            }
        }

        if (queueSummary != null) {
            item(key = "queue_banner", span = { GridItemSpan(maxLineSpan) }, contentType = "queue") {
                QueueBanner(queueSummary = queueSummary)
            }
        }

        if (entries.isEmpty()) {
            item(key = "empty_filter_result", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(Spacing.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        Text(
                            text = if (queryFilteredEmpty) "По запросу «$searchQuery» ничего не найдено." else {
                                "В разделе «${selectedFilter.label}» пока пусто."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (selectedFilter != LibraryFilter.ALL || searchQuery.isNotBlank()) {
                            Text(
                                text = "Попробуйте выбрать другой раздел или очистить поиск. Всего комиксов: $totalComicsCount.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        } else {
            entries.forEach { entry ->
                when (entry) {
                    is LibraryShelfEntry.Single -> {
                        item(key = entry.stableKey, span = { GridItemSpan(1) }, contentType = "comic_card") {
                            ComicLibraryCard(
                                comic = entry.comic,
                                queuePosition = queuePositions[entry.comic.id],
                                selected = selectedComicId == entry.comic.id,
                                onClick = { onComicClick(entry.comic) },
                                onLongClick = { onComicLongClick(entry.comic) },
                                onToggleFavorite = { onToggleFavorite(entry.comic) },
                            )
                        }
                    }
                    is LibraryShelfEntry.Run -> {
                        if (entry.runKey in expandedRunKeys) {
                            item(
                                key = "${entry.stableKey}_header",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "run_header",
                            ) {
                                ExpandedRunHeader(
                                    run = entry,
                                    onCollapse = { onToggleRunExpanded(entry.runKey) },
                                    onLongClick = { onRunLongClick(entry) },
                                )
                            }
                            items(
                                items = entry.issues,
                                key = { issue -> "${entry.stableKey}_issue_${issue.comic.id}" },
                                span = { _ -> GridItemSpan(maxLineSpan) },
                                contentType = { "run_issue" },
                            ) { issue ->
                                RunIssueRow(
                                    issue = issue,
                                    queuePosition = queuePositions[issue.comic.id],
                                    selected = selectedComicId == issue.comic.id,
                                    onClick = { onComicClick(issue.comic) },
                                    onLongClick = { onComicLongClick(issue.comic) },
                                    onToggleFavorite = { onToggleFavorite(issue.comic) },
                                    onToggleCompleted = { onToggleCompleted(issue.comic) },
                                )
                            }
                        } else {
                            item(key = entry.stableKey, span = { GridItemSpan(1) }, contentType = "run_card") {
                                ComicRunCard(
                                    run = entry,
                                    onClick = { onToggleRunExpanded(entry.runKey) },
                                    onLongClick = { onRunLongClick(entry) },
                                )
                            }
                        }
                    }
                    is LibraryShelfEntry.Arc -> {
                        if (entry.stableKey in expandedRunKeys) {
                            item(
                                key = "${entry.stableKey}_header",
                                span = { GridItemSpan(maxLineSpan) },
                                contentType = "arc_header",
                            ) {
                                ExpandedArcHeader(
                                    arc = entry,
                                    onCollapse = { onToggleRunExpanded(entry.stableKey) },
                                    onLongClick = { onRunLongClick(entry) },
                                )
                            }
                            items(
                                items = entry.issues,
                                key = { item -> "${entry.stableKey}_issue_${item.comic.id}" },
                                span = { _ -> GridItemSpan(maxLineSpan) },
                                contentType = { "arc_issue" },
                            ) { item ->
                                val issueLabel = item.issueLabel.ifBlank {
                                    StoryArcGrouper.buildIssueLabel(item.comic)
                                }
                                val syntheticIssue = RunIssueItem(
                                    comic = item.comic,
                                    parsed = ParsedComicRun(
                                        seriesTitle = item.seriesName,
                                        runKey = entry.arcKey,
                                        issueNumber = item.comic.issueNumber,
                                        rawIssueToken = issueLabel,
                                        issueLabel = issueLabel,
                                    ),
                                )
                                RunIssueRow(
                                    issue = syntheticIssue,
                                    queuePosition = queuePositions[item.comic.id],
                                    selected = selectedComicId == item.comic.id,
                                    primaryLabel = listOf(item.seriesName, issueLabel)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" "),
                                    secondaryPrefix = if (item.chronologyYear > 0) "${item.chronologyYear} • " else "",
                                    onClick = { onComicClick(item.comic) },
                                    onLongClick = { onComicLongClick(item.comic) },
                                    onToggleFavorite = { onToggleFavorite(item.comic) },
                                    onToggleCompleted = { onToggleCompleted(item.comic) },
                                )
                            }
                        } else {
                            item(key = entry.stableKey, span = { GridItemSpan(1) }, contentType = "arc_card") {
                                StoryArcCard(
                                    arc = entry,
                                    onClick = { onToggleRunExpanded(entry.stableKey) },
                                    onLongClick = { onRunLongClick(entry) },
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
private fun QueueBanner(queueSummary: QueueSummary) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                text = "Обработка: «${queueSummary.activeComic.title}»",
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "В очереди: ${queueSummary.waitingCount} • осталось примерно ${ComicQueuePlanner.formatEtaDuration(queueSummary.totalRemainingSeconds)}",
                style = monoSmallStyle(),
            )
            val total = (queueSummary.activeComic.pageCount).coerceAtLeast(1)
            val done = queueSummary.activeComic.processedPages.coerceIn(0, total)
            LinearWavyProgressIndicator(
                progress = { done.toFloat() / total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ContinueReadingHeroCard(comic: ComicEntity, onReadClick: () -> Unit) {
    Card(
        onClick = onReadClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.l),
            horizontalArrangement = Arrangement.spacedBy(Spacing.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(82.dp)
                    .aspectRatio(0.7f)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                ComicCoverArt(comic = comic, grayscale = comic.isCompleted)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = if (comic.lastReadPage > 0 || comic.isCompleted) "Продолжить чтение" else "Можно начинать",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
                Text(
                    text = comic.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Стр. ${(comic.lastReadPage + 1).coerceAtMost(comic.pageCount.coerceAtLeast(1))} из ${comic.pageCount} • ${comic.format} • ${comic.readingDirection.shortLabel()}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = monoSmallStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Button(onClick = onReadClick, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.s))
                    Text(if (comic.isCompleted) "Перечитать" else if (comic.lastReadPage > 0) "Продолжить" else "Читать")
                }
            }
        }
    }
}

@Composable
private fun ComicRunCard(
    run: LibraryShelfEntry.Run,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.72f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    ComicCoverArt(comic = run.coverComic, grayscale = run.isFullyCompleted)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.s),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.inverseSurface,
                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            Icon(Icons.Rounded.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text("${run.totalCount} вып.", maxLines = 1, style = monoSmallStyle())
                        }
                    }
                    if (run.issues.any { it.comic.isFavorite }) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.s),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Есть избранные выпуски",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(5.dp).size(15.dp),
                            )
                        }
                    }
                    if (run.completedCount > 0) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Spacing.s),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = if (run.isFullyCompleted) "Прочитано" else "${run.completedCount}/${run.totalCount}",
                                modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                                style = monoSmallStyle(),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = run.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = run.issueRangeLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = monoSmallStyle(),
                    )
                    if (run.missingIssues.isNotEmpty()) {
                        Text(
                            text = "Пропуски: ${run.missingIssues.joinToString(", ")}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.error,
                            style = monoSmallStyle(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryArcCard(
    arc: LibraryShelfEntry.Arc,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.m)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(MaterialTheme.colorScheme.tertiaryContainer),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.s)
                .height(4.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(MaterialTheme.colorScheme.secondaryContainer),
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.72f)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                ) {
                    ComicCoverArt(comic = arc.coverComic, grayscale = arc.isFullyCompleted)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(Spacing.s),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                        ) {
                            Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text("История", maxLines = 1, style = monoSmallStyle())
                        }
                    }
                    if (arc.issues.any { it.comic.isFavorite }) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(Spacing.s),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Есть избранные выпуски",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(5.dp).size(15.dp),
                            )
                        }
                    }
                    if (arc.completedCount > 0) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(Spacing.s),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ) {
                            Text(
                                text = if (arc.isFullyCompleted) "Прочитано" else "${arc.completedCount}/${arc.totalCount}",
                                modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                                style = monoSmallStyle(),
                            )
                        }
                    }
                    if (arc.startYear > 0) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(Spacing.s),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        ) {
                            Text(
                                text = arc.startYear.toString(),
                                modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                                style = monoSmallStyle(),
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = arc.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = listOf(arc.seriesLabel, arc.issueRangeLabel, "${arc.totalCount} вып.")
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = monoSmallStyle(),
                    )
                    if (arc.missingIssues.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Не хватает: ${StoryArcGrouper.formatMissingIssues(arc.missingIssues, maxItems = 3)}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.tertiary,
                                style = monoSmallStyle(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandedArcHeader(
    arc: LibraryShelfEntry.Arc,
    onCollapse: () -> Unit,
    onLongClick: () -> Unit,
) {
    val source = arc.issues.firstOrNull { it.comic.metadataSource.isNotBlank() }?.comic?.metadataSource.orEmpty()
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onCollapse, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = arc.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val parts = ArrayList<String>()
                if (arc.startYear > 0) parts.add(arc.startYear.toString())
                if (arc.seriesLabel.isNotBlank()) parts.add(arc.seriesLabel)
                parts.add("${arc.completedCount}/${arc.totalCount} прочитано")
                Text(
                    text = parts.joinToString(" • "),
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (arc.missingIssues.isNotEmpty()) {
                    Text(
                        text = "Для полноты истории не хватает: ${StoryArcGrouper.formatMissingIssues(arc.missingIssues)} • чтение доступно",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (arc.issueRangeLabel.isNotBlank()) {
                    Text(
                        text = "Все выпуски истории ${arc.issueRangeLabel} на полке",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (source.isNotBlank()) {
                    Text(
                        text = "Проверено: $source",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.Rounded.ExpandLess, contentDescription = "Свернуть историю")
        }
    }
}

@Composable
private fun OrganizationStatusBanner(
    comics: List<ComicEntity>,
    progress: EnrichmentProgress,
    backgroundOrganizationEnabled: Boolean,
    onOrganize: () -> Unit,
    onRecheckAll: () -> Unit,
) {
    if (comics.isEmpty()) return
    val verified = comics.count { it.metadataStatus == MetadataStatus.VERIFIED }
    val partial = comics.count { it.metadataStatus == MetadataStatus.PARTIAL }
    val notFound = comics.count { it.metadataStatus == MetadataStatus.NOT_FOUND }
    val errors = comics.count { it.metadataStatus == MetadataStatus.ERROR }
    val local = comics.count { it.metadataStatus == MetadataStatus.LOCAL }
    val arcCount = comics.count { it.storyArc.isNotBlank() }
    val incompleteArcs = remember(comics) {
        StoryArcGrouper.organize(comics).filterIsInstance<LibraryShelfEntry.Arc>().count { it.missingIssues.isNotEmpty() }
    }
    val needsCheck = local + errors + notFound > 0

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.padding(Spacing.s).size(20.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("Автоорганизация по историям", style = MaterialTheme.typography.titleSmall)
                    if (progress.isRunning) {
                        Text(
                            text = "Проверка по открытым источникам: ${progress.processed} из ${progress.total}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (progress.currentTitle.isNotBlank()) {
                            Text(
                                text = progress.currentTitle,
                                style = monoSmallStyle(),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress.fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                    } else {
                        val summary = buildString {
                            append("Историй: $arcCount • подтверждено: $verified • частично: $partial")
                            if (notFound > 0) append(" • не найдено: $notFound")
                            if (errors > 0) append(" • ошибок сети: $errors")
                            if (local > 0) append(" • ожидают: $local")
                            if (incompleteArcs > 0) append(" • неполных историй: $incompleteArcs")
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (backgroundOrganizationEnabled) {
                                "Фоновая автоорганизация: вкл — проверка после импорта и каждые 6 часов."
                            } else {
                                "Фоновая автоорганизация: выкл — проверка запускается вручную."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Википедия (EN/RU) и OpenLibrary сверяют серию, арку и годы; без сети остаётся локальная сортировка.",
                            style = monoSmallStyle(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (incompleteArcs > 0) {
                            Text(
                                text = "В $incompleteArcs историях(ях) не хватает выпусков — это не критично для чтения, подсказки есть на карточках историй.",
                                style = monoSmallStyle(),
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }
            }
            if (!progress.isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onRecheckAll, shapes = ButtonDefaults.shapes()) {
                        Text("Проверить всё заново", style = MaterialTheme.typography.labelMedium)
                    }
                    FilledTonalButton(
                        onClick = onOrganize,
                        enabled = needsCheck,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
                    ) {
                        Text(
                            text = if (needsCheck) "Проверить и организовать" else "Всё проверено",
                            style = MaterialTheme.typography.labelMediumEmphasized,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicOrganizationInfo(comic: ComicEntity) {
    if (comic.metadataStatus == MetadataStatus.LOCAL && comic.storyArc.isBlank() && comic.chronologyYear == 0) return
    val statusLabel = when (comic.metadataStatus) {
        MetadataStatus.LOCAL -> "Ожидает проверки"
        MetadataStatus.VERIFIED -> "Подтверждено по открытым источникам"
        MetadataStatus.PARTIAL -> "Проверено частично"
        MetadataStatus.NOT_FOUND -> "Совпадений не найдено"
        MetadataStatus.ERROR -> "Нет связи с открытыми источниками"
    }
    val statusColor = when (comic.metadataStatus) {
        MetadataStatus.VERIFIED -> MaterialTheme.colorScheme.primary
        MetadataStatus.PARTIAL -> MaterialTheme.colorScheme.tertiary
        MetadataStatus.NOT_FOUND, MetadataStatus.ERROR -> MaterialTheme.colorScheme.error
        MetadataStatus.LOCAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "История и хронология",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    modifier = Modifier.weight(1f),
                )
                Text(statusLabel, style = monoSmallStyle(), color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OrganizationInfoLine("Сюжетная арка", comic.storyArc.ifBlank { "не определена" })
            val seriesLabel = buildString {
                append(comic.seriesName.ifBlank { "серия не указана" })
                if (comic.issueNumber > 0.0) {
                    val number = if (comic.issueNumber % 1.0 == 0.0) comic.issueNumber.toInt().toString() else comic.issueNumber.toString()
                    append(" • выпуск #").append(number)
                }
            }
            OrganizationInfoLine("Серия и выпуск", seriesLabel)
            if (comic.arcIssueRangeStart > 0 && comic.arcIssueRangeEnd >= comic.arcIssueRangeStart) {
                val range = if (comic.arcIssueRangeStart == comic.arcIssueRangeEnd) {
                    "#${comic.arcIssueRangeStart}"
                } else {
                    "#${comic.arcIssueRangeStart}–#${comic.arcIssueRangeEnd}"
                }
                OrganizationInfoLine("Выпуски арки", "$range • нехватка выпусков показывается на карточке истории и не мешает чтению")
            }
            OrganizationInfoLine("Хронология", chronologyLabel(comic.chronologyYear, comic.chronologyMonth))
            if (comic.metadataSource.isNotBlank()) {
                OrganizationInfoLine("Источник", comic.metadataSource)
            }
            if (comic.metadataNote.isNotBlank()) {
                Text(
                    text = comic.metadataNote,
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun OrganizationInfoLine(label: String, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(112.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
}

private fun chronologyLabel(year: Int, month: Int): String {
    if (year <= 0) return "не определена"
    if (month !in 1..12) return year.toString()
    val months = arrayOf(
        "январь", "февраль", "март", "апрель", "май", "июнь",
        "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь"
    )
    return "$year • ${months[month - 1]}"
}

@Composable
private fun ExpandedRunHeader(
    run: LibraryShelfEntry.Run,
    onCollapse: () -> Unit,
    onLongClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onCollapse, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = run.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${run.issueRangeLabel} • ${run.completedCount}/${run.totalCount} прочитано",
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (run.missingIssues.isNotEmpty()) {
                    Text(
                        text = "Пропущены: ${run.missingIssues.joinToString(", ")}",
                        style = monoSmallStyle(),
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.Rounded.ExpandLess, contentDescription = "Свернуть серию")
        }
    }
}

@Composable
private fun RunIssueRow(
    issue: RunIssueItem,
    queuePosition: Int?,
    selected: Boolean,
    primaryLabel: String? = null,
    secondaryPrefix: String = "",
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
) {
    val comic = issue.comic
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Box(
                modifier = Modifier
                    .width(42.dp)
                    .aspectRatio(0.7f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                ComicCoverArt(comic = comic, grayscale = comic.isCompleted)
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = primaryLabel?.takeIf { it.isNotBlank() }
                        ?: issue.parsed.issueLabel.ifBlank { comic.title },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = secondaryPrefix + comic.progressLabel(queuePosition),
                    style = monoSmallStyle(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val progress = comic.readingProgress()
                if (progress > 0f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                    )
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (comic.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = if (comic.isFavorite) "Убрать из избранного" else "В избранное",
                    tint = if (comic.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onToggleCompleted) {
                Icon(
                    imageVector = if (comic.isCompleted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (comic.isCompleted) "Отметить непрочитанным" else "Отметить прочитанным",
                    tint = if (comic.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ComicLibraryCard(
    comic: ComicEntity,
    queuePosition: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                ComicCoverArt(comic = comic, grayscale = comic.isCompleted)
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(Spacing.xs),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                ) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (comic.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = if (comic.isFavorite) "Убрать из избранного" else "В избранное",
                            tint = if (comic.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                when (comic.processingStatus) {
                    ProcessingStatus.PROCESSING, ProcessingStatus.QUEUED -> {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.xs),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            ) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text(
                                    text = if (comic.processingStatus == ProcessingStatus.PROCESSING) "Сканирование" else "В очереди",
                                    style = monoSmallStyle(),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    ProcessingStatus.FAILED -> {
                        Surface(
                            modifier = Modifier.align(Alignment.BottomStart).padding(Spacing.xs),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = Spacing.s, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("Ошибка", style = monoSmallStyle(), maxLines = 1)
                            }
                        }
                    }
                    ProcessingStatus.READY -> Unit
                }
                if (comic.isCompleted) {
                    Surface(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.xs),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Прочитано",
                            modifier = Modifier.padding(4.dp).size(16.dp),
                        )
                    }
                }
                val progress = comic.readingProgress()
                if (progress > 0f && !comic.isCompleted) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = comic.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = comic.progressLabel(queuePosition),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = monoSmallStyle(),
                )
            }
        }
    }
}

@Composable
private fun ComicCoverArt(comic: ComicEntity, grayscale: Boolean = false) {
    if (comic.coverImagePath.isNotBlank()) {
        AsyncImage(
            model = comic.coverImagePath,
            contentDescription = comic.title,
            contentScale = ContentScale.Crop,
            colorFilter = if (grayscale) CompletedCoverColorFilter else null,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    onPickFiles: () -> Unit,
    onPickFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.padding(horizontal = Spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoStories,
                    contentDescription = null,
                    modifier = Modifier.padding(Spacing.l).size(40.dp),
                )
            }
            Text("Библиотека пока пуста", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                text = "Добавьте CBZ, CBR или PDF. Файлы хранятся локально, интернет не требуется. Можно импортировать целую папку, включая папки Google Drive, OneDrive или Dropbox через системный выбор.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onPickFiles, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.s))
                Text("Выбрать файлы комиксов")
            }
            FilledTonalButton(onClick = onPickFolder, shapes = ButtonDefaults.shapes(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.s))
                Text("Импортировать папку")
            }
        }
    }
}

@Composable
private fun ExpandedComicDetailPane(
    comic: ComicEntity?,
    queuePosition: Int?,
    bottomContentPadding: Dp,
    onRead: (ComicEntity) -> Unit,
    onToggleFavorite: (ComicEntity) -> Unit,
    onToggleCompleted: (ComicEntity) -> Unit,
    onToggleReadingMode: (ComicEntity) -> Unit,
    onToggleDirection: (ComicEntity) -> Unit,
    onReindex: (ComicEntity) -> Unit,
    onDelete: (ComicEntity) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        if (comic == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(Spacing.xl),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Выберите выпуск, чтобы посмотреть детали",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        } else {
            val contentPadding = if (compact) Spacing.l else Spacing.xl
            val sectionSpacing = if (compact) Spacing.m else Spacing.l
            val completedTag = if (comic.isCompleted) " • прочитано" else ""
            val metaText = "${comic.pageCount} стр. • ${comic.format} • ${comic.readingDirection.label()} • ${comic.readingMode.label()}$completedTag"
            val readLabel = when {
                comic.isCompleted -> "Перечитать"
                comic.lastReadPage > 0 -> "Продолжить чтение"
                else -> "Открыть ридер"
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = contentPadding,
                        top = contentPadding,
                        end = contentPadding,
                        bottom = bottomContentPadding,
                    ),
                verticalArrangement = Arrangement.spacedBy(sectionSpacing),
            ) {
                if (compact) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.l),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(118.dp)
                                .aspectRatio(0.72f)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            ComicCoverArt(comic = comic, grayscale = comic.isCompleted)
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            Text(
                                text = comic.title,
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = metaText,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = monoSmallStyle(),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Button(
                                onClick = { onRead(comic) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.fillMaxWidth(),
                                enabled = comic.processingStatus == ProcessingStatus.READY,
                                contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.s),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(Spacing.s))
                                Text(readLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        ComicCoverArt(comic = comic, grayscale = comic.isCompleted)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(comic.title, style = MaterialTheme.typography.headlineSmall)
                        Text(metaText, color = MaterialTheme.colorScheme.onSurfaceVariant, style = monoLabelStyle())
                    }
                }

                ComicOrganizationInfo(comic)

                if (comic.processingStatus == ProcessingStatus.PROCESSING && comic.pageCount > 0) {
                    val progress = (comic.processedPages.toFloat() / comic.pageCount.toFloat()).coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Сканирование ${comic.processedPages}/${comic.pageCount} • ${ComicQueuePlanner.formatEtaDuration(comic.estimatedSecondsRemaining)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = monoSmallStyle(),
                        )
                    }
                } else if (comic.processingStatus == ProcessingStatus.QUEUED) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("В очереди • #${queuePosition ?: 1}", style = MaterialTheme.typography.labelMediumEmphasized)
                        }
                    }
                } else if (comic.processingStatus == ProcessingStatus.FAILED) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Не удалось прочитать архив. Нажмите «Пересканировать».", style = MaterialTheme.typography.labelMediumEmphasized)
                        }
                    }
                }

                if (!compact) {
                    Button(
                        onClick = { onRead(comic) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = comic.processingStatus == ProcessingStatus.READY,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.s))
                        Text(readLabel)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    FilledTonalButton(
                        onClick = { onToggleFavorite(comic) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (comic.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(if (comic.isFavorite) "В избранном" else "В избранное", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = { onToggleCompleted(comic) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (comic.isCompleted) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(Spacing.xs))
                        Text(if (comic.isCompleted) "Не прочитано" else "Прочитано", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                FilledTonalButton(
                    onClick = { onToggleReadingMode(comic) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.s))
                    Text("Сменить режим (${comic.readingMode.label()})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = { onToggleDirection(comic) },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        text = if (comic.readingDirection == ReadingDirection.RTL) "Переключить на западные (LTR)" else "Переключить на мангу (RTL)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    OutlinedButton(
                        onClick = { onReindex(comic) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) { Text("Пересканировать") }
                    OutlinedButton(
                        onClick = { onDelete(comic) },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Удалить") }
                }
            }
        }
    }
}

private fun ComicEntity.readingProgress(): Float {
    if (isCompleted) return 1f
    if (pageCount <= 0 || lastReadPage <= 0) return 0f
    return ((lastReadPage + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
}

private fun ComicEntity.progressLabel(queuePosition: Int?): String {
    val queueTag = when (processingStatus) {
        ProcessingStatus.QUEUED -> queuePosition?.let { " • очередь #$it" } ?: " • в очереди"
        ProcessingStatus.PROCESSING -> " • сканирование"
        ProcessingStatus.FAILED -> " • ошибка"
        ProcessingStatus.READY -> ""
    }
    if (isCompleted) return "${pageCount} стр. • прочитано$queueTag"
    if (lastReadPage > 0) {
        val percent = ((lastReadPage + 1).toFloat() / pageCount.coerceAtLeast(1).toFloat() * 100f).roundToInt().coerceIn(1, 100)
        return "${lastReadPage + 1}/${pageCount} стр. • $percent%$queueTag"
    }
    return "${pageCount} стр. • ${format.uppercase(Locale.ROOT)}$queueTag"
}

private fun ReadingDirection.label(): String = if (this == ReadingDirection.RTL) "манга (RTL)" else "западные (LTR)"

private fun ReadingDirection.shortLabel(): String = if (this == ReadingDirection.RTL) "RTL" else "LTR"

private fun ReadingMode.label(): String = when (this) {
    ReadingMode.PAGED -> "постраничный"
    ReadingMode.VERTICAL -> "вертикальный"
    ReadingMode.WEBTOON -> "вебтун"
}
