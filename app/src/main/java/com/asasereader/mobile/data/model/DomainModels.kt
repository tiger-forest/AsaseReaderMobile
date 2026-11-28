package com.asasereader.mobile.data.model

import kotlinx.serialization.Serializable
import java.io.File

data class WorkItem(
    val id: String,
    val name: String,
    val author: String,
    val coverFile: File?,
    val chapterIds: List<String>,
    val tags: List<String>,
    val createdAt: String,
    val updatedAt: String,
    val lastReadAt: String
)

data class ChapterItem(
    val id: String,
    val source: String,
    val opusId: String?,
    val title: String,
    val author: String,
    val dirRel: String,
    val coverFile: File?,
    val note: String,
    val addedAt: String,
    val imageCount: Int,
    val isVideo: Boolean
)

data class ReaderImage(
    val file: File,
    val relPath: String,
    val index: Int,
    val width: Int?,
    val height: Int?
) {
    val isLongImage: Boolean
        get() = width != null && height != null && width > 0 && height.toFloat() / width.toFloat() > 1.8f
}

data class VideoMedia(
    val file: File,
    val format: String,
    val size: Long?
)

enum class TagFilterMode {
    ANY, ALL
}

enum class ShelfSortMode {
    RECENT, TITLE, AUTHOR
}

data class ShelfFilterState(
    val query: String = "",
    val selectedTags: Set<String> = emptySet(),
    val selectedAuthors: Set<String> = emptySet(),
    val tagMode: TagFilterMode = TagFilterMode.ANY,
    val sortMode: ShelfSortMode = ShelfSortMode.RECENT
) {
    val hasFilter: Boolean
        get() = query.isNotBlank() || selectedTags.isNotEmpty() || selectedAuthors.isNotEmpty()
}

data class FacetCount(
    val value: String,
    val count: Int
)

data class ShelfStats(
    val workCount: Int = 0,
    val chapterCount: Int = 0,
    val totalBytes: Long = 0L,
    val backupFolders: List<File> = emptyList()
)

@Serializable
data class ReadingHistoryEntry(
    val workId: String,
    val chapterId: String,
    val workName: String,
    val chapterTitle: String,
    val coverPath: String? = null,
    val pageIndex: Int = 0,
    val totalPages: Int = 0,
    val isVideo: Boolean = false,
    val videoPositionMs: Long = 0L,
    val lastReadAtMs: Long = System.currentTimeMillis()
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class ReaderStyle {
    STANDARD, PIXIV
}

enum class RestorePolicy {
    CLEAR_AND_PULL,
    BACKUP_BEFORE_PULL
}

enum class ShelfSource {
    APP_WEBDAV,
    LOCAL_FOLDER
}
