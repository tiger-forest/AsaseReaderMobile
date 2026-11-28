package com.asasereader.mobile.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.asasereader.mobile.AsaseApplication
import com.asasereader.mobile.data.local.AppSettings
import com.asasereader.mobile.data.local.ShelfFilter
import com.asasereader.mobile.data.model.FacetCount
import com.asasereader.mobile.data.model.ReaderStyle
import com.asasereader.mobile.data.model.ReadingHistoryEntry
import com.asasereader.mobile.data.model.RestorePolicy
import com.asasereader.mobile.data.model.ShelfFilterState
import com.asasereader.mobile.data.model.ShelfSortMode
import com.asasereader.mobile.data.model.ShelfSource
import com.asasereader.mobile.data.model.ShelfStats
import com.asasereader.mobile.data.model.TagFilterMode
import com.asasereader.mobile.data.model.ThemeMode
import com.asasereader.mobile.data.model.WorkItem
import com.asasereader.mobile.data.remote.RestoreProgress
import com.asasereader.mobile.ui.components.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SyncUiState(
    val isTesting: Boolean = false,
    val isRestoring: Boolean = false,
    val progress: RestoreProgress? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class LocalShelfUiState(
    val isScanning: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AsaseApplication
    val shelfRepo = app.shelfRepository
    val historyStore = app.historyStore
    val settingsStore = app.settingsStore
    private val webDavClient = app.webDavClient

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val works: StateFlow<List<WorkItem>> = shelfRepo.works
    val stats: StateFlow<ShelfStats> = shelfRepo.stats

    private val _filterState = MutableStateFlow(ShelfFilterState())
    val filterState: StateFlow<ShelfFilterState> = _filterState.asStateFlow()

    val filteredWorks: StateFlow<List<WorkItem>> = combine(works, _filterState) { list, f ->
        ShelfFilter.filterWorks(list, f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tagPool: StateFlow<List<FacetCount>> = combine(works, _filterState) { list, _ ->
        ShelfFilter.tagPool(list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val authorPool: StateFlow<List<FacetCount>> = combine(works, _filterState) { list, _ ->
        ShelfFilter.authorPool(list)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<ReadingHistoryEntry>> = combine(
        historyStore.entries,
        works
    ) { entries, currentWorks ->
        if (currentWorks.isEmpty()) {
            entries
        } else {
            val workIds = currentWorks.map { it.id }.toSet()
            entries.filter { it.workId in workIds }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _localShelfState = MutableStateFlow(LocalShelfUiState())
    val localShelfState: StateFlow<LocalShelfUiState> = _localShelfState.asStateFlow()

    private var restoreJob: Job? = null

    fun getStoredPassword(): String = settingsStore.getWebDavPassword()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setReaderStyle(style: ReaderStyle) {
        viewModelScope.launch { settingsStore.setReaderStyle(style) }
    }

    fun setRestorePolicy(policy: RestorePolicy) {
        viewModelScope.launch { settingsStore.setRestorePolicy(policy) }
    }

    fun setShelfSource(source: ShelfSource) {
        viewModelScope.launch {
            settingsStore.setShelfSource(source)
            _localShelfState.value = LocalShelfUiState(isScanning = true)
            val res = shelfRepo.setSourceAndReload(source, settings.value.localShelfPath)
            _localShelfState.value = if (source == ShelfSource.LOCAL_FOLDER) {
                if (res.ok) {
                    LocalShelfUiState(
                        statusMessage = "已加载本地书库：作品 ${res.workCount} 部，章节 ${res.chapterCount} 个",
                        isError = false
                    )
                } else {
                    LocalShelfUiState(statusMessage = res.error, isError = true)
                }
            } else {
                LocalShelfUiState()
            }
        }
    }

    fun setLocalShelfPath(path: String) {
        viewModelScope.launch {
            val cleaned = path.trim()
            settingsStore.setLocalShelfPath(cleaned)
            settingsStore.setShelfSource(ShelfSource.LOCAL_FOLDER)
            _localShelfState.value = LocalShelfUiState(isScanning = true)
            val res = shelfRepo.setSourceAndReload(ShelfSource.LOCAL_FOLDER, cleaned)
            _localShelfState.value = if (res.ok) {
                LocalShelfUiState(
                    statusMessage = "已加载本地书库：作品 ${res.workCount} 部，章节 ${res.chapterCount} 个",
                    isError = false
                )
            } else {
                LocalShelfUiState(statusMessage = res.error, isError = true)
            }
        }
    }

    fun refreshShelf() {
        viewModelScope.launch {
            val cur = settings.value
            _localShelfState.value = LocalShelfUiState(isScanning = true)
            val res = shelfRepo.setSourceAndReload(cur.shelfSource, cur.localShelfPath)
            _localShelfState.value = if (res.ok) {
                LocalShelfUiState(
                    statusMessage = "已刷新书库：作品 ${res.workCount} 部，章节 ${res.chapterCount} 个",
                    isError = false
                )
            } else {
                LocalShelfUiState(statusMessage = res.error, isError = true)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _filterState.value = _filterState.value.copy(query = query)
    }

    fun toggleTag(tag: String) {
        val cur = _filterState.value.selectedTags
        val next = if (tag in cur) cur - tag else cur + tag
        _filterState.value = _filterState.value.copy(selectedTags = next)
    }

    fun toggleAuthor(author: String) {
        val cur = _filterState.value.selectedAuthors
        val next = if (author in cur) cur - author else cur + author
        _filterState.value = _filterState.value.copy(selectedAuthors = next)
    }

    fun setTagMode(mode: TagFilterMode) {
        _filterState.value = _filterState.value.copy(tagMode = mode)
    }

    fun setSortMode(mode: ShelfSortMode) {
        _filterState.value = _filterState.value.copy(sortMode = mode)
    }

    fun clearFilters() {
        _filterState.value = _filterState.value.copy(
            query = "",
            selectedTags = emptySet(),
            selectedAuthors = emptySet(),
            tagMode = TagFilterMode.ANY
        )
    }

    fun testWebDavConnection(url: String, username: String, password: String) {
        viewModelScope.launch {
            settingsStore.saveWebDavConfig(url, username, password)
            _syncState.value = SyncUiState(isTesting = true)
            runCatching {
                webDavClient.testConnection(url, username, password)
            }.onSuccess { res ->
                val latest = res.latest
                val msg = if (latest == null) {
                    "连接成功（${res.dirUrl}），云端暂无备份"
                } else {
                    "连接成功！最新备份：${latest.createdAt}（${latest.files} 个文件，${formatBytes(latest.size)}）"
                }
                _syncState.value = SyncUiState(statusMessage = msg, isError = false)
            }.onFailure { err ->
                _syncState.value = SyncUiState(
                    statusMessage = err.message ?: "连接失败",
                    isError = true
                )
            }
        }
    }

    fun restoreFromCloud(url: String, username: String, password: String, policy: RestorePolicy) {
        if (restoreJob?.isActive == true) return
        restoreJob = viewModelScope.launch {
            settingsStore.saveWebDavConfig(url, username, password)
            settingsStore.setRestorePolicy(policy)
            _syncState.value = SyncUiState(isRestoring = true)
            try {
                val tmpDir = File(app.cacheDir, "webdav_tmp")
                val res = webDavClient.downloadAndRestore(
                    rawUrl = url,
                    username = username,
                    password = password,
                    targetShelfDir = shelfRepo.internalShelfDir,
                    tmpDir = tmpDir,
                    policy = policy,
                    onProgress = { p ->
                        _syncState.value = _syncState.value.copy(progress = p)
                    }
                )
                settingsStore.setShelfSource(ShelfSource.APP_WEBDAV)
                shelfRepo.setSourceAndReload(ShelfSource.APP_WEBDAV, settings.value.localShelfPath)
                val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                val summary = "已恢复 ${res.fileCount} 个文件（云端时间 ${res.createdAt}）"
                settingsStore.recordSyncResult(nowStr, summary)
                _syncState.value = SyncUiState(
                    statusMessage = summary + if (res.backupDir != null) "，旧书架已保留备份" else "",
                    isError = false
                )
            } catch (_: CancellationException) {
                _syncState.value = SyncUiState(statusMessage = "已取消恢复", isError = false)
            } catch (err: Throwable) {
                _syncState.value = SyncUiState(
                    statusMessage = err.message ?: "恢复失败",
                    isError = true
                )
            }
        }
    }

    fun cancelRestore() {
        restoreJob?.cancel()
    }

    fun clearOldBackups() {
        viewModelScope.launch {
            val count = shelfRepo.clearBackupFolders()
            _syncState.value = SyncUiState(
                statusMessage = if (count > 0) "已清理 $count 个旧备份目录" else "没有可清理的旧备份",
                isError = false
            )
        }
    }

    fun clearReadingHistory() {
        viewModelScope.launch {
            historyStore.clearAll()
        }
    }

    fun recordReadingProgress(entry: ReadingHistoryEntry) {
        viewModelScope.launch {
            historyStore.recordProgress(entry)
        }
    }
}
