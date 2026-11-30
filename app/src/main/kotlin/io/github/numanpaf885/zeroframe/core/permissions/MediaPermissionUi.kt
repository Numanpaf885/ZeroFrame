package io.github.numanpaf885.zeroframe.core.permissions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.numanpaf885.zeroframe.R

/** Returns a function that asks for the media permissions of this API level, then calls [onResult]. */
@Composable
fun rememberMediaPermissionRequest(onResult: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onResult() }
    return { launcher.launch(StorageAccess.mediaPermissions()) }
}

/** Shown when the app can't read any media: what's missing, what still works, and how to grant it. */
@Composable
fun MediaPermissionRequired(onRequest: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.permission_media_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(stringResource(R.string.permission_media_text), textAlign = TextAlign.Center)
        Button(onClick = onRequest) { Text(stringResource(R.string.permission_grant)) }
        OutlinedButton(onClick = { StorageAccess.openAppSettings(context) }) { Text(stringResource(R.string.permission_open_settings)) }
    }
}

/** Android 14+ partial access banner: "Limited access: select more / allow all". */
@Composable
fun LimitedAccessBanner(onSelectMore: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.permission_limited_text), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onSelectMore) { Text(stringResource(R.string.permission_select_more)) }
                TextButton(onClick = { StorageAccess.openAppSettings(context) }) { Text(stringResource(R.string.permission_allow_all)) }
            }
        }
    }
}
