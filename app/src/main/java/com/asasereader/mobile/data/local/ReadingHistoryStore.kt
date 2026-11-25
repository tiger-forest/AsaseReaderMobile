package com.asasereader.mobile.data.local

import com.asasereader.mobile.data.model.ReadingHistoryEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 纯本地最近阅读与阅读进度存储（不修改桌面端 library.json）。
 */
class ReadingHistoryStore(private val filesRoot: File) {

    private val historyFile = File(filesRoot, "reading_history.json")
    private val mutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private val _entries = MutableStateFlow<List<ReadingHistoryEntry>>(emptyList())
    val entries: StateFlow<List<ReadingHistoryEntry>> = _entries.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!historyFile.isFile) {
                _entries.value = emptyList()
                return@withLock
            }
            val list = runCatching {
                json.decodeFromString<List<ReadingHistoryEntry>>(historyFile.readText(Charsets.UTF_8))
            }.getOrDefault(emptyList())
            _entries.value = list.sortedByDescending { it.lastReadAtMs }
        }
    }

    suspend fun recordProgress(entry: ReadingHistoryEntry) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = _entries.value
                .filterNot { it.workId == entry.workId && it.chapterId == entry.chapterId }
                .toMutableList()
            updated.add(0, entry.copy(lastReadAtMs = System.currentTimeMillis()))
            val trimmed = updated.take(50)
            _entries.value = trimmed
            writeLocked(trimmed)
        }
    }

    fun getChapterProgress(workId: String, chapterId: String): ReadingHistoryEntry? {
        return _entries.value.firstOrNull { it.workId == workId && it.chapterId == chapterId }
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            _entries.value = emptyList()
            if (historyFile.exists()) historyFile.delete()
        }
    }

    private fun writeLocked(list: List<ReadingHistoryEntry>) {
        historyFile.parentFile?.mkdirs()
        val tmp = File(historyFile.parentFile, "reading_history.json.tmp")
        tmp.writeText(json.encodeToString(list), Charsets.UTF_8)
        tmp.renameTo(historyFile)
    }
}
