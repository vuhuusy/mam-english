package app.mamenglish.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.LexiconRepository
import app.mamenglish.domain.practice.Exercise
import app.mamenglish.domain.practice.ExercisePlanner
import app.mamenglish.domain.practice.ExerciseType
import app.mamenglish.domain.practice.Grader
import app.mamenglish.domain.practice.Interleaver
import app.mamenglish.ui.exercise.AnswerChecker
import app.mamenglish.ui.exercise.AnswerState
import app.mamenglish.ui.exercise.ExerciseState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.random.Random

enum class ReviewPhase { Loading, Ready, Empty, Active, Done }

data class ReviewUiState(
    val phase: ReviewPhase = ReviewPhase.Loading,
    val exercise: ExerciseState? = null,
    val done: Int = 0,
    val total: Int = 0,
    val correct: Int = 0,
    val nextDue: Instant? = null,
    /** Ready phase: how many cards are due and how many the learner chose for this session (0 = all). */
    val dueCount: Int = 0,
    val sessionSize: Int = 20,
)

/**
 * Daily review session: due cards from FSRS, interleaved across topics, each shown in a format
 * matched to its current stability. Every answer is graded automatically and written back
 * immediately, so quitting mid-session loses nothing.
 */
class ReviewViewModel(
    private val lexicon: LexiconRepository,
    private val study: StudyRepository,
    private val settings: SettingsRepository,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewUiState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private val queue = ArrayDeque<Exercise>()
    /** Distractor pools per due word: (same topic, wider). Precomputed so retries can be built synchronously. */
    private var pools: Map<String, Pair<List<String>, List<String>>> = emptyMap()
    private val requeued = HashSet<String>()

    init {
        prepare()
    }

    /** Shows how many cards are due and lets the learner pick the session size before starting. */
    fun prepare() {
        viewModelScope.launch {
            _state.value = ReviewUiState()
            val due = study.observeDueCount(study.now()).first()
            val size = settings.settings.first().reviewSessionSize
            _state.value = if (due == 0) {
                ReviewUiState(phase = ReviewPhase.Empty, nextDue = nextDue())
            } else {
                ReviewUiState(phase = ReviewPhase.Ready, dueCount = due, sessionSize = size)
            }
        }
    }

    fun chooseSize(size: Int) {
        _state.update { it.copy(sessionSize = size) }
        viewModelScope.launch { settings.setReviewSessionSize(size) }
    }

    fun start() {
        val size = _state.value.sessionSize
        viewModelScope.launch {
            _state.value = ReviewUiState(sessionSize = size)
            val limit = if (size <= 0) MAX_SESSION else size
            val dueCards = study.dueCards(limit)
            val words = lexicon.words(dueCards.map { it.wordId }).associateBy { it.id }
            val due = dueCards.filter { it.wordId in words }
            if (due.isEmpty()) {
                _state.value = ReviewUiState(phase = ReviewPhase.Empty, nextDue = nextDue())
                return@launch
            }
            pools = words.values.associate { it.id to lexicon.distractorPools(it, random) }
            queue.clear()
            requeued.clear()
            Interleaver.interleave(due) { words.getValue(it.wordId).topic }.forEach { card ->
                val word = words.getValue(card.wordId)
                var type = ExercisePlanner.typeFor(if (card.reps == 0) null else card.stability, random)
                // Typing a whole idiom, proverb or sentence is spelling practice, not recall: cap at choosing.
                if (type == ExerciseType.Typing && word.kind != "word") type = ExerciseType.WordChoice
                queue.addLast(build(type, card.wordId))
            }
            _state.value = ReviewUiState(phase = ReviewPhase.Active, total = queue.size)
            showNext()
        }
    }

    private fun build(type: ExerciseType, wordId: String): Exercise {
        val (sameTopic, wider) = pools[wordId] ?: (emptyList<String>() to emptyList())
        return ExercisePlanner.build(type, wordId, sameTopic, wider, random)
    }

    private fun showNext() {
        val next = queue.removeFirstOrNull()
        if (next == null) {
            viewModelScope.launch {
                _state.update { it.copy(phase = ReviewPhase.Done, exercise = null, nextDue = nextDue()) }
            }
            return
        }
        viewModelScope.launch {
            val target = lexicon.word(next.targetId) ?: return@launch showNext()
            _state.update {
                it.copy(exercise = ExerciseState(next, target, lexicon.words(next.optionIds), System.currentTimeMillis()))
            }
        }
    }

    fun choose(optionId: String) = answer { AnswerChecker.choose(it, optionId) }
    fun type(text: String) = answer { AnswerChecker.type(it, text) }

    private inline fun answer(check: (ExerciseState) -> AnswerState) {
        val ex = _state.value.exercise ?: return
        if (ex.answer != null) return
        val result = check(ex)
        val elapsed = System.currentTimeMillis() - ex.startedAtMs
        val rating = Grader.rate(ex.exercise.type, result.correct, result.nearMiss, elapsed)
        val isRequeue = ex.target.id in requeued

        if (!result.correct && !isRequeue) {
            // One in-session retry in an easier format; FSRS has already scheduled the relearning step.
            requeued += ex.target.id
            queue.addLast(build(ExerciseType.MeaningChoice, ex.target.id))
        }
        _state.update {
            it.copy(
                exercise = ex.copy(answer = result),
                done = it.done + 1,
                total = it.done + 1 + queue.size,
                correct = it.correct + if (result.correct) 1 else 0,
            )
        }
        viewModelScope.launch { study.recordReview(ex.target.id, rating, ex.exercise.type, elapsed) }
    }

    fun continueAfterAnswer() = showNext()

    /** The tab keeps its ViewModel alive; pick up cards that became due while we were away. */
    fun refreshIfIdle() {
        val phase = _state.value.phase
        if (phase == ReviewPhase.Empty || phase == ReviewPhase.Done || phase == ReviewPhase.Ready) prepare()
    }

    private suspend fun nextDue(): Instant? =
        study.observeNextDue(study.now()).first()?.let(Instant::ofEpochMilli)

    companion object {
        private const val MAX_SESSION = 500
        val SESSION_SIZES = listOf(10, 20, 30, 50, 0)

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { ReviewViewModel(it.lexicon, it.study, it.settings) } }
        }
    }
}
