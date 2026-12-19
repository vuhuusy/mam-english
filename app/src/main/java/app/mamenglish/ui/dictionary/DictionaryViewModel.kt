package app.mamenglish.ui.dictionary

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.BuildConfig
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.Word
import app.mamenglish.data.dictionary.SearchHistory
import app.mamenglish.data.dictionary.pack.DictHit
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


data class DictionaryUiState(
    val query: String = "",
    /** Course vocabulary matches (always available, also without the pack). */
    val courseResults: List<Word> = emptyList(),
    /** Offline pack matches. */
    val packResults: List<DictHit> = emptyList(),
    val expandedId: String? = null,
    val pack: DictionaryPackManager.State = DictionaryPackManager.State.Checking,
    val packUrlConfigured: Boolean = BuildConfig.DICT_PACK_URL.isNotBlank(),
    /** The query has Vietnamese letters: nothing is searched, the screen explains why. */
    val vietnameseInput: Boolean = false,
    val recent: List<String> = emptyList(),
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DictionaryViewModel(
    private val content: ContentRepository,
    private val packs: DictionaryPackManager,
    private val offline: OfflineDictionary,
    private val history: SearchHistory,
) : ViewModel() {

    private val _state = MutableStateFlow(DictionaryUiState())
    val state: StateFlow<DictionaryUiState> = _state.asStateFlow()
    private val queries = MutableStateFlow("")

    init {
        packs.state.onEach { s -> _state.update { it.copy(pack = s) } }.launchIn(viewModelScope)
        history.recent.onEach { r -> _state.update { it.copy(recent = r) } }.launchIn(viewModelScope)

        // Re-run the search when the query changes or a pack gets installed/replaced.
        combine(queries.debounce(150).distinctUntilChanged(), packs.generation) { q, _ -> q }
            .mapLatest { q ->
                if (OfflineDictionary.looksVietnamese(q)) emptyList<Word>() to emptyList()
                else content.search(q, limit = 8) to offline.search(q)
            }
            .onEach { (course, hits) ->
                _state.update {
                    it.copy(
                        courseResults = course,
                        packResults = hits,
                        expandedId = if (hits.isEmpty()) course.singleOrNull()?.id else null,
                    )
                }
            }
            .launchIn(viewModelScope)
    }

    fun onQueryChange(q: String) {
        _state.update { it.copy(query = q, vietnameseInput = OfflineDictionary.looksVietnamese(q)) }
        queries.value = q
    }

    /** Remembers a word the learner opened, for the recent list. */
    fun onOpened(word: String) {
        viewModelScope.launch { history.add(word) }
    }

    fun clearHistory() {
        viewModelScope.launch { history.clear() }
    }

    fun toggle(id: String) = _state.update { it.copy(expandedId = if (it.expandedId == id) null else id) }

    fun importPack(uri: Uri) = packs.importFrom(uri)
    fun downloadPack() = packs.download(BuildConfig.DICT_PACK_URL)
    fun cancelPack() = packs.cancel()

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                container.let { DictionaryViewModel(it.content, it.dictionaryPack, it.offlineDictionary, it.dictionaryHistory) }
            }
        }
    }
}
