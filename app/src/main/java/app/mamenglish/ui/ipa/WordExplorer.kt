package app.mamenglish.ui.ipa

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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import app.mamenglish.domain.phonics.IpaText
import app.mamenglish.ui.navigation.WordExplorerRoute
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExplorerResult(
    val word: String,
    val ipa: String,
    /** Transcription as found in the source, when it was converted. */
    val sourceIpa: String?,
    val fromCourse: Boolean,
    val phonemes: List<String>,
    val syllables: List<IpaText.Syllable>,
)

data class ExplorerState(
    val query: String = "",
    val suggestions: List<String> = emptyList(),
    val loading: Boolean = false,
    val result: ExplorerResult? = null,
    val notFound: String? = null,
)

/**
 * IPA Word Explorer: reuses the course word list (app notation) and the offline dictionary
 * (Wiktionary US IPA, normalised to the app's notation). No separate word list is kept.
 */
class WordExplorerViewModel(
    saved: SavedStateHandle,
    private val content: ContentRepository,
    private val dictionary: OfflineDictionary,
) : ViewModel() {
    private val _state = MutableStateFlow(ExplorerState())
    val state: StateFlow<ExplorerState> = _state.asStateFlow()
    private var suggestJob: Job? = null

    init {
        saved.toRoute<WordExplorerRoute>().word.takeIf { it.isNotBlank() }?.let { lookup(it) }
    }

    @OptIn(FlowPreview::class)
    fun onQuery(q: String) {
        _state.update { it.copy(query = q) }
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(200)
            val course = content.search(q, limit = 5).map { it.text }
            val dict = dictionary.search(q, limit = 8).map { it.word }.filter { ' ' !in it }
            _state.update { it.copy(suggestions = (course + dict).distinctBy { w -> w.lowercase() }.take(10)) }
        }
    }

    fun lookup(word: String) {
        val w = word.trim()
        if (w.isEmpty()) return
        _state.update { it.copy(query = w, suggestions = emptyList(), loading = true, notFound = null) }
        viewModelScope.launch {
            val chart = content.ipaChart()
            val symbols = chart.symbols
            val vowels = chart.phonemes.filter { it.isVowel }.map { it.symbol }.toSet()
            val course = content.search(w, limit = 30).firstOrNull { it.text.equals(w, ignoreCase = true) }
            val (ipa, source) = when {
                course != null -> course.ipa to null
                else -> {
                    val raw = dictionary.idOf(w)?.let { dictionary.entry(it) }?.ipaUs
                    if (raw == null) null to null else IpaText.normalize(raw) to raw
                }
            }
            if (ipa == null) {
                _state.update { it.copy(loading = false, result = null, notFound = w) }
                return@launch
            }
            val result = ExplorerResult(
                word = course?.text ?: w,
                ipa = ipa,
                sourceIpa = source,
                fromCourse = course != null,
                phonemes = IpaText.tokens(ipa, symbols),
                syllables = IpaText.syllables(ipa, symbols, vowels),
            )
            _state.update { it.copy(loading = false, result = result) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { WordExplorerViewModel(createSavedStateHandle(), it.content, it.offlineDictionary) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WordExplorerScreen(
    onBack: () -> Unit,
    onOpenPhoneme: (String) -> Unit,
    vm: WordExplorerViewModel = viewModel(factory = WordExplorerViewModel.Factory),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val speak = rememberSpeakUs()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.explorer_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = vm::onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text(stringResource(R.string.explorer_hint)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.lookup(state.query) }),
                )
            }
            items(state.suggestions, key = { "s:$it" }) { s ->
                ListItem(headlineContent = { Text(s) }, modifier = Modifier.clickable { vm.lookup(s) })
            }
            if (state.loading) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            state.notFound?.let { w ->
                item { Text(stringResource(R.string.explorer_not_found, w), style = MaterialTheme.typography.bodyMedium) }
            }
            state.result?.let { r ->
                item(key = "result") {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.word, style = MaterialTheme.typography.headlineMedium)
                                    Text(r.ipa, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                }
                                FilledTonalButton(onClick = { speak(r.word, false) }) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.action_listen)) }
                                IconButton(onClick = { speak(r.word, true) }) { Icon(Icons.Rounded.SlowMotionVideo, stringResource(R.string.action_listen_slow)) }
                            }
                            Text(
                                if (r.fromCourse) stringResource(R.string.explorer_source_course)
                                else stringResource(R.string.explorer_source_dict, r.sourceIpa.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(stringResource(R.string.explorer_syllables, r.syllables.size), style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.syllables.forEach { syl ->
                                    val stressed = syl.stress == IpaText.Stress.Primary
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (stressed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    ) {
                                        Text(
                                            (if (syl.stress == IpaText.Stress.Primary) "ˈ" else if (syl.stress == IpaText.Stress.Secondary) "ˌ" else "") + syl.phonemes.joinToString(""),
                                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            fontSize = 18.sp,
                                            fontWeight = if (stressed) FontWeight.Bold else FontWeight.Normal,
                                            textDecoration = if (syl.stress == IpaText.Stress.Secondary) TextDecoration.Underline else null,
                                        )
                                    }
                                }
                            }
                            Text(stringResource(R.string.explorer_stress_note), style = MaterialTheme.typography.bodySmall)
                            Text(stringResource(R.string.explorer_phonemes), style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.phonemes.forEach { p -> AssistChip(onClick = { onOpenPhoneme(p) }, label = { Text("/$p/", fontSize = 16.sp) }) }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.width(1.dp)) }
        }
    }
}
