package io.github.numanpaf885.zeroframe.vault

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    onOpen: (index: Int) -> Unit,
    onCamera: () -> Unit,
    onImport: () -> Unit,
    vm: VaultViewModel = hiltViewModel(),
) {
    SecureWindow()
    val unlocked by vm.unlocked.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var confirmDelete by remember { mutableStateOf(false) }
    var destroyStep by remember { mutableStateOf(0) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.events.collect { e ->
            val text = when (e) {
                VaultEvent.Unavailable -> R.string.vault_unavailable
                VaultEvent.Destroyed -> R.string.vault_destroyed
                VaultEvent.Saved -> R.string.camera_saved
                VaultEvent.CaptureFailed -> R.string.camera_failed
            }
            snackbar.showSnackbar(resources.getString(text))
        }
    }
    BackHandler(enabled = selection.isNotEmpty()) { vm.clearSelection() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selection.isNotEmpty()) {
                TopAppBar(
                    title = { Text(pluralStringResource(R.plurals.selection_count, selection.size, selection.size)) },
                    navigationIcon = { IconButton(onClick = vm::clearSelection) { Icon(Icons.Filled.Close, stringResource(R.string.action_clear_selection)) } },
                    actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) } },
                )
            } else {
                TopAppBar(
                    title = { Text(stringResource(R.string.nav_vault)) },
                    actions = {
                        if (unlocked) {
                            IconButton(onClick = vm::lock) { Icon(Icons.Filled.Lock, stringResource(R.string.vault_lock)) }
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.vault_destroy), color = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; destroyStep = 1 },
                                )
                            }
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (unlocked && selection.isEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExtendedFloatingActionButton(
                        onClick = onImport,
                        icon = { Icon(Icons.Filled.Add, null) },
                        text = { Text(stringResource(R.string.vault_import)) },
                    )
                    ExtendedFloatingActionButton(
                        onClick = onCamera,
                        icon = { Icon(painterResource(R.drawable.ic_photo_camera), null) },
                        text = { Text(stringResource(R.string.vault_camera)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (!unlocked) {
                Locked(onAuthenticated = vm::onAuthenticated)
            } else if (entries.isEmpty()) {
                Text(
                    stringResource(R.string.vault_empty),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp),
                )
            } else {
                LazyVerticalGrid(columns = GridCells.Adaptive(104.dp), contentPadding = PaddingValues(2.dp, 2.dp, 2.dp, 96.dp)) {
                    items(entries.size, key = { entries[it].id }) { index ->
                        val entry = entries[index]
                        VaultThumb(
                            vm.vault,
                            entry,
                            selected = entry.id in selection,
                            onClick = { if (selection.isNotEmpty()) vm.toggle(entry.id) else onOpen(index) },
                            onLongClick = { vm.toggle(entry.id) },
                        )
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        val count = selection.size
        ConfirmDialog(
            title = pluralStringResource(R.plurals.vault_delete_title, count, count),
            text = stringResource(R.string.vault_delete_text),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = vm::deleteSelected,
            onDismiss = { confirmDelete = false },
        )
    }
    if (destroyStep == 1) {
        ConfirmDialog(
            title = stringResource(R.string.vault_destroy_title),
            text = stringResource(R.string.vault_destroy_text, entries.size),
            confirmLabel = stringResource(R.string.action_continue),
            onConfirm = { destroyStep = 2 },
            onDismiss = { if (destroyStep == 1) destroyStep = 0 },
        )
    } else if (destroyStep == 2) {
        ConfirmDialog(
            title = stringResource(R.string.vault_destroy_confirm_title),
            text = stringResource(R.string.vault_destroy_confirm_text, entries.size),
            confirmLabel = stringResource(R.string.vault_destroy_button),
            onConfirm = vm::destroy,
            onDismiss = { destroyStep = 0 },
        )
    }
}

@Composable
private fun Locked(onAuthenticated: () -> Unit) {
    val context = LocalContext.current
    val title = stringResource(R.string.vault_auth_title)
    val subtitle = stringResource(R.string.vault_auth_subtitle)
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.padding(8.dp))
        Text(stringResource(R.string.vault_locked_text), textAlign = TextAlign.Center)
        if (VaultAuth.available(context)) {
            Button(onClick = {
                (context.findActivity() as? FragmentActivity)?.let { activity ->
                    VaultAuth.authenticate(activity, title, subtitle, onSuccess = onAuthenticated, onError = { error = it.toString() })
                }
            }) { Text(stringResource(R.string.vault_unlock)) }
        } else {
            Text(stringResource(R.string.vault_no_lock), textAlign = TextAlign.Center)
            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
                Text(stringResource(R.string.vault_open_security))
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultThumb(vault: Vault, entry: VaultEntry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, entry.id) { value = vault.thumbnail(entry) }
    val label = stringResource(if (entry.isVideo) R.string.cd_video else R.string.cd_photo, entry.name)
    Box(
        Modifier.aspectRatio(1f).padding(1.dp).background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
    ) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (entry.isVideo) Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center))
        if (selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
            Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp))
        }
    }
}
