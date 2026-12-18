package app.mamenglish.ui.dictionary

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.BuildConfig
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.dictionary.CambridgeLinks
import app.mamenglish.data.dictionary.pack.DictHit
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.WordCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(
    onOpenEntry: (Long) -> Unit,
    vm: DictionaryViewModel = viewModel(factory = DictionaryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang
    val context = LocalContext.current
    val packReady = state.pack is DictionaryPackManager.State.Ready
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importPack(uri)
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.dict_title)) }) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { vm.onQueryChange("") }) { Icon(Icons.Rounded.Clear, stringResource(R.string.action_clear)) }
                        }
                    },
                    placeholder = { Text(stringResource(if (packReady) R.string.dict_hint_pack else R.string.dict_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                )
            }
            if (!packReady) {
                item {
                    PackSetupCard(
                        state = state.pack,
                        urlConfigured = state.packUrlConfigured,
                        onDownload = vm::downloadPack,
                        onImport = { picker.launch(arrayOf("*/*")) },
                        onOpenReleases = { openUrl(context, Uri.parse(BuildConfig.DICT_RELEASES_PAGE)) },
                        onCancel = vm::cancelPack,
                    )
                }
            }
            if (state.query.isNotBlank()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { openUrl(context, CambridgeLinks.entryUrl(state.query, lang)) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.padding(end = 6.dp))
                            Text(stringResource(if (lang == ExplainLang.VI) R.string.dict_cambridge_vi else R.string.dict_cambridge_en))
                        }
                        if (state.apiEnabled) {
                            OutlinedButton(onClick = vm::lookupCambridge) { Text(stringResource(R.string.dict_cambridge_inapp)) }
                        }
                    }
                }
                item { CambridgeResult(state.cambridge) }
            }

            if (packReady) {
                items(state.packResults, key = { "p${it.id}" }) { hit -> PackHitRow(hit, lang) { onOpenEntry(hit.id) } }
                if (state.query.isNotBlank() && state.packResults.isEmpty()) {
                    item { Hint(stringResource(R.string.dict_pack_no_result, state.query)) }
                }
            } else {
                if (state.query.isNotBlank() && state.courseResults.isEmpty()) {
                    item { Hint(stringResource(R.string.dict_no_local, state.query)) }
                }
                items(state.courseResults, key = { it.id }) { w ->
                    if (state.expandedId == w.id) {
                        Column(Modifier.clickable { vm.toggle(w.id) }) { WordCard(w) }
                    } else {
                        Card(onClick = { vm.toggle(w.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            ListItem(
                                headlineContent = { Text(w.text, style = MaterialTheme.typography.titleMedium) },
                                supportingContent = { Text("${w.ipa} · ${w.meaning.pick(lang)}") },
                                trailingContent = { Text(w.partOfSpeech, style = MaterialTheme.typography.labelMedium) },
                            )
                        }
                    }
                }
            }
            if (state.query.isBlank()) {
                item { Hint(stringResource(if (packReady) R.string.dict_intro_pack else R.string.dict_intro)) }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PackHitRow(hit: DictHit, lang: ExplainLang, onClick: () -> Unit) {
    val preview = if (lang == ExplainLang.VI) hit.previewVi ?: hit.previewEn else hit.previewEn ?: hit.previewVi
    ListItem(
        headlineContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(hit.word, style = MaterialTheme.typography.titleMedium)
                hit.ipa?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        supportingContent = if (preview != null) {
            { Text(preview, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        } else {
            null
        },
        trailingContent = if (hit.level != null) {
            { LevelChip(hit.level) }
        } else {
            null
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackSetupCard(
    state: DictionaryPackManager.State,
    urlConfigured: Boolean,
    onDownload: () -> Unit,
    onImport: () -> Unit,
    onOpenReleases: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pack_title), style = MaterialTheme.typography.titleMedium)
            when (state) {
                is DictionaryPackManager.State.Working -> {
                    Text(stringResource(if (state.stage == DictionaryPackManager.Stage.Downloading) R.string.pack_downloading else R.string.pack_installing))
                    if (state.progress != null) {
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                }
                DictionaryPackManager.State.Checking -> CircularProgressIndicator()
                else -> {
                    Text(stringResource(R.string.pack_body), style = MaterialTheme.typography.bodyMedium)
                    if (state is DictionaryPackManager.State.Failed) {
                        Text(
                            stringResource(failureText(state.reason)) + (state.detail?.let { " ($it)" } ?: ""),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (urlConfigured) {
                            Button(onClick = onDownload) {
                                Icon(Icons.Rounded.CloudDownload, null, Modifier.padding(end = 6.dp))
                                Text(stringResource(R.string.pack_download))
                            }
                        }
                        OutlinedButton(onClick = onImport) {
                            Icon(Icons.Rounded.FileOpen, null, Modifier.padding(end = 6.dp))
                            Text(stringResource(R.string.pack_import))
                        }
                    }
                    TextButton(onClick = onOpenReleases) { Text(stringResource(R.string.pack_open_releases)) }
                }
            }
        }
    }
}

fun failureText(f: DictionaryPackManager.Failure): Int = when (f) {
    DictionaryPackManager.Failure.Network -> R.string.pack_err_network
    DictionaryPackManager.Failure.NotFound -> R.string.pack_err_not_found
    DictionaryPackManager.Failure.NotAPack -> R.string.pack_err_not_pack
    DictionaryPackManager.Failure.IncompatibleVersion -> R.string.pack_err_version
    DictionaryPackManager.Failure.NoSpace -> R.string.pack_err_space
    DictionaryPackManager.Failure.Unknown -> R.string.error_generic
}

@Composable
private fun CambridgeResult(state: CambridgeState) {
    when (state) {
        CambridgeState.Idle -> Unit
        CambridgeState.Loading -> CircularProgressIndicator()
        CambridgeState.NotFound -> Text(stringResource(R.string.dict_cambridge_not_found))
        is CambridgeState.Failed -> Text(stringResource(R.string.dict_cambridge_failed, state.message), color = MaterialTheme.colorScheme.error)
        is CambridgeState.Loaded -> CambridgeHtml(state.entry.entryContent.orEmpty())
    }
}

/** Renders licensed API HTML. JavaScript stays disabled: the content is static markup. */
@Composable
private fun CambridgeHtml(html: String) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val css = "body{font-family:sans-serif;color:rgb(${(textColor.red * 255).toInt()},${(textColor.green * 255).toInt()},${(textColor.blue * 255).toInt()});background:transparent}"
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { it.loadDataWithBaseURL("https://dictionary.cambridge.org", "<style>$css</style>$html", "text/html", "utf-8", null) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 600.dp).padding(8.dp),
        )
    }
}

fun openUrl(context: Context, uri: Uri) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (_: ActivityNotFoundException) {
        // No Custom Tabs provider: fall back to any browser; ignore if the device has none at all.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }
}
