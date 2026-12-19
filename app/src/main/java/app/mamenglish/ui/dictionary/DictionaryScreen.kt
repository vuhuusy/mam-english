package app.mamenglish.ui.dictionary

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import app.mamenglish.data.dictionary.pack.WordLevel
import app.mamenglish.ui.theme.Space
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mamenglish.BuildConfig
import app.mamenglish.R
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.dictionary.pack.DictHit
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.WordCard

@Composable
fun DictionaryScreen(
    onOpenEntry: (Long) -> Unit,
    onOpenWord: (String) -> Unit,
    vm: DictionaryViewModel = viewModel(factory = DictionaryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importPack(uri)
    }
    DictionaryContent(
        state = state,
        lang = LocalSettings.current.explainLang,
        actions = DictionaryActions(
            onQueryChange = vm::onQueryChange,
            onOpenHit = { hit -> vm.onOpened(hit.word); onOpenEntry(hit.id) },
            onOpenRecent = { w -> vm.onOpened(w); onOpenWord(w) },
            onClearHistory = vm::clearHistory,
            onToggleCourseWord = vm::toggle,
            onDownloadPack = vm::downloadPack,
            onImportPack = { picker.launch(arrayOf("*/*")) },
            onOpenReleases = { openUrl(context, Uri.parse(BuildConfig.DICT_RELEASES_PAGE)) },
            onCancelPack = vm::cancelPack,
        ),
    )
}

data class DictionaryActions(
    val onQueryChange: (String) -> Unit = {},
    val onOpenHit: (DictHit) -> Unit = {},
    val onOpenRecent: (String) -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onToggleCourseWord: (String) -> Unit = {},
    val onDownloadPack: () -> Unit = {},
    val onImportPack: () -> Unit = {},
    val onOpenReleases: () -> Unit = {},
    val onCancelPack: () -> Unit = {},
)

/** Stateless dictionary search: field, then either Vietnamese-input hint, results, or recent words. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryContent(state: DictionaryUiState, lang: ExplainLang, actions: DictionaryActions) {
    val packReady = state.pack is DictionaryPackManager.State.Ready
    val searching = state.query.isNotBlank()
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.dict_title)) }) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = Space.maxContent).fillMaxSize(),
                contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.xs, bottom = Space.xxl),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                item(key = "field") {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = actions.onQueryChange,
                        modifier = Modifier.fillMaxWidth().padding(bottom = Space.xs),
                        singleLine = true,
                        shape = MaterialTheme.shapes.extraLarge,
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (state.query.isNotEmpty()) {
                                IconButton(onClick = { actions.onQueryChange("") }) {
                                    Icon(Icons.Rounded.Clear, stringResource(R.string.action_clear))
                                }
                            }
                        },
                        placeholder = { Text(stringResource(if (packReady) R.string.dict_hint_pack else R.string.dict_hint)) },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Search,
                        ),
                    )
                }
                if (!packReady) {
                    item(key = "pack") {
                        PackSetupCard(
                            state = state.pack,
                            urlConfigured = state.packUrlConfigured,
                            onDownload = actions.onDownloadPack,
                            onImport = actions.onImportPack,
                            onOpenReleases = actions.onOpenReleases,
                            onCancel = actions.onCancelPack,
                        )
                    }
                }
                when {
                    state.vietnameseInput -> item(key = "vi") { Hint(stringResource(R.string.dict_english_only)) }
                    searching && packReady -> {
                        items(state.packResults, key = { "p${it.id}" }) { hit ->
                            val english = lang == ExplainLang.EN || hit.previewVi == null
                            ResultRow(
                                word = hit.word,
                                ipa = hit.ipa,
                                tag = hit.level?.let { if (it == WordLevel.NAWL) "NAWL" else "NGSL" },
                                tagDescription = hit.level?.let { stringResource(if (it == WordLevel.NAWL) R.string.level_nawl else R.string.level_ngsl) },
                                meaning = (if (english) hit.previewEn ?: hit.previewVi else hit.previewVi),
                                // Only flag English when the learner reads Vietnamese and got English instead.
                                meaningIsEnglish = lang == ExplainLang.VI && hit.previewVi == null && hit.previewEn != null,
                                onClick = { actions.onOpenHit(hit) },
                            )
                        }
                        if (state.packResults.isEmpty()) {
                            item(key = "none") { Hint(stringResource(R.string.dict_pack_no_result, state.query)) }
                        }
                    }
                    searching -> {
                        if (state.courseResults.isEmpty()) {
                            item(key = "none") { Hint(stringResource(R.string.dict_no_local, state.query)) }
                        }
                        items(state.courseResults, key = { it.id }) { w ->
                            if (state.expandedId == w.id) {
                                Column(Modifier.clickable { actions.onToggleCourseWord(w.id) }) { WordCard(w) }
                            } else {
                                ResultRow(
                                    word = w.text,
                                    ipa = w.ipa,
                                    tag = w.partOfSpeech,
                                    tagDescription = null,
                                    meaning = w.meaning.pick(lang),
                                    meaningIsEnglish = false,
                                    onClick = { actions.onToggleCourseWord(w.id) },
                                )
                            }
                        }
                    }
                    packReady && state.recent.isNotEmpty() -> {
                        item(key = "recent-title") {
                            Row(Modifier.fillMaxWidth().padding(top = Space.sm), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.dict_recent),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f).semantics { heading() },
                                )
                                TextButton(onClick = actions.onClearHistory) { Text(stringResource(R.string.dict_recent_clear)) }
                            }
                        }
                        items(state.recent, key = { "r$it" }) { w -> RecentRow(w) { actions.onOpenRecent(w) } }
                    }
                    else -> item(key = "intro") {
                        Hint(stringResource(if (packReady) R.string.dict_intro_pack else R.string.dict_intro))
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Space.xs, vertical = Space.sm),
    )
}

/**
 * One search result. Word and tag share the first line; IPA and meaning each get the full width
 * below, so long IPA never squeezes into a narrow column.
 */
@Composable
fun ResultRow(
    word: String,
    ipa: String?,
    tag: String?,
    tagDescription: String?,
    meaning: String?,
    meaningIsEnglish: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = Space.lg, vertical = Space.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    word,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (tag != null) {
                    Spacer(Modifier.width(Space.sm))
                    Text(
                        tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .then(if (tagDescription != null) Modifier.semantics { contentDescription = tagDescription } else Modifier),
                    )
                }
            }
            if (!ipa.isNullOrBlank()) {
                Text(
                    ipa,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!meaning.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                val label = MaterialTheme.colorScheme.tertiary
                Text(
                    buildAnnotatedString {
                        if (meaningIsEnglish) {
                            withStyle(SpanStyle(color = label, fontWeight = FontWeight.Bold, fontSize = 11.sp)) { append("EN  ") }
                        }
                        append(meaning)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RecentRow(word: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .heightIn(min = Space.touch)
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Space.md))
        Text(word, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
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

fun openUrl(context: Context, uri: Uri) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (_: ActivityNotFoundException) {
        // No Custom Tabs provider: fall back to any browser; ignore if the device has none at all.
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }
}
