package io.github.numanpaf885.zeroframe.settings

import android.os.Build
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.media.openUrl
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.vault.findActivity

const val REPO_URL = "https://github.com/Numanpaf885/ZeroFrame"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onGuarantees: () -> Unit, onLicenses: () -> Unit) {
    val context = LocalContext.current
    val theme by AppSettings.theme.collectAsStateWithLifecycle()
    var fileAccess by remember { mutableStateOf(StorageAccess.hasFileAccess(context)) }
    var language by remember { mutableStateOf(AppSettings.language(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { fileAccess = StorageAccess.hasFileAccess(context) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Section(stringResource(R.string.settings_storage)) {
                Text(
                    stringResource(
                        when {
                            !StorageAccess.allFilesAccessApplies && fileAccess -> R.string.settings_legacy_granted
                            !StorageAccess.allFilesAccessApplies -> R.string.settings_legacy_denied
                            fileAccess -> R.string.settings_all_files_granted
                            else -> R.string.settings_all_files_denied
                        },
                    ),
                )
                OutlinedButton(onClick = {
                    if (StorageAccess.allFilesAccessApplies) StorageAccess.openAllFilesAccessSettings(context) else StorageAccess.openAppSettings(context)
                }) { Text(stringResource(R.string.settings_open_permission)) }
            }
            Section(stringResource(R.string.settings_theme)) {
                ThemeMode.entries.forEach { mode ->
                    Choice(
                        label = stringResource(
                            when (mode) {
                                ThemeMode.System -> R.string.settings_theme_system
                                ThemeMode.Light -> R.string.settings_theme_light
                                ThemeMode.Dark -> R.string.settings_theme_dark
                            },
                        ),
                        selected = theme == mode,
                        onClick = { AppSettings.setTheme(context, mode) },
                    )
                }
            }
            Section(stringResource(R.string.settings_language)) {
                AppSettings.languages.forEach { tag ->
                    Choice(
                        label = when (tag) {
                            "" -> stringResource(R.string.settings_language_system)
                            "en" -> "English"
                            else -> "Español"
                        },
                        selected = language == tag,
                        onClick = {
                            language = tag
                            AppSettings.setLanguage(context, tag)
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) context.findActivity()?.recreate()
                        },
                    )
                }
            }
            Section(stringResource(R.string.settings_about)) {
                Link(stringResource(R.string.guarantees_title), onGuarantees)
                Link(stringResource(R.string.settings_licenses), onLicenses)
                Link(stringResource(R.string.settings_source_code), { openUrl(context, REPO_URL) })
                Text(stringResource(R.string.settings_version, version), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.settings_no_network), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
    HorizontalDivider()
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Link(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp),
    )
}
