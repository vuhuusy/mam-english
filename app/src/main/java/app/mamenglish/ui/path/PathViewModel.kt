package app.mamenglish.ui.path

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.phonics.PhonicsRepository
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.domain.progress.Streak
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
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
) {
    val currentLesson: LessonUi? get() = HomeModel.currentLesson(units)
    val plan: TodayPlan get() = HomeModel.plan(dueCount, currentLesson, weakWordIds.size)
}

private data class Progress(val due: Int, val learned: Int, val activity: List<Long>, val weak: List<String>)

@OptIn(ExperimentalCoroutinesApi::class)
class PathViewModel(
    private val content: ContentRepository,
    private val study: StudyRepository,
    private val phonics: PhonicsRepository,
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

    val state: StateFlow<PathUiState> = reload.flatMapLatest {
        combine(
            flow { emit(content.curriculum()) },
            study.observeLessonProgress(),
            progress,
            sounds,
        ) { curriculum, lessonProgress, p, revision ->
            val best = lessonProgress.associate { it.lessonId to it.bestScorePercent }
            val now = Instant.now(clock)
            val today = LocalDate.now(clock)
            val instants = p.activity.map(Instant::ofEpochMilli)
            PathUiState(
                loading = false,
                units = HomeModel.buildPath(curriculum.units, best),
                dueCount = p.due,
                learnedCount = p.learned,
                streak = Streak.current(instants, today, clock.zone),
                week = HomeModel.week(instants, today, clock.zone),
                greeting = HomeModel.greeting(LocalTime.ofInstant(now, clock.zone).hour),
                soundsToPractise = revision,
                weakWordIds = p.weak,
            )
        }.catch { e ->
            Log.e(TAG, "home failed to load", e)
            emit(PathUiState(loading = false, error = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PathUiState())

    fun retry() {
        reload.value++
    }

    fun setMusic(on: Boolean) {
        viewModelScope.launch { settings.setMusicEnabled(on) }
    }

    companion object {
        private const val TAG = "Home"
        private const val WEAK_LIMIT = 30
        private const val SOUNDS_SHOWN = 3

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { PathViewModel(it.content, it.study, it.phonics, it.clock, it.settings) } }
        }
    }
}
