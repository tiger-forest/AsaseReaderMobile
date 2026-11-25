package com.asasereader.mobile.data.remote

import com.asasereader.mobile.data.model.LatestManifestDto
import com.asasereader.mobile.data.model.RestorePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class WebDavException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class WebDavConnectionResult(
    val dirUrl: String,
    val latest: LatestManifestDto?
)

data class RestoreProgress(
    val phase: String,
    val doneBytes: Long,
    val totalBytes: Long,
    val detail: String
)

data class RestoreResult(
    val filename: String,
    val createdAt: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val backupDir: File?
)

/**
 * 与桌面端 webdav.py 完全对齐的 WebDAV 单向拉取客户端：
 * - 固定子目录 AsaseReader/
 * - Depth: 1 PROPFIND + MKCOL
 * - 读取 latest.json 并流式下载 asase_backup_*.zip
 * - Zip Slip 安全校验解压 + 原子/旁移替换本地书架目录
 */
class WebDavClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(600, TimeUnit.SECONDS)
        .writeTimeout(600, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    companion object {
        const val BACKUP_SUBDIR = "AsaseReader"
        const val LATEST_MANIFEST = "latest.json"
        const val BACKUP_PREFIX = "asase_backup_"
        const val BACKUP_SUFFIX = ".zip"
        private const val BUFFER_SIZE = 256 * 1024

        fun normalizeDirUrl(rawUrl: String): String {
            val u = rawUrl.trim()
            if (u.isEmpty()) throw WebDavException("请先填写 WebDAV 地址")
            val parsed = u.toHttpUrlOrNull()
                ?: throw WebDavException("WebDAV 地址格式无效，需以 http:// 或 https:// 开头")
            if (parsed.scheme != "http" && parsed.scheme != "https") {
                throw WebDavException("WebDAV 地址格式无效，需以 http:// 或 https:// 开头")
            }
            var clean = u.trimEnd('/')
            if (!clean.endsWith("/$BACKUP_SUBDIR")) {
                clean = "$clean/$BACKUP_SUBDIR"
            }
            return "$clean/"
        }

        fun isSafeBackupName(name: String): Boolean {
            if (name.isBlank() || "/" in name || "\\" in name || ".." in name) return false
            return name.startsWith(BACKUP_PREFIX) && name.endsWith(BACKUP_SUFFIX)
        }
    }

    suspend fun testConnection(
        rawUrl: String,
        username: String,
        password: String
    ): WebDavConnectionResult = withContext(Dispatchers.IO) {
        val dirUrl = normalizeDirUrl(rawUrl)
        val auth = makeAuthHeader(username, password)
        ensureDir(dirUrl, auth)
        val latest = readLatestManifest(dirUrl, auth)
        WebDavConnectionResult(dirUrl = dirUrl, latest = latest)
    }

    suspend fun downloadAndRestore(
        rawUrl: String,
        username: String,
        password: String,
        targetShelfDir: File,
        tmpDir: File,
        policy: RestorePolicy,
        onProgress: (RestoreProgress) -> Unit = {}
    ): RestoreResult = withContext(Dispatchers.IO) {
        val dirUrl = normalizeDirUrl(rawUrl)
        val auth = makeAuthHeader(username, password)
        ensureDir(dirUrl, auth)

        val latest = readLatestManifest(dirUrl, auth)
            ?: throw WebDavException("云端暂无备份（未找到 latest.json）")
        val filename = latest.filename

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        tmpDir.mkdirs()
        val localZip = File(tmpDir, "restore_$stamp.zip")
        val parentDir = targetShelfDir.parentFile ?: tmpDir
        val stageDir = File(parentDir, ".asase_restore_stage_$stamp")

        try {
            val req = Request.Builder()
                .url(dirUrl + filename)
                .header("Authorization", auth)
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                checkAuthOrThrow(resp.code, "下载备份")
                val body = resp.body ?: throw WebDavException("下载备份失败：响应体为空")
                val total = resp.header("Content-Length")?.toLongOrNull() ?: latest.size
                var done = 0L
                val buf = ByteArray(BUFFER_SIZE)
                body.byteStream().use { input ->
                    FileOutputStream(localZip).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            done += n
                            onProgress(RestoreProgress("downloading", done, total, filename))
                        }
                    }
                }
            }

            currentCoroutineContext().ensureActive()
            onProgress(RestoreProgress("extracting", 0L, 1L, filename))
            stageDir.mkdirs()
            val fileCount = safeExtractZip(localZip, stageDir)

            var backupDir: File? = null
            var trashDir: File? = null

            if (targetShelfDir.exists()) {
                val hasContent = targetShelfDir.list()?.isNotEmpty() == true
                if (hasContent && policy == RestorePolicy.BACKUP_BEFORE_PULL) {
                    var cand = File(parentDir, "shelf_backup_$stamp")
                    var idx = 1
                    while (cand.exists()) {
                        cand = File(parentDir, "shelf_backup_${stamp}_$idx")
                        idx++
                    }
                    if (!targetShelfDir.renameTo(cand)) {
                        throw WebDavException("无法备份当前书架目录")
                    }
                    backupDir = cand
                } else {
                    val old = File(parentDir, ".shelf_old_$stamp")
                    if (!targetShelfDir.renameTo(old)) {
                        if (!targetShelfDir.deleteRecursively()) {
                            throw WebDavException("无法清理旧书架目录")
                        }
                    } else {
                        trashDir = old
                    }
                }
            }

            if (!stageDir.renameTo(targetShelfDir)) {
                if (backupDir != null && backupDir.exists() && !targetShelfDir.exists()) {
                    backupDir.renameTo(targetShelfDir)
                } else if (trashDir != null && trashDir.exists() && !targetShelfDir.exists()) {
                    trashDir.renameTo(targetShelfDir)
                }
                throw WebDavException("恢复目录替换失败")
            }

            trashDir?.deleteRecursively()

            RestoreResult(
                filename = filename,
                createdAt = latest.createdAt,
                sizeBytes = latest.size,
                fileCount = fileCount,
                backupDir = backupDir
            )
        } finally {
            localZip.delete()
            if (stageDir.exists()) {
                stageDir.deleteRecursively()
            }
        }
    }

    private fun makeAuthHeader(username: String, password: String): String {
        val u = username.trim()
        if (u.isEmpty() || password.isEmpty()) {
            throw WebDavException("请填写 WebDAV 用户名和密码")
        }
        return Credentials.basic(u, password, Charsets.UTF_8)
    }

    private fun checkAuthOrThrow(code: Int, action: String) {
        when (code) {
            401, 403 -> throw WebDavException("WebDAV 认证失败，请检查用户名或密码")
            507 -> throw WebDavException("WebDAV 网盘空间不足")
            in 400..599 -> throw WebDavException("${action}失败：HTTP $code")
        }
    }

    private fun ensureDir(dirUrl: String, auth: String) {
        val propReq = Request.Builder()
            .url(dirUrl)
            .header("Authorization", auth)
            .header("Depth", "1")
            .method("PROPFIND", ByteArray(0).toRequestBody(null))
            .build()

        val propCode = try {
            httpClient.newCall(propReq).execute().use { it.code }
        } catch (e: IOException) {
            throw WebDavException("连接 WebDAV 失败：${e.message}", e)
        }

        if (propCode == 200 || propCode == 207) return
        if (propCode == 404) {
            val mkReq = Request.Builder()
                .url(dirUrl)
                .header("Authorization", auth)
                .method("MKCOL", ByteArray(0).toRequestBody(null))
                .build()
            val mkCode = try {
                httpClient.newCall(mkReq).execute().use { it.code }
            } catch (e: IOException) {
                throw WebDavException("创建备份目录失败：${e.message}", e)
            }
            if (mkCode in listOf(200, 201, 204, 405)) return
            checkAuthOrThrow(mkCode, "创建备份目录")
        }
        checkAuthOrThrow(propCode, "检查备份目录")
    }

    private fun readLatestManifest(dirUrl: String, auth: String): LatestManifestDto? {
        val req = Request.Builder()
            .url(dirUrl + LATEST_MANIFEST)
            .header("Authorization", auth)
            .get()
            .build()

        val (code, bodyStr) = try {
            httpClient.newCall(req).execute().use { resp ->
                resp.code to (resp.body?.string().orEmpty())
            }
        } catch (e: IOException) {
            throw WebDavException("读取备份清单失败：${e.message}", e)
        }

        if (code == 404) return null
        checkAuthOrThrow(code, "读取备份清单")

        val manifest = runCatching { json.decodeFromString<LatestManifestDto>(bodyStr) }
            .getOrElse { throw WebDavException("云端备份清单（latest.json）格式损坏", it) }
        if (!isSafeBackupName(manifest.filename)) {
            throw WebDavException("云端备份清单（latest.json）内容无效")
        }
        return manifest
    }

    private suspend fun safeExtractZip(zipFile: File, stageDir: File): Int {
        val stageCanon = stageDir.canonicalFile
        val stagePrefix = stageCanon.path + File.separator
        var count = 0
        val buf = ByteArray(BUFFER_SIZE)

        try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val entry = zis.nextEntry ?: break
                    val target = File(stageCanon, entry.name).canonicalFile
                    if (target != stageCanon && !target.path.startsWith(stagePrefix)) {
                        throw WebDavException("备份包内含非法路径：${entry.name}")
                    }
                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        FileOutputStream(target).use { out ->
                            while (true) {
                                val n = zis.read(buf)
                                if (n <= 0) break
                                out.write(buf, 0, n)
                            }
                        }
                        count++
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: WebDavException) {
            throw e
        } catch (e: Exception) {
            throw WebDavException("下载的备份包已损坏，无法解压：${e.message}", e)
        }
        return count
    }
}
