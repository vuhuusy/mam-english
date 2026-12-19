package app.mamenglish.ui.vocab

import app.mamenglish.platform.SLOW_FACTOR
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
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
import app.mamenglish.ui.components.uiLang
import androidx.compose.ui.platform.LocalContext
import app.mamenglish.ui.components.formatDue
import app.mamenglish.container
import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.dictionary.pack.DictEntry
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import app.mamenglish.data.dictionary.pack.SentencePair
import app.mamenglish.data.settings.Accent
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.Collocation
import app.mamenglish.data.vocab.Confusable
import app.mamenglish.data.vocab.SynonymGroup
import app.mamenglish.data.vocab.VocabExtrasRepository
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.data.vocab.VocabPrefs
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.data.vocab.WordFamily
import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.ui.components.LocalSettings
import app.mamenglish.ui.components.LocalSpeaker
import app.mamenglish.ui.components.Pill
import app.mamenglish.ui.navigation.VocabItemRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

data class FamilyIpa(val word: String, val ipa: String?)

data class WordDetail(
    val item: VocabItem,
    /** From the dictionary pack when installed. */
    val entry: DictEntry?,
    val sentences: List<SentencePair>,
    val collocations: List<Collocation>,
    val family: WordFamily?,
    val familyIpa: Map<String, String?>,
    val synonyms: SynonymGroup?,
    val confusables: List<Confusable>,
    val expressions: List<VocabItem>,
    val related: List<VocabItem>,
)

data class WordDetailState(
    val loading: Boolean = true,
    val detail: WordDetail? = null,
    val saved: Boolean = false,
    val card: CardEntity? = null,
)

class WordDetailViewModel(
    saved: SavedStateHandle,
    private val vocab: VocabRepository,
    private val extras: VocabExtrasRepository,
    private val dictionary: OfflineDictionary,
    private val prefs: VocabPrefs,
    private val study: StudyRepository,
) : ViewModel() {
    /** Either a vocabulary id or "t:<text>" to look a word up by its spelling. */
    private val routeId: String = saved.toRoute<VocabItemRoute>().id
    val lookupText: String? = routeId.takeIf { it.startsWith(TEXT_PREFIX) }?.removePrefix(TEXT_PREFIX)
    private val id = MutableStateFlow(routeId)
    private val detail = MutableStateFlow<WordDetail?>(null)
    private val loaded = MutableStateFlow(false)

    val state: StateFlow<WordDetailState> = combine(detail, loaded, prefs.saved, study.observeCards(), id) { d, l, s, cards, wid ->
        WordDetailState(loading = !l, detail = d, saved = wid in s, card = cards.firstOrNull { it.wordId == wid })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WordDetailState())

    init {
        viewModelScope.launch {
            val item = if (lookupText != null) vocab.byText(lookupText) else vocab.items(listOf(routeId)).firstOrNull()
            if (item != null) {
                id.value = item.id
                val id = item.id
                prefs.markEncountered(id) // "encountered" only; never counted as learning progress
                val head = item.text
                val entry = dictionary.idOf(head)?.let { dictionary.entry(it) }
                val family = extras.family(head)
                detail.value = WordDetail(
                    item = item,
                    entry = entry,
                    sentences = dictionary.sentences(head, 6).filter { !it.en.equals(item.exampleEn, true) }.take(4),
                    collocations = extras.collocations(head),
                    family = family,
                    familyIpa = family?.members?.associate { m ->
                        m.word to dictionary.idOf(m.word)?.let { dictionary.entry(it) }?.ipaUs
                    }.orEmpty(),
                    synonyms = extras.synonyms(head),
                    confusables = extras.confusables(head),
                    expressions = if (item.type == "word") vocab.expressionsWith(head) else emptyList(),
                    related = vocab.items(vocab.relatedIds(id)),
                )
            }
            loaded.value = true
        }
    }

    fun toggleSaved() {
        val wid = id.value
        viewModelScope.launch { prefs.toggleSaved(wid) }
    }

    fun addToDeck() {
        val wid = id.value
        viewModelScope.launch { study.addToDeck(wid) }
    }

    companion object {
        const val TEXT_PREFIX = "t:"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                container.let { WordDetailViewModel(createSavedStateHandle(), it.vocab, it.vocabExtras, it.offlineDictionary, it.vocabPrefs, it.study) }
            }
        }
    }
}

/** Highlights [word] (and simple inflections: words starting with it) inside [sentence]. */
fun highlightTarget(sentence: String, word: String, color: Color): AnnotatedString = buildAnnotatedString {
    val stem = word.lowercase().let { if (it.length > 4 && it.endsWith("e")) it.dropLast(1) else it }
    val regex = Regex("\\b" + Regex.escape(stem) + "[a-z]*", RegexOption.IGNORE_CASE)
    var i = 0
    regex.findAll(sentence).forEach { m ->
        append(sentence.substring(i, m.range.first))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold)) { append(m.value) }
        i = m.range.last + 1
    }
    append(sentence.substring(i))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordDetailScreen(
    onBack: () -> Unit,
    onOpenDictionary: (word: String) -> Unit,
    onOpenList: (level: String, topic: String) -> Unit,
    onPractice: (ids: String) -> Unit,
    onOpenItem: (id: String) -> Unit,
    onOpenWord: (text: String) -> Unit,
    vm: WordDetailViewModel = viewModel(factory = WordDetailViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val d = state.detail
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(d?.item?.text.orEmpty(), maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
                actions = {
                    IconButton(onClick = vm::toggleSaved) {
                        Icon(
                            if (state.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            stringResource(if (state.saved) R.string.word_unsave else R.string.word_save),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (state.loading) {
                    CircularProgressIndicator()
                } else {
                    // Fallback: not in the graded list – offer the full offline dictionary instead.
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.vocab_item_missing))
                        vm.lookupText?.let { t -> OutlinedButton(onClick = { onOpenDictionary(t) }) { Text(stringResource(R.string.vocab_item_dictionary)) } }
                    }
                }
            }
            return@Scaffold
        }
        val item = d.item
        val accent = MaterialTheme.colorScheme.primary
        val uiLangEn = uiLang() == app.mamenglish.data.content.ExplainLang.EN
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") { Header(d, state, onOpenDictionary, vm::addToDeck, { onPractice(item.id) }) }
            item(key = "meaning") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(item.meaningVi, style = MaterialTheme.typography.titleLarge)
                    if (item.meaningEn.isNotBlank()) Text(item.meaningEn, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item(key = "examples") {
                val examples = buildList {
                    if (item.exampleEn.isNotBlank()) add(SentencePair(item.exampleEn, item.exampleVi))
                    addAll(d.sentences)
                }.take(5)
                if (examples.isNotEmpty()) {
                    Section(stringResource(R.string.word_examples, examples.size), initiallyOpen = true) {
                        examples.forEachIndexed { i, s -> ExampleRow(s, item.text, accent, fromCorpus = i > 0 || item.exampleEn.isBlank()) }
                    }
                }
            }
            d.entry?.let { e ->
                val senses = e.data.pos.filter { it.of == null }.flatMap { b -> b.s.take(3).map { b.p to it.g } }
                val hnd = e.data.hnd.filter { it.e == null }.flatMap { b -> b.m.take(4).map { (b.p ?: "") to it.t } }.filter { it.second.isNotBlank() }
                if (senses.size + hnd.size > 1) {
                    item(key = "meanings") {
                        Section(stringResource(R.string.word_more_meanings, senses.size + hnd.size)) {
                            hnd.take(8).forEach { (p, t) -> MeaningRow(p, t) }
                            if (hnd.isNotEmpty() && senses.isNotEmpty()) HorizontalDivider()
                            senses.take(8).forEach { (p, g) -> MeaningRow(p, g) }
                        }
                    }
                }
            }
            if (uiLangEn && (d.family != null || d.synonyms != null || d.confusables.isNotEmpty())) {
                item(key = "vinote") {
                    Text(stringResource(R.string.content_vi_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (d.collocations.isNotEmpty()) {
                item(key = "colloc") {
                    Section(stringResource(R.string.word_collocations, d.collocations.size), initiallyOpen = true) {
                        d.collocations.forEach { c -> CollocationRow(c, accent) }
                    }
                }
            }
            d.family?.let { f ->
                item(key = "family") {
                    Section(stringResource(R.string.word_family, f.members.size)) {
                        f.members.forEach { m ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onOpenWord(m.word) }.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        buildAnnotatedString {
                                            withStyle(SpanStyle(fontWeight = if (m.word.equals(item.text, true)) FontWeight.Bold else FontWeight.Normal)) { append(m.word) }
                                            append("  ")
                                            withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)) { append(m.pos) }
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(listOfNotNull(d.familyIpa[m.word], m.vi).joinToString("  ·  "), style = MaterialTheme.typography.bodySmall)
                                }
                                SpeakIcon(m.word)
                            }
                        }
                        Text(f.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(key = "syn") { SynonymSection(d, onOpenWord) }
            if (d.expressions.isNotEmpty() || d.entry?.data?.hnd?.any { it.ph.isNotEmpty() } == true) {
                item(key = "expr") {
                    val phrases = d.entry?.data?.hnd?.flatMap { it.ph }.orEmpty().take(6)
                    Section(stringResource(R.string.word_expressions, d.expressions.size + phrases.size)) {
                        d.expressions.forEach { x ->
                            Column(Modifier.fillMaxWidth().clickable { onOpenItem(x.id) }.padding(vertical = 2.dp)) {
                                Text(x.text, style = MaterialTheme.typography.titleSmall, color = accent)
                                Text(x.meaningVi, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        phrases.filter { p -> d.expressions.none { it.text.equals(p.e.removePrefix("to "), true) } }.forEach { p ->
                            Column(Modifier.padding(vertical = 2.dp)) {
                                Text(p.e, style = MaterialTheme.typography.titleSmall)
                                Text(p.m.joinToString("; ") { it.t }, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            if (d.confusables.isNotEmpty()) {
                item(key = "mistakes") {
                    Section(stringResource(R.string.word_mistakes), initiallyOpen = true) {
                        d.confusables.forEach { c ->
                            Text(c.words.joinToString(" / "), style = MaterialTheme.typography.titleSmall, color = accent)
                            Text(c.explain, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            item(key = "practice") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onPractice(item.id) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.FitnessCenter, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.word_practice))
                    }
                    OutlinedButton(onClick = { onOpenList(item.level, item.topic) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.vocab_item_study_topic))
                    }
                }
            }
            if (d.related.isNotEmpty()) {
                item(key = "related") {
                    Section(stringResource(R.string.word_related), initiallyOpen = true) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            d.related.forEach { r -> AssistChip(onClick = { onOpenItem(r.id) }, label = { Text(r.text) }) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(d: WordDetail, state: WordDetailState, onOpenDictionary: (String) -> Unit, onAdd: () -> Unit, onPractice: () -> Unit) {
    val item = d.item
    val speaker = LocalSpeaker.current
    val rate = LocalSettings.current.speechRate
    val us = d.entry?.ipaUs ?: item.ipa.takeIf { it.isNotBlank() }
    val uk = d.entry?.ipaUk
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(item.text, style = MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (item.pos.isNotBlank()) Pill(item.pos)
            Pill(item.level)
            frequencyLabel(item, d)?.let { Pill(stringResource(it)) }
        }
        PronunciationRow("US", us) { slow -> speaker?.speak(item.text, Accent.US, if (slow) rate * SLOW_FACTOR else rate) }
        if (uk != null && uk != us) PronunciationRow("UK", uk) { slow -> speaker?.speak(item.text, Accent.UK, if (slow) rate * SLOW_FACTOR else rate) }
        // Learning status comes from FSRS reviews only.
        val card = state.card
        val status = when {
            card == null -> R.string.word_status_new
            card.reps == 0 -> R.string.word_status_added
            card.phase == CardPhase.Review.value && (card.stability ?: 0.0) >= 21 -> R.string.word_status_retained
            card.phase == CardPhase.Review.value -> R.string.word_status_reviewing
            else -> R.string.word_status_learning
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (card != null) Icon(Icons.Rounded.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(status), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            card?.takeIf { it.reps > 0 }?.let {
                Text(
                    stringResource(R.string.word_next_due, formatDue(LocalContext.current.resources, it.dueAt, Instant.now().toEpochMilli())),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (card == null) {
                FilledTonalButton(onClick = onAdd) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.word_mark_learning))
                }
            } else {
                FilledTonalButton(onClick = onPractice) { Text(stringResource(R.string.word_practice)) }
            }
            if (item.type == "word") {
                OutlinedButton(onClick = { onOpenDictionary(item.text) }) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.vocab_item_dictionary))
                }
            }
        }
    }
}

/** Coarse usage band from the word's position in the frequency-ordered course. */
private fun frequencyLabel(item: VocabItem, d: WordDetail): Int? = when (item.level) {
    "A1", "A2" -> R.string.freq_very_common
    "B1", "B2" -> R.string.freq_common
    "C1" -> R.string.freq_less_common
    "C2" -> R.string.freq_rare
    else -> null
}

@Composable
private fun PronunciationRow(label: String, ipa: String?, speak: (slow: Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
        Text(ipa ?: "—", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        IconButton(onClick = { speak(false) }) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.cd_listen_accent, label)) }
        IconButton(onClick = { speak(true) }) { Icon(Icons.Rounded.SlowMotionVideo, stringResource(R.string.cd_listen_slow_accent, label)) }
    }
}

@Composable
fun SpeakIcon(text: String) {
    val speaker = LocalSpeaker.current
    val s = LocalSettings.current
    IconButton(onClick = { speaker?.speak(text, s.accent, s.speechRate) }) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen))
    }
}

@Composable
private fun ExampleRow(s: SentencePair, word: String, accent: Color, fromCorpus: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(highlightTarget(s.en, word, accent), style = MaterialTheme.typography.bodyLarge)
            if (s.vi.isNotBlank()) Text(s.vi, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontStyle = FontStyle.Italic)
            if (fromCorpus) Text(stringResource(R.string.word_example_source), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
        SpeakIcon(s.en)
    }
}

@Composable
private fun MeaningRow(pos: String, text: String) {
    Row(Modifier.fillMaxWidth()) {
        if (pos.isNotBlank()) Text(pos, style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic, modifier = Modifier.width(64.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CollocationRow(c: Collocation, accent: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(c.phrase, style = MaterialTheme.typography.titleSmall, color = accent)
            Text(c.vi, style = MaterialTheme.typography.bodySmall)
            Text(c.en, style = MaterialTheme.typography.bodyMedium)
            Text(c.exVi, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SpeakIcon(c.en)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SynonymSection(d: WordDetail, onOpenWord: (String) -> Unit) {
    val group = d.synonyms
    val wn = d.entry?.data?.wn.orEmpty()
    val syn = wn.flatMap { it.syn }.filterNot { it.equals(d.item.text, true) || ' ' in it }.distinct().take(8)
    val ant = wn.flatMap { it.ant }.distinct().take(6)
    if (group == null && syn.isEmpty() && ant.isEmpty()) return
    Section(stringResource(R.string.word_synonyms)) {
        if (group != null) {
            if (group.overview.isNotBlank()) Text(group.overview, style = MaterialTheme.typography.bodyMedium)
            group.items.forEach { n ->
                Column(Modifier.fillMaxWidth().clickable { onOpenWord(n.word) }.padding(vertical = 2.dp)) {
                    Text(
                        n.word,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = if (n.word.equals(d.item.text, true)) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(n.note, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            Text(stringResource(R.string.word_synonyms_wordnet), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (group == null && syn.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { syn.forEach { AssistChip(onClick = { onOpenWord(it) }, label = { Text(it) }) } }
        }
        if (ant.isNotEmpty()) {
            Text(stringResource(R.string.word_antonyms), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { ant.forEach { AssistChip(onClick = { onOpenWord(it) }, label = { Text(it) }) } }
        }
    }
}

/** Collapsible section (progressive disclosure): only the essentials are open by default. */
@Composable
private fun Section(title: String, initiallyOpen: Boolean = false, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        AnimatedVisibility(open) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }
        HorizontalDivider()
    }
}
