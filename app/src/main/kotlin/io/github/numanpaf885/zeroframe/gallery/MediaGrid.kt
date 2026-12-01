package io.github.numanpaf885.zeroframe.gallery

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import coil3.compose.AsyncImage
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.pressable
import io.github.numanpaf885.zeroframe.core.ui.sharedMedia
import io.github.numanpaf885.zeroframe.gallery.data.Album
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem

/** Adaptive grid: more columns on tablets and unfolded foldables. */
@Composable
fun MediaGrid(
    items: LazyPagingItems<GalleryItem>,
    selected: Set<Long>,
    onOpen: (index: Int) -> Unit,
    onToggle: (GalleryItem) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(2.dp),
) {
    val selecting = selected.isNotEmpty()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(count = items.itemCount, key = items.itemKey { it.id }, contentType = { "media" }) { index ->
            val item = items[index]
            if (item == null) {
                Box(Modifier.aspectRatio(1f).padding(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
            } else {
                MediaThumbnail(
                    item = item,
                    isSelected = item.id in selected,
                    onClick = { if (selecting) onToggle(item) else onOpen(index) },
                    onLongClick = { onToggle(item) },
                )
            }
        }
    }
}

@Composable
fun MediaThumbnail(
    item: GalleryItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(if (item.isVideo) R.string.cd_video else R.string.cd_photo, item.displayName)
    // Selected photos settle back slightly, like iOS Photos.
    val inset by animateFloatAsState(if (isSelected) 0.9f else 1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "sel")
    Box(
        modifier
            .aspectRatio(1f)
            .padding(1.dp)
            .pressable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                contentDescription = label
                selected = isSelected
            },
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .sharedMedia(item.id)
                .graphicsLayer {
                    scaleX = inset
                    scaleY = inset
                }
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        if (item.isVideo) {
            Text(
                DateUtils.formatElapsedTime(item.durationMs / 1000),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
            )
            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(2.dp))
        }
        AnimatedVisibility(
            visible = isSelected,
            enter = scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
        ) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.background(Color.White, CircleShape),
            )
        }
    }
}

@Composable
fun AlbumGrid(albums: List<Album>, onOpen: (Album) -> Unit, modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(8.dp),
    ) {
        items(albums, key = { it.bucketId }, contentType = { "album" }) { album ->
            Column(
                Modifier.animateItem().padding(6.dp).pressable(onClick = { onOpen(album) }, role = Role.Button),
            ) {
                AsyncImage(
                    model = album.cover.uri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Text(album.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                Text(
                    pluralStringResource(R.plurals.album_count, album.count, album.count),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
