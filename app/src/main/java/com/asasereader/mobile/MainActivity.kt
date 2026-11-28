package com.asasereader.mobile

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.asasereader.mobile.data.model.ReadingHistoryEntry
import com.asasereader.mobile.ui.MainViewModel
import com.asasereader.mobile.ui.screen.HomeScreen
import com.asasereader.mobile.ui.screen.ImageReaderScreen
import com.asasereader.mobile.ui.screen.SettingsScreen
import com.asasereader.mobile.ui.screen.ShelfScreen
import com.asasereader.mobile.ui.screen.VideoPlayerScreen
import com.asasereader.mobile.ui.screen.WorkDetailScreen
import com.asasereader.mobile.ui.theme.AsaseReaderTheme
import java.net.URLDecoder
import java.net.URLEncoder

private object Routes {
    const val HOME = "home"
    const val SHELF = "shelf"
    const val SETTINGS = "settings"
    const val WORK_DETAIL = "work/{workId}"
    const val READER = "reader/{workId}/{chapterId}"
    const val VIDEO = "video/{workId}/{chapterId}"

    fun workDetail(workId: String) = "work/${encode(workId)}"
    fun reader(workId: String, chapterId: String) = "reader/${encode(workId)}/${encode(chapterId)}"
    fun video(workId: String, chapterId: String) = "video/${encode(workId)}/${encode(chapterId)}"

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
    fun decode(s: String?): String = if (s == null) "" else URLDecoder.decode(s, "UTF-8")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AsaseMobileApp()
        }
    }
}

@Composable
fun AsaseMobileApp(vm: MainViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val works by vm.works.collectAsState()
    val filteredWorks by vm.filteredWorks.collectAsState()
    val filterState by vm.filterState.collectAsState()
    val tagPool by vm.tagPool.collectAsState()
    val authorPool by vm.authorPool.collectAsState()
    val history by vm.recentHistory.collectAsState()
    val stats by vm.stats.collectAsState()
    val syncState by vm.syncState.collectAsState()
    val localShelfState by vm.localShelfState.collectAsState()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.SHELF, Routes.SETTINGS)

    AsaseReaderTheme(themeMode = settings.themeMode) {
        Scaffold(
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar {
                        val tabs = listOf(
                            Triple(Routes.HOME, "首页", Icons.Outlined.Home),
                            Triple(Routes.SHELF, "书架", Icons.Outlined.CollectionsBookmark),
                            Triple(Routes.SETTINGS, "设置", Icons.Outlined.Settings)
                        )
                        tabs.forEach { (route, label, icon) ->
                            NavigationBarItem(
                                selected = currentRoute == route,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            history = history,
                            hasWorks = works.isNotEmpty(),
                            onContinueReading = { entry ->
                                if (entry.isVideo) {
                                    navController.navigate(Routes.video(entry.workId, entry.chapterId))
                                } else {
                                    navController.navigate(Routes.reader(entry.workId, entry.chapterId))
                                }
                            },
                            onOpenWork = { wid ->
                                navController.navigate(Routes.workDetail(wid))
                            },
                            onGoShelf = {
                                navController.navigate(Routes.SHELF) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onGoSettings = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onClearHistory = { vm.clearReadingHistory() }
                        )
                    }

                    composable(Routes.SHELF) {
                        ShelfScreen(
                            works = filteredWorks,
                            filterState = filterState,
                            tagPool = tagPool,
                            authorPool = authorPool,
                            shelfSource = settings.shelfSource,
                            localShelfError = if (localShelfState.isError) localShelfState.statusMessage else null,
                            onQueryChange = vm::updateSearchQuery,
                            onToggleTag = vm::toggleTag,
                            onToggleAuthor = vm::toggleAuthor,
                            onTagModeChange = vm::setTagMode,
                            onSortModeChange = vm::setSortMode,
                            onClearFilters = vm::clearFilters,
                            onRefreshShelf = vm::refreshShelf,
                            onOpenWork = { wid -> navController.navigate(Routes.workDetail(wid)) }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settings = settings,
                            initialPassword = vm.getStoredPassword(),
                            stats = stats,
                            syncState = syncState,
                            localShelfState = localShelfState,
                            onThemeChange = vm::setThemeMode,
                            onReaderStyleChange = vm::setReaderStyle,
                            onShelfSourceChange = vm::setShelfSource,
                            onLocalShelfPathChange = vm::setLocalShelfPath,
                            onRefreshShelf = vm::refreshShelf,
                            onTestConnection = vm::testWebDavConnection,
                            onRestore = vm::restoreFromCloud,
                            onCancelRestore = vm::cancelRestore,
                            onClearOldBackups = vm::clearOldBackups
                        )
                    }

                    composable(
                        route = Routes.WORK_DETAIL,
                        arguments = listOf(navArgument("workId") { type = NavType.StringType })
                    ) { backStack ->
                        val workId = Routes.decode(backStack.arguments?.getString("workId"))
                        val work = vm.shelfRepo.getWork(workId)
                        val chapters = vm.shelfRepo.getChaptersForWork(workId)
                        val progressMap = history
                            .filter { it.workId == workId }
                            .associateBy { it.chapterId }

                        WorkDetailScreen(
                            work = work,
                            chapters = chapters,
                            progressMap = progressMap,
                            onBack = { navController.popBackStack() },
                            onOpenChapter = { ch ->
                                if (ch.isVideo) {
                                    navController.navigate(Routes.video(workId, ch.id))
                                } else {
                                    navController.navigate(Routes.reader(workId, ch.id))
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.READER,
                        arguments = listOf(
                            navArgument("workId") { type = NavType.StringType },
                            navArgument("chapterId") { type = NavType.StringType }
                        )
                    ) { backStack ->
                        val workId = Routes.decode(backStack.arguments?.getString("workId"))
                        val chapterId = Routes.decode(backStack.arguments?.getString("chapterId"))
                        val work = vm.shelfRepo.getWork(workId)
                        val chapters = vm.shelfRepo.getChaptersForWork(workId)
                        val chapterIdx = chapters.indexOfFirst { it.id == chapterId }
                        val chapter = chapters.getOrNull(chapterIdx) ?: vm.shelfRepo.getChapter(chapterId)
                        val images = vm.shelfRepo.getChapterImages(chapterId)
                        val saved = vm.historyStore.getChapterProgress(workId, chapterId)

                        val openSibling: (Int) -> Unit = { targetIdx ->
                            val target = chapters.getOrNull(targetIdx)
                            if (target != null) {
                                val nextRoute = if (target.isVideo) {
                                    Routes.video(workId, target.id)
                                } else {
                                    Routes.reader(workId, target.id)
                                }
                                navController.navigate(nextRoute) {
                                    popUpTo(Routes.reader(workId, chapterId)) { inclusive = true }
                                }
                            }
                        }

                        ImageReaderScreen(
                            workName = work?.name ?: "",
                            chapter = chapter,
                            images = images,
                            initialPage = saved?.pageIndex ?: 0,
                            readerStyle = settings.readerStyle,
                            hasPrevChapter = chapterIdx > 0,
                            hasNextChapter = chapterIdx in 0 until chapters.lastIndex,
                            onReaderStyleChange = vm::setReaderStyle,
                            onPrevChapter = { openSibling(chapterIdx - 1) },
                            onNextChapter = { openSibling(chapterIdx + 1) },
                            onSaveProgress = { pageIdx, total ->
                                vm.recordReadingProgress(
                                    ReadingHistoryEntry(
                                        workId = workId,
                                        chapterId = chapterId,
                                        workName = work?.name ?: "",
                                        chapterTitle = chapter?.title ?: chapterId,
                                        coverPath = (work?.coverFile ?: chapter?.coverFile)?.absolutePath,
                                        pageIndex = pageIdx,
                                        totalPages = total,
                                        isVideo = false
                                    )
                                )
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.VIDEO,
                        arguments = listOf(
                            navArgument("workId") { type = NavType.StringType },
                            navArgument("chapterId") { type = NavType.StringType }
                        )
                    ) { backStack ->
                        val workId = Routes.decode(backStack.arguments?.getString("workId"))
                        val chapterId = Routes.decode(backStack.arguments?.getString("chapterId"))
                        val work = vm.shelfRepo.getWork(workId)
                        val chapter = vm.shelfRepo.getChapter(chapterId)
                        val videoMedia = vm.shelfRepo.getChapterVideo(chapterId)
                        val saved = vm.historyStore.getChapterProgress(workId, chapterId)

                        VideoPlayerScreen(
                            workName = work?.name ?: "",
                            chapter = chapter,
                            videoMedia = videoMedia,
                            initialPositionMs = saved?.videoPositionMs ?: 0L,
                            onSaveProgress = { posMs ->
                                vm.recordReadingProgress(
                                    ReadingHistoryEntry(
                                        workId = workId,
                                        chapterId = chapterId,
                                        workName = work?.name ?: "",
                                        chapterTitle = chapter?.title ?: chapterId,
                                        coverPath = (work?.coverFile ?: chapter?.coverFile)?.absolutePath,
                                        isVideo = true,
                                        videoPositionMs = posMs
                                    )
                                )
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
