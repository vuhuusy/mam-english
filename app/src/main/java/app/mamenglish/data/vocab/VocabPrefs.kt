package app.mamenglish.data.vocab

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Lightweight per-user vocabulary state that doesn't affect scheduling: saved (bookmarked) words,
 * words opened ("encountered", never counted as progress) and recent searches. Kept in DataStore
 * so no database migration is needed.
 */
class VocabPrefs(
    private val store: DataStore<Preferences>,
    private val sync: () -> app.mamenglish.data.sync.SyncSink = { app.mamenglish.data.sync.NoSync },
) {
    val saved: Flow<Set<String>> = store.data.map { it[SAVED].orEmpty() }.distinctUntilChanged()
    val encountered: Flow<Set<String>> = store.data.map { it[SEEN].orEmpty() }.distinctUntilChanged()
    val recentSearches: Flow<List<String>> = store.data.map { p ->
        p[RECENT]?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    }.distinctUntilChanged()

    suspend fun toggleSaved(id: String) {
        val after = store.edit { p ->
            val cur = p[SAVED].orEmpty()
            p[SAVED] = if (id in cur) cur - id else cur + id
        }
        sync().savedWordsChanged(after[SAVED].orEmpty())
    }

    /** Replaces saved words with the merged set from the cloud. */
    suspend fun setSaved(ids: Set<String>) = store.edit { it[SAVED] = ids }

    suspend fun savedNow(): Set<String> = store.data.map { it[SAVED].orEmpty() }.first()

    /** Per-learner state, wiped on sign-out so the next account starts clean. */
    suspend fun clear() = store.edit { p ->
        p.remove(SAVED)
        p.remove(SEEN)
        p.remove(RECENT)
    }

    suspend fun markEncountered(id: String) = store.edit { p ->
        val cur = p[SEEN].orEmpty()
        if (id !in cur) p[SEEN] = cur + id
    }

    suspend fun addRecentSearch(q: String) = store.edit { p ->
        val query = q.trim().replace('\n', ' ')
        if (query.isEmpty()) return@edit
        val cur = p[RECENT]?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        p[RECENT] = (listOf(query) + cur.filterNot { it.equals(query, true) }).take(MAX_RECENT).joinToString("\n")
    }

    suspend fun clearRecentSearches() = store.edit { it.remove(RECENT) }

    private companion object {
        const val MAX_RECENT = 12
        val SAVED = stringSetPreferencesKey("vocab_saved")
        val SEEN = stringSetPreferencesKey("vocab_encountered")
        val RECENT = stringPreferencesKey("vocab_recent_searches")
    }
}
