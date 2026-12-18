package app.mamenglish.ui.dictionary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.Word
import app.mamenglish.data.dictionary.CambridgeApiClient
import app.mamenglish.data.dictionary.CambridgeEntry
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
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
    val results: List<Word> = emptyList(),
    val expandedId: String? = null,
    val apiEnabled: Boolean = false,
    val cambridge: CambridgeState = CambridgeState.Idle,
)

@OptIn(FlowPreview::class)
class DictionaryViewModel(
    private val content: ContentRepository,
    private val cambridge: CambridgeApiClient,
) : ViewModel() {

    private val _state = MutableStateFlow(DictionaryUiState(apiEnabled = cambridge.isEnabled))
    val state: StateFlow<DictionaryUiState> = _state.asStateFlow()
    private val queries = MutableStateFlow("")
    private var apiJob: Job? = null

    init {
        queries.debounce(150).distinctUntilChanged().onEach { q ->
            val results = content.search(q)
            _state.update { it.copy(results = results, expandedId = results.singleOrNull()?.id) }
        }.launchIn(viewModelScope)
    }

    fun onQueryChange(q: String) {
        _state.update { it.copy(query = q, cambridge = CambridgeState.Idle) }
        queries.value = q
    }

    fun toggle(id: String) = _state.update { it.copy(expandedId = if (it.expandedId == id) null else id) }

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
            initializer { container.let { DictionaryViewModel(it.content, it.cambridgeApi) } }
        }
    }
}
