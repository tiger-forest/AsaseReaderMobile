package com.asasereader.mobile.ui.screen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.asasereader.mobile.data.model.FacetCount
import com.asasereader.mobile.data.model.ShelfFilterState
import com.asasereader.mobile.data.model.ShelfSortMode
import com.asasereader.mobile.data.model.ShelfSource
import com.asasereader.mobile.data.model.TagFilterMode
import com.asasereader.mobile.data.model.WorkItem
import com.asasereader.mobile.ui.components.CoverImage

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShelfScreen(
    works: List<WorkItem>,
    filterState: ShelfFilterState,
    tagPool: List<FacetCount>,
    authorPool: List<FacetCount>,
    shelfSource: ShelfSource,
    localShelfError: String?,
    onQueryChange: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleAuthor: (String) -> Unit,
    onTagModeChange: (TagFilterMode) -> Unit,
    onSortModeChange: (ShelfSortMode) -> Unit,
    onClearFilters: () -> Unit,
    onRefreshShelf: () -> Unit,
    onOpenWork: (String) -> Unit
) {
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 顶部搜索 + 筛选 + 排序栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = filterState.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = "搜索作品、作者、标签",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filterState.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "清除")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                val activeFilterCount = filterState.selectedTags.size + filterState.selectedAuthors.size
                IconButton(onClick = { showFilterSheet = true }) {
                    BadgedBox(
                        badge = {
                            if (activeFilterCount > 0) {
                                Badge { Text(activeFilterCount.toString()) }
                            }
                        }
                    ) {
                        Icon(Icons.Outlined.FilterList, contentDescription = "筛选")
                    }
                }

                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "排序")
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        ShelfSortMode.entries.forEach { mode ->
                            val label = when (mode) {
                                ShelfSortMode.RECENT -> "最近更新 / 阅读"
                                ShelfSortMode.TITLE -> "按名称"
                                ShelfSortMode.AUTHOR -> "按作者"
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = label,
                                        fontWeight = if (filterState.sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                        color = if (filterState.sortMode == mode) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    onSortModeChange(mode)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                if (shelfSource == ShelfSource.LOCAL_FOLDER) {
                    IconButton(onClick = onRefreshShelf) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新本地书库")
                    }
                }
            }

            // 已选筛选条件 Chip 栏
            if (filterState.selectedTags.isNotEmpty() || filterState.selectedAuthors.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (filterState.selectedTags.size >= 2) {
                        Text(
                            text = if (filterState.tagMode == TagFilterMode.ALL) "全部标签:" else "任一标签:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    filterState.selectedTags.forEach { tag ->
                        InputChip(
                            selected = true,
                            onClick = { onToggleTag(tag) },
                            label = { Text("#$tag") },
                            trailingIcon = {
                                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                    filterState.selectedAuthors.forEach { author ->
                        InputChip(
                            selected = true,
                            onClick = { onToggleAuthor(author) },
                            label = { Text(author) },
                            trailingIcon = {
                                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                    TextButton(onClick = onClearFilters) {
                        Text("重置")
                    }
                }
            }

            if (works.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (filterState.hasFilter) "没有匹配的作品" else "书架暂无作品",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (filterState.hasFilter) {
                            TextButton(onClick = onClearFilters) {
                                Text("清除筛选条件")
                            }
                        } else {
                            val hint = when {
                                shelfSource == ShelfSource.LOCAL_FOLDER && !localShelfError.isNullOrBlank() -> localShelfError
                                shelfSource == ShelfSource.LOCAL_FOLDER -> "请前往「设置」选择包含 library.json 的本地书库目录"
                                else -> "请前往「设置」从云端恢复书库"
                            }
                            Text(
                                text = hint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(works, key = { it.id }) { work ->
                        WorkGridCard(
                            work = work,
                            onClick = { onOpenWork(work.id) }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "分类筛选",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onClearFilters) {
                        Text("全部重置")
                    }
                }

                // 标签匹配模式（与桌面端 any / all 完全一致）
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("标签", style = MaterialTheme.typography.titleMedium)
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier.widthIn(min = 184.dp)
                    ) {
                        SegmentedButton(
                            selected = filterState.tagMode == TagFilterMode.ANY,
                            onClick = { onTagModeChange(TagFilterMode.ANY) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            icon = {}
                        ) {
                            Text("含任一", maxLines = 1, softWrap = false)
                        }
                        SegmentedButton(
                            selected = filterState.tagMode == TagFilterMode.ALL,
                            onClick = { onTagModeChange(TagFilterMode.ALL) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            icon = {}
                        ) {
                            Text("需全部", maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (tagPool.isEmpty()) {
                    Text(
                        "暂无标签",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tagPool.forEach { facet ->
                            FilterChip(
                                selected = facet.value in filterState.selectedTags,
                                onClick = { onToggleTag(facet.value) },
                                label = { Text("${facet.value} (${facet.count})") }
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text("作者", style = MaterialTheme.typography.titleMedium)
                if (authorPool.isEmpty()) {
                    Text(
                        "暂无作者信息",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        authorPool.forEach { facet ->
                            FilterChip(
                                selected = facet.value in filterState.selectedAuthors,
                                onClick = { onToggleAuthor(facet.value) },
                                label = { Text("${facet.value} (${facet.count})") }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun WorkGridCard(
    work: WorkItem,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            CoverImage(
                coverFile = work.coverFile,
                contentDescription = work.name,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
            )
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = work.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = buildString {
                    if (work.author.isNotBlank()) append(work.author).append(" · ")
                    append("${work.chapterIds.size} 章")
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
