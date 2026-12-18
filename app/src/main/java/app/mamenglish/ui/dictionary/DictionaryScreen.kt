package app.mamenglish.ui.dictionary

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.webkit.WebView
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.dictionary.CambridgeLinks
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.WordCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(vm: DictionaryViewModel = viewModel(factory = DictionaryViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang
    val context = LocalContext.current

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
                    placeholder = { Text(stringResource(R.string.dict_hint)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                )
            }
            if (state.query.isNotBlank()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { openCambridge(context, state.query, lang) }) {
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
            if (state.query.isNotBlank() && state.results.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.dict_no_local, state.query),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.results, key = { it.id }) { w ->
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
            if (state.query.isBlank()) {
                item {
                    Text(
                        stringResource(R.string.dict_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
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

private fun openCambridge(context: Context, query: String, lang: ExplainLang) {
    val uri = CambridgeLinks.entryUrl(query, lang)
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (_: ActivityNotFoundException) {
        // No Custom Tabs provider: fall back to any browser; ignore if the device has none at all.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }
}
