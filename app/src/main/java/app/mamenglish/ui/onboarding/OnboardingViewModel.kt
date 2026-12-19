package app.mamenglish.ui.onboarding

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.data.account.ProfileRepository
import app.mamenglish.data.placement.PlacementBank
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.domain.placement.PlacementEngine
import app.mamenglish.domain.placement.PlacementItem
import app.mamenglish.domain.placement.PlacementResult
import app.mamenglish.domain.placement.Skill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

enum class OnboardingStep { Goal, Minutes, TestIntro, Test, Result }

data class OnboardingState(
    val step: OnboardingStep = OnboardingStep.Goal,
    val goal: LearningGoal? = null,
    val minutes: Int = 10,
    val loadingTest: Boolean = false,
    val item: PlacementItem? = null,
    val answered: Int = 0,
    val total: Int = PlacementEngine.DEFAULT_LENGTH,
    /** Option the learner just tapped, briefly highlighted before the next item. */
    val picked: Int? = null,
    val result: PlacementResult? = null,
    /** True when the learner skipped the test as a complete beginner. */
    val beginner: Boolean = false,
    val saving: Boolean = false,
)

/**
 * Goal → daily minutes → placement test → result. Re-taking the test from Settings starts at the
 * test intro with the current goal and minutes kept.
 */
class OnboardingViewModel(
    private val profiles: ProfileRepository,
    private val settings: SettingsRepository,
    private val bank: PlacementBank,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()
    private var engine: PlacementEngine? = null

    init {
        viewModelScope.launch {
            val p = profiles.current()
            if (p.goal != null) _state.update { it.copy(step = OnboardingStep.TestIntro, goal = p.goal, minutes = p.dailyMinutes) }
        }
    }

    fun chooseGoal(goal: LearningGoal) = _state.update { it.copy(goal = goal, step = OnboardingStep.Minutes) }

    fun chooseMinutes(minutes: Int) = _state.update { it.copy(minutes = minutes, step = OnboardingStep.TestIntro) }

    fun back() = _state.update {
        when (it.step) {
            OnboardingStep.Minutes -> it.copy(step = OnboardingStep.Goal)
            OnboardingStep.TestIntro -> it.copy(step = OnboardingStep.Minutes)
            else -> it
        }
    }

    fun startTest() {
        _state.update { it.copy(loadingTest = true) }
        viewModelScope.launch {
            val items = runCatching { bank.build(settings.settings.first().explainLang) }
                .onFailure { Log.e(TAG, "could not build placement test", it) }
                .getOrDefault(emptyList())
            if (items.isEmpty()) {
                // Without items the learner can still start as a beginner; the path adapts later.
                startAsBeginner()
                return@launch
            }
            val e = PlacementEngine(items)
            engine = e
            _state.update { it.copy(loadingTest = false, step = OnboardingStep.Test, item = e.next(), answered = 0, total = e.total, picked = null) }
        }
    }

    /** [option] = -1 means "I don't know", scored as wrong without guessing. */
    fun answer(option: Int) {
        val e = engine ?: return
        val item = _state.value.item ?: return
        if (_state.value.picked != null) return
        _state.update { it.copy(picked = option) }
        e.answer(item, option == item.answer)
        viewModelScope.launch {
            kotlinx.coroutines.delay(PICK_FEEDBACK_MS)
            val next = e.next()
            if (next == null) {
                _state.update { it.copy(step = OnboardingStep.Result, item = null, result = e.result(), answered = e.answered, picked = null) }
            } else {
                _state.update { it.copy(item = next, answered = e.answered, picked = null) }
            }
        }
    }

    fun startAsBeginner() = _state.update {
        it.copy(
            loadingTest = false,
            step = OnboardingStep.Result,
            beginner = true,
            result = PlacementResult(Level.A0, emptyMap(), emptyMap(), 0),
        )
    }

    fun retakeFromResult() = startTest()

    /** Saves goal, minutes and level; the app shell then shows the personalised Home. */
    fun finish() {
        val s = _state.value
        val result = s.result ?: return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val now = clock.millis()
            val per = PlacementResultScores(result)
            profiles.update(now) {
                it.copy(
                    goal = s.goal ?: LearningGoal.COMMUNICATION,
                    dailyMinutes = s.minutes,
                    level = result.level,
                    placementAt = if (s.beginner) null else now,
                    placementVocab = per.vocab,
                    placementListening = per.listening,
                    placementGrammar = per.grammar,
                    placementReading = result.skillScores[Skill.READING],
                    skillLevels = result.skillLevels.mapKeys { e -> e.key.name },
                    vocabSize = if (s.beginner) null else result.vocabSize,
                    grammarGaps = result.grammarGaps,
                    placementCorrect = if (s.beginner) null else result.correct,
                    placementAnswered = if (s.beginner) null else result.answered,
                    lastLevelChange = null,
                )
            }
            val p = profiles.current()
            settings.setNewPerSession(p.newPerSession)
            settings.setReviewSessionSize(p.dailyTarget.coerceIn(10, 80))
        }
    }

    private class PlacementResultScores(r: PlacementResult) {
        val vocab = r.skillScores[Skill.VOCAB]
        val listening = r.skillScores[Skill.LISTENING]
        val grammar = r.skillScores[Skill.GRAMMAR]
    }

    companion object {
        private const val TAG = "Onboarding"
        private const val PICK_FEEDBACK_MS = 250L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                container.let { OnboardingViewModel(it.profile, it.settings, it.placementBank, it.clock) }
            }
        }
    }
}
