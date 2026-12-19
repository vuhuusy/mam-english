package app.mamenglish.ui.vocab

import app.mamenglish.ui.components.uiLang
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import app.mamenglish.data.db.LogStat
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.Collocation
import app.mamenglish.data.vocab.Confusable
import app.mamenglish.data.vocab.VocabExtrasRepository
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.data.vocab.VocabPrefs
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.domain.progress.Streak
import app.mamenglish.domain.srs.CardPhase
import app.mamenglish.ui.components.Pill
import app.mamenglish.ui.navigation.VocabCollectionRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// ------------------------------------------------------------------------------------------ search

data class VocabSearchState(
    val query: String = "",
    val results: List<VocabItem> = emptyList(),
    val searching: Boolean = false,
    val searched: Boolean = false,
    val recent: List<String> = emptyList(),
)

class VocabSearchViewModel(private val vocab: VocabRepository, private val prefs: VocabPrefs) : ViewModel() {
    private val _state = MutableStateFlow(VocabSearchState())
    val state: StateFlow<VocabSearchState> = combine(_state, prefs.recentSearches) { s, r -> s.copy(recent = r) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VocabSearchState())
    private var job: Job? = null

    fun onQuery(q: String) {
        _state.update { it.copy(query = q, searching = q.isNotBlank()) }
        job?.cancel()
        job = viewModelScope.launch {
            delay(180)
            val results = vocab.search(q)
            _state.update { it.copy(results = results, searching = false, searched = q.isNotBlank()) }
        }
    }

    fun remember(q: String) {
        viewModelScope.launch { prefs.addRecentSearch(q) }
    }

    fun clearRecent() {
        viewModelScope.launch { prefs.clearRecentSearches() }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabSearchViewModel(it.vocab, it.vocabPrefs) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VocabSearchScreen(
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    onOpenDictionary: (String) -> Unit,
    vm: VocabSearchViewModel = viewModel(factory = VocabSearchViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.vocab_search_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) IconButton(onClick = { vm.onQuery("") }) { Icon(Icons.Rounded.Clear, stringResource(R.string.action_clear)) }
                    },
                    placeholder = { Text(stringResource(R.string.vocab_search_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.remember(state.query) }),
                )
            }
            if (state.query.isBlank() && state.recent.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.vocab_recent), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::clearRecent) { Text(stringResource(R.string.action_clear)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.recent.forEach { r -> AssistChip(onClick = { vm.onQuery(r) }, label = { Text(r) }) }
                    }
                }
            }
            items(state.results, key = { it.id }) { item ->
                ItemRow(item) {
                    vm.remember(state.query)
                    onOpenItem(item.id)
                }
            }
            if (state.searching) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            if (state.searched && !state.searching && state.results.isEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.vocab_search_empty, state.query), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { onOpenDictionary(state.query) }) { Text(stringResource(R.string.vocab_item_dictionary)) }
                    }
                }
            }
        }
    }
}

@Composable
fun ItemRow(item: VocabItem, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(item.text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(item.meaningVi, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        trailingContent = {
            Column(horizontalAlignment = Alignment.End) {
                Pill(item.level)
                if (item.pos.isNotBlank()) Text(item.pos, style = MaterialTheme.typography.labelSmall)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

// ------------------------------------------------------------------------------------------ collections

enum class CollectionKind { Saved, Weak, Collocations, Confusables }

data class CollectionState(
    val loading: Boolean = true,
    val items: List<VocabItem> = emptyList(),
    val collocations: Map<String, List<Collocation>> = emptyMap(),
    val confusables: List<Confusable> = emptyList(),
)

class VocabCollectionViewModel(
    saved: SavedStateHandle,
    private val vocab: VocabRepository,
    private val extras: VocabExtrasRepository,
    prefs: VocabPrefs,
    study: StudyRepository,
) : ViewModel() {
    val kind: CollectionKind = runCatching { CollectionKind.valueOf(saved.toRoute<VocabCollectionRoute>().kind) }.getOrDefault(CollectionKind.Saved)

    val state: StateFlow<CollectionState> = when (kind) {
        CollectionKind.Saved -> combine(prefs.saved, flow { emit(Unit) }) { ids, _ -> CollectionState(false, vocab.items(ids.toList())) }
        // Frequently forgotten / hard words, straight from FSRS (lapses, difficulty).
        CollectionKind.Weak -> combine(study.observeWeakIds(60), flow { emit(Unit) }) { ids, _ ->
            CollectionState(false, vocab.items(ids.filter { VocabRepository.isVocabId(it) }))
        }
        CollectionKind.Collocations -> flow { emit(CollectionState(false, collocations = extras.extras().collocations)) }
        CollectionKind.Confusables -> flow { emit(CollectionState(false, confusables = extras.extras().confusables)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionState())

    /** Vocabulary ids for the words of a confusable set (for practice). */
    suspend fun idsFor(words: List<String>): List<String> = words.mapNotNull { vocab.byText(it)?.id }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabCollectionViewModel(createSavedStateHandle(), it.vocab, it.vocabExtras, it.vocabPrefs, it.study) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabCollectionScreen(
    onBack: () -> Unit,
    onOpenItem: (String) -> Unit,
    onOpenWord: (String) -> Unit,
    onPractice: (ids: String) -> Unit,
    vm: VocabCollectionViewModel = viewModel(factory = VocabCollectionViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val title = stringResource(
        when (vm.kind) {
            CollectionKind.Saved -> R.string.coll_saved
            CollectionKind.Weak -> R.string.coll_weak
            CollectionKind.Collocations -> R.string.coll_collocations
            CollectionKind.Confusables -> R.string.coll_confusables
        },
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (vm.kind) {
                CollectionKind.Saved, CollectionKind.Weak -> {
                    item {
                        Text(
                            stringResource(if (vm.kind == CollectionKind.Saved) R.string.coll_saved_body else R.string.coll_weak_body),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (state.items.isNotEmpty()) {
                        item {
                            FilledTonalButton(
                                onClick = { onPractice(state.items.take(10).joinToString(",") { it.id }) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.FitnessCenter, null)
                                Spacer(Modifier.width(6.dp))
                                Text(minOf(10, state.items.size).let { n -> pluralStringResource(R.plurals.coll_practice, n, n) })
                            }
                        }
                    } else {
                        item { Text(stringResource(R.string.coll_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    items(state.items, key = { it.id }) { ItemRow(it) { onOpenItem(it.id) } }
                }
                CollectionKind.Collocations -> {
                    item { Text(stringResource(R.string.coll_collocations_body), style = MaterialTheme.typography.bodyMedium) }
                    items(state.collocations.entries.toList(), key = { it.key }) { (head, list) ->
                        Card(onClick = { onOpenWord(head) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(14.dp)) {
                                Text(head, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                Text(list.joinToString(" · ") { it.phrase }, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                CollectionKind.Confusables -> {
                    item { Text(stringResource(R.string.coll_confusables_body), style = MaterialTheme.typography.bodyMedium) }
                    items(state.confusables, key = { it.id }) { c ->
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(c.words.joinToString(" / "), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                                Text(c.explain, style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = {
                                    scope.launch { vm.idsFor(c.words).takeIf { it.isNotEmpty() }?.let { onPractice(it.joinToString(",")) } }
                                }) { Text(stringResource(R.string.word_practice)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------ analytics

data class VocabStats(
    val encountered: Int = 0,
    val saved: Int = 0,
    val inDeck: Int = 0,
    val learning: Int = 0,
    val retained: Int = 0,
    val mastered: Int = 0,
    val due: Int = 0,
    val retention: Double? = null,
    val streak: Int = 0,
    val dimensions: List<LogStat> = emptyList(),
    val byLevel: List<Pair<String, Int>> = emptyList(),
    val byTopic: List<Pair<app.mamenglish.data.content.Bilingual, Int>> = emptyList(),
)

class VocabStatsViewModel(
    vocab: VocabRepository,
    prefs: VocabPrefs,
    study: StudyRepository,
) : ViewModel() {
    private val now = study.now()

    val state: StateFlow<VocabStats?> = combine(
        study.observeCards(),
        combine(prefs.saved, prefs.encountered) { s, e -> s to e },
        study.observeLogStats(now.minus(Duration.ofDays(30))),
        study.observeActivitySince(now.minus(Duration.ofDays(400))),
        flow { emit(vocab.index().associateBy { it.id } to vocab.categories(app.mamenglish.data.vocab.VocabGroup.TOPIC).associate { it.id to it.name }) },
    ) { cards, (saved, seen), logs, activity, (index, topics) ->
        val t = Instant.now().toEpochMilli()
        val started = cards.filter { it.reps > 0 }
        val total = logs.sumOf { it.total }
        VocabStats(
            encountered = seen.size,
            saved = saved.size,
            inDeck = cards.size,
            learning = started.count { it.phase != CardPhase.Review.value },
            retained = started.count { it.phase == CardPhase.Review.value },
            mastered = started.count { it.phase == CardPhase.Review.value && (it.stability ?: 0.0) >= 21 },
            due = cards.count { it.dueAt <= t },
            retention = if (total == 0) null else logs.sumOf { it.good }.toDouble() / total,
            streak = Streak.current(activity.map(Instant::ofEpochMilli), LocalDate.now(), ZoneId.systemDefault()),
            dimensions = logs.sortedByDescending { it.total },
            byLevel = started.groupingBy { index[it.wordId]?.level ?: "A1" }.eachCount().toSortedMap().toList(),
            byTopic = started.mapNotNull { index[it.wordId]?.topic }.groupingBy { topics[it] ?: app.mamenglish.data.content.Bilingual(it, it) }.eachCount()
                .entries.sortedByDescending { it.value }.take(6).map { it.key to it.value },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabStatsViewModel(it.vocab, it.vocabPrefs, it.study) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabStatsScreen(onBack: () -> Unit, vm: VocabStatsViewModel = viewModel(factory = VocabStatsViewModel.Factory)) {
    val s by vm.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        val st = s
        if (st == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(stringResource(R.string.stats_funnel), style = MaterialTheme.typography.titleMedium)
                val max = maxOf(1, st.encountered, st.inDeck)
                StatBar(stringResource(R.string.stats_encountered), st.encountered, max)
                StatBar(stringResource(R.string.stats_saved), st.saved, max)
                StatBar(stringResource(R.string.stats_learning), st.learning, max)
                StatBar(stringResource(R.string.stats_retained), st.retained, max)
                StatBar(stringResource(R.string.stats_mastered), st.mastered, max)
                Text(stringResource(R.string.stats_funnel_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tile(stringResource(R.string.stats_due), "${st.due}", Modifier.weight(1f))
                    Tile(stringResource(R.string.stats_retention), st.retention?.let { "${(it * 100).roundToInt()}%" } ?: "—", Modifier.weight(1f))
                    Tile(stringResource(R.string.stats_streak), "${st.streak}", Modifier.weight(1f))
                }
            }
            if (st.dimensions.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.stats_dimensions), style = MaterialTheme.typography.titleMedium)
                    st.dimensions.forEach { d ->
                        val pct = if (d.total == 0) 0f else d.good.toFloat() / d.total
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(dimensionLabel(d.exerciseType), Modifier.width(140.dp), style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(progress = { pct }, modifier = Modifier.weight(1f))
                            Text(" ${(pct * 100).roundToInt()}% (${d.total})", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (st.byLevel.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.stats_by_level), style = MaterialTheme.typography.titleMedium)
                    val max = st.byLevel.maxOf { it.second }
                    st.byLevel.forEach { (l, n) -> StatBar(l, n, max) }
                }
            }
            if (st.byTopic.isNotEmpty()) {
                item {
                    Text(stringResource(R.string.stats_by_topic), style = MaterialTheme.typography.titleMedium)
                    val max = st.byTopic.maxOf { it.second }
                    val lang = uiLang()
                    st.byTopic.forEach { (t, n) -> StatBar(t.pick(lang), n, max) }
                }
            }
        }
    }
}

@Composable
private fun dimensionLabel(type: String) = when (type) {
    "MeaningChoice", "Meaning" -> stringResource(R.string.dim_meaning)
    "WordChoice", "Typing" -> stringResource(R.string.dim_word)
    "ListeningChoice", "Listening" -> stringResource(R.string.dim_listening)
    "Recall" -> stringResource(R.string.act_recall)
    "Context" -> stringResource(R.string.act_context)
    "FillBlank" -> stringResource(R.string.act_fill)
    "WordForm" -> stringResource(R.string.act_form)
    else -> type
}

@Composable
private fun StatBar(label: String, value: Int, max: Int) {
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(140.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        LinearProgressIndicator(progress = { value.toFloat() / max.coerceAtLeast(1) }, modifier = Modifier.weight(1f))
        Text("  $value", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
