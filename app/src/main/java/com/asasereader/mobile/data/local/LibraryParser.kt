package com.asasereader.mobile.data.local

import com.asasereader.mobile.data.model.ChapterDto
import com.asasereader.mobile.data.model.LibraryJson
import com.asasereader.mobile.data.model.WorkDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 解析桌面端 library.json（主支持 v2，同时兼容只读解析 v1 内嵌结构）。
 */
object LibraryParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(rawText: String): LibraryJson {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return LibraryJson()

        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull()
        if (root !is JsonObject) return LibraryJson()

        val chaptersElem = root["chapters"]
        if (chaptersElem is JsonArray) {
            return runCatching { json.decodeFromString<LibraryJson>(trimmed) }
                .getOrDefault(LibraryJson())
        }

        // v1 兼容：chapters 内嵌在 works[].chapters[]
        val rawWorks = (root["works"] as? JsonArray) ?: return LibraryJson()
        val chapters = mutableListOf<ChapterDto>()
        val works = mutableListOf<WorkDto>()

        for (wElem in rawWorks) {
            val wObj = wElem as? JsonObject ?: continue
            val cids = mutableListOf<String>()
            val rawChs = wObj["chapters"] as? JsonArray
            if (rawChs != null) {
                for (cElem in rawChs) {
                    val cObj = cElem as? JsonObject ?: continue
                    val opusId = cObj["opus_id"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
                    val cid = if (opusId != null) "opus_$opusId" else "v1_${chapters.size}"
                    val rel = cObj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    chapters += ChapterDto(
                        id = cid,
                        source = if (opusId != null) "opus" else "local",
                        opusId = opusId,
                        title = cObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        dir = rel.ifEmpty { "chapters/$cid" },
                        cover = cObj["cover"]?.jsonPrimitive?.contentOrNull,
                        note = cObj["note"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    )
                    cids += cid
                }
            }
            works += WorkDto(
                id = wObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty().ifEmpty { "w_${works.size}" },
                name = wObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty().ifEmpty { "未命名作品" },
                author = wObj["author"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                cover = wObj["cover"]?.jsonPrimitive?.contentOrNull,
                chapters = cids,
                createdAt = wObj["created_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                updatedAt = wObj["updated_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                lastReadAt = wObj["last_read_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                tags = (wObj["tags"] as? JsonArray)
                    ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null } }
                    ?.distinct()
                    ?: emptyList()
            )
        }
        return LibraryJson(version = 2, chapters = chapters, works = works)
    }
}
