package app.mamenglish.ui.path

import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HomeModelTest {

    private fun t(s: String) = Bilingual(s, s)
    private fun unit(id: String, n: Int) = CourseUnit(id, t(id), t(id), "*", List(n) { Lesson("$id-$it", t("$id-$it"), listOf("a")) })
    private val course = listOf(unit("a", 3), unit("b", 2), unit("c", 2))

    @Test
    fun firstLessonIsCurrentOnFreshInstall() {
        val units = HomeModel.buildPath(course, emptyMap())
        assertEquals(LessonStatus.Current, units[0].lessons[0].status)
        assertTrue(units.flatMap { it.lessons }.drop(1).all { it.status == LessonStatus.Locked })
        assertEquals(UnitStage.Active, units[0].stage)
        assertEquals(UnitStage.Upcoming, units[1].stage)
        assertEquals(setOf("a"), HomeModel.initiallyExpanded(units))
    }

    @Test
    fun currentMovesToNextUnitAfterFinishingOne() {
        val units = HomeModel.buildPath(course, mapOf("a-0" to 90, "a-1" to 80, "a-2" to 100))
        assertEquals(UnitStage.Done, units[0].stage)
        assertEquals(UnitStage.Active, units[1].stage)
        assertEquals("b-0", HomeModel.currentLesson(units)?.lesson?.id)
        assertEquals(setOf("b"), HomeModel.initiallyExpanded(units))
        assertEquals(100, units[0].lessons[2].bestScore)
    }

    @Test
    fun everythingDoneHasNoCurrentLesson() {
        val all = course.flatMap { it.lessons }.associate { it.id to 100 }
        val units = HomeModel.buildPath(course, all)
        assertNull(HomeModel.currentLesson(units))
        assertTrue(units.all { it.stage == UnitStage.Done })
        assertEquals(emptySet<String>(), HomeModel.initiallyExpanded(units))
    }

    @Test
    fun reviewsOutrankNewLessons() {
        val units = HomeModel.buildPath(course, emptyMap())
        val current = HomeModel.currentLesson(units)
        val review = HomeModel.plan(dueCount = 4, current = current, weakCount = 0)
        assertTrue(review is TodayPlan.Review)
        assertEquals(current, (review as TodayPlan.Review).nextLesson)
        assertEquals(TodayPlan.Learn(current!!), HomeModel.plan(0, current, 3))
        assertEquals(TodayPlan.AllDone(3), HomeModel.plan(0, null, 3))
    }

    @Test
    fun weekIsSevenDaysEndingToday() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val today = LocalDate.of(2026, 12, 19) // a Saturday
        // 23:30 local on the 18th is still the 18th locally even though it's the 18th 16:30 UTC.
        val studied = listOf(
            LocalDateTime.of(2026, 12, 18, 23, 30).atZone(zone).toInstant(),
            LocalDateTime.of(2026, 12, 13, 8, 0).atZone(zone).toInstant(),
            LocalDateTime.of(2026, 12, 12, 8, 0).atZone(zone).toInstant(), // outside the window
        )
        val week = HomeModel.week(studied, today, zone)
        assertEquals(7, week.size)
        assertEquals(LocalDate.of(2026, 12, 13), week.first().date)
        assertTrue(week.last().isToday)
        assertFalse(week.last().studied)
        assertEquals(listOf(true, false, false, false, false, true, false), week.map { it.studied })
        assertEquals(6, week.first().weekdayIndex) // Sunday
        assertEquals(5, week.last().weekdayIndex) // Saturday
    }

    @Test
    fun greetingFollowsTimeOfDay() {
        assertEquals(Greeting.Evening, HomeModel.greeting(2))
        assertEquals(Greeting.Morning, HomeModel.greeting(4))
        assertEquals(Greeting.Morning, HomeModel.greeting(11))
        assertEquals(Greeting.Afternoon, HomeModel.greeting(12))
        assertEquals(Greeting.Evening, HomeModel.greeting(18))
    }
}
