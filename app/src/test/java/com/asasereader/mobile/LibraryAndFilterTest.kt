package com.asasereader.mobile

import com.asasereader.mobile.data.local.LibraryParser
import com.asasereader.mobile.data.local.ShelfFilter
import com.asasereader.mobile.data.local.ShelfRepository
import com.asasereader.mobile.data.model.ShelfFilterState
import com.asasereader.mobile.data.model.ShelfSortMode
import com.asasereader.mobile.data.model.TagFilterMode
import com.asasereader.mobile.data.model.WorkItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LibraryAndFilterTest {

    @get:Rule
    val tmpFolder = TemporaryFolder()

    @Test
    fun parseV2AndV1LibraryJson() {
        val v2 = """
            {
              "version": 2,
              "chapters": [
                {"id": "opus_123", "source": "opus", "opus_id": "123", "title": "Ch1", "dir": "chapters/opus_123"}
              ],
              "works": [
                {"id": "w1", "name": "Work 1", "author": "Author A", "chapters": ["opus_123"], "tags": ["日常", "短篇"]}
              ]
            }
        """.trimIndent()
        val parsedV2 = LibraryParser.parse(v2)
        assertEquals(1, parsedV2.chapters.size)
        assertEquals("opus_123", parsedV2.chapters[0].id)
        assertEquals(listOf("日常", "短篇"), parsedV2.works[0].tags)

        val v1 = """
            {
              "works": [
                {
                  "id": "w_old",
                  "name": "Old Work",
                  "chapters": [
                    {"opus_id": "999", "title": "Old Ch", "path": "Author/999_Old"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedV1 = LibraryParser.parse(v1)
        assertEquals(1, parsedV1.chapters.size)
        assertEquals("opus_999", parsedV1.chapters[0].id)
        assertEquals(listOf("opus_999"), parsedV1.works[0].chapters)
    }

    @Test
    fun shelfFilterMatchesDesktopSemantics() {
        val works = listOf(
            WorkItem("w1", "海边日记", "Alice", null, listOf("c1"), listOf("日常", "治愈"), "", "2026-01-02", ""),
            WorkItem("w2", "山间故事", "Bob", null, listOf("c2"), listOf("日常", "冒险"), "", "2026-01-03", ""),
            WorkItem("w3", "夜空星辰", "Alice", null, listOf("c3"), listOf("科幻"), "", "2026-01-01", "")
        )

        // Tag ANY
        val anyRes = ShelfFilter.filterWorks(
            works,
            ShelfFilterState(selectedTags = setOf("治愈", "科幻"), tagMode = TagFilterMode.ANY)
        )
        assertEquals(listOf("w1", "w3"), anyRes.map { it.id })

        // Tag ALL
        val allRes = ShelfFilter.filterWorks(
            works,
            ShelfFilterState(selectedTags = setOf("日常", "治愈"), tagMode = TagFilterMode.ALL)
        )
        assertEquals(listOf("w1"), allRes.map { it.id })

        // Author + Query
        val authRes = ShelfFilter.filterWorks(
            works,
            ShelfFilterState(query = "日记", selectedAuthors = setOf("Alice"))
        )
        assertEquals(listOf("w1"), authRes.map { it.id })

        // Sort by title
        val titleSorted = ShelfFilter.filterWorks(works, ShelfFilterState(sortMode = ShelfSortMode.TITLE))
        assertEquals(3, titleSorted.size)

        // Pools
        val tags = ShelfFilter.tagPool(works)
        assertEquals("日常", tags.first().value)
        assertEquals(2, tags.first().count)
        val authors = ShelfFilter.authorPool(works)
        assertEquals("Alice", authors.first().value)
        assertEquals(2, authors.first().count)
    }

    @Test
    fun shelfRepositoryResolvesCoversImagesAndVideo() = runTest {
        val root = tmpFolder.newFolder("app_files")
        val shelf = File(root, "shelf").apply { mkdirs() }
        val ch1 = File(shelf, "chapters/c1/images").apply { mkdirs() }
        File(ch1, "001.jpg").writeBytes(byteArrayOf(1, 2, 3))
        File(ch1, "002.jpg").writeBytes(byteArrayOf(4, 5, 6))
        File(shelf, "chapters/c1/meta.json").writeText(
            """
            {
              "source": "local",
              "title": "第1话",
              "cover": null,
              "images": [
                {"index": 1, "file": "images/001.jpg", "width": 800, "height": 2000},
                {"index": 2, "file": "images/bad.jpg", "error": "404"},
                {"index": 3, "file": "images/002.jpg", "width": 800, "height": 1000}
              ]
            }
            """.trimIndent()
        )

        val ch2 = File(shelf, "chapters/c2").apply { mkdirs() }
        File(ch2, "video.mp4").writeBytes(byteArrayOf(9, 8, 7))
        File(ch2, "cover.jpg").writeBytes(byteArrayOf(1, 1))
        File(ch2, "meta.json").writeText(
            """
            {
              "source": "video",
              "title": "动画",
              "cover": {"file": "cover.jpg"},
              "images": [],
              "video": {"file": "video.mp4", "size": 3}
            }
            """.trimIndent()
        )

        File(shelf, "library.json").writeText(
            """
            {
              "version": 2,
              "chapters": [
                {"id": "c1", "source": "local", "title": "第1话", "dir": "chapters/c1"},
                {"id": "c2", "source": "video", "title": "动画", "dir": "chapters/c2"}
              ],
              "works": [
                {"id": "w1", "name": "测试作品", "author": "测试者", "chapters": ["c1", "c2"], "tags": ["测试"]}
              ]
            }
            """.trimIndent()
        )

        val repo = ShelfRepository(root)
        repo.reload()

        val work = repo.getWork("w1")
        assertNotNull(work)
        // Work cover falls back to c1's first valid image
        assertEquals("001.jpg", work?.coverFile?.name)

        val imgs = repo.getChapterImages("c1")
        assertEquals(2, imgs.size)
        assertTrue(imgs[0].isLongImage)
        assertEquals("images/002.jpg", imgs[1].relPath)

        val video = repo.getChapterVideo("c2")
        assertNotNull(video)
        assertEquals("mp4", video?.format)
        assertNull(repo.getChapterVideo("c1"))
    }
}
