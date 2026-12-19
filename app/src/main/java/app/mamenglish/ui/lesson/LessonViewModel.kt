package app.mamenglish.ui.lesson

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.toRoute
import app.mamenglish.container
import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.Lesson
import app.mamenglish.data.content.Word
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.LexiconRepository
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.domain.practice.Exercise
import app.mamenglish.domain.practice.ExercisePlanner
import app.mamenglish.domain.practice.ExerciseType
import app.mamenglish.domain.srs.Rating
import app.mamenglish.ui.exercise.AnswerChecker
import app.mamenglish.ui.exercise.AnswerState
import app.mamenglish.ui.exercise.ExerciseState
import app.mamenglish.ui.navigation.LessonRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.random.Random

enum class LessonPhase { Loading, Intro, Learn, Practice, Saving, Summary, Error, NothingNew }

data class LessonUiState(
    val phase: LessonPhase = LessonPhase.Loading,
    val unitTitle: Bilingual? = null,
    /** Vocabulary sessions: CEFR level for the header (text comes from resources), "" = all levels. */
    val vocabLevel: String? = null,
    val lesson: Lesson? = null,
    val words: List<Word> = emptyList(),
    val learnIndex: Int = 0,
    val exercise: ExerciseState? = null,
    val practiceDone: Int = 0,
    val practiceTotal: Int = 0,
    val scorePercent: Int = 0,
)

/**
 * Lesson flow: Intro (sentence pattern) -> Learn (one word card at a time, listen + shadow) ->
 * Practice (retrieval practice in three passes of increasing difficulty; misses are re-queued
 * until answered correctly) -> Summary. Words enter the FSRS deck at the end, graded by how
 * many misses they needed.
 */
class LessonViewModel(
    savedState: SavedStateHandle,
    private val content: ContentRepository,
    private val lexicon: LexiconRepository,
    private val vocab: VocabRepository,
    private val study: StudyRepository,
    private val settings: SettingsRepository,
    private val random: Random = Random.Default,
) : ViewModel() {

    private val lessonId = savedState.toRoute<LessonRoute>().lessonId
    private val isVocabSession = lessonId.startsWith(VOCAB_PREFIX)
    private val _state = MutableStateFlow(LessonUiState())
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    private val queue = ArrayDeque<Exercise>()
    private val mistakes = HashMap<String, Int>()
    private var allIds: List<String> = emptyList()
    private var initialTotal = 0
    private var firstTryCorrect = 0
    // Identity set: a retry may be structurally equal to an exercise still waiting in the queue.
    private val retried: MutableSet<Exercise> = Collections.newSetFromMap(IdentityHashMap<Exercise, Boolean>())

    init {
        viewModelScope.launch {
            if (isVocabSession) loadVocabSession() else loadCourseLesson()
        }
    }

    private suspend fun loadCourseLesson() {
        val found = content.lesson(lessonId)
        if (found == null) {
            _state.update { it.copy(phase = LessonPhase.Error) }
            return
        }
        val (unit, lesson) = found
        allIds = content.curriculum().words.map { it.id }
        val words = content.words(lesson.wordIds)
        _state.update {
            it.copy(
                phase = if (lesson.pattern != null) LessonPhase.Intro else LessonPhase.Learn,
                unitTitle = unit.title,
                lesson = lesson,
                words = words,
            )
        }
    }

    /** "vocab:<level>:<group>:<key>": the next N items (user setting) of a category not yet in the deck. */
    private suspend fun loadVocabSession() {
        val parts = lessonId.removePrefix(VOCAB_PREFIX).split(":")
        if (parts.size != 3) {
            _state.update { it.copy(phase = LessonPhase.Error) }
            return
        }
        val (level, groupKey, key) = parts
        val group = VocabGroup.of(groupKey)
        val categoryIds = vocab.ids(level, group, key)
        val known = study.existingCardIds(categoryIds)
        val ids = categoryIds.filter { it !in known }.take(settings.settings.first().newPerSession)
        val category = vocab.category(group, key)
        val title = Bilingual(
            vi = "${category?.name?.vi ?: key} · ${level.ifEmpty { "A1–C2" }}",
            en = "${category?.name?.en ?: key} · ${level.ifEmpty { "A1–C2" }}",
        )
        if (ids.isEmpty()) {
            _state.update { it.copy(phase = LessonPhase.NothingNew, lesson = Lesson(lessonId, title, emptyList())) }
            return
        }
        // Distractors from the whole category keep options plausible even for a short session.
        allIds = categoryIds.shuffled(random).take(40)
        _state.update {
            it.copy(
                phase = LessonPhase.Learn,
                unitTitle = null,
                vocabLevel = level,
                lesson = Lesson(lessonId, title, ids),
                words = lexicon.words(ids),
            )
        }
    }

    fun startLearning() = _state.update { it.copy(phase = LessonPhase.Learn, learnIndex = 0) }

    fun nextCard() {
        val s = _state.value
        if (s.learnIndex < s.words.lastIndex) {
            _state.update { it.copy(learnIndex = it.learnIndex + 1) }
        } else {
            startPractice()
        }
    }

    fun previousCard() = _state.update { it.copy(learnIndex = (it.learnIndex - 1).coerceAtLeast(0)) }

    private fun startPractice() {
        val ids = _state.value.words.map { it.id }
        queue.clear()
        mistakes.clear()
        retried.clear()
        firstTryCorrect = 0
        // Three passes, recognition -> production -> listening. Each pass is shuffled so that
        // order cues can't substitute for memory.
        // Course lessons get three passes; vocabulary sessions (10 items, often long expressions) two.
        val passes = if (isVocabSession) {
            listOf(ExerciseType.MeaningChoice, ExerciseType.WordChoice)
        } else {
            listOf(ExerciseType.MeaningChoice, ExerciseType.WordChoice, ExerciseType.ListeningChoice)
        }
        passes.forEach { type ->
            ids.shuffled(random).forEach { id ->
                queue.addLast(ExercisePlanner.build(type, id, sameTopicIds = ids, allIds = allIds, random = random))
            }
        }
        initialTotal = queue.size
        _state.update { it.copy(phase = LessonPhase.Practice, practiceTotal = initialTotal, practiceDone = 0) }
        showNext()
    }

    private fun showNext() {
        val next = queue.removeFirstOrNull()
        if (next == null) {
            finish()
            return
        }
        viewModelScope.launch {
            val target = lexicon.word(next.targetId) ?: return@launch showNext()
            val options = lexicon.words(next.optionIds)
            _state.update {
                it.copy(exercise = ExerciseState(next, target, options, System.currentTimeMillis()))
            }
        }
    }

    fun choose(optionId: String) = answer { AnswerChecker.choose(it, optionId) }

    fun type(text: String) = answer { AnswerChecker.type(it, text) }

    private inline fun answer(check: (ExerciseState) -> AnswerState) {
        val ex = _state.value.exercise ?: return
        if (ex.answer != null) return
        val result = check(ex)
        val isRetry = ex.exercise in retried
        if (result.correct && !isRetry) firstTryCorrect++
        if (!result.correct) {
            mistakes[ex.target.id] = (mistakes[ex.target.id] ?: 0) + 1
            // Re-queue a freshly shuffled copy at the end: retrieval until success.
            val again = ExercisePlanner.build(ex.exercise.type, ex.target.id, _state.value.words.map { it.id }, allIds, random)
            retried += again
            queue.addLast(again)
        }
        _state.update {
            val done = if (result.correct) it.practiceDone + 1 else it.practiceDone
            // Total grows when a miss is re-queued, so the bar reflects the real remaining work.
            it.copy(exercise = ex.copy(answer = result), practiceDone = done, practiceTotal = done + queue.size)
        }
    }

    fun continueAfterAnswer() = showNext()

    private fun finish() {
        val score = if (initialTotal == 0) 100 else firstTryCorrect * 100 / initialTotal
        _state.update { it.copy(phase = LessonPhase.Saving, exercise = null, scorePercent = score) }
        viewModelScope.launch {
            _state.value.words.forEach { w ->
                val rating = when (mistakes[w.id] ?: 0) {
                    0 -> Rating.Good
                    1 -> Rating.Hard
                    else -> Rating.Again
                }
                study.recordReview(w.id, rating, ExerciseType.MeaningChoice, elapsedMs = 0)
            }
            if (!isVocabSession) study.completeLesson(lessonId, score)
            _state.update { it.copy(phase = LessonPhase.Summary) }
        }
    }

    companion object {
        const val VOCAB_PREFIX = "vocab:"
        val NEW_PER_SESSION_CHOICES = listOf(5, 10, 15, 20, 30)

        fun vocabSessionId(level: String, group: VocabGroup, key: String) = "$VOCAB_PREFIX$level:${group.key}:$key"

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val c = container
                LessonViewModel(createSavedStateHandle(), c.content, c.lexicon, c.vocab, c.study, c.settings)
            }
        }
    }
}
