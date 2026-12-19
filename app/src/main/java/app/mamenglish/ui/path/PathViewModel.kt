package app.mamenglish.ui.path

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.account.LevelChange
import app.mamenglish.data.account.ProfileRepository
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.phonics.PhonicsRepository
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.VocabGroup
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.domain.path.AdaptiveRules
import app.mamenglish.domain.path.LevelledReview
import app.mamenglish.domain.path.PathPlanner
import app.mamenglish.domain.path.PlannedUnit
import app.mamenglish.domain.progress.Streak
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

data class PathUiState(
    val loading: Boolean = true,
    val error: Boolean = false,
    val units: List<UnitUi> = emptyList(),
    val dueCount: Int = 0,
    val learnedCount: Int = 0,
    val streak: Int = 0,
    val week: List<DayActivity> = emptyList(),
    val greeting: Greeting = Greeting.Morning,
    /** Sounds the phonics scheduler wants practised now, weakest first. */
    val soundsToPractise: List<String> = emptyList(),
    /** Often-forgotten words, most lapses first. */
    val weakWordIds: List<String> = emptyList(),
    /** Practice items done today, against the target from the learner's daily minutes. */
    val todayCount: Int = 0,
    val dailyTarget: Int = 0,
    /** An automatic level change to explain once, until dismissed. */
    val levelChange: LevelChange? = null,
    /** Listening was the learner's weak skill at placement: keep a listening shortcut on Home. */
    val listeningFocus: Boolean = false,
) {
    val currentLesson: LessonUi? get() = HomeModel.currentLesson(units)
    val plan: TodayPlan get() = HomeModel.plan(dueCount, currentLesson, weakWordIds.size, HomeModel.redoCandidate(units))
}

private data class Progress(val due: Int, val learned: Int, val activity: List<Long>, val weak: List<String>)
private data class PlanInputs(val units: List<PlannedUnit>, val profile: LearnerProfile)

@OptIn(ExperimentalCoroutinesApi::class)
class PathViewModel(
    private val content: ContentRepository,
    private val study: StudyRepository,
    private val phonics: PhonicsRepository,
    private val vocab: VocabRepository,
    private val profiles: ProfileRepository,
    private val clock: Clock,
    private val settings: SettingsRepository,
) : ViewModel() {

    /** Due counts and the greeting depend on wall-clock time, not just DB changes, so re-query every minute. */
    private val ticker = flow {
        while (true) {
            emit(clock.instant())
            delay(60_000)
        }
    }

    private val reload = MutableStateFlow(0)

    private val progress: Flow<Progress> = combine(
        ticker.flatMapLatest { study.observeDueCount(it) },
        study.observeLearnedCount(),
        study.observeActivitySince(Instant.now(clock).minus(Duration.ofDays(400))),
        study.observeWeakIds(WEAK_LIMIT),
    ) { due, learned, activity, weak -> Progress(due, learned, activity, weak) }

    private val sounds: Flow<List<String>> = combine(
        flow { emit(content.ipaChart()) },
        phonics.observeRecords(),
    ) { chart, records -> phonics.overview(chart, records, emptyList(), phonics.now()).revision.take(SOUNDS_SHOWN) }
        // The Sounds tile is optional; a phonics failure must never take the whole Home screen down.
        .catch { e -> Log.w(TAG, "phonics overview failed", e); emit(emptyList()) }

    /** The personalised path; recomputed when the profile or the set of learned words changes. */
    private val planned: Flow<PlanInputs> = combine(
        flow { emit(Triple(content.curriculum().units, vocab.index(), vocab.categories(VocabGroup.TOPIC) + vocab.categories(VocabGroup.DOMAIN))) },
        profiles.profile.distinctUntilChanged(),
        study.observeCardIds().map { it.toHashSet() },
    ) { (course, index, categories), profile, known ->
        PlanInputs(PathPlanner.plan(course, profile.level, profile.goal, index, categories, known, profile.skillLevels["VOCAB"]), profile)
    }

    val state: StateFlow<PathUiState> = reload.flatMapLatest {
        combine(planned, study.observeLessonProgress(), progress, sounds) { inputs, lessonProgress, p, revision ->
            val best = lessonProgress.associate { it.lessonId to it.bestScorePercent }
            val now = Instant.now(clock)
            val today = LocalDate.now(clock)
            val instants = p.activity.map(Instant::ofEpochMilli)
            val startOfDay = today.atStartOfDay(clock.zone).toInstant().toEpochMilli()
            PathUiState(
                loading = false,
                units = HomeModel.buildPath(inputs.units, best),
                dueCount = p.due,
                learnedCount = p.learned,
                streak = Streak.current(instants, today, clock.zone),
                week = HomeModel.week(instants, today, clock.zone),
                greeting = HomeModel.greeting(LocalTime.ofInstant(now, clock.zone).hour),
                soundsToPractise = revision,
                weakWordIds = p.weak,
                todayCount = p.activity.count { it >= startOfDay },
                dailyTarget = inputs.profile.dailyTarget,
                levelChange = inputs.profile.lastLevelChange,
                listeningFocus = inputs.profile.let { pr ->
                    val l = pr.skillLevels["LISTENING"]; val lv = pr.level
                    l != null && lv != null && l.ordinal < lv.ordinal
                },
            )
        }.catch { e ->
            Log.e(TAG, "home failed to load", e)
            emit(PathUiState(loading = false, error = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PathUiState())

    init {
        viewModelScope.launch { runCatching { adapt() }.onFailure { Log.w(TAG, "adaptive rules failed", it) } }
    }

    /** At most once a day: move the level with recent results (see [AdaptiveRules]). */
    private suspend fun adapt() {
        val profile = profiles.current()
        val level = profile.level ?: return
        val today = LocalDate.now(clock).toEpochDay()
        if (profile.adaptedOnDay == today) return
        val now = clock.millis()
        val levels = vocab.index().associate { it.id to it.level }
        val reviews = study.logsSince(Instant.ofEpochMilli(now).minus(Duration.ofDays(14))).map {
            LevelledReview(levels[it.wordId] ?: "A1", it.rating > 1, it.reviewedAt)
        }
        val next = AdaptiveRules.decide(level, reviews, now, profile.lastLevelChange?.at)
        profiles.update(now) {
            it.copy(
                adaptedOnDay = today,
                level = next,
                lastLevelChange = if (next != level) LevelChange(level, next, now) else it.lastLevelChange,
            )
        }
    }

    fun dismissLevelChange() {
        viewModelScope.launch { profiles.update(clock.millis()) { it.copy(lastLevelChange = null) } }
    }

    fun retry() {
        reload.value++
    }

    companion object {
        private const val TAG = "Home"
        private const val WEAK_LIMIT = 30
        private const val SOUNDS_SHOWN = 3

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { PathViewModel(it.content, it.study, it.phonics, it.vocab, it.profile, it.clock, it.settings) } }
        }
    }
}
