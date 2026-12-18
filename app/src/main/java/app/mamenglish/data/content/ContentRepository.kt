package app.mamenglish.data.content

import android.content.res.AssetManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Read-only course content bundled in assets. Parsed once and cached in memory (a few hundred KB).
 * Kept behind this class so content can later be fetched/updated from a backend without touching UI.
 */
class ContentRepository(
    private val assets: AssetManager,
    private val io: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var curriculum: Curriculum? = null
    private var index: Map<String, Word> = emptyMap()
    private var ipa: IpaChart? = null
    private var diagrams: DiagramSet? = null

    suspend fun curriculum(): Curriculum = mutex.withLock {
        curriculum ?: withContext(io) {
            assets.open(CURRICULUM).bufferedReader().use { json.decodeFromString<Curriculum>(it.readText()) }
        }.also { c ->
            curriculum = c
            index = c.words.associateBy { it.id }
        }
    }

    suspend fun ipaChart(): IpaChart = mutex.withLock {
        ipa ?: withContext(io) {
            assets.open(IPA).bufferedReader().use { json.decodeFromString<IpaChart>(it.readText()) }
        }.also { ipa = it }
    }

    suspend fun diagrams(): DiagramSet = mutex.withLock {
        diagrams ?: withContext(io) {
            assets.open(DIAGRAMS).bufferedReader().use { json.decodeFromString<DiagramSet>(it.readText()) }
        }.also { diagrams = it }
    }

    suspend fun word(id: String): Word? {
        curriculum()
        return index[id]
    }

    suspend fun words(ids: Collection<String>): List<Word> {
        curriculum()
        return ids.mapNotNull { index[it] }
    }

    suspend fun lesson(lessonId: String): Pair<CourseUnit, Lesson>? =
        curriculum().units.firstNotNullOfOrNull { u -> u.lessons.firstOrNull { it.id == lessonId }?.let { u to it } }

    /** Prefix match on the English headword first, then substring on either meaning. */
    suspend fun search(query: String, limit: Int = 30): List<Word> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val all = curriculum().words
        val prefix = all.filter { it.text.lowercase().startsWith(q) }
        val rest = all.filter {
            it !in prefix && (it.text.lowercase().contains(q) ||
                it.meaning.vi.lowercase().contains(q) || it.meaning.en.lowercase().contains(q))
        }
        return (prefix + rest).take(limit)
    }

    private companion object {
        const val CURRICULUM = "content/curriculum.json"
        const val IPA = "content/ipa.json"
        const val DIAGRAMS = "content/ipa_diagrams.json"
    }
}
