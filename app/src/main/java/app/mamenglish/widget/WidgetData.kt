package app.mamenglish.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.mamenglish.MainActivity
import app.mamenglish.MamApp
import app.mamenglish.data.content.ExplainLang
import app.mamenglish.data.vocab.CEFR_LEVELS
import app.mamenglish.data.vocab.VocabItem
import app.mamenglish.domain.progress.Streak
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** Deep-link targets understood by MainActivity / MamNavHost. */
object DeepLink {
    const val EXTRA_DEST = "app.mamenglish.DEST"
    const val EXTRA_ITEM = "app.mamenglish.ITEM"
    const val LEARN = "learn"
    const val REVIEW = "review"
    const val VOCAB = "vocab"
    const val DICTIONARY = "dictionary"
    const val ITEM = "item"

    fun intent(context: Context, dest: String, item: String? = null): Intent =
        Intent(context, MainActivity::class.java)
            .setAction("app.mamenglish.OPEN_$dest")
            // Unique data so PendingIntents for different targets never collapse into one.
            .setData(Uri.parse("mamenglish://open/$dest/${item.orEmpty()}"))
            .putExtra(EXTRA_DEST, dest)
            .apply { if (item != null) putExtra(EXTRA_ITEM, item) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

data class WidgetStats(val due: Int, val streak: Int, val learned: Int, val cards: Int, val nextDue: Instant?)

data class WordOfDay(val item: VocabItem, val lang: ExplainLang)

/** Reads widget data straight from the app's repositories (widgets run in the app process). */
object WidgetData {

    private fun container(context: Context) = (context.applicationContext as MamApp).container

    suspend fun stats(context: Context): WidgetStats {
        val c = container(context)
        val now = c.clock.instant()
        val activity = c.study.observeActivitySince(now.minus(Duration.ofDays(400))).first()
        return WidgetStats(
            due = c.study.observeDueCount(now).first(),
            streak = Streak.current(activity.map(Instant::ofEpochMilli), LocalDate.now(c.clock), c.clock.zone),
            learned = c.study.observeLearnedCount().first(),
            cards = c.study.observeCardCount().first(),
            nextDue = c.study.observeNextDue(now).first()?.let(Instant::ofEpochMilli),
        )
    }

    /**
     * A not-yet-learned word at the learner's current level: the first CEFR level where under 80% of words
     * are in the deck. Stable for a day; [offset] advances it when the learner taps "another word".
     */
    suspend fun wordOfDay(context: Context, offset: Int): WordOfDay? {
        val c = container(context)
        val index = c.vocab.index().filter { it.type == "word" }
        if (index.isEmpty()) return null
        val known = c.study.observeCardIds().first().toHashSet()
        val level = CEFR_LEVELS.firstOrNull { lv ->
            val atLevel = index.filter { it.level == lv }
            atLevel.isNotEmpty() && atLevel.count { it.id in known } < atLevel.size * 0.8
        } ?: CEFR_LEVELS.last()
        val candidates = index.filter { it.level == level && it.id !in known }.ifEmpty { index.filter { it.level == level } }
        val day = LocalDate.now(c.clock).toEpochDay()
        val pick = candidates[Math.floorMod(day * 7919 + offset, candidates.size.toLong()).toInt()]
        val item = c.vocab.items(listOf(pick.id)).firstOrNull() ?: return null
        return WordOfDay(item, c.settings.settings.first().explainLang)
    }
}
