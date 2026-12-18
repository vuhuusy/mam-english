package app.mamenglish.ui.ipa

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.Contrast
import app.mamenglish.data.content.DiagramSet
import app.mamenglish.data.content.IpaChart
import app.mamenglish.data.content.Phoneme
import app.mamenglish.data.phonics.PhonicsOverview
import app.mamenglish.data.phonics.PhonicsRepository
import app.mamenglish.domain.phonics.PhonemeRecord
import app.mamenglish.domain.phonics.PhonemeStatus
import app.mamenglish.ui.navigation.ContrastRoute
import app.mamenglish.ui.navigation.PhonemeRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Everything the Sounds screens read: content, diagrams and live progress. */
data class SoundsState(
    val chart: IpaChart? = null,
    val diagrams: DiagramSet? = null,
    val overview: PhonicsOverview? = null,
) {
    fun status(symbol: String) = overview?.statuses?.get(symbol) ?: PhonemeStatus.NotStarted
    fun record(symbol: String): PhonemeRecord? = overview?.records?.get(symbol)
}

private fun soundsFlow(content: ContentRepository, phonics: PhonicsRepository) = combine(
    flow { emit(content.ipaChart() to content.diagrams()) },
    phonics.observeRecords(),
    phonics.observeTypeAccuracy(),
    // Due dates depend on wall-clock time, so refresh statuses every minute.
    flow { while (true) { emit(Unit); delay(60_000) } },
) { (chart, diagrams), records, types, _ ->
    SoundsState(chart, diagrams, phonics.overview(chart, records, types, phonics.now()))
}

class IpaViewModel(content: ContentRepository, phonics: PhonicsRepository) : ViewModel() {
    val state: StateFlow<SoundsState> = soundsFlow(content, phonics)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundsState())

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { IpaViewModel(it.content, it.phonics) } }
        }
    }
}

class PhonemeViewModel(saved: SavedStateHandle, content: ContentRepository, phonics: PhonicsRepository) : ViewModel() {
    val symbol: String = saved.toRoute<PhonemeRoute>().symbol
    val state: StateFlow<SoundsState> = soundsFlow(content, phonics)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundsState())

    fun phoneme(s: SoundsState): Phoneme? = s.chart?.phoneme(symbol)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { PhonemeViewModel(createSavedStateHandle(), it.content, it.phonics) } }
        }
    }
}

class ContrastViewModel(saved: SavedStateHandle, content: ContentRepository, phonics: PhonicsRepository) : ViewModel() {
    val id: String = saved.toRoute<ContrastRoute>().id
    val state: StateFlow<SoundsState> = soundsFlow(content, phonics)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SoundsState())

    fun contrast(s: SoundsState): Contrast? = s.chart?.contrasts?.firstOrNull { it.id == id }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { ContrastViewModel(createSavedStateHandle(), it.content, it.phonics) } }
        }
    }
}
