package app.mamenglish.ui.path

import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import app.mamenglish.domain.path.PlannedUnit
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Pure Home-screen model: no Android or Compose types, so every rule the screen depends on
 * (path order, what "today" asks for, the week strip) is unit-tested in isolation.
 */

enum class LessonStatus { Done, Current, Locked }

/** Where a unit sits on the path; decides whether it starts expanded and how it is drawn. */
enum class UnitStage { Done, Active, Upcoming }

data class LessonUi(
    val lesson: Lesson,
    val status: LessonStatus,
    val bestScore: Int?,
    /** Known from the placement test rather than completed. */
    val testedOut: Boolean = false,
    /** Vocabulary blocks: words already learned, and the block's goal. */
    val known: Int? = null,
    val target: Int? = null,
) {
    val isVocabBlock: Boolean get() = target != null
}

data class UnitUi(val unit: CourseUnit, val lessons: List<LessonUi>) {
    val doneCount get() = lessons.count { it.status == LessonStatus.Done }
    val stage: UnitStage
        get() = when {
            lessons.isNotEmpty() && lessons.all { it.status == LessonStatus.Done } -> UnitStage.Done
            lessons.any { it.status == LessonStatus.Current } -> UnitStage.Active
            // Partly done but nothing current can only happen if content changed under saved progress.
            lessons.any { it.status == LessonStatus.Done } -> UnitStage.Active
            else -> UnitStage.Upcoming
        }
}

data class DayActivity(val date: LocalDate, val studied: Boolean, val isToday: Boolean) {
    /** 0 = Monday … 6 = Sunday, the index into the weekday label array. */
    val weekdayIndex: Int get() = date.dayOfWeek.value - DayOfWeek.MONDAY.value
}

/** The single thing Home asks the learner to do now. Reviews outrank new material (retention first). */
sealed interface TodayPlan {
    data class Review(val due: Int, val nextLesson: LessonUi?) : TodayPlan
    /** A lesson scored below [HomeModel.REDO_BELOW]: worth doing again before moving on. */
    data class Redo(val lesson: LessonUi) : TodayPlan
    data class Learn(val lesson: LessonUi) : TodayPlan
    data class AllDone(val weakCount: Int) : TodayPlan
}

enum class Greeting { Morning, Afternoon, Evening }

object HomeModel {

    const val REDO_BELOW = 60

    /** Course-only path (no personalisation), kept for previews and tests. */
    fun buildPath(units: List<CourseUnit>, best: Map<String, Int>): List<UnitUi> =
        buildPath(units.map { u -> PlannedUnit(u, u.lessons.map { app.mamenglish.domain.path.PlannedLesson(it) }) }, best)

    /**
     * Linear path: the first lesson that is neither completed, tested out, nor (for vocabulary
     * blocks) learned is current; everything after it is locked.
     */
    @JvmName("buildPlannedPath")
    fun buildPath(units: List<PlannedUnit>, best: Map<String, Int>): List<UnitUi> {
        var currentAssigned = false
        return units.map { unit ->
            UnitUi(unit.unit, unit.lessons.map { p ->
                val done = when {
                    p.target != null -> (p.known ?: 0) >= p.target
                    else -> p.lesson.id in best || p.testedOut
                }
                val status = when {
                    done -> LessonStatus.Done
                    !currentAssigned -> LessonStatus.Current.also { currentAssigned = true }
                    else -> LessonStatus.Locked
                }
                LessonUi(p.lesson, status, best[p.lesson.id], testedOut = p.testedOut && p.lesson.id !in best, known = p.known, target = p.target)
            })
        }
    }

    fun currentLesson(units: List<UnitUi>): LessonUi? =
        units.firstNotNullOfOrNull { u -> u.lessons.firstOrNull { it.status == LessonStatus.Current } }

    fun plan(dueCount: Int, current: LessonUi?, weakCount: Int, redo: LessonUi? = null): TodayPlan = when {
        dueCount > 0 -> TodayPlan.Review(dueCount, current)
        redo != null -> TodayPlan.Redo(redo)
        current != null -> TodayPlan.Learn(current)
        else -> TodayPlan.AllDone(weakCount)
    }

    /** The weakest completed course lesson in the unit being worked on, if it scored below [REDO_BELOW]. */
    fun redoCandidate(units: List<UnitUi>): LessonUi? {
        val active = units.firstOrNull { it.stage == UnitStage.Active } ?: return null
        return active.lessons.filter { !it.isVocabBlock && it.bestScore != null && it.bestScore < REDO_BELOW }.minByOrNull { it.bestScore!! }
    }

    /** The last seven days ending today, oldest first. */
    fun week(activity: Collection<Instant>, today: LocalDate, zone: ZoneId): List<DayActivity> {
        val days = activity.mapTo(HashSet()) { it.atZone(zone).toLocalDate() }
        return (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayActivity(d, d in days, back == 0)
        }
    }

    fun greeting(hour: Int): Greeting = when (hour) {
        in 4..11 -> Greeting.Morning
        in 12..17 -> Greeting.Afternoon
        else -> Greeting.Evening
    }

    /** Units start collapsed except the one being worked on (or the first, on a fresh install). */
    fun initiallyExpanded(units: List<UnitUi>): Set<String> {
        val active = units.firstOrNull { it.stage == UnitStage.Active } ?: units.firstOrNull { it.stage == UnitStage.Upcoming }
        return setOfNotNull(active?.unit?.id)
    }
}
