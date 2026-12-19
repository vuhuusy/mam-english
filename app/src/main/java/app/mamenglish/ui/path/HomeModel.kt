package app.mamenglish.ui.path

import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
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

data class LessonUi(val lesson: Lesson, val status: LessonStatus, val bestScore: Int?)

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
    data class Learn(val lesson: LessonUi) : TodayPlan
    data class AllDone(val weakCount: Int) : TodayPlan
}

enum class Greeting { Morning, Afternoon, Evening }

object HomeModel {

    /** Linear path: the first not-yet-completed lesson is current; everything after it is locked. */
    fun buildPath(units: List<CourseUnit>, best: Map<String, Int>): List<UnitUi> {
        var currentAssigned = false
        return units.map { unit ->
            UnitUi(unit, unit.lessons.map { lesson ->
                val status = when {
                    lesson.id in best -> LessonStatus.Done
                    !currentAssigned -> LessonStatus.Current.also { currentAssigned = true }
                    else -> LessonStatus.Locked
                }
                LessonUi(lesson, status, best[lesson.id])
            })
        }
    }

    fun currentLesson(units: List<UnitUi>): LessonUi? =
        units.firstNotNullOfOrNull { u -> u.lessons.firstOrNull { it.status == LessonStatus.Current } }

    fun plan(dueCount: Int, current: LessonUi?, weakCount: Int): TodayPlan = when {
        dueCount > 0 -> TodayPlan.Review(dueCount, current)
        current != null -> TodayPlan.Learn(current)
        else -> TodayPlan.AllDone(weakCount)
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
