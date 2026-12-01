package io.github.numanpaf885.zeroframe.gallery.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.media.shareMedia
import io.github.numanpaf885.zeroframe.core.ui.VideoPlayer
import io.github.numanpaf885.zeroframe.core.ui.sharedMedia
import io.github.numanpaf885.zeroframe.core.ui.ZoomableBox
import io.github.numanpaf885.zeroframe.gallery.DeleteConfirmDialog
import io.github.numanpaf885.zeroframe.gallery.DeleteEffects
import io.github.numanpaf885.zeroframe.gallery.GalleryViewModel
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Full-screen viewer: swipe between items, pinch-zoom images, play videos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(onBack: () -> Unit, onDeepDelete: () -> Unit, vm: GalleryViewModel = hiltViewModel()) {
    val items = vm.items.collectAsLazyPagingItems()
    val snackbar = remember { SnackbarHostState() }
    DeleteEffects(vm, snackbar)

    if (items.itemCount == 0) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    val pager = rememberPagerState(initialPage = vm.initialIndex.coerceIn(0, items.itemCount - 1)) { items.itemCount }
    val current: GalleryItem? = items.peek(pager.currentPage.coerceIn(0, items.itemCount - 1))
    var chrome by rememberSaveable { mutableStateOf(true) }
    val dismiss = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<GalleryItem?>(null) }
    var confirmDelete by remember { mutableStateOf<GalleryItem?>(null) }
    val context = LocalContext.current

    Scaffold(
        containerColor = Color.Black,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AnimatedVisibility(chrome && dismiss.value == 0f, enter = fadeIn(), exit = fadeOut()) {
                TopAppBar(
                    title = { Text(current?.displayName.orEmpty(), maxLines = 1) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Black.copy(alpha = 0.5f),
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
                    },
                    actions = {
                        current?.let { item ->
                            IconButton(onClick = { shareMedia(context, listOf(item.uri), listOf(item.mimeType)) }) {
                                Icon(Icons.Filled.Share, stringResource(R.string.action_share))
                            }
                            IconButton(onClick = { info = item }) { Icon(Icons.Filled.Info, stringResource(R.string.action_info)) }
                            IconButton(onClick = { confirmDelete = item }) {
                                Icon(Icons.Filled.Delete, stringResource(R.string.action_delete))
                            }
                            IconButton(onClick = { vm.prepareDeepDelete(listOf(item)); onDeepDelete() }) {
                                Icon(painterResource(R.drawable.ic_delete_forever), stringResource(R.string.action_deep_delete))
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        // Full-bleed on purpose: media draws under the translucent bar.
        // Swipe down to close, like iOS Photos: the photo follows the finger and shrinks. When zoomed
        // in, ZoomableBox consumes the drag (it pans) and this doesn't start.
        HorizontalPager(
            state = pager,
            key = items.itemKey { it.id },
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(padding)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (abs(dismiss.value) > size.height * 0.15f) onBack() else dismiss.animateTo(0f, spring(dampingRatio = 0.7f))
                            }
                        },
                        onDragCancel = { scope.launch { dismiss.animateTo(0f) } },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            scope.launch { dismiss.snapTo(dismiss.value + dy) }
                        },
                    )
                }
                .graphicsLayer {
                    val progress = (abs(dismiss.value) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    translationY = dismiss.value
                    scaleX = 1f - progress * 0.3f
                    scaleY = 1f - progress * 0.3f
                },
        ) { page ->
            val item = items[page]
            if (item == null) {
                Box(Modifier.fillMaxSize())
            } else {
                ViewerPage(item, isCurrent = page == pager.currentPage, onTap = { chrome = !chrome })
            }
        }
    }

    info?.let { InfoSheet(it, onDismiss = { info = null }) }
    confirmDelete?.let { item ->
        DeleteConfirmDialog(count = 1, onConfirm = { vm.delete(listOf(item)) }, onDismiss = { confirmDelete = null })
    }
}

@Composable
private fun ViewerPage(item: GalleryItem, isCurrent: Boolean, onTap: () -> Unit) {
    if (!item.isVideo) {
        ZoomableBox(Modifier.fillMaxSize(), onTap = onTap) {
            AsyncImage(
                item.uri,
                contentDescription = item.displayName,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().sharedMedia(item.id),
            )
        }
        return
    }
    var playing by remember(item.id) { mutableStateOf(false) }
    if (playing && isCurrent) {
        VideoPlayer(item.uri, Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AsyncImage(item.uri, contentDescription = item.displayName, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            FilledTonalIconButton(onClick = { playing = true }, modifier = Modifier.size(72.dp)) {
                Icon(Icons.Filled.PlayArrow, stringResource(R.string.action_play), Modifier.size(40.dp))
            }
        }
    }
}
