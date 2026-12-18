package app.mamenglish.domain.progress

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object Streak {

    /**
     * Consecutive study days ending today, or ending yesterday if the learner hasn't studied yet
     * today (so the streak doesn't look broken in the morning).
     */
    fun current(activity: Collection<Instant>, today: LocalDate, zone: ZoneId): Int {
        val days = activity.mapTo(HashSet()) { it.atZone(zone).toLocalDate() }
        var cursor = if (today in days) today else today.minusDays(1)
        var count = 0
        while (cursor in days) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }
}
