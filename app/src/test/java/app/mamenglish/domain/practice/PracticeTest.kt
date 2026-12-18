package app.mamenglish.domain.practice

import app.mamenglish.domain.progress.Streak
import app.mamenglish.domain.srs.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

class PracticeTest {

    @Test
    fun typingAcceptsOneTypoOnlyForLongerWords() {
        assertEquals(Grader.TypingResult.Exact, Grader.checkTyping("Teacher", "  teacher "))
        assertEquals(Grader.TypingResult.NearMiss, Grader.checkTyping("teacher", "teachr"))
        assertEquals(Grader.TypingResult.Wrong, Grader.checkTyping("cat", "cot"))
        assertEquals(Grader.TypingResult.Wrong, Grader.checkTyping("teacher", ""))
        assertEquals(Grader.TypingResult.Exact, Grader.checkTyping("thank you", "Thank you!"))
    }

    @Test
    fun gradingMapsOutcomesToRatings() {
        assertEquals(Rating.Again, Grader.rate(ExerciseType.Typing, correct = false, nearMiss = false, elapsedMs = 1_000))
        assertEquals(Rating.Hard, Grader.rate(ExerciseType.Typing, correct = true, nearMiss = true, elapsedMs = 1_000))
        assertEquals(Rating.Easy, Grader.rate(ExerciseType.MeaningChoice, correct = true, nearMiss = false, elapsedMs = 1_500))
        assertEquals(Rating.Good, Grader.rate(ExerciseType.MeaningChoice, correct = true, nearMiss = false, elapsedMs = 5_000))
        assertEquals(Rating.Hard, Grader.rate(ExerciseType.WordChoice, correct = true, nearMiss = false, elapsedMs = 30_000))
    }

    @Test
    fun choiceExerciseContainsTargetAndUniqueOptions() {
        val ex = ExercisePlanner.build(
            ExerciseType.WordChoice, "a", sameTopicIds = listOf("a", "b"), allIds = listOf("a", "b", "c", "d", "e"),
            random = Random(1),
        )
        assertEquals(4, ex.optionIds.size)
        assertEquals(4, ex.optionIds.toSet().size)
        assertTrue("a" in ex.optionIds)
        assertTrue("b" in ex.optionIds) // same-topic distractor preferred
    }

    @Test
    fun interleaveAvoidsSameGroupBackToBack() {
        val items = listOf("f1", "f2", "f3", "n1", "n2", "c1")
        val out = Interleaver.interleave(items) { it.take(1) }
        assertEquals(items.toSet(), out.toSet())
        out.zipWithNext().forEach { (x, y) -> assertTrue("$out", x.take(1) != y.take(1)) }
        assertTrue(out.indexOf("f1") < out.indexOf("f2")) // in-group order preserved
    }

    @Test
    fun shadowingScoreIsOrderAwareTokenOverlap() {
        assertEquals(1.0, Shadowing.score("Nice to meet you.", "nice to meet you"), 1e-9)
        assertEquals(0.75, Shadowing.score("Nice to meet you", "nice meet you"), 1e-9)
        assertEquals(0.0, Shadowing.score("hello", ""), 1e-9)
    }

    @Test
    fun streakCountsConsecutiveDaysAndToleratesNotYetToday() {
        val zone = ZoneId.of("Asia/Ho_Chi_Minh")
        val today = LocalDate.of(2026, 12, 18)
        fun at(d: LocalDate) = d.atTime(20, 0).atZone(zone).toInstant()
        val acts = listOf(at(today.minusDays(1)), at(today.minusDays(2)), at(today.minusDays(4)))
        assertEquals(2, Streak.current(acts, today, zone))
        assertEquals(3, Streak.current(acts + at(today), today, zone))
        assertEquals(0, Streak.current(listOf<Instant>(at(today.minusDays(3))), today, zone))
    }
}
