@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.bubblereader.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bubblereader.data.opds.OpdsEntry
import com.bubblereader.data.opds.OpdsFeed
import com.bubblereader.ui.theme.Spacing
import com.bubblereader.ui.theme.monoSmallStyle
import kotlinx.coroutines.launch

@Composable
fun OpdsCatalogDialog(viewModel: LibraryViewModel, onDismiss: () -> Unit) {
    var url by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var feed by remember { mutableStateOf<OpdsFeed?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var activeUser by remember { mutableStateOf<String?>(null) }
    var activePass by remember { mutableStateOf<String?>(null) }
    val backStack = remember { mutableStateListOf<OpdsFeed>() }
    val downloadingTitle by viewModel.opdsDownloadingTitle.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    fun loadFeed(target: String, user: String?, pass: String?, pushCurrent: Boolean) {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            val result = viewModel.fetchOpdsFeed(target, user, pass)
            result.onSuccess { loaded ->
                if (pushCurrent) feed?.let { backStack.add(it) }
                feed = loaded
                if (url.isBlank()) url = loaded.currentUrl
            }.onFailure { failure ->
                error = failure.message ?: "Не удалось загрузить каталог."
            }
            loading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(Spacing.m),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(0.95f),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 3.dp,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Spacing.xl, end = Spacing.s, top = Spacing.m, bottom = Spacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("OPDS / Komga каталог", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Самостоятельные серверы OPDS и Komga. Скачанные выпуски сохраняются для офлайна.",
                                style = monoSmallStyle(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Закрыть")
                        }
                    }
                    HorizontalDivider()

                    Column(
                        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                        verticalArrangement = Arrangement.spacedBy(Spacing.s),
                    ) {
                        OutlinedTextField(
                            value = url,
                            onValueChange = { url = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Адрес каталога") },
                            placeholder = { Text("http://192.168.1.10:25600/opds/v1.2") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                        ) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Логин (необязательно)") },
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Пароль") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                        }
                        Button(
                            onClick = {
                                activeUser = username.trim().ifBlank { null }
                                activePass = password.ifBlank { null }
                                backStack.clear()
                                loadFeed(url, activeUser, activePass, pushCurrent = false)
                            },
                            enabled = !loading && url.isNotBlank(),
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (loading && feed == null) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.size(Spacing.s))
                            }
                            Text(if (loading && feed == null) "Подключение…" else "Открыть каталог")
                        }
                        error?.let { message ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ) {
                                Text(
                                    text = message,
                                    modifier = Modifier.padding(Spacing.m),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    val currentFeed = feed
                    if (currentFeed == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(Spacing.xl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.m),
                        ) {
                            Text("Как подключить", style = MaterialTheme.typography.titleMediumEmphasized)
                            Text(
                                text = "• Komga: адрес вида http://IP:25600/opds/v1.2 (логин и пароль — от вашего аккаунта Komga).\n" +
                                    "• Другие OPDS-каталоги: укажите адрес каталога, при необходимости — логин и пароль.\n" +
                                    "• Приложение не отправляет данные третьим лицам: запросы идут только на указанный вами сервер.\n" +
                                    "• Скачанный файл сохраняется в памяти приложения и открывается без сети.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Можно также импортировать обычную папку с комиксами через меню «Ещё → Импорт из папки» — включая папки Google Drive, OneDrive и Dropbox, подключённые в системе.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.m, vertical = Spacing.s),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                            ) {
                                if (backStack.isNotEmpty()) {
                                    IconButton(onClick = {
                                        val previous = backStack.removeAt(backStack.lastIndex)
                                        feed = previous
                                        error = null
                                    }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад по каталогу")
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentFeed.title,
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "Записей: ${currentFeed.entries.size}",
                                        style = monoSmallStyle(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (loading) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            if (currentFeed.entries.isEmpty()) {
                                Text(
                                    text = "В этом каталоге нет записей для чтения или ссылок на подкаталоги.",
                                    modifier = Modifier.padding(Spacing.xl),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                ) {
                                    items(
                                        items = currentFeed.entries,
                                        key = { entry -> "${entry.id}_${entry.title}" },
                                    ) { entry ->
                                        OpdsEntryRow(
                                            entry = entry,
                                            downloadingTitle = downloadingTitle,
                                            onOpen = { navUrl ->
                                                loadFeed(navUrl, activeUser, activePass, pushCurrent = true)
                                            },
                                            onDownload = { index ->
                                                entry.primaryDownload?.let { download ->
                                                    viewModel.downloadOpdsEntry(
                                                        download = download,
                                                        title = entry.title,
                                                        username = activeUser,
                                                        password = activePass,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                    if (currentFeed.nextUrl != null) {
                                        item(key = "opds_next_page") {
                                            Box(
                                                modifier = Modifier.fillMaxWidth().padding(Spacing.m),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                FilledTonalButton(
                                                    onClick = {
                                                        currentFeed.nextUrl?.let { next ->
                                                            loadFeed(next, activeUser, activePass, pushCurrent = true)
                                                        }
                                                    },
                                                    enabled = !loading,
                                                    shapes = ButtonDefaults.shapes(),
                                                ) { Text("Загрузить следующую страницу") }
                                            }
                                        }
                                    }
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
private fun OpdsEntryRow(
    entry: OpdsEntry,
    downloadingTitle: String?,
    onOpen: (String) -> Unit,
    onDownload: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = 4.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.authors.isNotBlank()) {
                Text(
                    text = entry.authors,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (entry.summary.isNotBlank()) {
                Text(
                    text = entry.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val download = entry.primaryDownload
                if (download != null) {
                    val isDownloadingThis = downloadingTitle == entry.title
                    FilledTonalButton(
                        onClick = { onDownload(0) },
                        enabled = downloadingTitle == null,
                        shapes = ButtonDefaults.shapes(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = Spacing.m,
                            vertical = Spacing.xs,
                        ),
                    ) {
                        if (isDownloadingThis) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.size(Spacing.xs))
                        Text(
                            text = when {
                                isDownloadingThis -> "Загрузка…"
                                download.format != null -> "Скачать ${download.format}"
                                else -> "Скачать"
                            },
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (entry.navigationUrl != null) {
                    val nav = entry.navigationUrl
                    TextButton(
                        onClick = { onOpen(nav) },
                        enabled = downloadingTitle == null,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Открыть", style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
