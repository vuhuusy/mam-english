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
import app.mamenglish.data.dictionary.CambridgeApiClient
import app.mamenglish.data.dictionary.CambridgeEntry
import app.mamenglish.data.dictionary.pack.DictHit
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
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

sealed interface CambridgeState {
    data object Idle : CambridgeState
    data object Loading : CambridgeState
    data class Loaded(val entry: CambridgeEntry) : CambridgeState
    data object NotFound : CambridgeState
    data class Failed(val message: String) : CambridgeState
}

data class DictionaryUiState(
    val query: String = "",
    /** Course vocabulary matches (always available, also without the pack). */
    val courseResults: List<Word> = emptyList(),
    /** Offline pack matches. */
    val packResults: List<DictHit> = emptyList(),
    val expandedId: String? = null,
    val apiEnabled: Boolean = false,
    val cambridge: CambridgeState = CambridgeState.Idle,
    val pack: DictionaryPackManager.State = DictionaryPackManager.State.Checking,
    val packUrlConfigured: Boolean = BuildConfig.DICT_PACK_URL.isNotBlank(),
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DictionaryViewModel(
    private val content: ContentRepository,
    private val cambridge: CambridgeApiClient,
    private val packs: DictionaryPackManager,
    private val offline: OfflineDictionary,
) : ViewModel() {

    private val _state = MutableStateFlow(DictionaryUiState(apiEnabled = cambridge.isEnabled))
    val state: StateFlow<DictionaryUiState> = _state.asStateFlow()
    private val queries = MutableStateFlow("")
    private var apiJob: Job? = null

    init {
        packs.state.onEach { s -> _state.update { it.copy(pack = s) } }.launchIn(viewModelScope)

        // Re-run the search when the query changes or a pack gets installed/replaced.
        combine(queries.debounce(150).distinctUntilChanged(), packs.generation) { q, _ -> q }
            .mapLatest { q -> content.search(q, limit = 8) to offline.search(q) }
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
        _state.update { it.copy(query = q, cambridge = CambridgeState.Idle) }
        queries.value = q
    }

    fun toggle(id: String) = _state.update { it.copy(expandedId = if (it.expandedId == id) null else id) }

    fun importPack(uri: Uri) = packs.importFrom(uri)
    fun downloadPack() = packs.download(BuildConfig.DICT_PACK_URL)
    fun cancelPack() = packs.cancel()

    /** In-app Cambridge entry; only reachable when an API key was configured at build time. */
    fun lookupCambridge() {
        val q = _state.value.query.trim()
        if (q.isEmpty() || !cambridge.isEnabled) return
        apiJob?.cancel()
        _state.update { it.copy(cambridge = CambridgeState.Loading) }
        apiJob = viewModelScope.launch {
            val next: CambridgeState = cambridge.searchFirst(q).fold(
                onSuccess = { entry -> entry?.let { CambridgeState.Loaded(it) } ?: CambridgeState.NotFound },
                onFailure = { CambridgeState.Failed(it.message ?: it.javaClass.simpleName) },
            )
            _state.update { it.copy(cambridge = next) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                container.let { DictionaryViewModel(it.content, it.cambridgeApi, it.dictionaryPack, it.offlineDictionary) }
            }
        }
    }
}
