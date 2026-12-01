package io.github.numanpaf885.zeroframe.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.numanpaf885.zeroframe.R
import io.github.numanpaf885.zeroframe.core.media.openUrl
import io.github.numanpaf885.zeroframe.core.permissions.StorageAccess
import io.github.numanpaf885.zeroframe.core.ui.GroupedDivider
import io.github.numanpaf885.zeroframe.core.ui.GroupedRow
import io.github.numanpaf885.zeroframe.core.ui.GroupedSection
import io.github.numanpaf885.zeroframe.core.ui.LargeTitleScaffold
import io.github.numanpaf885.zeroframe.core.ui.SegmentedControl
import io.github.numanpaf885.zeroframe.vault.findActivity

const val REPO_URL = "https://github.com/Numanpaf885/ZeroFrame"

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

    LargeTitleScaffold(title = stringResource(R.string.nav_settings)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            GroupedSection(
                header = stringResource(R.string.settings_storage),
                footer = stringResource(
                    when {
                        !StorageAccess.allFilesAccessApplies && fileAccess -> R.string.settings_legacy_granted
                        !StorageAccess.allFilesAccessApplies -> R.string.settings_legacy_denied
                        fileAccess -> R.string.settings_all_files_granted
                        else -> R.string.settings_all_files_denied
                    },
                ),
            ) {
                GroupedRow(
                    title = stringResource(R.string.settings_open_permission),
                    value = stringResource(if (fileAccess) R.string.settings_status_on else R.string.settings_status_off),
                    chevron = true,
                    onClick = {
                        if (StorageAccess.allFilesAccessApplies) StorageAccess.openAllFilesAccessSettings(context) else StorageAccess.openAppSettings(context)
                    },
                )
            }
            GroupedSection(header = stringResource(R.string.settings_theme)) {
                SegmentedControl(
                    options = listOf(
                        stringResource(R.string.settings_theme_system),
                        stringResource(R.string.settings_theme_light),
                        stringResource(R.string.settings_theme_dark),
                    ),
                    selected = theme.ordinal,
                    onSelect = { AppSettings.setTheme(context, ThemeMode.entries[it]) },
                    modifier = Modifier.padding(12.dp),
                )
            }
            GroupedSection(header = stringResource(R.string.settings_language)) {
                AppSettings.languages.forEachIndexed { i, tag ->
                    if (i > 0) GroupedDivider()
                    GroupedRow(
                        title = when (tag) {
                            "" -> stringResource(R.string.settings_language_system)
                            "en" -> "English"
                            else -> "Español"
                        },
                        checked = language == tag,
                        onClick = {
                            language = tag
                            AppSettings.setLanguage(context, tag)
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) context.findActivity()?.recreate()
                        },
                    )
                }
            }
            GroupedSection(header = stringResource(R.string.settings_about), footer = stringResource(R.string.settings_no_network)) {
                GroupedRow(stringResource(R.string.guarantees_title), chevron = true, onClick = onGuarantees)
                GroupedDivider()
                GroupedRow(stringResource(R.string.settings_licenses), chevron = true, onClick = onLicenses)
                GroupedDivider()
                GroupedRow(stringResource(R.string.settings_source_code), chevron = true, onClick = { openUrl(context, REPO_URL) })
                GroupedDivider()
                GroupedRow(stringResource(R.string.settings_version_label), value = version)
            }
        }
    }
}
