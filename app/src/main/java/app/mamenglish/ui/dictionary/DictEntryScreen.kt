package app.mamenglish.ui.dictionary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.mamenglish.R
import app.mamenglish.container
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.dictionary.CambridgeLinks
import app.mamenglish.data.dictionary.pack.DictEntry
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import app.mamenglish.data.dictionary.pack.SentencePair
import app.mamenglish.data.dictionary.pack.WordLevel
import app.mamenglish.data.settings.Accent
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.LocalSpeaker
import app.mamenglish.ui.components.SpeakButtons
import app.mamenglish.ui.navigation.DictEntryRoute
import app.mamenglish.ui.theme.IpaStyle
import app.mamenglish.ui.theme.WordStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DictEntryUiState(
    val loading: Boolean = true,
    val entry: DictEntry? = null,
    val sentences: List<SentencePair> = emptyList(),
    val notFound: String? = null,
)

class DictEntryViewModel(saved: SavedStateHandle, private val dict: OfflineDictionary) : ViewModel() {
    private val route = saved.toRoute<DictEntryRoute>()
    private val _state = MutableStateFlow(DictEntryUiState())
    val state: StateFlow<DictEntryUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val id = if (route.id > 0) route.id else dict.idOf(route.word)
            val entry = id?.let { dict.entry(it) }
            if (entry == null) {
                _state.value = DictEntryUiState(loading = false, notFound = route.word)
                return@launch
            }
            _state.value = DictEntryUiState(loading = false, entry = entry)
            _state.value = _state.value.copy(sentences = dict.sentences(entry.word))
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { DictEntryViewModel(createSavedStateHandle(), container.offlineDictionary) }
        }
    }
}

private const val COLLAPSED_SENSES = 6

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictEntryScreen(
    onBack: () -> Unit,
    onOpenWord: (String) -> Unit,
    vm: DictEntryViewModel = viewModel(factory = DictEntryViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lang = LocalSettings.current.explainLang
    val context = LocalContext.current
    // Keys of sections the learner expanded ("show all senses").
    val expanded = remember { mutableStateListOf<String>() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.entry?.word ?: state.notFound.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) }
                },
            )
        },
    ) { padding ->
        val entry = state.entry
        if (entry == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (state.loading) CircularProgressIndicator()
                else Text(stringResource(R.string.dict_pack_no_result, state.notFound.orEmpty()))
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(entry, onOpenWord) }
            if (lang == ExplainLang.VI) {
                vietnameseSection(entry, expanded)
                englishSection(entry, expanded)
            } else {
                englishSection(entry, expanded)
                vietnameseSection(entry, expanded)
            }
            wordNetSection(entry, onOpenWord)
            if (state.sentences.isNotEmpty()) {
                item { SectionTitle(stringResource(R.string.entry_sentences)) }
                state.sentences.forEach { s ->
                    item {
                        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.en, style = MaterialTheme.typography.bodyLarge)
                                    Text(s.vi, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                SpeakButtons(s.en, showSlow = false)
                            }
                        }
                    }
                }
            }
            item {
                FilledTonalButton(onClick = { openUrl(context, CambridgeLinks.entryUrl(entry.word, lang)) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.padding(end = 6.dp))
                    Text(stringResource(if (lang == ExplainLang.VI) R.string.dict_cambridge_vi else R.string.dict_cambridge_en))
                }
            }
            item {
                Text(
                    stringResource(R.string.entry_sources),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(entry: DictEntry, onOpenWord: (String) -> Unit) {
    val speaker = LocalSpeaker.current
    val rate = LocalSettings.current.speechRate
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(20.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(entry.word, style = WordStyle, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.Center) {
                IpaWithSpeaker("US", entry.ipaUs) { speaker?.speak(entry.word, Accent.US, rate) }
                IpaWithSpeaker("UK", entry.ipaUk) { speaker?.speak(entry.word, Accent.UK, rate) }
            }
            entry.level?.let { LevelChip(it) }
            val lemmas = entry.data.pos.mapNotNull { it.of }.distinct()
            lemmas.forEach { lemma ->
                TextButton(onClick = { onOpenWord(lemma) }) { Text(stringResource(R.string.entry_form_of, lemma)) }
            }
        }
    }
}

@Composable
private fun IpaWithSpeaker(label: String, ipa: String?, onSpeak: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        Text(ipa ?: "—", style = IpaStyle)
        IconButton(onClick = onSpeak) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.cd_listen), Modifier.size(20.dp))
        }
    }
}

@Composable
fun LevelChip(level: WordLevel) {
    AssistChip(
        onClick = {},
        label = { Text(stringResource(if (level == WordLevel.NAWL) R.string.level_nawl else R.string.level_ngsl)) },
    )
}

@Composable
private fun SectionTitle(text: String) {
    Column {
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ShowMore(key: String, hidden: Int, expanded: MutableList<String>) {
    TextButton(onClick = { expanded += key }) { Text(stringResource(R.string.entry_show_more, hidden)) }
}

private fun LazyListScope.vietnameseSection(entry: DictEntry, expanded: MutableList<String>) {
    val hnd = entry.data.hnd
    val wikt = entry.data.vi
    if (hnd.isEmpty() && wikt.isEmpty()) return
    item { SectionTitle(stringResourceText(R.string.entry_vi)) }
    hnd.forEachIndexed { bi, block ->
        val key = "hnd$bi"
        val all = key in expanded
        val shown = if (all) block.m else block.m.take(COLLAPSED_SENSES)
        item(key = key) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.p?.let { PosLabel(if (block.e != null) "${it} · ${block.e}" else it) }
                shown.forEachIndexed { i, m ->
                    Text("${i + 1}. ${m.t}", style = MaterialTheme.typography.bodyLarge)
                    m.x.take(if (all) 6 else 2).forEach { pair ->
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(pair.getOrElse(0) { "" }) }
                                if (pair.size > 1 && pair[1].isNotBlank()) {
                                    append(" — ")
                                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(pair[1]) }
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
                if (!all && block.m.size > COLLAPSED_SENSES) ShowMore(key, block.m.size - COLLAPSED_SENSES, expanded)
            }
        }
    }
    val phrases = hnd.flatMap { it.ph }
    if (phrases.isNotEmpty()) {
        val key = "hndph"
        val all = key in expanded
        item(key = key) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResourceText(R.string.entry_phrases), style = MaterialTheme.typography.labelLarge)
                (if (all) phrases else phrases.take(COLLAPSED_SENSES)).forEach { ph ->
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(ph.e) }
                            append(": ")
                            append(ph.m.joinToString("; ") { it.t })
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (!all && phrases.size > COLLAPSED_SENSES) ShowMore(key, phrases.size - COLLAPSED_SENSES, expanded)
            }
        }
    }
    if (wikt.isNotEmpty()) {
        item(key = "wiktvi") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResourceText(R.string.entry_vi_wiktionary), style = MaterialTheme.typography.labelLarge)
                wikt.forEach { t ->
                    Text(
                        buildAnnotatedString {
                            if (t.s.isNotBlank()) {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) { append("(${t.s}) ") }
                            }
                            append(t.t.joinToString(", "))
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.englishSection(entry: DictEntry, expanded: MutableList<String>) {
    val blocks = entry.data.pos
    if (blocks.isEmpty()) return
    item { SectionTitle(stringResourceText(R.string.entry_en)) }
    blocks.forEachIndexed { bi, block ->
        val key = "en$bi"
        val all = key in expanded
        val shown = if (all) block.s else block.s.take(COLLAPSED_SENSES)
        item(key = key) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PosLabel(block.p)
                shown.forEachIndexed { i, s ->
                    Text(
                        buildAnnotatedString {
                            append("${i + 1}. ")
                            if (s.t.isNotEmpty()) {
                                withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.secondary)) {
                                    append("(${s.t.joinToString(", ")}) ")
                                }
                            }
                            append(s.g)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    s.x.forEach { ex ->
                        Text(
                            "“$ex”",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp),
                        )
                    }
                }
                if (!all && block.s.size > COLLAPSED_SENSES) ShowMore(key, block.s.size - COLLAPSED_SENSES, expanded)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.wordNetSection(entry: DictEntry, onOpenWord: (String) -> Unit) {
    val senses = entry.data.wn.filter { it.syn.isNotEmpty() || it.ant.isNotEmpty() }
    if (senses.isEmpty()) return
    item { SectionTitle(stringResourceText(R.string.entry_synonyms)) }
    senses.take(8).forEachIndexed { i, wn ->
        item(key = "wn$i") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("(${wn.p}) ${wn.d}", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    wn.syn.forEach { w -> SuggestionChip(onClick = { onOpenWord(w) }, label = { Text(w) }) }
                    wn.ant.forEach { w ->
                        SuggestionChip(
                            onClick = { onOpenWord(w) },
                            label = { Text("≠ $w", color = MaterialTheme.colorScheme.error) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PosLabel(p: String) {
    Text(
        p,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.secondary,
    )
}

/** stringResource for use inside composable item lambdas built from LazyListScope extensions. */
@Composable
private fun stringResourceText(id: Int): String = stringResource(id)
