package com.yourgallery.app.ui

import android.app.Activity
import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.LayoutInflater
import android.widget.Toast
import com.yourgallery.app.R
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import com.yourgallery.app.DeviceMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InteractiveViewerPager(
    mediaList: List<DeviceMedia>,
    initialIndex: Int,
    imageLoader: ImageLoader,
    onClose: () -> Unit,
    onShare: (DeviceMedia) -> Unit,
    onFavorite: (DeviceMedia) -> Unit,
    onEdit: (DeviceMedia) -> Unit,
    onInfo: (DeviceMedia) -> Unit,
    onDelete: (DeviceMedia) -> Unit,
    onRestore: ((DeviceMedia) -> Unit)? = null,
    onLock: ((DeviceMedia) -> Unit)? = null,
    onSetWallpaper: ((DeviceMedia) -> Unit)? = null
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, (mediaList.size - 1).coerceAtLeast(0))) {
        mediaList.size
    }
    val currentItem = mediaList.getOrNull(pagerState.currentPage)
    var showChrome by remember { mutableStateOf(true) }
    var isImageZoomedIn by remember { mutableStateOf(false) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pagerState.currentPage) {
        isImageZoomedIn = false
        dismissProgress = 0f
    }

    BackHandler { 
        onClose()
    }

    val backdropAlpha = (1f - dismissProgress * 0.75f).coerceIn(0.2f, 1f)
    val effectiveChromeVisible = showChrome && dismissProgress < 0.05f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha))
    ) {
        // Native HorizontalPager for fluid 120Hz swiping with gap & adjacent preload
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isImageZoomedIn,
            pageSpacing = 16.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = mediaList[page]
            Box(Modifier.fillMaxSize()) {
                if (item.isVideo) {
                    val isActivePage = pagerState.currentPage == page
                    VideoPlayerItem(
                        uri = item.uri,
                        isActivePage = isActivePage,
                        showChrome = effectiveChromeVisible,
                        hasFilmstrip = mediaList.size > 1,
                        onSingleTap = { showChrome = !showChrome }
                    )
                } else {
                    ZoomableImageItem(
                        item = item,
                        imageLoader = imageLoader,
                        onSingleTap = { showChrome = !showChrome },
                        onZoomChanged = { isZoomed -> isImageZoomedIn = isZoomed },
                        onDismissProgress = { progress -> dismissProgress = progress },
                        onDismissRequest = onClose,
                        onSwipeUpDetails = { currentItem?.let { onInfo(it) } }
                    )
                }
            }
        }

        // Minimal iOS/Samsung Top Header with Gradient Scrim & Position Indicator
        AnimatedVisibility(
            visible = effectiveChromeVisible,
            enter = slideInVertically(initialOffsetY = { -it / 2 }, animationSpec = tween(200)) + fadeIn(tween(200)),
            exit = slideOutVertically(targetOffsetY = { -it / 2 }, animationSpec = tween(160)) + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.75f),
                                Color.Black.copy(alpha = 0.4f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                currentItem?.let { item ->
                    val dateStr = remember(item.dateTakenMs) {
                        java.text.SimpleDateFormat("MMM d, yyyy", java.util.Locale.getDefault()).format(java.util.Date(item.dateTakenMs))
                    }
                    val timeStr = remember(item.dateTakenMs) {
                        java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(item.dateTakenMs))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(
                            text = dateStr,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = "$timeStr  •  ${pagerState.currentPage + 1} / ${mediaList.size}",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    currentItem?.let { item ->
                        if (!item.isVideo && onSetWallpaper != null) {
                            IconButton(onClick = { onSetWallpaper(item) }) {
                                Icon(Icons.Filled.Wallpaper, contentDescription = "Wallpaper", tint = Color.White)
                            }
                        }
                    }
                    IconButton(onClick = { currentItem?.let { onInfo(it) } }) {
                        Icon(Icons.Filled.Info, contentDescription = "Info", tint = Color.White)
                    }
                }
            }
        }

        // Bottom Bar with Interactive Thumbnail Filmstrip Scrubber + Actions
        AnimatedVisibility(
            visible = effectiveChromeVisible,
            enter = slideInVertically(initialOffsetY = { it / 2 }, animationSpec = tween(200)) + fadeIn(tween(200)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(160)) + fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val stripCoroutineScope = rememberCoroutineScope()
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.55f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .navigationBarsPadding()
            ) {
                if (mediaList.size > 1) {
                    ViewerThumbnailStrip(
                        mediaList = mediaList,
                        currentPage = pagerState.currentPage,
                        imageLoader = imageLoader,
                        onSelectPage = { targetPage ->
                            stripCoroutineScope.launch {
                                pagerState.animateScrollToPage(targetPage)
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    currentItem?.let { item ->
                        if (item.trashedAt > 0L) {
                            ViewerActionButton(
                                icon = Icons.Filled.Restore,
                                label = "Restore",
                                onClick = { onRestore?.invoke(item) }
                            )
                            ViewerActionButton(
                                icon = Icons.Filled.Info,
                                label = "Details",
                                onClick = { onInfo(item) }
                            )
                            ViewerActionButton(
                                icon = Icons.Filled.DeleteForever,
                                label = "Delete",
                                tint = Color(0xFFFF5252),
                                onClick = { onDelete(item) }
                            )
                        } else {
                            ViewerActionButton(
                                icon = Icons.Filled.Share,
                                label = "Share",
                                onClick = { onShare(item) }
                            )
                            ViewerActionButton(
                                icon = if (item.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                label = "Favorite",
                                tint = if (item.isFavorite) Color(0xFFFF4081) else Color.White,
                                onClick = { onFavorite(item) }
                            )
                            if (!item.isVideo) {
                                ViewerActionButton(
                                    icon = Icons.Filled.Edit,
                                    label = "Edit",
                                    onClick = { onEdit(item) }
                                )
                            }
                            ViewerActionButton(
                                icon = Icons.Filled.Lock,
                                label = "Lock",
                                onClick = { onLock?.invoke(item) }
                            )
                            ViewerActionButton(
                                icon = Icons.Filled.Delete,
                                label = "Trash",
                                tint = Color(0xFFFF5252),
                                onClick = { onDelete(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ViewerThumbnailStrip(
    mediaList: List<DeviceMedia>,
    currentPage: Int,
    imageLoader: ImageLoader,
    onSelectPage: (Int) -> Unit
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage.coerceAtLeast(0))
    var hasInitialized by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .height(56.dp)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.08f to Color.Black,
                        0.92f to Color.Black,
                        1.0f to Color.Transparent
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        val sidePadding = (maxWidth - 44.dp) / 2f

        LaunchedEffect(currentPage) {
            if (currentPage in mediaList.indices) {
                if (!hasInitialized) {
                    listState.scrollToItem(index = currentPage, scrollOffset = 0)
                    hasInitialized = true
                } else {
                    listState.animateScrollToItem(index = currentPage, scrollOffset = 0)
                }
            }
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = sidePadding),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                count = mediaList.size,
                key = { idx -> mediaList[idx].id },
                contentType = { "thumb" }
            ) { idx ->
                val thumbItem = mediaList[idx]
                val isActive = idx == currentPage
                val cornerRadius = if (isActive) 8.dp else 5.dp

                Box(
                    modifier = Modifier
                        .width(if (isActive) 44.dp else 32.dp)
                        .height(if (isActive) 52.dp else 42.dp)
                        .graphicsLayer { alpha = if (isActive) 1f else 0.58f }
                        .clip(RoundedCornerShape(cornerRadius))
                        .then(
                            if (isActive) {
                                Modifier.border(2.dp, Color.White, RoundedCornerShape(cornerRadius))
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectPage(idx) }
                ) {
                    AsyncImage(
                        model = coil.request.ImageRequest.Builder(LocalContext.current)
                            .data(thumbItem.uri)
                            .size(120, 120)
                            .precision(coil.size.Precision.INEXACT)
                            .crossfade(false)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = thumbItem.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (thumbItem.isVideo) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(16.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ViewerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ZoomableImageItem(
    item: DeviceMedia, 
    imageLoader: ImageLoader, 
    onSingleTap: () -> Unit = {},
    onZoomChanged: (Boolean) -> Unit = {},
    onDismissProgress: (Float) -> Unit = {},
    onDismissRequest: () -> Unit = {},
    onSwipeUpDetails: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    val scaleAnim = remember(item.id) { Animatable(1f) }
    val offsetXAnim = remember(item.id) { Animatable(0f) }
    val offsetYAnim = remember(item.id) { Animatable(0f) }
    val dismissYAnim = remember(item.id) { Animatable(0f) }

    val isZoomed = scaleAnim.value > 1.05f

    // Notify parent pager whether page swiping should be disabled (when zoomed in)
    LaunchedEffect(isZoomed) {
        onZoomChanged(isZoomed)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(containerSize) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pointerCount = event.changes.size
                        val currentScale = scaleAnim.value

                        if (currentScale > 1.05f) {
                            // Zoomed in: calculate zoom & pan with STRICT boundary clamping
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (currentScale * zoom).coerceIn(1f, 5f)

                            val maxOffsetX = max(0f, (containerSize.width * (newScale - 1f)) / 2f)
                            val maxOffsetY = max(0f, (containerSize.height * (newScale - 1f)) / 2f)

                            val targetX = if (newScale <= 1.02f) 0f else (offsetXAnim.value + pan.x).coerceIn(-maxOffsetX, maxOffsetX)
                            val targetY = if (newScale <= 1.02f) 0f else (offsetYAnim.value + pan.y).coerceIn(-maxOffsetY, maxOffsetY)

                            coroutineScope.launch {
                                scaleAnim.snapTo(newScale)
                                offsetXAnim.snapTo(targetX)
                                offsetYAnim.snapTo(targetY)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (pointerCount >= 2) {
                            // At 1x scale: 2 fingers touch = Pinch to Zoom in!
                            val zoom = event.calculateZoom()
                            if (zoom > 1.01f) {
                                val newScale = (currentScale * zoom).coerceIn(1f, 5f)
                                coroutineScope.launch {
                                    scaleAnim.snapTo(newScale)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }

                        // Check if all pointers released to smoothly snap back if needed
                        val allPointersUp = event.changes.all { !it.pressed }
                        if (allPointersUp) {
                            val activeScale = scaleAnim.value
                            if (activeScale < 1.05f) {
                                coroutineScope.launch {
                                    launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                }
                            } else {
                                val maxOffsetX = max(0f, (containerSize.width * (activeScale - 1f)) / 2f)
                                val maxOffsetY = max(0f, (containerSize.height * (activeScale - 1f)) / 2f)
                                val clampedX = offsetXAnim.value.coerceIn(-maxOffsetX, maxOffsetX)
                                val clampedY = offsetYAnim.value.coerceIn(-maxOffsetY, maxOffsetY)
                                if (clampedX != offsetXAnim.value || clampedY != offsetYAnim.value) {
                                    coroutineScope.launch {
                                        launch { offsetXAnim.animateTo(clampedX, spring(stiffness = Spring.StiffnessMediumLow)) }
                                        launch { offsetYAnim.animateTo(clampedY, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            .pointerInput(containerSize) {
                detectVerticalDragGestures(
                    onDragStart = {},
                    onDragEnd = {
                        val currentDismissY = dismissYAnim.value
                        if (currentDismissY > 160f) {
                            onDismissRequest()
                        } else if (currentDismissY < -100f) {
                            onSwipeUpDetails()
                            coroutineScope.launch {
                                dismissYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        } else {
                            coroutineScope.launch {
                                dismissYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            dismissYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        // Only allow vertical swipe-to-dismiss/details when NOT zoomed in
                        if (scaleAnim.value <= 1.05f) {
                            change.consume()
                            coroutineScope.launch {
                                dismissYAnim.snapTo(dismissYAnim.value + dragAmount)
                            }
                        }
                    }
                )
            }
            .pointerInput(containerSize) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        coroutineScope.launch {
                            if (scaleAnim.value > 1.1f) {
                                launch { scaleAnim.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                            } else {
                                val targetScale = 2.5f
                                val maxOffsetX = max(0f, (containerSize.width * (targetScale - 1f)) / 2f)
                                val maxOffsetY = max(0f, (containerSize.height * (targetScale - 1f)) / 2f)
                                val centerX = containerSize.width / 2f
                                val centerY = containerSize.height / 2f
                                val targetX = ((centerX - tapOffset.x) * 1.5f).coerceIn(-maxOffsetX, maxOffsetX)
                                val targetY = ((centerY - tapOffset.y) * 1.5f).coerceIn(-maxOffsetY, maxOffsetY)
                                launch { scaleAnim.animateTo(targetScale, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetXAnim.animateTo(targetX, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { offsetYAnim.animateTo(targetY, spring(stiffness = Spring.StiffnessMediumLow)) }
                            }
                        }
                    },
                    onTap = { onSingleTap() }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val dismissY = dismissYAnim.value
        val dismissProgress = if (dismissY > 0f) (dismissY / 450f).coerceIn(0f, 1f) else 0f
        LaunchedEffect(dismissProgress) {
            onDismissProgress(dismissProgress)
        }
        val dismissScale = if (dismissY > 0f) (1f - (dismissY / 1800f)).coerceIn(0.84f, 1f) else 1f
        val dismissAlpha = if (dismissY > 0f) (1f - (dismissY / 700f)).coerceIn(0.5f, 1f) else 1f

        AsyncImage(
            model = item.uri,
            imageLoader = imageLoader,
            contentDescription = item.displayName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scaleAnim.value * dismissScale,
                    scaleY = scaleAnim.value * dismissScale,
                    translationX = offsetXAnim.value,
                    translationY = offsetYAnim.value + dismissY,
                    alpha = dismissAlpha
                )
        )
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoPlayerItem(
    uri: android.net.Uri,
    isActivePage: Boolean,
    showChrome: Boolean,
    hasFilmstrip: Boolean = false,
    onSingleTap: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (!isActivePage) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = uri,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
        return
    }

    var playbackError by remember(uri) { mutableStateOf<String?>(null) }
    val exoPlayer = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = true
            prepare()
        }
    }

    var isPlaying by remember(uri) { mutableStateOf(true) }
    var currentPosition by remember(uri) { mutableLongStateOf(0L) }
    var duration by remember(uri) { mutableLongStateOf(0L) }
    var isUserScrubbing by remember(uri) { mutableStateOf(false) }
    var isMuted by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(exoPlayer) {
        while (true) {
            isPlaying = exoPlayer.isPlaying
            if (!isUserScrubbing) {
                currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            duration = exoPlayer.duration.coerceAtLeast(0L)
            delay(250L)
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val playerListener = object : androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_READY) {
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                }
                isPlaying = exoPlayer.isPlaying
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                playbackError = error.localizedMessage ?: "Unable to play video"
            }
        }
        exoPlayer.addListener(playerListener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            exoPlayer.removeListener(playerListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.release()
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val maxVolume = remember { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15 }

    var hudType by remember { mutableStateOf<String?>(null) } // "brightness", "volume", "seek"
    var hudText by remember { mutableStateOf("") }
    var hudIcon by remember { mutableStateOf(Icons.AutoMirrored.Filled.VolumeUp) }
    var hudProgress by remember { mutableFloatStateOf(0f) }

    var containerWidth by remember { mutableIntStateOf(0) }
    var containerHeight by remember { mutableIntStateOf(0) }

    var isLeftHalf by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged {
                containerWidth = it.width
                containerHeight = it.height
            }
            .pointerInput(containerWidth, containerHeight) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        val dur = exoPlayer.duration
                        if (dur > 0) {
                            if (offset.x < containerWidth / 2) {
                                val target = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                hudType = "seek"
                                hudIcon = Icons.Filled.Replay10
                                hudText = "-10s (${formatDuration(target)})"
                            } else {
                                val target = (exoPlayer.currentPosition + 10000L).coerceAtMost(dur)
                                exoPlayer.seekTo(target)
                                hudType = "seek"
                                hudIcon = Icons.Filled.Forward10
                                hudText = "+10s (${formatDuration(target)})"
                            }
                            coroutineScope.launch {
                                delay(800)
                                hudType = null
                            }
                        }
                    },
                    onTap = { onSingleTap() }
                )
            }
            .pointerInput(containerWidth, containerHeight) {
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isLeftHalf = offset.x < containerWidth / 2
                    },
                    onDragEnd = {
                        coroutineScope.launch {
                            delay(600)
                            hudType = null
                        }
                    },
                    onDragCancel = {
                        coroutineScope.launch {
                            delay(400)
                            hudType = null
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val dragRatio = -dragAmount / (containerHeight * 0.7f).coerceAtLeast(1f)
                        if (isLeftHalf) {
                            val activity = context as? Activity
                            val window = activity?.window
                            if (window != null) {
                                val currentBrightness = window.attributes.screenBrightness.let { if (it < 0f) 0.5f else it }
                                val newBrightness = (currentBrightness + dragRatio).coerceIn(0.02f, 1f)
                                val lp = window.attributes
                                lp.screenBrightness = newBrightness
                                window.attributes = lp
                                hudType = "brightness"
                                hudIcon = Icons.Filled.BrightnessMedium
                                hudProgress = newBrightness
                                hudText = "${(newBrightness * 100).toInt()}%"
                            }
                        } else {
                            audioManager?.let { am ->
                                val currentVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val volDelta = (dragRatio * maxVolume).toInt()
                                if (volDelta != 0) {
                                    val newVol = (currentVol + volDelta).coerceIn(0, maxVolume)
                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                                    hudType = "volume"
                                    hudIcon = if (newVol == 0) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp
                                    hudProgress = newVol.toFloat() / maxVolume.toFloat()
                                    hudText = "${((newVol.toFloat() / maxVolume) * 100).toInt()}%"
                                }
                            }
                        }
                    }
                )
            }
    ) {
        AndroidView(
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.video_player_view, null, false) as PlayerView).apply {
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (playbackError != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.8f),
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            ) {
                Text(
                    text = playbackError ?: "Unable to play video",
                    color = Color.White,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // Sleek Minimal iOS Video Scrubber Bar
        AnimatedVisibility(
            visible = showChrome && duration > 0,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (hasFilmstrip) 144.dp else 76.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color.Black.copy(alpha = 0.75f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (exoPlayer.isPlaying) {
                                exoPlayer.pause()
                                isPlaying = false
                            } else {
                                if (exoPlayer.playbackState == androidx.media3.common.Player.STATE_ENDED) {
                                    exoPlayer.seekTo(0)
                                }
                                exoPlayer.play()
                                isPlaying = true
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Text(
                        text = formatDuration(currentPosition),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    Slider(
                        value = if (duration > 0) currentPosition.toFloat() else 0f,
                        onValueChange = { newPos ->
                            isUserScrubbing = true
                            currentPosition = newPos.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(currentPosition)
                            isUserScrubbing = false
                        },
                        valueRange = 0f..(duration.toFloat().coerceAtLeast(1f)),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                    )

                    Text(
                        text = formatDuration(duration),
                        color = Color.LightGray,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    IconButton(
                        onClick = {
                            isMuted = !isMuted
                            exoPlayer.volume = if (isMuted) 0f else 1f
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Glassmorphic Gesture HUD
        AnimatedVisibility(
            visible = hudType != null,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                modifier = Modifier.padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Icon(hudIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(hudText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    if (hudType == "brightness" || hudType == "volume") {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { hudProgress },
                            modifier = Modifier.width(120.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = Color.White.copy(alpha = 0.2f),
                        )
                    }
                }
            }
        }
    }
}

fun setMediaAsWallpaper(context: Context, uri: Uri) {
    try {
        val wallpaperManager = WallpaperManager.getInstance(context)
        val intent = wallpaperManager.getCropAndSetWallpaperIntent(uri)
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val intent = Intent(Intent.ACTION_ATTACH_DATA).apply {
                setDataAndType(uri, "image/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra("mimeType", "image/*")
            }
            context.startActivity(Intent.createChooser(intent, "Set as Wallpaper"))
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot open wallpaper chooser", Toast.LENGTH_SHORT).show()
        }
    }
}

suspend fun performQuickCrop(
    context: Context,
    item: DeviceMedia,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    containerSize: IntSize
): Uri? = withContext(Dispatchers.IO) {
    try {
        val stream = context.contentResolver.openInputStream(item.uri) ?: return@withContext null
        val original = BitmapFactory.decodeStream(stream) ?: return@withContext null
        stream.close()

        val imgW = original.width.toFloat()
        val imgH = original.height.toFloat()
        val contW = containerSize.width.toFloat()
        val contH = containerSize.height.toFloat()
        if (contW <= 0f || contH <= 0f || imgW <= 0f || imgH <= 0f) return@withContext null

        val fitScale = minOf(contW / imgW, contH / imgH)
        val fittedW = imgW * fitScale
        val fittedH = imgH * fitScale
        val left0 = (contW - fittedW) / 2f
        val top0 = (contH - fittedH) / 2f

        val xMin = contW / 2f - (contW / 2f + offsetX) / scale
        val xMax = contW / 2f + (contW / 2f - offsetX) / scale
        val yMin = contH / 2f - (contH / 2f + offsetY) / scale
        val yMax = contH / 2f + (contH / 2f - offsetY) / scale

        val normX1 = ((xMin - left0) / fittedW).coerceIn(0f, 1f)
        val normX2 = ((xMax - left0) / fittedW).coerceIn(0f, 1f)
        val normY1 = ((yMin - top0) / fittedH).coerceIn(0f, 1f)
        val normY2 = ((yMax - top0) / fittedH).coerceIn(0f, 1f)

        val cropX = (normX1 * imgW).toInt().coerceIn(0, original.width - 1)
        val cropY = (normY1 * imgH).toInt().coerceIn(0, original.height - 1)
        val cropW = ((normX2 - normX1) * imgW).toInt().coerceIn(1, original.width - cropX)
        val cropH = ((normY2 - normY1) * imgH).toInt().coerceIn(1, original.height - cropY)

        val cropped = Bitmap.createBitmap(original, cropX, cropY, cropW, cropH)
        if (cropped != original) original.recycle()

        val filename = "QuickCrop_${System.currentTimeMillis()}.jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/YourGallery")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val outUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (outUri != null) {
            context.contentResolver.openOutputStream(outUri)?.use { out ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(outUri, values, null, null)
            }
        }
        cropped.recycle()
        outUri
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

suspend fun loadExifData(context: Context, uri: Uri): Map<String, String> {
    return withContext(Dispatchers.IO) {
        val map = mutableMapOf<String, String>()
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                map["Camera"] = exif.getAttribute(ExifInterface.TAG_MAKE) ?: "Unknown"
                map["Model"] = exif.getAttribute(ExifInterface.TAG_MODEL) ?: "Unknown"
                map["Aperture"] = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" } ?: "N/A"
                map["Focal Length"] = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { "${it}mm" } ?: "N/A"
                map["ISO"] = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY) ?: "N/A"
                map["Shutter"] = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { "${it}s" } ?: "N/A"
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        map
    }
}
