package io.github.numanpaf885.zeroframe.scanner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import io.github.numanpaf885.zeroframe.core.ui.GroupedDivider
import io.github.numanpaf885.zeroframe.core.ui.GroupedRow
import io.github.numanpaf885.zeroframe.core.ui.GroupedSection
import io.github.numanpaf885.zeroframe.core.ui.LargeTitleScaffold
import android.app.Activity
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.core.ui.ConfirmDialog
import io.github.numanpaf885.zeroframe.deepdelete.DeepDeleteReportList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(vm: ScannerViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val consent by vm.consent.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmRecoverLowRes by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onConsentResult(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(consent) { consent?.let { launcher.launch(IntentSenderRequest.Builder(it).build()) } }
    LaunchedEffect(vm) {
        vm.events.collect { e ->
            val res = resources
            snackbar.showSnackbar(
                when (e) {
                    is ScanEvent.Recovered -> res.getString(R.string.scan_recovered, e.copied, e.restored, e.failed)
                    is ScanEvent.Ignored -> res.getQuantityString(R.plurals.scan_ignored, e.count, e.count)
                },
            )
        }
    }
    BackHandler(enabled = ui is ScanUi.Results || ui is ScanUi.Report) { vm.backToIdle() }

    LargeTitleScaffold(
        title = stringResource(R.string.nav_scanner),
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (ui is ScanUi.Results && selection.isNotEmpty()) {
                BottomAppBar {
                    Text(
                        pluralStringResource(R.plurals.selection_count, selection.size, selection.size),
                        modifier = Modifier.padding(horizontal = 16.dp).weight(1f),
                    )
                    TextButton(onClick = {
                        if (vm.selectedFindings().any { it.lowResolution }) confirmRecoverLowRes = true else vm.recover()
                    }) { Text(stringResource(R.string.scan_action_recover)) }
                    TextButton(onClick = vm::ignore) { Text(stringResource(R.string.scan_action_ignore)) }
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.action_deep_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(ui, contentKey = { it::class }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "scan") { state ->
            when (state) {
                ScanUi.Idle -> ScanStart(canFull = vm.canFullScan(), onScan = vm::scan)
                is ScanUi.Scanning -> Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.scan_progress, state.progress.scanned, state.progress.found))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    OutlinedButton(onClick = vm::cancel) { Text(stringResource(R.string.action_cancel)) }
                }
                is ScanUi.Results -> Results(state, selection, onToggle = vm::toggle, onToggleAll = vm::toggleAll, onRescan = vm::rescan)
                ScanUi.Working -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LinearProgressIndicator() }
                is ScanUi.Report -> DeepDeleteReportList(state.reports, onDone = vm::rescan)
            }
            }
        }
    }

    if (confirmDelete) {
        val count = selection.size
        ConfirmDialog(
            title = pluralStringResource(R.plurals.deep_delete_confirm_title, count, count),
            text = stringResource(R.string.scan_deep_delete_text),
            confirmLabel = stringResource(R.string.action_deep_delete),
            onConfirm = vm::deepDelete,
            onDismiss = { confirmDelete = false },
        )
    }
    if (confirmRecoverLowRes) {
        ConfirmDialog(
            title = stringResource(R.string.scan_low_res_title),
            text = stringResource(R.string.scan_low_res_text),
            confirmLabel = stringResource(R.string.scan_action_recover),
            onConfirm = vm::recover,
            onDismiss = { confirmRecoverLowRes = false },
        )
    }
}

@Composable
private fun ScanStart(canFull: Boolean, onScan: (Boolean) -> Unit) {
    val context = LocalContext.current
    val intro = stringResource(R.string.scan_intro) +
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "\n\n" + stringResource(R.string.scan_android_data_note) else ""
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        GroupedSection(footer = intro) {
            GroupedRow(
                title = stringResource(R.string.scan_quick),
                subtitle = stringResource(R.string.scan_quick_desc),
                chevron = true,
                onClick = { onScan(false) },
            )
            GroupedDivider()
            GroupedRow(
                title = stringResource(R.string.scan_full),
                subtitle = stringResource(R.string.scan_full_desc),
                chevron = canFull,
                titleColor = if (canFull) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = if (canFull) ({ onScan(true) }) else null,
            )
        }
        if (!canFull) {
            GroupedSection(
                footer = stringResource(if (StorageAccess.allFilesAccessApplies) R.string.scan_full_needs_all_files else R.string.scan_full_needs_storage),
            ) {
                GroupedRow(
                    title = stringResource(if (StorageAccess.allFilesAccessApplies) R.string.all_files_access_grant else R.string.permission_open_settings),
                    titleColor = MaterialTheme.colorScheme.primary,
                    chevron = true,
                    onClick = {
                        if (StorageAccess.allFilesAccessApplies) StorageAccess.openAllFilesAccessSettings(context) else StorageAccess.openAppSettings(context)
                    },
                )
            }
        }
    }
}

@Composable
private fun Results(
    state: ScanUi.Results,
    selection: Set<String>,
    onToggle: (String) -> Unit,
    onToggleAll: (List<String>) -> Unit,
    onRescan: () -> Unit,
) {
    if (state.findings.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.scan_nothing_found))
            OutlinedButton(onClick = onRescan) { Text(stringResource(R.string.scan_again)) }
        }
        return
    }
    val groups = state.findings.groupBy { it.category }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                pluralStringResource(R.plurals.scan_found_total, state.findings.size, state.findings.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp),
            )
        }
        groups.forEach { (category, items) ->
            item(key = "h_$category") {
                val keys = items.map { it.key }
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Checkbox) { onToggleAll(keys) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = keys.all { it in selection }, onCheckedChange = { onToggleAll(keys) })
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text("${stringResource(categoryLabel(category))} (${items.size})", style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(categoryHelp(category)), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            items(items, key = { it.key }) { f -> FindingRow(f, f.key in selection) { onToggle(f.key) } }
        }
    }
}

@Composable
private fun FindingRow(f: Finding, selected: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val date = remember(f.dateMs) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(f.dateMs)) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable(role = Role.Checkbox, onClick = onToggle).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
        FindingPreview(f, Modifier.size(64.dp))
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text("${Formatter.formatShortFileSize(context, f.size)} · $date", style = MaterialTheme.typography.bodySmall)
            Text(f.location, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Preview straight from the source; carved JPEGs are read into memory (never written anywhere). */
@Composable
private fun FindingPreview(f: Finding, modifier: Modifier) {
    val model: Any? = when (val s = f.source) {
        is FindingSource.Media -> s.item.uri
        is FindingSource.Plain -> File(s.path)
        is FindingSource.Embedded -> produceState<ByteArray?>(null, s) {
            value = withContext(Dispatchers.IO) {
                runCatching { RangeInputStream(File(s.path), s.offset, s.length).use { it.readBytes() } }.getOrNull()
            }
        }.value
    }
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
    )
}

private fun categoryLabel(c: FindingCategory) = when (c) {
    FindingCategory.Trash -> R.string.cat_trash
    FindingCategory.Thumbnails -> R.string.cat_thumbnails
    FindingCategory.Hidden -> R.string.cat_hidden
    FindingCategory.AppMedia -> R.string.cat_app_media
    FindingCategory.Disguised -> R.string.cat_disguised
    FindingCategory.Embedded -> R.string.cat_embedded
    FindingCategory.Orphans -> R.string.cat_orphans
}

private fun categoryHelp(c: FindingCategory) = when (c) {
    FindingCategory.Trash -> R.string.cat_trash_help
    FindingCategory.Thumbnails -> R.string.cat_thumbnails_help
    FindingCategory.Hidden -> R.string.cat_hidden_help
    FindingCategory.AppMedia -> R.string.cat_app_media_help
    FindingCategory.Disguised -> R.string.cat_disguised_help
    FindingCategory.Embedded -> R.string.cat_embedded_help
    FindingCategory.Orphans -> R.string.cat_orphans_help
}
