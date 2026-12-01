package io.github.numanpaf885.zeroframe.deepdelete

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import io.github.numanpaf885.zeroframe.core.ui.LargeTitleScaffold
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.core.ui.ConfirmDialog
import io.github.numanpaf885.zeroframe.gallery.MediaThumbnail

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepDeleteScreen(onClose: () -> Unit, vm: DeepDeleteViewModel = hiltViewModel()) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val chosen by vm.chosen.collectAsStateWithLifecycle()
    val consent by vm.consent.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        vm.onConsentResult(it.resultCode == Activity.RESULT_OK)
    }
    LaunchedEffect(consent) { consent?.let { launcher.launch(IntentSenderRequest.Builder(it).build()) } }
    // Leaving mid-run would hide the report; block back while deleting.
    BackHandler(enabled = ui is DeepDeleteUi.Running) {}

    LargeTitleScaffold(
        title = stringResource(R.string.deep_delete_title),
        navigationIcon = {
            if (ui !is DeepDeleteUi.Running) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedContent(ui, contentKey = { it::class }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "deepDelete") { state ->
            when (state) {
                is DeepDeleteUi.FindingSimilar -> Progress(
                    stringResource(R.string.deep_delete_finding_similar, state.done, state.total),
                    if (state.total > 0) state.done / state.total.toFloat() else null,
                )
                is DeepDeleteUi.Review -> Review(state, chosen, onToggle = vm::toggle, onStart = { confirm = true })
                is DeepDeleteUi.Running -> Progress(
                    stringResource(R.string.deep_delete_running, state.done, state.total),
                    if (state.total > 0) state.done / state.total.toFloat() else null,
                )
                is DeepDeleteUi.Finished -> DeepDeleteReportList(state.reports, onDone = onClose)
            }
            }
        }
    }

    if (confirm) {
        val count = vm.selectedCount()
        ConfirmDialog(
            title = pluralStringResource(R.plurals.deep_delete_confirm_title, count, count),
            text = stringResource(R.string.deep_delete_confirm_text),
            confirmLabel = stringResource(R.string.action_deep_delete),
            onConfirm = vm::start,
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun Progress(text: String, fraction: Float?) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text)
        val f = fraction
        if (f != null) LinearProgressIndicator(progress = { f }, modifier = Modifier.fillMaxWidth())
        else LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun Review(
    state: DeepDeleteUi.Review,
    chosen: Set<Long>,
    onToggle: (io.github.numanpaf885.zeroframe.gallery.data.GalleryItem) -> Unit,
    onStart: () -> Unit,
) {
    val context = LocalContext.current
    val count = state.targets.size + chosen.size
    LazyVerticalGrid(
        columns = GridCells.Adaptive(96.dp),
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.deep_delete_explainer), style = MaterialTheme.typography.bodyMedium)
                if (StorageAccess.allFilesAccessApplies && !StorageAccess.hasFileAccess(context)) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.deep_delete_no_all_files))
                            OutlinedButton(onClick = { StorageAccess.openAllFilesAccessSettings(context) }) {
                                Text(stringResource(R.string.all_files_access_grant))
                            }
                        }
                    }
                }
                Text(
                    pluralStringResource(R.plurals.deep_delete_selected, state.targets.size, state.targets.size),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        items(state.targets, key = { "t${it.id}" }) { item ->
            MediaThumbnail(item, isSelected = true, onClick = {}, onLongClick = {})
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    pluralStringResource(R.plurals.deep_delete_similar_found, state.similar.size, state.similar.size),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(if (state.similar.isEmpty()) R.string.deep_delete_similar_none else R.string.deep_delete_similar_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        items(state.similar, key = { "s${it.id}" }) { item ->
            MediaThumbnail(item, isSelected = item.id in chosen, onClick = { onToggle(item) }, onLongClick = { onToggle(item) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Button(
                onClick = onStart,
                enabled = count > 0,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            ) { Text(pluralStringResource(R.plurals.deep_delete_button, count, count)) }
        }
    }
}

/** Per-item deep delete report plus the reminder about copies the app can't reach. */
@Composable
fun DeepDeleteReportList(reports: List<DeepDeleteReport>, onDone: () -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(reports.size) { i -> ReportCard(reports[i]) }
        item(span = { GridItemSpan(maxLineSpan) }) { ReminderCard() }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_done)) }
        }
    }
}

@Composable
private fun ReportCard(r: DeepDeleteReport) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.name, style = MaterialTheme.typography.titleSmall)
            val skipped = r.overwriteSkipped?.let { stringResource(skipReasonText(it)) }
            Step(stringResource(R.string.report_overwritten), r.overwritten, detail = skipped?.let { stringResource(R.string.report_overwrite_skipped, it) })
            Step(stringResource(R.string.report_renamed), r.renamed, detail = if (r.renamed == null) stringResource(R.string.report_renamed_na) else null)
            Step(stringResource(R.string.report_deleted), r.deleted)
            Text(stringResource(R.string.report_thumbnails, r.thumbnailsRemoved), style = MaterialTheme.typography.bodyMedium)
            if (r.embedded) Text(stringResource(R.string.report_embedded_note), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Step(label: String, ok: Boolean?, detail: String? = null) {
    val mark = when (ok) {
        true -> "✓"
        false -> "✗"
        null -> "–"
    }
    val color = when (ok) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val status = stringResource(
        when (ok) {
            true -> R.string.report_status_ok
            false -> R.string.report_status_failed
            null -> R.string.report_status_na
        },
    )
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(mark, color = color, modifier = Modifier.size(20.dp))
            Text("$label: $status", style = MaterialTheme.typography.bodyMedium)
        }
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 28.dp))
    }
}

/** Copies the app can't reach, which the user should remove by hand. */
@Composable
fun ReminderCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.reminder_title), style = MaterialTheme.typography.titleSmall)
            Text("• " + stringResource(R.string.reminder_trash))
            Text("• " + stringResource(R.string.reminder_cloud))
            Text("• " + stringResource(R.string.reminder_chat))
        }
    }
}

fun skipReasonText(reason: SkipReason): Int = when (reason) {
    SkipReason.NoWriteAccess -> R.string.skip_no_write_access
    SkipReason.WriteDenied -> R.string.skip_write_denied
    SkipReason.Failed -> R.string.skip_failed
}
