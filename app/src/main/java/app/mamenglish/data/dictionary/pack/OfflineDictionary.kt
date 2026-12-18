package app.mamenglish.data.dictionary.pack

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Read-side of the dictionary pack. Holds one read-only connection, reopened when the manager
 * swaps the file (tracked via [DictionaryPackManager.generation]).
 */
class OfflineDictionary(
    private val manager: DictionaryPackManager,
    private val io: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var db: SQLiteDatabase? = null
    private var openedGeneration = -1

    private suspend fun <T> withDb(block: (SQLiteDatabase) -> T): T? = withContext(io) {
        mutex.withLock {
            if (manager.state.value !is DictionaryPackManager.State.Ready) return@withLock null
            val gen = manager.generation.value
            if (db == null || gen != openedGeneration) {
                db?.close()
                db = runCatching {
                    SQLiteDatabase.openDatabase(
                        manager.dbFile.path, null,
                        SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                    )
                }.getOrNull()
                openedGeneration = gen
            }
            db?.let(block)
        }
    }

    /**
     * English input: headword prefix match, exact match first, then by corpus frequency.
     * Vietnamese input (has diacritics, or no English hit): full-text search over Vietnamese meanings.
     */
    suspend fun search(query: String, limit: Int = 50): List<DictHit> {
        val q = query.trim().lowercase().replace(Regex("\\s+"), " ")
        if (q.isEmpty()) return emptyList()
        return withDb { db ->
            val english = if (looksVietnamese(q)) emptyList() else prefixSearch(db, q, limit)
            english.ifEmpty { vietnameseSearch(db, q, limit) }
        }.orEmpty()
    }

    private fun prefixSearch(db: SQLiteDatabase, q: String, limit: Int): List<DictHit> =
        db.rawQuery(
            """SELECT id, word, ipa_us, ipa_uk, level, preview_vi, preview_en FROM headword
               WHERE lc >= ? AND lc < ?
               ORDER BY (lc = ?) DESC, freq DESC, length(lc)
               LIMIT $limit""",
            arrayOf(q, q + '\uFFFF', q),
        ).use { c -> buildList { while (c.moveToNext()) add(c.toHit()) } }

    private fun vietnameseSearch(db: SQLiteDatabase, q: String, limit: Int): List<DictHit> =
        db.rawQuery(
            """SELECT h.id, h.word, h.ipa_us, h.ipa_uk, h.level, h.preview_vi, h.preview_en
               FROM vi_fts JOIN headword h ON h.id = vi_fts.docid
               WHERE vi_fts MATCH ?
               ORDER BY h.freq DESC
               LIMIT $limit""",
            arrayOf(ftsPhrase(q)),
        ).use { c -> buildList { while (c.moveToNext()) add(c.toHit()) } }

    suspend fun entry(id: Long): DictEntry? = withDb { db ->
        db.rawQuery(
            "SELECT id, word, ipa_us, ipa_uk, level, data FROM headword WHERE id = ?",
            arrayOf(id.toString()),
        ).use { c ->
            if (!c.moveToFirst()) return@use null
            DictEntry(
                id = c.getLong(0),
                word = c.getString(1),
                ipaUs = c.getStringOrNull(2),
                ipaUk = c.getStringOrNull(3),
                level = levelOf(c.getStringOrNull(4)),
                data = json.decodeFromString(DictData.serializer(), c.getString(5)),
            )
        }
    }

    suspend fun idOf(word: String): Long? = withDb { db ->
        db.rawQuery("SELECT id FROM headword WHERE lc = ? LIMIT 1", arrayOf(word.trim().lowercase())).use { c ->
            if (c.moveToFirst()) c.getLong(0) else null
        }
    }

    /** Tatoeba sentence pairs containing [word] (porter-stemmed, so "run" also finds "running"). */
    suspend fun sentences(word: String, limit: Int = 6): List<SentencePair> = withDb { db ->
        db.rawQuery(
            """SELECT s.en, s.vi FROM sentence_fts JOIN sentence s ON s.id = sentence_fts.docid
               WHERE sentence_fts MATCH ? ORDER BY length(s.en) LIMIT $limit""",
            arrayOf(ftsPhrase(word.lowercase())),
        ).use { c -> buildList { while (c.moveToNext()) add(SentencePair(c.getString(0), c.getString(1))) } }
    }.orEmpty()

    private fun android.database.Cursor.toHit() = DictHit(
        id = getLong(0),
        word = getString(1),
        ipa = getStringOrNull(2) ?: getStringOrNull(3),
        level = levelOf(getStringOrNull(4)),
        previewVi = getStringOrNull(5),
        previewEn = getStringOrNull(6),
    )

    private fun android.database.Cursor.getStringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)

    private fun levelOf(s: String?) = when (s) {
        "ngsl" -> WordLevel.NGSL
        "nawl" -> WordLevel.NAWL
        else -> null
    }

    companion object {
        private val VIETNAMESE = Regex("[àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ]")

        fun looksVietnamese(s: String) = VIETNAMESE.containsMatchIn(s)

        /** Quotes the query as one FTS phrase so user input can't inject FTS operators. */
        fun ftsPhrase(s: String) = "\"" + s.replace("\"", " ").trim() + "\""
    }
}
