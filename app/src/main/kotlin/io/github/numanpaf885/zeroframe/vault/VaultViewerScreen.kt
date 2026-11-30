package io.github.numanpaf885.zeroframe.vault

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.VideoPlayer
import io.github.numanpaf885.zeroframe.core.ui.ZoomableBox

/** Decrypts into memory only: images downsampled to the screen, videos streamed through Tink. */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultViewerScreen(startIndex: Int, onBack: () -> Unit, vm: VaultViewModel = hiltViewModel()) {
    SecureWindow()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    LaunchedEffect(unlocked, entries.isEmpty()) { if (!unlocked || entries.isEmpty()) onBack() }
    if (entries.isEmpty()) return
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, entries.size - 1)) { entries.size }
    val screenPx = with(LocalDensity.current) { maxOf(LocalConfiguration.current.screenWidthDp, LocalConfiguration.current.screenHeightDp).dp.roundToPx() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(state = pager, key = { entries[it].id }, modifier = Modifier.fillMaxSize()) { page ->
            val entry = entries[page]
            if (entry.isVideo) VaultVideo(vm.vault, entry, isCurrent = page == pager.currentPage)
            else VaultImage(vm.vault, entry, screenPx)
        }
        TopAppBar(
            title = { Text(entries.getOrNull(pager.currentPage)?.name.orEmpty(), maxLines = 1) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Black.copy(alpha = 0.5f),
                titleContentColor = Color.White,
                navigationIconContentColor = Color.White,
            ),
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
        )
    }
}

@Composable
private fun VaultImage(vault: Vault, entry: VaultEntry, screenPx: Int) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, entry.id) { value = vault.decodeImage(entry, screenPx / 2) }
    ZoomableBox(Modifier.fillMaxSize()) {
        val b = bitmap
        if (b == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Image(b.asImageBitmap(), contentDescription = entry.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VaultVideo(vault: Vault, entry: VaultEntry, isCurrent: Boolean) {
    var playing by remember(entry.id) { mutableStateOf(false) }
    val uri = remember(entry.id) { Uri.parse("zeroframe-vault://${entry.id}") }
    if (playing && isCurrent) {
        VideoPlayer(
            uri,
            Modifier.fillMaxSize(),
            mediaSource = { ProgressiveMediaSource.Factory(DecryptingDataSource.Factory(vault, entry)).createMediaSource(MediaItem.fromUri(uri)) },
        )
    } else {
        val thumb by produceState<android.graphics.Bitmap?>(null, entry.id) { value = vault.thumbnail(entry) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            thumb?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            FilledTonalIconButton(onClick = { playing = true }, modifier = Modifier.size(72.dp)) {
                Icon(Icons.Filled.PlayArrow, stringResource(R.string.action_play), Modifier.size(40.dp))
            }
        }
    }
}
