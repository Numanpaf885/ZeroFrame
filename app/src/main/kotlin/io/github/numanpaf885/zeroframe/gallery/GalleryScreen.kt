package io.github.numanpaf885.zeroframe.gallery

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.media.shareMedia
import io.github.numanpaf885.zeroframe.core.permissions.LimitedAccessBanner
import io.github.numanpaf885.zeroframe.core.permissions.MediaAccess
import io.github.numanpaf885.zeroframe.core.permissions.MediaPermissionRequired
import io.github.numanpaf885.zeroframe.core.permissions.rememberMediaPermissionRequest
import io.github.numanpaf885.zeroframe.core.ui.LargeTitleScaffold
import io.github.numanpaf885.zeroframe.core.ui.SegmentedControl
import io.github.numanpaf885.zeroframe.gallery.data.GalleryItem

/**
 * The photo grid. Top level (no album): "Photos" and "Albums" tabs. Inside an album: just the grid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    onOpenViewer: (bucketId: Long?, index: Int, newestFirst: Boolean) -> Unit,
    onOpenAlbum: (bucketId: Long, name: String) -> Unit,
    onDeepDelete: () -> Unit,
    albumName: String? = null,
    onBack: (() -> Unit)? = null,
    pickForVault: Boolean = false,
    onImported: () -> Unit = {},
    vm: GalleryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val newestFirst by vm.newestFirst.collectAsStateWithLifecycle()
    val albums by vm.albums.collectAsStateWithLifecycle()
    val items = vm.items.collectAsLazyPagingItems()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf<List<GalleryItem>?>(null) }
    val requestPermission = rememberMediaPermissionRequest { vm.reload() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.reload() }
    BackHandler(enabled = selection.isNotEmpty()) { vm.clearSelection() }
    val importing by vm.importing.collectAsStateWithLifecycle()
    DeleteEffects(vm, snackbar, onImported = onImported)

    val title = albumName ?: stringResource(if (pickForVault) R.string.vault_pick_title else R.string.nav_gallery)
    LargeTitleScaffold(
        title = title,
        snackbarHost = { SnackbarHost(snackbar) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            }
        },
        actions = {
            if (access != MediaAccess.None) {
                TextButton(onClick = vm::toggleSort) {
                    Text(stringResource(if (newestFirst) R.string.gallery_sort_newest else R.string.gallery_sort_oldest))
                }
            }
        },
        topBarOverride = if (selection.isEmpty()) null else {
            {
                TopAppBar(
                    title = { Text(pluralStringResource(R.plurals.selection_count, selection.size, selection.size)) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        actionIconContentColor = MaterialTheme.colorScheme.primary,
                        navigationIconContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    navigationIcon = {
                        IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, stringResource(R.string.action_clear_selection)) }
                    },
                    actions = {
                        val chosen = selection.values.toList()
                        if (pickForVault) {
                            TextButton(onClick = { vm.importToVault(chosen) }) { Text(stringResource(R.string.vault_add)) }
                        } else {
                            IconButton(onClick = { shareMedia(context, chosen.map { it.uri }, chosen.map { it.mimeType }) }) {
                                Icon(Icons.Filled.Share, stringResource(R.string.action_share))
                            }
                            IconButton(onClick = { confirmDelete = chosen }) {
                                Icon(Icons.Filled.Delete, stringResource(R.string.action_delete))
                            }
                            IconButton(onClick = { vm.prepareDeepDelete(chosen); onDeepDelete() }) {
                                Icon(
                                    painterResource(R.drawable.ic_delete_forever),
                                    stringResource(R.string.action_deep_delete),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (access == MediaAccess.None) {
                MediaPermissionRequired(onRequest = requestPermission)
                return@Column
            }
            AnimatedVisibility(access == MediaAccess.Partial) { LimitedAccessBanner(onSelectMore = requestPermission) }
            if (vm.bucketId == null && !pickForVault) {
                SegmentedControl(
                    options = listOf(stringResource(R.string.gallery_tab_photos), stringResource(R.string.gallery_tab_albums)),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Crossfade(targetState = if (vm.bucketId == null) tab else 0, label = "galleryTab") { shown ->
                when {
                    shown == 1 -> AlbumGrid(albums, onOpen = { onOpenAlbum(it.bucketId, it.name) })
                    items.itemCount == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.gallery_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> MediaGrid(
                        items = items,
                        selected = selection.keys,
                        onOpen = { index ->
                            if (pickForVault) items.peek(index)?.let(vm::toggleSelection) else onOpenViewer(vm.bucketId, index, newestFirst)
                        },
                        onToggle = vm::toggleSelection,
                    )
                }
            }
        }
    }

    importing?.let { (done, total) ->
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(stringResource(R.string.vault_add)) },
            text = { Text(stringResource(R.string.vault_importing, done + 1, total)) },
        )
    }
    confirmDelete?.let { chosen ->
        DeleteConfirmDialog(count = chosen.size, onConfirm = { vm.delete(chosen) }, onDismiss = { confirmDelete = null })
    }
}

/** Launches system consent dialogs for deletes and shows the outcome as a snackbar. */
@Composable
fun DeleteEffects(vm: GalleryViewModel, snackbar: SnackbarHostState, onImported: () -> Unit = {}) {
    val resources = LocalResources.current
    val consent by vm.consent.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onConsentResult(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(consent) {
        consent?.let { launcher.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            val res = resources
            val text = when (event) {
                is GalleryEvent.Trashed -> res.getQuantityString(R.plurals.trash_done, event.count, event.count)
                is GalleryEvent.Imported -> {
                    if (event.count > 0) onImported()
                    res.getString(R.string.vault_imported, event.count, event.failed)
                }
                is GalleryEvent.Deleted -> buildString {
                    append(res.getQuantityString(R.plurals.delete_done, event.count, event.count))
                    if (event.failed > 0) append(" ").append(res.getQuantityString(R.plurals.delete_failed, event.failed, event.failed))
                }
            }
            snackbar.showSnackbar(text)
        }
    }
}
