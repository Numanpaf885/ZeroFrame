package io.github.numanpaf885.zeroframe.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import io.github.numanpaf885.zeroframe.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubScreen(title: String, onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
}

/** "What deep delete can and can't guarantee": the honest version. */
@Composable
fun GuaranteesScreen(onBack: () -> Unit) {
    SubScreen(stringResource(R.string.guarantees_title), onBack) { modifier ->
        Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                R.string.guarantees_can_title to R.string.guarantees_can,
                R.string.guarantees_cannot_title to R.string.guarantees_cannot,
                R.string.guarantees_flash_title to R.string.guarantees_flash,
                R.string.guarantees_copies_title to R.string.guarantees_copies,
                R.string.guarantees_vault_title to R.string.guarantees_vault,
            ).forEach { (title, body) ->
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(body))
            }
        }
    }
}

/** Open-source licenses (generated at build time by the AboutLibraries plugin, no network). */
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val libs by produceState<Libs?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val json = context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() }
                Libs.Builder().withJson(json).build()
            }.getOrNull()
        }
    }
    SubScreen(stringResource(R.string.settings_licenses), onBack) { modifier -> LibrariesContainer(libs, modifier) }
}
