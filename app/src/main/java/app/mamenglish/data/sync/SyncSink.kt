package app.mamenglish.data.sync

import app.mamenglish.data.account.LearnerProfile
import app.mamenglish.data.db.CardEntity
import app.mamenglish.data.db.LessonProgressEntity
import app.mamenglish.data.db.PhonemeProgressEntity
import app.mamenglish.data.db.PhonemeSessionEntity
import app.mamenglish.data.db.ReviewLogEntity

/**
 * Receives every local progress write so it can be mirrored to the cloud. Room stays the source of
 * truth (the app works fully offline); implementations must never throw or block the caller.
 */
interface SyncSink {
    fun cardsChanged(cards: List<CardEntity>) {}
    fun logsAdded(logs: List<ReviewLogEntity>) {}
    fun lessonChanged(progress: LessonProgressEntity) {}
    fun phonemesChanged(rows: List<PhonemeProgressEntity>) {}
    fun drillSessionAdded(session: PhonemeSessionEntity) {}
    fun savedWordsChanged(ids: Set<String>) {}
    fun profileChanged(profile: LearnerProfile) {}
}

object NoSync : SyncSink
