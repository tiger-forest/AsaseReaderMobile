package com.asasereader.mobile.ui.screen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.asasereader.mobile.data.model.ChapterItem
import com.asasereader.mobile.data.model.ReaderImage
import com.asasereader.mobile.data.model.ReaderStyle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class ReaderMode {
    SCROLL, PAGE
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun ImageReaderScreen(
    workName: String,
    chapter: ChapterItem?,
    images: List<ReaderImage>,
    initialPage: Int,
    readerStyle: ReaderStyle,
    hasPrevChapter: Boolean,
    hasNextChapter: Boolean,
    onReaderStyleChange: (ReaderStyle) -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSaveProgress: (pageIndex: Int, totalPages: Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var isLandscape by remember { mutableStateOf(false) }

    LaunchedEffect(isLandscape) {
        activity?.requestedOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val safeInitial = initialPage.coerceIn(0, (images.size - 1).coerceAtLeast(0))
    var standardMode by remember { mutableStateOf(ReaderMode.SCROLL) }
    var showChrome by remember { mutableStateOf(false) }
    var currentPage by remember(chapter?.id) { mutableIntStateOf(safeInitial) }
    // Pixiv 风格点击图片进入看图模式的页码（null 表示处于纵向滚动浏览）
    var pixivLightboxPage by remember(chapter?.id) { mutableStateOf<Int?>(null) }

    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = safeInitial)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { images.size })

    val visibleScrollIndex by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }

    LaunchedEffect(readerStyle, standardMode, visibleScrollIndex, pixivLightboxPage) {
        if (images.isEmpty()) return@LaunchedEffect
        if (readerStyle == ReaderStyle.PIXIV) {
            if (pixivLightboxPage == null) {
                currentPage = visibleScrollIndex.coerceIn(0, images.lastIndex)
            }
        } else if (standardMode == ReaderMode.SCROLL) {
            currentPage = visibleScrollIndex.coerceIn(0, images.lastIndex)
        }
    }

    LaunchedEffect(readerStyle, standardMode, pagerState.currentPage) {
        if (images.isEmpty()) return@LaunchedEffect
        if (readerStyle == ReaderStyle.STANDARD && standardMode == ReaderMode.PAGE) {
            currentPage = pagerState.currentPage.coerceIn(0, images.lastIndex)
        }
    }

    LaunchedEffect(standardMode, readerStyle) {
        if (images.isEmpty()) return@LaunchedEffect
        val target = currentPage.coerceIn(0, images.lastIndex)
        if (readerStyle == ReaderStyle.PIXIV || standardMode == ReaderMode.SCROLL) {
            listState.scrollToItem(target)
        } else {
            pagerState.scrollToPage(target)
        }
    }

    DisposableEffect(chapter?.id, images.size) {
        onDispose {
            if (images.isNotEmpty()) {
                onSaveProgress(currentPage, images.size)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111111))
    ) {
        if (images.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("该章节暂无可显示的图片", color = Color(0xFFEDE8E1))
                TextButton(onClick = onBack) {
                    Text("返回", color = Color(0xFFFF7A50))
                }
            }
        } else if (readerStyle == ReaderStyle.PIXIV) {
            // ===== Pixiv 风格：纵向滚动浏览 + 常驻小巧悬浮工具条 + 点击进看图左右滑动 =====
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(images, key = { _, img -> img.relPath }) { idx, img ->
                    val ratio = if (img.width != null && img.height != null && img.width > 0 && img.height > 0) {
                        img.width.toFloat() / img.height.toFloat()
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                currentPage = idx
                                pixivLightboxPage = idx
                            }
                    ) {
                        AsyncImage(
                            model = img.file,
                            contentDescription = "第 ${img.index} 页",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier)
                        )
                    }
                }
            }

            // 常驻小巧悬浮工具条
            if (pixivLightboxPage == null) {
                Surface(
                    color = Color(0xCC181716),
                    shape = CircleShape,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                                tint = Color(0xFFEDE8E1),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (hasPrevChapter) {
                            IconButton(
                                onClick = {
                                    onSaveProgress(currentPage, images.size)
                                    onPrevChapter()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.NavigateBefore,
                                    contentDescription = "上一章",
                                    tint = Color(0xFFEDE8E1),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = "${currentPage + 1} / ${images.size}",
                            color = Color(0xFFEDE8E1),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        if (hasNextChapter) {
                            IconButton(
                                onClick = {
                                    onSaveProgress(currentPage, images.size)
                                    onNextChapter()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.NavigateNext,
                                    contentDescription = "下一章",
                                    tint = Color(0xFFEDE8E1),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { isLandscape = !isLandscape },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ScreenRotation,
                                contentDescription = "切换横竖屏",
                                tint = if (isLandscape) Color(0xFFFF7A50) else Color(0xFFEDE8E1),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { onReaderStyleChange(ReaderStyle.STANDARD) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ViewAgenda,
                                contentDescription = "切回标准风格",
                                tint = Color(0xFFEDE8E1),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            // 单击图片打开的全屏看图模式（左右滑动切图 + 缩放）
            pixivLightboxPage?.let { startIdx ->
                PixivLightboxOverlay(
                    images = images,
                    initialIndex = startIdx,
                    isLandscape = isLandscape,
                    onToggleLandscape = { isLandscape = !isLandscape },
                    onPageChanged = { currentPage = it },
                    onClose = { lastIdx ->
                        pixivLightboxPage = null
                        currentPage = lastIdx
                        scope.launch {
                            listState.scrollToItem(lastIdx.coerceIn(0, images.lastIndex))
                        }
                    }
                )
            }
        } else {
            // ===== 标准风格：连续滚动 / 单页翻页 =====
            when (standardMode) {
                ReaderMode.SCROLL -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { showChrome = !showChrome }
                    ) {
                        itemsIndexed(images, key = { _, img -> img.relPath }) { _, img ->
                            val ratio = if (img.width != null && img.height != null && img.width > 0 && img.height > 0) {
                                img.width.toFloat() / img.height.toFloat()
                            } else {
                                null
                            }
                            AsyncImage(
                                model = img.file,
                                contentDescription = "第 ${img.index} 页",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (ratio != null) Modifier.aspectRatio(ratio) else Modifier)
                            )
                        }
                    }
                }

                ReaderMode.PAGE -> {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        ZoomablePageImage(
                            image = images[page],
                            onTap = { showChrome = !showChrome }
                        )
                    }
                }
            }

            // 标准风格顶部栏
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    color = Color(0xDD181716),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                                tint = Color(0xFFEDE8E1)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter?.title ?: workName,
                                color = Color(0xFFEDE8E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = workName,
                                color = Color(0xFF9E978E),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { isLandscape = !isLandscape }) {
                            Icon(
                                Icons.Outlined.ScreenRotation,
                                contentDescription = "切换横竖屏",
                                tint = if (isLandscape) Color(0xFFFF7A50) else Color(0xFFEDE8E1)
                            )
                        }
                        TextButton(
                            onClick = { onReaderStyleChange(ReaderStyle.PIXIV) }
                        ) {
                            Text("Pixiv", color = Color(0xFFEDE8E1), maxLines = 1, softWrap = false)
                        }
                        TextButton(
                            onClick = {
                                standardMode = if (standardMode == ReaderMode.SCROLL) ReaderMode.PAGE else ReaderMode.SCROLL
                            }
                        ) {
                            Icon(
                                imageVector = if (standardMode == ReaderMode.SCROLL) {
                                    Icons.Outlined.ViewStream
                                } else {
                                    Icons.Outlined.AutoStories
                                },
                                contentDescription = null,
                                tint = Color(0xFFFF7A50)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (standardMode == ReaderMode.SCROLL) "连续" else "单页",
                                color = Color(0xFFFF7A50),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // 标准风格底部进度与切章栏
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    color = Color(0xDD181716),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        if (images.size > 1) {
                            Slider(
                                value = currentPage.toFloat(),
                                onValueChange = { v ->
                                    val idx = v.roundToInt().coerceIn(0, images.lastIndex)
                                    currentPage = idx
                                    scope.launch {
                                        if (standardMode == ReaderMode.SCROLL) {
                                            listState.scrollToItem(idx)
                                        } else {
                                            pagerState.scrollToPage(idx)
                                        }
                                    }
                                },
                                valueRange = 0f..images.lastIndex.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFFF7A50),
                                    activeTrackColor = Color(0xFFFF7A50)
                                )
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    onSaveProgress(currentPage, images.size)
                                    onPrevChapter()
                                },
                                enabled = hasPrevChapter
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.NavigateBefore,
                                    contentDescription = null,
                                    tint = if (hasPrevChapter) Color(0xFFEDE8E1) else Color(0xFF555555)
                                )
                                Text(
                                    "上一章",
                                    color = if (hasPrevChapter) Color(0xFFEDE8E1) else Color(0xFF555555)
                                )
                            }
                            Text(
                                text = "${currentPage + 1} / ${images.size}",
                                color = Color(0xFFEDE8E1)
                            )
                            TextButton(
                                onClick = {
                                    onSaveProgress(currentPage, images.size)
                                    onNextChapter()
                                },
                                enabled = hasNextChapter
                            ) {
                                Text(
                                    "下一章",
                                    color = if (hasNextChapter) Color(0xFFEDE8E1) else Color(0xFF555555)
                                )
                                Icon(
                                    Icons.AutoMirrored.Outlined.NavigateNext,
                                    contentDescription = null,
                                    tint = if (hasNextChapter) Color(0xFFEDE8E1) else Color(0xFF555555)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixivLightboxOverlay(
    images: List<ReaderImage>,
    initialIndex: Int,
    isLandscape: Boolean,
    onToggleLandscape: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onClose: (Int) -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, images.lastIndex),
        pageCount = { images.size }
    )
    var showBar by remember { mutableStateOf(true) }

    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    BackHandler {
        onClose(pagerState.currentPage)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            ZoomablePageImage(
                image = images[page],
                onTap = { showBar = !showBar }
            )
        }

        AnimatedVisibility(
            visible = showBar,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { onClose(pagerState.currentPage) }) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "关闭看图",
                        tint = Color.White
                    )
                }
                Surface(
                    color = Color(0x66000000),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${images.size}",
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onToggleLandscape) {
                    Icon(
                        Icons.Outlined.ScreenRotation,
                        contentDescription = "切换横竖屏",
                        tint = if (isLandscape) Color(0xFFFF7A50) else Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ZoomablePageImage(
    image: ReaderImage,
    onTap: () -> Unit
) {
    var scale by remember(image.relPath) { mutableFloatStateOf(1f) }
    var offset by remember(image.relPath) { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(image.relPath) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    }
                )
            }
            .pointerInput(image.relPath) {
                // 仅在双指缩放或已放大状态才消费拖动事件；未放大时单指滑动直接透传给 HorizontalPager
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || scale > 1.01f) {
                            val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = nextScale
                            if (nextScale > 1.01f) {
                                val maxX = (boxSize.width * (nextScale - 1f)) / 2f
                                val maxY = (boxSize.height * (nextScale - 1f)) / 2f
                                val nextX = (offset.x + panChange.x).coerceIn(-maxX, maxX)
                                val nextY = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                offset = Offset(nextX, nextY)
                            } else {
                                offset = Offset.Zero
                            }
                            event.changes.forEach {
                                if (it.positionChanged()) it.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = image.file,
            contentDescription = "第 ${image.index} 页",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}
