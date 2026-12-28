package com.bubblereader.worker

import android.net.Uri

data class PendingComicImport(
    val uri: Uri,
    val suggestedTitle: String,
    val format: String,
    /** Folder path relative to the picked tree (empty for individual file picks). */
    val folderPath: String = "",
)

/** A comic file discovered while scanning a picked folder tree. */
data class PickedFolderComic(
    val uri: Uri,
    val folderPath: String,
)
