package com.asasereader.mobile.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class LatestManifestDto(
    val filename: String = "",
    @SerialName("created_at") val createdAt: String = "",
    val size: Long = 0L,
    val files: Int = 0
)

@Serializable
data class ChapterDto(
    val id: String = "",
    val source: String = "opus",
    @SerialName("opus_id") val opusId: String? = null,
    val title: String = "",
    val author: String = "",
    val dir: String = "",
    val cover: String? = null,
    val note: String = "",
    @SerialName("added_at") val addedAt: String = ""
)

@Serializable
data class WorkDto(
    val id: String = "",
    val name: String = "未命名作品",
    val author: String = "",
    val cover: String? = null,
    val chapters: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    @SerialName("last_read_at") val lastReadAt: String = "",
    val tags: List<String> = emptyList()
)

@Serializable
data class LibraryJson(
    val version: Int = 2,
    val chapters: List<ChapterDto> = emptyList(),
    val works: List<WorkDto> = emptyList()
)

@Serializable
data class MetaAuthorDto(
    val mid: JsonElement? = null,
    val name: String = ""
)

@Serializable
data class MetaImageDto(
    val index: Int = 0,
    val file: String? = null,
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val size: Long? = null,
    val error: String? = null
)

@Serializable
data class MetaVideoDto(
    val file: String = "",
    val size: Long? = null,
    @SerialName("orig_path") val origPath: String? = null
)

@Serializable
data class ChapterMetaDto(
    val source: String = "opus",
    @SerialName("opus_id") val opusId: String? = null,
    val title: String = "",
    val author: MetaAuthorDto? = null,
    val cover: JsonElement? = null,
    val images: List<MetaImageDto> = emptyList(),
    val video: MetaVideoDto? = null
)
