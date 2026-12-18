package app.mamenglish.data.vocab

import android.content.res.AssetManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Curated usage knowledge (assets/vocab/extras.json, built by scripts/vocab/build_extras.py). */
@Serializable
data class VocabExtras(
    val version: Int = 1,
    val collocations: Map<String, List<Collocation>> = emptyMap(),
    val families: List<WordFamily> = emptyList(),
    val synonyms: List<SynonymGroup> = emptyList(),
    val confusables: List<Confusable> = emptyList(),
)

@Serializable
data class Collocation(val phrase: String, val vi: String, val en: String, val exVi: String)

@Serializable
data class FamilyMember(val word: String, val pos: String, val vi: String)

@Serializable
data class BlankExercise(
    val sentence: String,
    val answer: String,
    val vi: String,
    val options: List<String>,
    /** Why the answer is right (confusables); empty for word-form items. */
    val why: String = "",
)

@Serializable
data class WordFamily(val root: String, val members: List<FamilyMember>, val note: String, val exercises: List<BlankExercise>)

@Serializable
data class SynonymNote(val word: String, val note: String)

@Serializable
data class SynonymGroup(val topic: String, val overview: String, val items: List<SynonymNote>)

@Serializable
data class Confusable(val id: String, val words: List<String>, val explain: String, val exercises: List<BlankExercise>)

class VocabExtrasRepository(private val assets: AssetManager, private val io: CoroutineDispatcher) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var cache: VocabExtras? = null

    suspend fun extras(): VocabExtras = mutex.withLock {
        cache ?: withContext(io) {
            runCatching {
                assets.open(ASSET).bufferedReader().use { json.decodeFromString(VocabExtras.serializer(), it.readText()) }
            }.getOrDefault(VocabExtras())
        }.also { cache = it }
    }

    suspend fun collocations(word: String): List<Collocation> = extras().collocations[word.lowercase()].orEmpty()

    suspend fun family(word: String): WordFamily? =
        extras().families.firstOrNull { f -> f.root.equals(word, true) || f.members.any { it.word.equals(word, true) } }

    suspend fun synonyms(word: String): SynonymGroup? =
        extras().synonyms.firstOrNull { g -> g.items.any { it.word.equals(word, true) } }

    suspend fun confusables(word: String): List<Confusable> =
        extras().confusables.filter { c -> c.words.any { it.equals(word, true) } }

    companion object {
        const val ASSET = "vocab/extras.json"
    }
}
