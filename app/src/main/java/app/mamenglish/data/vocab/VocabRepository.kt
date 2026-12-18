package app.mamenglish.data.vocab

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.mamenglish.BuildConfig
import app.mamenglish.data.content.Bilingual
import app.mamenglish.data.content.Example
import app.mamenglish.data.content.Word
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

enum class VocabGroup(val key: String) {
    TOPIC("topic"), DOMAIN("domain"), TYPE("type");

    companion object {
        fun of(key: String) = entries.first { it.key == key }
    }
}

val CEFR_LEVELS = listOf("A1", "A2", "B1", "B2", "C1", "C2")

data class VocabCategory(val group: VocabGroup, val id: String, val name: Bilingual, val emoji: String, val order: Int)

/** Lightweight row kept in memory for all ~11k items: enough to filter, count and pick. */
data class VocabIndexRow(
    val id: String,
    val type: String,
    val level: String,
    val topic: String,
    val domain: String,
    val order: Int,
) {
    fun key(group: VocabGroup) = when (group) {
        VocabGroup.TOPIC -> topic
        VocabGroup.DOMAIN -> domain
        VocabGroup.TYPE -> type
    }
}

data class VocabItem(
    val id: String,
    val type: String,
    val text: String,
    val ipa: String,
    val pos: String,
    val level: String,
    val topic: String,
    val domain: String,
    val meaningVi: String,
    val meaningEn: String,
    val exampleEn: String,
    val exampleVi: String,
) {
    /** Adapts an item to the course [Word] model so lessons, review and FSRS treat both the same way. */
    fun toWord() = Word(
        id = id,
        text = text,
        ipa = ipa,
        partOfSpeech = pos,
        // Sentences have no English gloss; their "meaning" in either language is the translation.
        meaning = Bilingual(vi = meaningVi, en = meaningEn.ifBlank { meaningVi }),
        example = Example(en = exampleEn, vi = exampleVi),
        topic = "$level/$topic",
        kind = type,
    )
}

/**
 * Graded vocabulary (assets/vocab/vocab.db, built by scripts/vocab/build_vocab.py).
 * The DB is copied out of the APK once per app version because SQLite can't open compressed assets.
 */
class VocabRepository(private val context: Context, private val io: CoroutineDispatcher) {
    private val mutex = Mutex()
    private var db: SQLiteDatabase? = null
    private var index: List<VocabIndexRow> = emptyList()
    private var byId: Map<String, VocabIndexRow> = emptyMap()
    private var categories: Map<VocabGroup, List<VocabCategory>> = emptyMap()

    private suspend fun open(): SQLiteDatabase = mutex.withLock {
        db ?: withContext(io) {
            val dir = File(context.filesDir, "vocab").apply { mkdirs() }
            val file = File(dir, "vocab-${BuildConfig.VERSION_CODE}.db")
            if (!file.exists()) {
                dir.listFiles()?.forEach { it.delete() } // drop copies from older app versions
                val tmp = File(dir, "vocab.tmp")
                context.assets.open(ASSET).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(tmp.renameTo(file)) { "could not install vocab db" }
            }
            val opened = SQLiteDatabase.openDatabase(
                file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            index = opened.rawQuery("SELECT id, type, level, topic, domain, ord FROM item ORDER BY ord", null).use { c ->
                buildList(11_000) {
                    while (c.moveToNext()) add(VocabIndexRow(c.getString(0), c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getInt(5)))
                }
            }
            byId = index.associateBy { it.id }
            categories = opened.rawQuery("SELECT kind, id, name_vi, name_en, emoji, ord FROM category ORDER BY ord", null).use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(VocabCategory(VocabGroup.of(c.getString(0)), c.getString(1), Bilingual(c.getString(2), c.getString(3)), c.getString(4), c.getInt(5)))
                    }
                }
            }.groupBy { it.group }
            opened
        }.also { db = it }
    }

    suspend fun index(): List<VocabIndexRow> {
        open()
        return index
    }

    suspend fun categories(group: VocabGroup): List<VocabCategory> {
        open()
        return categories[group].orEmpty()
    }

    suspend fun category(group: VocabGroup, id: String): VocabCategory? = categories(group).firstOrNull { it.id == id }

    /** Ids in a category at a level (level "" = all levels), in course order (level, then frequency). */
    suspend fun ids(level: String, group: VocabGroup, key: String): List<String> =
        index().filter { (level.isEmpty() || it.level == level) && it.key(group) == key }.map { it.id }

    suspend fun items(ids: List<String>): List<VocabItem> {
        if (ids.isEmpty()) return emptyList()
        val database = open()
        return withContext(io) {
            val found = HashMap<String, VocabItem>(ids.size)
            ids.chunked(500).forEach { chunk ->
                val placeholders = chunk.joinToString(",") { "?" }
                database.rawQuery(
                    "SELECT id, type, text, ipa, pos, level, topic, domain, meaning_vi, meaning_en, example_en, example_vi " +
                        "FROM item WHERE id IN ($placeholders)",
                    chunk.toTypedArray(),
                ).use { c -> while (c.moveToNext()) c.toItem().let { found[it.id] = it } }
            }
            ids.mapNotNull { found[it] }
        }
    }

    suspend fun words(ids: List<String>): List<Word> = items(ids).map { it.toWord() }

    /**
     * Distractor pool for an item: same type and level, preferring the same topic, so options are plausible
     * and the learner has to discriminate (similar items side by side).
     */
    suspend fun neighbourIds(id: String, n: Int = 12, random: Random = Random.Default): Pair<List<String>, List<String>> {
        val row = index().let { byId[id] } ?: return emptyList<String>() to emptyList()
        val sameKind = index.filter { it.type == row.type && it.level == row.level && it.id != id }
        val sameTopic = sameKind.filter { it.topic == row.topic }.shuffled(random).take(n).map { it.id }
        val wider = sameKind.shuffled(random).take(n).map { it.id }
        return sameTopic to wider
    }

    /**
     * Search by English text (prefix first, then substring) or Vietnamese meaning. Exact matches
     * come first, then by course order (level, frequency).
     */
    suspend fun search(query: String, limit: Int = 40): List<VocabItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val database = open()
        return withContext(io) {
            database.rawQuery(
                """SELECT id, type, text, ipa, pos, level, topic, domain, meaning_vi, meaning_en, example_en, example_vi FROM item
                   WHERE lower(text) LIKE ? ESCAPE '\' OR lower(meaning_vi) LIKE ? ESCAPE '\'
                   ORDER BY (lower(text) = ?) DESC, (lower(text) LIKE ? ESCAPE '\') DESC, (lower(text) LIKE ? ESCAPE '\') DESC, ord
                   LIMIT $limit""",
                arrayOf("%${q.escapeLike()}%", "%${q.escapeLike()}%", q, "${q.escapeLike()}%", "%${q.escapeLike()}%"),
            ).use { c -> buildList { while (c.moveToNext()) add(c.toItem()) } }
        }
    }

    /** The graded item whose text is exactly [text] (words preferred over phrases). */
    suspend fun byText(text: String): VocabItem? {
        val database = open()
        return withContext(io) {
            database.rawQuery(
                "SELECT id, type, text, ipa, pos, level, topic, domain, meaning_vi, meaning_en, example_en, example_vi FROM item " +
                    "WHERE lower(text) = ? ORDER BY (type = 'word') DESC LIMIT 1",
                arrayOf(text.trim().lowercase()),
            ).use { c -> if (c.moveToFirst()) c.toItem() else null }
        }
    }

    /** Phrasal verbs, idioms and phrases that contain [word] as a whole word. */
    suspend fun expressionsWith(word: String, limit: Int = 12): List<VocabItem> {
        val w = word.trim().lowercase()
        if (w.isEmpty() || ' ' in w) return emptyList()
        val database = open()
        return withContext(io) {
            database.rawQuery(
                """SELECT id, type, text, ipa, pos, level, topic, domain, meaning_vi, meaning_en, example_en, example_vi FROM item
                   WHERE type IN ('phrasal', 'idiom', 'phrase') AND (' ' || lower(text) || ' ') LIKE ? ESCAPE '\'
                   ORDER BY (type = 'phrasal') DESC, ord LIMIT $limit""",
                arrayOf("% ${w.escapeLike()} %"),
            ).use { c -> buildList { while (c.moveToNext()) add(c.toItem()) } }
        }
    }

    /** Same topic and level, for "related words". */
    suspend fun relatedIds(id: String, n: Int = 8): List<String> {
        val row = index().let { byId[id] } ?: return emptyList()
        return index.filter { it.id != id && it.type == row.type && it.topic == row.topic && it.level == row.level }.take(n).map { it.id }
    }

    suspend fun row(id: String): VocabIndexRow? = index().let { byId[id] }

    private fun String.escapeLike() = replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun Cursor.toItem() = VocabItem(
        id = getString(0), type = getString(1), text = getString(2), ipa = getString(3), pos = getString(4),
        level = getString(5), topic = getString(6), domain = getString(7), meaningVi = getString(8),
        meaningEn = getString(9), exampleEn = getString(10), exampleVi = getString(11),
    )

    companion object {
        const val ASSET = "vocab/vocab.db"
        const val ID_PREFIX = "v:"

        fun isVocabId(id: String) = id.startsWith(ID_PREFIX)
    }
}
