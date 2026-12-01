package io.github.numanpaf885.zeroframe.wipe

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import io.github.numanpaf885.zeroframe.core.ui.LargeTitleScaffold
import android.Manifest
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.ui.ConfirmDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WipeScreen() {
    val context = LocalContext.current
    val status by WipeState.status.collectAsStateWithLifecycle()
    val volumes = remember { WipeEngine(context).volumes() }
    var selected by rememberSaveable { mutableStateOf(volumes.firstOrNull()?.id) }
    var confirm by remember { mutableStateOf(false) }
    var batteryLow by remember { mutableStateOf(false) }
    val start = { selected?.let { WipeService.start(context, it) } }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    LargeTitleScaffold(title = stringResource(R.string.wipe_title)) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Text(stringResource(R.string.wipe_explainer), Modifier.padding(16.dp))
            }
            AnimatedContent(status, contentKey = { it::class }, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "wipe") { s ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (s) {
                is WipeStatus.Running -> {
                    Text(stringResource(R.string.wipe_running, s.volumeLabel), style = MaterialTheme.typography.titleMedium)
                    if (s.target > 0) {
                        LinearProgressIndicator(progress = { (s.written.toFloat() / s.target).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    Text(
                        stringResource(
                            R.string.wipe_notification_text,
                            Formatter.formatShortFileSize(context, s.written),
                            Formatter.formatShortFileSize(context, s.target),
                        ),
                    )
                    OutlinedButton(onClick = { WipeService.cancel(context) }) { Text(stringResource(R.string.action_cancel)) }
                }
                else -> {
                    if (s is WipeStatus.Finished) {
                        Text(
                            stringResource(resultText(s.reason), Formatter.formatShortFileSize(context, s.written)),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                    Text(stringResource(R.string.wipe_choose_volume), style = MaterialTheme.typography.titleMedium)
                    volumes.forEach { v ->
                        val stats = remember(v.id) { runCatching { v.stats() }.getOrNull() }
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp)
                                .selectable(selected = selected == v.id, role = Role.RadioButton, onClick = { selected = v.id }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected == v.id, onClick = null)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(v.label)
                                stats?.let {
                                    Text(
                                        stringResource(
                                            R.string.wipe_volume_stats,
                                            Formatter.formatShortFileSize(context, it.free),
                                            Formatter.formatShortFileSize(context, it.total),
                                            Formatter.formatShortFileSize(context, WipeMath.safetyMargin(it.total)),
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                    if (batteryLow) Text(stringResource(R.string.wipe_battery_low), color = MaterialTheme.colorScheme.error)
                    Button(
                        onClick = { if (WipeService.batteryOk(context)) confirm = true else batteryLow = true },
                        enabled = selected != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.wipe_start)) }
                }
            }
            }
            }
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.wipe_confirm_title),
            text = stringResource(R.string.wipe_confirm_text),
            confirmLabel = stringResource(R.string.wipe_start),
            onConfirm = {
                WipeState.set(WipeStatus.Idle)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
            },
            onDismiss = { confirm = false },
        )
    }
}

private fun resultText(reason: StopReason) = when (reason) {
    StopReason.Done -> R.string.wipe_done
    StopReason.Cancelled -> R.string.wipe_cancelled
    StopReason.LowStorage -> R.string.wipe_low_storage
    StopReason.TimeLimit -> R.string.wipe_time_limit
    StopReason.Failed -> R.string.wipe_failed
}
