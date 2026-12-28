package com.bubblereader.worker

data class BatchImportResult(
    val importedComicIds: List<Long>,
    val failedTitles: List<String>,
    /** Existing comics whose folder path was refreshed from a re-imported folder tree. */
    val updatedFolderPaths: Int = 0,
)
