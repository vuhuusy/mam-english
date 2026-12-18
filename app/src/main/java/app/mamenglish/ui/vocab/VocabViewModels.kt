package app.mamenglish.ui.vocab

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.mamenglish.container
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.CEFR_LEVELS
import app.mamenglish.data.vocab.VocabCategory
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.data.vocab.VocabIndexRow
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.ui.navigation.VocabItemRoute
import app.mamenglish.ui.navigation.VocabListRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryProgress(val category: VocabCategory, val total: Int, val learned: Int)

data class VocabHomeState(
    val loading: Boolean = true,
    val level: String = "A1",
    val group: VocabGroup = VocabGroup.TOPIC,
    val categories: List<CategoryProgress> = emptyList(),
    val levelTotal: Int = 0,
    val levelLearned: Int = 0,
    val total: Int = 0,
)

class VocabHomeViewModel(vocab: VocabRepository, study: StudyRepository) : ViewModel() {
    private val selection = MutableStateFlow(CEFR_LEVELS.first() to VocabGroup.TOPIC)

    private val data = flow {
        val index = vocab.index()
        emit(index to VocabGroup.entries.associateWith { vocab.categories(it) })
    }

    val state: StateFlow<VocabHomeState> = combine(data, study.observeCardIds(), selection) { (index, cats), cardIds, (level, group) ->
        val learned = cardIds.toHashSet()
        val atLevel = index.filter { it.level == level }
        val byKey: Map<String, List<VocabIndexRow>> = atLevel.groupBy { it.key(group) }
        VocabHomeState(
            loading = false,
            level = level,
            group = group,
            categories = cats[group].orEmpty().mapNotNull { c ->
                val rows = byKey[c.id] ?: return@mapNotNull null
                CategoryProgress(c, rows.size, rows.count { it.id in learned })
            }.sortedByDescending { it.total },
            levelTotal = atLevel.size,
            levelLearned = atLevel.count { it.id in learned },
            total = index.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VocabHomeState())

    fun select(level: String? = null, group: VocabGroup? = null) {
        val (l, g) = selection.value
        selection.value = (level ?: l) to (group ?: g)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabHomeViewModel(it.vocab, it.study) } }
        }
    }
}

data class VocabListState(
    val loading: Boolean = true,
    val category: VocabCategory? = null,
    val level: String = "",
    val group: VocabGroup = VocabGroup.TOPIC,
    val items: List<VocabItem> = emptyList(),
    val learned: Set<String> = emptySet(),
    val newPerSession: Int = 10,
)

class VocabListViewModel(
    saved: SavedStateHandle,
    vocab: VocabRepository,
    study: StudyRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val route = saved.toRoute<VocabListRoute>()
    private val group = VocabGroup.of(route.group)

    private val items = flow {
        emit(vocab.category(group, route.key) to vocab.items(vocab.ids(route.level, group, route.key)))
    }

    val state: StateFlow<VocabListState> = combine(items, study.observeCardIds(), settings.settings) { (category, list), ids, s ->
        VocabListState(false, category, route.level, group, list, ids.toHashSet(), s.newPerSession)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VocabListState(level = route.level, group = group))

    fun setNewPerSession(n: Int) {
        viewModelScope.launch { settings.setNewPerSession(n) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabListViewModel(createSavedStateHandle(), it.vocab, it.study, it.settings) } }
        }
    }
}

data class VocabItemState(val loading: Boolean = true, val item: VocabItem? = null, val learned: Boolean = false)

/** One vocabulary item, opened from the word-of-the-day widget. */
class VocabItemViewModel(saved: SavedStateHandle, vocab: VocabRepository, study: StudyRepository) : ViewModel() {
    private val id = saved.toRoute<VocabItemRoute>().id

    val state: StateFlow<VocabItemState> = combine(flow { emit(vocab.items(listOf(id)).firstOrNull()) }, study.observeCardIds()) { item, ids ->
        VocabItemState(false, item, id in ids)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VocabItemState())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { VocabItemViewModel(createSavedStateHandle(), it.vocab, it.study) } }
        }
    }
}
