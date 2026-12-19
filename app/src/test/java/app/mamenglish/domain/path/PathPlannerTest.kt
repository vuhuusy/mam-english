package app.mamenglish.domain.path

import app.mamenglish.data.account.LearningGoal
import app.mamenglish.data.account.Level
import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.CourseUnit
import app.mamenglish.data.content.Lesson
import app.mamenglish.data.vocab.VocabIndexRow
import app.mamenglish.ui.path.HomeModel
import app.mamenglish.ui.path.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PathPlannerTest {
    private fun t(s: String) = Bilingual(s, s)
    private val course = List(4) { u -> CourseUnit("u$u", t("u$u"), t("u$u"), "*", List(2) { l -> Lesson("u$u-$l", t("l"), listOf("w")) }) }
    private val index = listOf("A1", "A2", "B1", "B2", "C1").flatMap { lv ->
        listOf("work", "food", "travel", "thinking", "people").flatMap { topic ->
            List(25) { i -> VocabIndexRow("v:$lv-$topic-$i", "word", lv, topic, if (topic == "work") "business" else "everyday", i) }
        }
    }

    @Test
    fun beginnerGetsTheWholeCourseThenA1Stage() {
        val plan = PathPlanner.plan(course, Level.A0, LearningGoal.COMMUNICATION, index, emptyList(), emptySet())
        assertTrue(plan.take(4).all { u -> u.lessons.none { it.testedOut } })
        assertEquals(Level.A1, plan[4].level)
        val ui = HomeModel.buildPath(plan, emptyMap())
        assertEquals(LessonStatus.Current, ui[0].lessons[0].status)
    }

    @Test
    fun b1LearnerSkipsTheCourseAndStartsAtB1() {
        val plan = PathPlanner.plan(course, Level.B1, LearningGoal.WORK, index, emptyList(), emptySet())
        assertTrue(plan.take(4).all { u -> u.lessons.all { it.testedOut } })
        assertEquals(listOf(Level.B1, Level.B2, Level.C1), plan.drop(4).map { it.level })
        // Work goal: the business domain block leads, then the work topic.
        val first = plan[4].lessons.map { it.lesson.id }
        assertEquals("vocab:B1:domain:business", first[0])
        assertEquals("vocab:B1:topic:work", first[1])
        val ui = HomeModel.buildPath(plan, emptyMap())
        assertEquals("vocab:B1:domain:business", HomeModel.currentLesson(ui)?.lesson?.id)
    }

    @Test
    fun aBlockIsDoneOnceEnoughOfItsWordsAreLearned() {
        val known = index.filter { it.level == "A2" && it.domain == "business" }.take(PathPlanner.BLOCK_TARGET).map { it.id }.toSet()
        val plan = PathPlanner.plan(course, Level.A2, LearningGoal.WORK, index, emptyList(), known)
        val ui = HomeModel.buildPath(plan, emptyMap())
        val block = ui.flatMap { it.lessons }.first { it.lesson.id == "vocab:A2:domain:business" }
        assertEquals(LessonStatus.Done, block.status)
        // In this fixture the work topic holds the same words as the business domain, so it is done too;
        // next in the work goal's order with enough words is "thinking".
        assertEquals("vocab:A2:topic:thinking", HomeModel.currentLesson(ui)?.lesson?.id)
    }

    @Test
    fun a1LearnerTestsOutOfTheFirstTwoUnitsOnly() {
        val plan = PathPlanner.plan(course, Level.A1, null, index, emptyList(), emptySet())
        assertEquals(listOf(true, true, false, false), plan.take(4).map { u -> u.lessons.all { it.testedOut } })
        val ui = HomeModel.buildPath(plan, emptyMap())
        assertEquals("u2-0", HomeModel.currentLesson(ui)?.lesson?.id)
    }
}
