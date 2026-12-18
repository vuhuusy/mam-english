package app.mamenglish.ui.ipa

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.IpaChart
import app.mamenglish.data.content.MinimalPair
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

class IpaViewModel(content: ContentRepository) : ViewModel() {
    val chart: StateFlow<IpaChart?> = flow { emit(content.ipaChart()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { IpaViewModel(container.content) }
        }
    }
}

data class PairRound(val pair: MinimalPair, val spokenIsA: Boolean, val chosenA: Boolean? = null) {
    val spoken get() = if (spokenIsA) pair.a else pair.b
    val correct get() = chosenA != null && chosenA == spokenIsA
}

data class MinimalPairsState(
    val round: PairRound? = null,
    val index: Int = 0,
    val total: Int = ROUNDS,
    val score: Int = 0,
    val finished: Boolean = false,
) {
    companion object {
        const val ROUNDS = 12
    }
}

/**
 * Perceptual discrimination drill: hear one word of a minimal pair (ship/sheep) and pick which.
 * Contrasts are mixed within a session (interleaving) because the skill being trained is telling
 * similar sounds apart, which blocked practice of a single contrast doesn't exercise.
 */
class MinimalPairsViewModel(
    private val content: ContentRepository,
    private val random: Random = Random.Default,
) : ViewModel() {
    private val _state = MutableStateFlow(MinimalPairsState())
    val state: StateFlow<MinimalPairsState> = _state.asStateFlow()
    private var rounds: List<PairRound> = emptyList()

    init {
        restart()
    }

    fun restart() {
        viewModelScope.launch {
            val pairs = content.ipaChart().minimalPairs
            rounds = List(MinimalPairsState.ROUNDS) { PairRound(pairs.random(random), random.nextBoolean()) }
            _state.value = MinimalPairsState(round = rounds.first(), total = rounds.size)
        }
    }

    fun choose(a: Boolean) {
        val s = _state.value
        val r = s.round ?: return
        if (r.chosenA != null) return
        val answered = r.copy(chosenA = a)
        _state.update { it.copy(round = answered, score = it.score + if (answered.correct) 1 else 0) }
    }

    fun next() {
        val s = _state.value
        val nextIndex = s.index + 1
        if (nextIndex >= rounds.size) {
            _state.update { it.copy(finished = true) }
        } else {
            _state.update { it.copy(index = nextIndex, round = rounds[nextIndex]) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { MinimalPairsViewModel(container.content) }
        }
    }
}
