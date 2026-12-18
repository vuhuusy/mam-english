package app.mamenglish.ui.path

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mamenglish.container
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.domain.progress.Streak
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class LessonStatus { Done, Current, Locked }

data class LessonUi(val lesson: Lesson, val status: LessonStatus, val bestScore: Int?)
data class UnitUi(val unit: CourseUnit, val lessons: List<LessonUi>) {
    val doneCount get() = lessons.count { it.status == LessonStatus.Done }
}

data class PathUiState(
    val loading: Boolean = true,
    val units: List<UnitUi> = emptyList(),
    val dueCount: Int = 0,
    val learnedCount: Int = 0,
    val streak: Int = 0,
    val currentLessonId: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class PathViewModel(
    content: ContentRepository,
    study: StudyRepository,
    private val clock: Clock,
    private val settings: SettingsRepository,
) : ViewModel() {

    /** Due counts depend on wall-clock time, not just DB changes, so re-query every minute. */
    private val ticker = flow {
        while (true) {
            emit(clock.instant())
            delay(60_000)
        }
    }

    val state: StateFlow<PathUiState> = combine(
        flow { emit(content.curriculum()) },
        study.observeLessonProgress(),
        ticker.flatMapLatest { study.observeDueCount(it) },
        study.observeLearnedCount(),
        study.observeActivitySince(Instant.now(clock).minus(Duration.ofDays(400))),
    ) { curriculum, progress, due, learned, activity ->
        val best = progress.associate { it.lessonId to it.bestScorePercent }
        // Linear path: the first not-yet-completed lesson is "current"; everything after is locked.
        var currentAssigned = false
        var currentId: String? = null
        val units = curriculum.units.map { unit ->
            UnitUi(unit, unit.lessons.map { lesson ->
                val status = when {
                    lesson.id in best -> LessonStatus.Done
                    !currentAssigned -> {
                        currentAssigned = true
                        currentId = lesson.id
                        LessonStatus.Current
                    }
                    else -> LessonStatus.Locked
                }
                LessonUi(lesson, status, best[lesson.id])
            })
        }
        PathUiState(
            loading = false,
            units = units,
            dueCount = due,
            learnedCount = learned,
            streak = Streak.current(activity.map(Instant::ofEpochMilli), LocalDate.now(clock), clock.zone),
            currentLessonId = currentId,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PathUiState())

    fun setMusic(on: Boolean) {
        viewModelScope.launch { settings.setMusicEnabled(on) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { container.let { PathViewModel(it.content, it.study, it.clock, it.settings) } }
        }
    }
}
