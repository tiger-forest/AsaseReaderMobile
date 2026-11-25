package com.asasereader.mobile.data.local

import com.asasereader.mobile.data.model.FacetCount
import com.asasereader.mobile.data.model.ShelfFilterState
import com.asasereader.mobile.data.model.ShelfSortMode
import com.asasereader.mobile.data.model.TagFilterMode
import com.asasereader.mobile.data.model.WorkItem

/**
 * 与桌面端 gui.html (awFiltered / awTagPool / awAuthorPool) 一致的筛选与统计逻辑。
 */
object ShelfFilter {

    fun filterWorks(works: List<WorkItem>, state: ShelfFilterState): List<WorkItem> {
        var out = works
        val q = state.query.trim().lowercase()
        if (q.isNotEmpty()) {
            out = out.filter { w ->
                w.name.lowercase().contains(q) ||
                    w.author.lowercase().contains(q) ||
                    w.tags.any { it.lowercase().contains(q) }
            }
        }
        if (state.selectedTags.isNotEmpty()) {
            out = out.filter { w ->
                val tagSet = w.tags
                when (state.tagMode) {
                    TagFilterMode.ALL -> state.selectedTags.all { it in tagSet }
                    TagFilterMode.ANY -> state.selectedTags.any { it in tagSet }
                }
            }
        }
        if (state.selectedAuthors.isNotEmpty()) {
            out = out.filter { w ->
                w.author.trim() in state.selectedAuthors
            }
        }
        return when (state.sortMode) {
            ShelfSortMode.RECENT -> out.sortedByDescending {
                maxOf(it.updatedAt, it.lastReadAt)
            }
            ShelfSortMode.TITLE -> out.sortedBy { it.name.lowercase() }
            ShelfSortMode.AUTHOR -> out.sortedWith(
                compareBy<WorkItem> { it.author.lowercase() }.thenBy { it.name.lowercase() }
            )
        }
    }

    fun tagPool(works: List<WorkItem>): List<FacetCount> {
        val counts = linkedMapOf<String, Int>()
        for (w in works) {
            for (tag in w.tags) {
                val t = tag.trim()
                if (t.isNotEmpty()) {
                    counts[t] = (counts[t] ?: 0) + 1
                }
            }
        }
        return counts.entries
            .map { FacetCount(it.key, it.value) }
            .sortedWith(compareByDescending<FacetCount> { it.count }.thenBy { it.value })
    }

    fun authorPool(works: List<WorkItem>): List<FacetCount> {
        val counts = linkedMapOf<String, Int>()
        for (w in works) {
            val a = w.author.trim()
            if (a.isNotEmpty()) {
                counts[a] = (counts[a] ?: 0) + 1
            }
        }
        return counts.entries
            .map { FacetCount(it.key, it.value) }
            .sortedWith(compareByDescending<FacetCount> { it.count }.thenBy { it.value })
    }
}
