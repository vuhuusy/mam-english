package app.mamenglish.data.sync

import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.account.Level
import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.db.LessonProgressEntity
import app.mamenglish.data.db.ReviewLogEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncMergeTest {
    private fun card(id: String, last: Long?, reps: Int) = CardEntity(id, 2, null, 3.0, 5.0, 1000, last, reps, 0)

    @Test
    fun moreRecentlyReviewedCardWins() {
        val a = card("w", 10, 3)
        val b = card("w", 20, 2)
        assertEquals(b, SyncMerge.card(a, b))
        assertEquals(b, SyncMerge.card(b, a))
        assertEquals(a, SyncMerge.card(a, null))
    }

    @Test
    fun planSendsEachSideWhatItLacks() {
        val local = mapOf("a" to card("a", 50, 5), "b" to card("b", 10, 1))
        val remote = mapOf("b" to card("b", 30, 2), "c" to card("c", 5, 1))
        val plan = SyncMerge.plan(local, remote, SyncMerge::card)
        assertEquals(setOf("b", "c"), plan.toLocal.map { it.wordId }.toSet())
        assertEquals(setOf("a"), plan.toRemote.map { it.wordId }.toSet())
    }

    @Test
    fun lessonsKeepBestScoreAndFirstCompletion() {
        val m = SyncMerge.lesson(LessonProgressEntity("l", 200, 70), LessonProgressEntity("l", 100, 90))
        assertEquals(LessonProgressEntity("l", 100, 90), m)
    }

    @Test
    fun logsAreUnionedByContentNotLocalId() {
        val l1 = ReviewLogEntity(1, "w", 3, "MEANING", 0, 100)
        val r1 = ReviewLogEntity(77, "w", 3, "MEANING", 0, 100) // same answer, different local id
        val r2 = ReviewLogEntity(78, "w", 1, "LISTEN", 0, 200)
        val plan = SyncMerge.union(listOf(l1), listOf(r1, r2), SyncMerge::logKey)
        assertEquals(listOf(r2), plan.toLocal)
        assertEquals(emptyList<ReviewLogEntity>(), plan.toRemote)
    }

    @Test
    fun newerProfileWins() {
        val local = LearnerProfile(level = Level.A2, updatedAt = 10)
        val remote = LearnerProfile(level = Level.B1, updatedAt = 20)
        assertEquals(remote, SyncMerge.profile(local, remote))
        assertEquals(local, SyncMerge.profile(local, null))
    }
}
