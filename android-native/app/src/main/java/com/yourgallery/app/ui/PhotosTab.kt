package com.yourgallery.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import com.yourgallery.app.DeviceMedia
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(
    mediaList: List<DeviceMedia>,
    imageLoader: ImageLoader,
    selectedMediaIds: Set<Long>,
    gridColumns: Int,
    gridState: LazyGridState,
    onGridColumnsChange: (Int) -> Unit = {},
    onItemClick: (DeviceMedia, Int) -> Unit,
    onItemLongClick: (DeviceMedia) -> Unit,
    onDragSelect: (DeviceMedia) -> Unit = {},
    onSelectGroup: (List<DeviceMedia>) -> Unit = {},
    onDeselectGroup: (List<DeviceMedia>) -> Unit = {},
    onToggleSelectMode: (() -> Unit)? = null,
    showTimelineBar: Boolean = true
) {
    var timelineZoom by remember { mutableStateOf("All") } // Years, Months, Days, All
    val isSelectionMode = selectedMediaIds.isNotEmpty()

    // O(1) lookup maps so scrolling & drag-selection never do O(N) linear scans
    val indexById = remember(mediaList) {
        mediaList.withIndex().associate { it.value.id to it.index }
    }
    val mediaById = remember(mediaList) {
        mediaList.associateBy { it.id }
    }

    // Grouping logic based on timelineZoom
    val groupedMedia = remember(mediaList, timelineZoom) {
        mediaList.groupBy { item ->
            when (timelineZoom) {
                "Years" -> SimpleDateFormat("yyyy", Locale.getDefault()).format(Date(item.dateTakenMs))
                "Months" -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(item.dateTakenMs))
                else -> { // Days and All
                    val date = Date(item.dateTakenMs)
                    val today = Date()
                    val fmt = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
                    if (fmt.format(date) == fmt.format(today)) "Today"
                    else if (fmt.format(date) == fmt.format(Date(today.time - 86400000))) "Yesterday"
                    else SimpleDateFormat("EEE, MMM dd", Locale.getDefault()).format(date)
                }
            }
        }
    }

    var lastZoomTime by remember { mutableLongStateOf(0L) }
    var gridScale by remember { mutableFloatStateOf(1f) }
    val animatedGridScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = gridScale, 
        animationSpec = androidx.compose.animation.core.spring(stiffness = 300f, dampingRatio = 0.8f),
        label = "gridScale"
    )

    Column(Modifier.fillMaxSize()) {
        if (showTimelineBar) {
            PhotosToolbar(
                timelineZoom = timelineZoom,
                onTimelineZoomChange = { timelineZoom = it },
                itemCount = mediaList.size
            )
        }

        if (mediaList.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No photos or videos found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val viewMode = when (timelineZoom) {
                "Years" -> "Years"
                "Months" -> "Months"
                else -> "Grid"
            }
            AnimatedContent(
                targetState = viewMode,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200))) togetherWith
                    (fadeOut(tween(150)) + scaleOut(targetScale = 0.98f, animationSpec = tween(150)))
                },
                label = "TimelineZoomTransition",
                modifier = Modifier.fillMaxSize()
            ) { activeMode ->
                if (activeMode == "Years") {
                    YearsTimelineView(
                        groupedMedia = groupedMedia,
                        imageLoader = imageLoader,
                        onYearClick = { timelineZoom = "Months" }
                    )
                } else if (activeMode == "Months") {
                    MonthsTimelineView(
                        groupedMedia = groupedMedia,
                        imageLoader = imageLoader,
                        onMonthClick = { timelineZoom = "All" }
                    )
                } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(gridColumns) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.size >= 2) {
                                    val zoom = event.calculateZoom()
                                    gridScale = (gridScale * zoom).coerceIn(0.7f, 1.4f)
                                    event.changes.forEach { it.consume() }

                                    val now = System.currentTimeMillis()
                                    if (now - lastZoomTime > 200L) {
                                        if (gridScale > 1.25f && gridColumns > 1) {
                                            onGridColumnsChange(gridColumns - 1)
                                            lastZoomTime = now
                                            gridScale = 1f
                                        } else if (gridScale < 0.8f && gridColumns < 8) {
                                            onGridColumnsChange(gridColumns + 1)
                                            lastZoomTime = now
                                            gridScale = 1f
                                        }
                                    }
                                } else {
                                    // Smoothly reset scale when gesture ends
                                    gridScale = 1f
                                }
                            }
                        }
                    }
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val maxHeightPx = constraints.maxHeight.toFloat()
                    val coroutineScope = rememberCoroutineScope()
                    val haptic = LocalHapticFeedback.current
                    var isDragSelecting by remember { mutableStateOf(false) }

                    val currentSelectedIds by rememberUpdatedState(selectedMediaIds)
                    val currentMediaList by rememberUpdatedState(mediaList)

                    val gridModifier = if (isSelectionMode) {
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = animatedGridScale,
                                scaleY = animatedGridScale
                            )
                            .pointerInput(isSelectionMode) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        isDragSelecting = true
                                        val hit = findItemAtOffset(offset, gridState, mediaById)
                                        hit?.let {
                                            if (!currentSelectedIds.contains(it.id)) {
                                                onDragSelect(it)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val hit = findItemAtOffset(change.position, gridState, mediaById)
                                        hit?.let {
                                            if (!currentSelectedIds.contains(it.id)) {
                                                onDragSelect(it)
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                        val y = change.position.y
                                        if (y < 120f) {
                                            coroutineScope.launch { gridState.scrollBy(-35f) }
                                        } else if (y > maxHeightPx - 120f) {
                                            coroutineScope.launch { gridState.scrollBy(35f) }
                                        }
                                    },
                                    onDragEnd = { isDragSelecting = false },
                                    onDragCancel = { isDragSelecting = false }
                                )
                            }
                    } else {
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = animatedGridScale,
                                scaleY = animatedGridScale
                            )
                    }

                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(gridColumns),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = gridModifier
                    ) {
                        groupedMedia.forEach { (date, itemsForDate) ->
                            item(
                                span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                                contentType = "header"
                            ) {
                                val isAllGroupSelected = itemsForDate.all { selectedMediaIds.contains(it.id) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = date,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    if (isSelectionMode) {
                                        Text(
                                            text = if (isAllGroupSelected) "Deselect All" else "Select All",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clickable {
                                                    if (isAllGroupSelected) {
                                                        onDeselectGroup(itemsForDate)
                                                    } else {
                                                        onSelectGroup(itemsForDate)
                                                    }
                                                }
                                                .padding(vertical = 4.dp, horizontal = 8.dp)
                                        )
                                    }
                                }
                            }
                            itemsIndexed(
                                items = itemsForDate,
                                key = { _, item -> item.id },
                                contentType = { _, item -> if (item.isVideo) "video" else "image" }
                            ) { _, item ->
                                val globalIndex = indexById[item.id] ?: 0
                                val isSelected = selectedMediaIds.contains(item.id)
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(if (isSelected) 12.dp else 2.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .combinedClickable(
                                            onLongClick = { onItemLongClick(item) },
                                            onClick = {
                                                if (isSelectionMode) {
                                                    onItemLongClick(item)
                                                } else {
                                                    onItemClick(item, globalIndex)
                                                }
                                            }
                                        )
                                ) {
                                    AsyncImage(
                                        model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                            .data(item.uri)
                                            .size(256, 256)
                                            .precision(coil.size.Precision.INEXACT)
                                            .crossfade(false)
                                            .build(),
                                        imageLoader = imageLoader,
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (isSelected) {
                                                    Modifier.graphicsLayer(scaleX = 0.86f, scaleY = 0.86f)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                    if (isSelectionMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .background(Color.Black.copy(alpha = 0.25f), CircleShape)
                                                .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                        )
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = isSelected,
                                            enter = scaleIn(spring(stiffness = Spring.StiffnessMedium)) + fadeIn(tween(120)),
                                            exit = scaleOut(tween(100)) + fadeOut(tween(100)),
                                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Filled.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                    if (item.isFavorite && !isSelected) {
                                        Icon(
                                            Icons.Filled.Favorite,
                                            contentDescription = "Favorite",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(16.dp)
                                        )
                                    }
                                    if (item.isVideo) {
                                        Row(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.PlayArrow,
                                                contentDescription = "Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = formatDuration(item.durationMs),
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                // Premium Fast-Scroller with Persistent Thumb & Floating Date Capsule
                var isDraggingScrollbar by remember { mutableStateOf(false) }
                var dragProgress by remember { mutableFloatStateOf(0f) }

                val scrollData by remember {
                    derivedStateOf {
                        val totalItems = gridState.layoutInfo.totalItemsCount.coerceAtLeast(1)
                        val firstIndex = gridState.firstVisibleItemIndex
                        val progress = (firstIndex.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
                        val visibleItems = gridState.layoutInfo.visibleItemsInfo
                        val firstMediaKey = visibleItems.firstOrNull { it.key is Long }?.key as? Long
                        val media = if (firstMediaKey != null) {
                            mediaById[firstMediaKey]
                        } else {
                            val estimatedIndex = (progress * (mediaList.size - 1)).toInt().coerceIn(0, (mediaList.size - 1).coerceAtLeast(0))
                            mediaList.getOrNull(estimatedIndex)
                        }
                        Triple(totalItems, progress, media)
                    }
                }

                if (mediaList.isNotEmpty()) {
                    val (totalGridItems, scrollProgress, currentVisibleMedia) = scrollData
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val thumbHeightDp = 52.dp
                    val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
                    val activeProgress = if (isDraggingScrollbar) dragProgress else scrollProgress
                    val thumbYPx = (activeProgress * (maxHeightPx - thumbHeightPx)).coerceIn(0f, (maxHeightPx - thumbHeightPx).coerceAtLeast(0f))

                    val isScrollActive = gridState.isScrollInProgress || isDraggingScrollbar
                    val thumbAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (isScrollActive) 1f else 0.4f,
                        animationSpec = androidx.compose.animation.core.tween(durationMillis = 200),
                        label = "thumbAlpha"
                    )
                    val bubbleAlpha by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (isScrollActive) 1f else 0f,
                        animationSpec = androidx.compose.animation.core.tween(durationMillis = 200),
                        label = "bubbleAlpha"
                    )

                    val displayMedia = if (isDraggingScrollbar) {
                        val estIndex = (dragProgress * (mediaList.size - 1)).toInt().coerceIn(0, (mediaList.size - 1).coerceAtLeast(0))
                        mediaList.getOrNull(estIndex)
                    } else {
                        currentVisibleMedia
                    }

                    // 36dp Wide Right-Edge Touch Strip for effortless grabbing
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(36.dp)
                            .pointerInput(totalGridItems, maxHeightPx) {
                                detectTapGestures(
                                    onPress = { offset ->
                                        isDraggingScrollbar = true
                                        val progress = (offset.y / maxHeightPx).coerceIn(0f, 1f)
                                        dragProgress = progress
                                        val targetGridItem = (progress * (totalGridItems - 1)).toInt().coerceIn(0, totalGridItems - 1)
                                        coroutineScope.launch { gridState.scrollToItem(targetGridItem) }
                                        tryAwaitRelease()
                                        isDraggingScrollbar = false
                                    }
                                )
                            }
                            .pointerInput(totalGridItems, maxHeightPx) {
                                detectVerticalDragGestures(
                                    onDragStart = { offset ->
                                        isDraggingScrollbar = true
                                        val progress = (offset.y / maxHeightPx).coerceIn(0f, 1f)
                                        dragProgress = progress
                                        val targetGridItem = (progress * (totalGridItems - 1)).toInt().coerceIn(0, totalGridItems - 1)
                                        coroutineScope.launch { gridState.scrollToItem(targetGridItem) }
                                    },
                                    onDragEnd = { isDraggingScrollbar = false },
                                    onDragCancel = { isDraggingScrollbar = false },
                                    onVerticalDrag = { change, _ ->
                                        change.consume()
                                        val progress = (change.position.y / maxHeightPx).coerceIn(0f, 1f)
                                        dragProgress = progress
                                        val targetGridItem = (progress * (totalGridItems - 1)).toInt().coerceIn(0, totalGridItems - 1)
                                        coroutineScope.launch { gridState.scrollToItem(targetGridItem) }
                                    }
                                )
                            }
                    ) {
                        // Visual Thumb
                        val thumbWidth by animateDpAsState(
                            targetValue = if (isDraggingScrollbar) 7.dp else 4.dp,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "thumbWidth"
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 4.dp)
                                .offset(y = with(density) { thumbYPx.toDp() })
                                .width(thumbWidth)
                                .height(thumbHeightDp)
                                .graphicsLayer { this.alpha = thumbAlpha }
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (isDraggingScrollbar) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                )
                        )
                    }

                    // Floating Date Capsule (beside thumb)
                    if (bubbleAlpha > 0f) {
                        displayMedia?.let { media ->
                            val dateText = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(media.dateTakenMs))
                            val bubbleOffsetMargin = with(density) { 8.dp.toPx() }
                            val bubbleHeightEstimate = with(density) { 36.dp.toPx() }
                            val bubbleYPx = (thumbYPx + (thumbHeightPx - bubbleHeightEstimate) / 2f)
                                .coerceIn(bubbleOffsetMargin, (maxHeightPx - bubbleHeightEstimate - bubbleOffsetMargin).coerceAtLeast(bubbleOffsetMargin))

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 44.dp)
                                    .offset(y = with(density) { bubbleYPx.toDp() })
                                    .graphicsLayer { this.alpha = bubbleAlpha }
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.95f))
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = dateText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
            }
        }
    }
}
}

@Composable
fun PhotosToolbar(
    timelineZoom: String,
    onTimelineZoomChange: (String) -> Unit,
    itemCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Timeline Segmented Capsule
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Years", "Months", "Days", "All").forEach { label ->
                val isSelected = timelineZoom == label
                val pillBg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    animationSpec = tween(180),
                    label = "pillBg"
                )
                val pillText by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(180),
                    label = "pillText"
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .clickable { onTimelineZoomChange(label) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = pillText
                    )
                }
            }
        }

        Text(
            text = "$itemCount items",
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = durationMs / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun findItemAtOffset(
    offset: Offset,
    gridState: LazyGridState,
    mediaById: Map<Long, DeviceMedia>
): DeviceMedia? {
    val items = gridState.layoutInfo.visibleItemsInfo
    val hit = items.firstOrNull { info ->
        val x = offset.x
        val y = offset.y
        x >= info.offset.x && x <= (info.offset.x + info.size.width) &&
        y >= info.offset.y && y <= (info.offset.y + info.size.height)
    } ?: return null

    val key = hit.key
    return if (key is Long) mediaById[key] else null
}

@Composable
fun YearsTimelineView(
    groupedMedia: Map<String, List<DeviceMedia>>,
    imageLoader: ImageLoader,
    onYearClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        groupedMedia.forEach { (year, itemsForYear) ->
            item(key = "year_$year") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onYearClick(year) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(year, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("${itemsForYear.size} items", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val previewItems = itemsForYear.take(4)
                        Row(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            previewItems.forEach { item ->
                                AsyncImage(
                                    model = item.uri,
                                    imageLoader = imageLoader,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (previewItems.size < 4) {
                                repeat(4 - previewItems.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthsTimelineView(
    groupedMedia: Map<String, List<DeviceMedia>>,
    imageLoader: ImageLoader,
    onMonthClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        groupedMedia.forEach { (month, itemsForMonth) ->
            item(key = "month_$month") {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onMonthClick(month) }
                ) {
                    Box(Modifier.fillMaxSize()) {
                        itemsForMonth.firstOrNull()?.let { cover ->
                            AsyncImage(
                                model = cover.uri,
                                imageLoader = imageLoader,
                                contentDescription = month,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                        ) {
                            Text(month, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("${itemsForMonth.size} photos & videos", fontSize = 13.sp, color = Color.LightGray)
                        }
                    }
                }
            }
        }
    }
}
