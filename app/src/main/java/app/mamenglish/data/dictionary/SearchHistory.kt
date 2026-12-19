package app.mamenglish.data.dictionary

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Words the learner opened in the dictionary, newest first. Stored as words, not ids, so they survive pack updates. */
class SearchHistory(private val store: DataStore<Preferences>) {

    val recent: Flow<List<String>> = store.data.map { decode(it[KEY]) }

    suspend fun add(word: String) {
        store.edit { it[KEY] = encode(push(decode(it[KEY]), word)) }
    }

    suspend fun clear() {
        store.edit { it.remove(KEY) }
    }

    companion object {
        private val KEY = stringPreferencesKey("dict_recent")
        const val MAX = 12

        /** Moves [word] to the front, case-insensitively de-duplicated, capped at [max]. */
        fun push(list: List<String>, word: String, max: Int = MAX): List<String> {
            val w = word.trim()
            if (w.isEmpty()) return list
            return (listOf(w) + list.filterNot { it.equals(w, ignoreCase = true) }).take(max)
        }

        private fun decode(s: String?): List<String> = s?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
        private fun encode(list: List<String>): String = list.joinToString("\n")
    }
}
