package com.asasereader.mobile.data.local

import com.asasereader.mobile.data.model.ChapterDto
import com.asasereader.mobile.data.model.ChapterItem
import com.asasereader.mobile.data.model.ChapterMetaDto
import com.asasereader.mobile.data.model.LibraryJson
import com.asasereader.mobile.data.model.ReaderImage
import com.asasereader.mobile.data.model.ShelfSource
import com.asasereader.mobile.data.model.ShelfStats
import com.asasereader.mobile.data.model.VideoMedia
import com.asasereader.mobile.data.model.WorkDto
import com.asasereader.mobile.data.model.WorkItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File

data class ShelfReloadResult(
    val ok: Boolean,
    val workCount: Int = 0,
    val chapterCount: Int = 0,
    val error: String? = null
)

/**
 * 本地书架只读仓库：加载 library.json 与章节 meta.json，解析封面/图片/视频文件。
 */
class ShelfRepository(private val filesRoot: File) {

    val internalShelfDir: File
        get() = File(filesRoot, "shelf")

    private var currentSource: ShelfSource = ShelfSource.APP_WEBDAV
    private var customLocalDir: File? = null

    val shelfDir: File
        get() = if (currentSource == ShelfSource.LOCAL_FOLDER) {
            customLocalDir ?: internalShelfDir
        } else {
            internalShelfDir
        }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private var currentLib: LibraryJson = LibraryJson()
    private val chapterMap = mutableMapOf<String, ChapterDto>()
    private val metaCache = mutableMapOf<String, ChapterMetaDto>()

    private val _works = MutableStateFlow<List<WorkItem>>(emptyList())
    val works: StateFlow<List<WorkItem>> = _works.asStateFlow()

    private val _stats = MutableStateFlow(ShelfStats())
    val stats: StateFlow<ShelfStats> = _stats.asStateFlow()

    suspend fun setSourceAndReload(source: ShelfSource, localPath: String): ShelfReloadResult {
        currentSource = source
        customLocalDir = localPath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }
        return reload()
    }

    suspend fun reload(): ShelfReloadResult = withContext(Dispatchers.IO) {
        metaCache.clear()
        chapterMap.clear()

        if (currentSource == ShelfSource.LOCAL_FOLDER) {
            val dir = customLocalDir
            if (dir == null) {
                currentLib = LibraryJson()
                _works.value = emptyList()
                _stats.value = ShelfStats()
                return@withContext ShelfReloadResult(ok = false, error = "未选择本地书库目录")
            }
            if (!dir.isDirectory) {
                currentLib = LibraryJson()
                _works.value = emptyList()
                _stats.value = ShelfStats()
                return@withContext ShelfReloadResult(
                    ok = false,
                    error = "本地书库目录不存在或无权限访问：${dir.absolutePath}"
                )
            }
            val libFile = File(dir, "library.json")
            if (!libFile.isFile) {
                currentLib = LibraryJson()
                _works.value = emptyList()
                _stats.value = ShelfStats()
                return@withContext ShelfReloadResult(
                    ok = false,
                    error = "所选目录中未找到 library.json，请选择与 PC 端 shelf_dir 一致的根目录"
                )
            }
        }

        val activeDir = shelfDir
        val libFile = File(activeDir, "library.json")
        if (!libFile.isFile) {
            currentLib = LibraryJson()
            _works.value = emptyList()
            _stats.value = ShelfStats(
                workCount = 0,
                chapterCount = 0,
                totalBytes = dirSize(internalShelfDir),
                backupFolders = listBackupFolders()
            )
            return@withContext ShelfReloadResult(ok = true, workCount = 0, chapterCount = 0)
        }

        val parsed = runCatching { LibraryParser.parse(libFile.readText(Charsets.UTF_8)) }
            .getOrElse { err ->
                currentLib = LibraryJson()
                _works.value = emptyList()
                _stats.value = ShelfStats()
                return@withContext ShelfReloadResult(
                    ok = false,
                    error = "读取 library.json 失败：${err.message ?: "文件不可读"}"
                )
            }
        currentLib = parsed
        for (c in parsed.chapters) {
            if (c.id.isNotEmpty()) {
                chapterMap[c.id] = c
            }
        }

        val items = parsed.works.map { w -> toWorkItem(w) }
        _works.value = items
        _stats.value = ShelfStats(
            workCount = items.size,
            chapterCount = parsed.chapters.size,
            totalBytes = if (currentSource == ShelfSource.APP_WEBDAV) dirSize(internalShelfDir) else 0L,
            backupFolders = if (currentSource == ShelfSource.APP_WEBDAV) listBackupFolders() else emptyList()
        )
        ShelfReloadResult(ok = true, workCount = items.size, chapterCount = parsed.chapters.size)
    }

    fun getWork(workId: String): WorkItem? = _works.value.firstOrNull { it.id == workId }

    fun getChaptersForWork(workId: String): List<ChapterItem> {
        val work = currentLib.works.firstOrNull { it.id == workId } ?: return emptyList()
        return work.chapters.mapNotNull { cid ->
            val ch = chapterMap[cid] ?: return@mapNotNull null
            val meta = readMeta(ch.dir)
            val validImages = meta?.images?.count { !it.file.isNullOrBlank() && it.error.isNullOrBlank() } ?: 0
            val isVideo = ch.source == "video" || meta?.source == "video"
            ChapterItem(
                id = ch.id,
                source = ch.source,
                opusId = ch.opusId,
                title = ch.title.ifBlank { meta?.title.orEmpty().ifBlank { ch.id } },
                author = ch.author.ifBlank { meta?.author?.name.orEmpty() },
                dirRel = ch.dir,
                coverFile = chapterCoverFile(ch, meta),
                note = ch.note,
                addedAt = ch.addedAt,
                imageCount = validImages,
                isVideo = isVideo
            )
        }
    }

    fun getChapter(chapterId: String): ChapterItem? {
        val ch = chapterMap[chapterId] ?: return null
        val meta = readMeta(ch.dir)
        val validImages = meta?.images?.count { !it.file.isNullOrBlank() && it.error.isNullOrBlank() } ?: 0
        val isVideo = ch.source == "video" || meta?.source == "video"
        return ChapterItem(
            id = ch.id,
            source = ch.source,
            opusId = ch.opusId,
            title = ch.title.ifBlank { meta?.title.orEmpty().ifBlank { ch.id } },
            author = ch.author.ifBlank { meta?.author?.name.orEmpty() },
            dirRel = ch.dir,
            coverFile = chapterCoverFile(ch, meta),
            note = ch.note,
            addedAt = ch.addedAt,
            imageCount = validImages,
            isVideo = isVideo
        )
    }

    fun getChapterImages(chapterId: String): List<ReaderImage> {
        val ch = chapterMap[chapterId] ?: return emptyList()
        val chDir = resolveSafe(shelfDir, ch.dir) ?: return emptyList()
        val meta = readMeta(ch.dir) ?: return emptyList()
        val out = mutableListOf<ReaderImage>()
        for (img in meta.images) {
            val rel = img.file ?: continue
            if (!img.error.isNullOrBlank()) continue
            val f = resolveSafe(chDir, rel) ?: continue
            if (f.isFile) {
                out += ReaderImage(
                    file = f,
                    relPath = rel,
                    index = out.size + 1,
                    width = img.width,
                    height = img.height
                )
            }
        }
        return out
    }

    fun getChapterVideo(chapterId: String): VideoMedia? {
        val ch = chapterMap[chapterId] ?: return null
        val meta = readMeta(ch.dir)
        if (ch.source != "video" && meta?.source != "video") return null
        val v = meta?.video ?: return null
        if (v.file.isBlank()) return null
        val chDir = resolveSafe(shelfDir, ch.dir) ?: return null
        val file = resolveSafe(chDir, v.file) ?: return null
        return VideoMedia(
            file = file,
            format = file.extension.lowercase(),
            size = v.size
        )
    }

    suspend fun clearBackupFolders(): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (dir in listBackupFolders()) {
            if (dir.deleteRecursively()) count++
        }
        _stats.value = _stats.value.copy(backupFolders = listBackupFolders())
        count
    }

    fun listBackupFolders(): List<File> {
        val list = filesRoot.listFiles() ?: return emptyList()
        return list.filter { it.isDirectory && it.name.startsWith("shelf_backup_") }
            .sortedByDescending { it.name }
    }

    private fun toWorkItem(w: WorkDto): WorkItem {
        return WorkItem(
            id = w.id,
            name = w.name.ifBlank { "未命名作品" },
            author = w.author,
            coverFile = workCoverFile(w),
            chapterIds = w.chapters,
            tags = w.tags,
            createdAt = w.createdAt,
            updatedAt = w.updatedAt,
            lastReadAt = w.lastReadAt
        )
    }

    private fun workCoverFile(work: WorkDto): File? {
        work.cover?.takeIf { it.isNotBlank() }?.let { rel ->
            resolveSafe(shelfDir, rel)?.takeIf { it.isFile }?.let { return it }
        }
        for (cid in work.chapters) {
            val ch = chapterMap[cid] ?: continue
            val meta = readMeta(ch.dir)
            chapterCoverFile(ch, meta)?.let { return it }
        }
        return null
    }

    private fun chapterCoverFile(ch: ChapterDto, meta: ChapterMetaDto?): File? {
        ch.cover?.takeIf { it.isNotBlank() }?.let { rel ->
            resolveSafe(shelfDir, rel)?.takeIf { it.isFile }?.let { return it }
        }
        val chDir = resolveSafe(shelfDir, ch.dir) ?: return null
        if (meta != null) {
            val metaCoverRel = when (val c = meta.cover) {
                is JsonPrimitive -> c.contentOrNull
                is JsonObject -> (c["file"] as? JsonPrimitive)?.contentOrNull
                else -> null
            }
            if (!metaCoverRel.isNullOrBlank()) {
                resolveSafe(chDir, metaCoverRel)?.takeIf { it.isFile }?.let { return it }
            }
            val firstImg = meta.images.firstOrNull { !it.file.isNullOrBlank() && it.error.isNullOrBlank() }?.file
            if (!firstImg.isNullOrBlank()) {
                resolveSafe(chDir, firstImg)?.takeIf { it.isFile }?.let { return it }
            }
        }
        return null
    }

    private fun readMeta(dirRel: String): ChapterMetaDto? {
        if (dirRel.isBlank()) return null
        metaCache[dirRel]?.let { return it }
        val chDir = resolveSafe(shelfDir, dirRel) ?: return null
        val metaFile = File(chDir, "meta.json")
        if (!metaFile.isFile) return null
        val parsed = runCatching {
            json.decodeFromString<ChapterMetaDto>(metaFile.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        metaCache[dirRel] = parsed
        return parsed
    }

    private fun resolveSafe(base: File, rel: String): File? {
        return runCatching {
            val baseCanon = base.canonicalFile
            val target = File(baseCanon, rel).canonicalFile
            if (target == baseCanon || target.path.startsWith(baseCanon.path + File.separator)) {
                target
            } else {
                null
            }
        }.getOrNull()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }
}
