package app.mamenglish.domain.phonics

import kotlin.random.Random

/** The six listening-drill exercise types, in order of increasing difficulty. */
enum class DrillType { WordRecognition, MinimalPair, SoundRecognition, TargetSound, WordToIpa, IpaToAudio }

data class DrillWord(val word: String, val ipa: String)

/** A minimal-pair contrast reduced to what the generator needs. */
data class DrillContrast(
    val id: String,
    val a: String,
    val b: String,
    val pairs: List<Pair<DrillWord, DrillWord>>,
    /** Difficulty for ordering: the harder of the two phonemes (1..3). */
    val level: Int,
)

/** One answer option. [audio] is set when the option is heard rather than read. */
data class DrillOption(val id: String, val label: String, val audio: String? = null)

data class DrillQuestion(
    val type: DrillType,
    /** Word played automatically (if any). */
    val audio: String?,
    /** Text shown in the prompt: an IPA transcription, a word or a target symbol. */
    val shown: String?,
    val options: List<DrillOption>,
    val answerId: String,
    /** Phoneme credited with the result. */
    val target: String,
    val contrastId: String?,
    /** The pair partner, for the explanation (e.g. "sheep /ʃiːp/ vs ship /ʃɪp/"). */
    val contrastWord: DrillWord?,
    val answerWord: DrillWord?,
)

/**
 * Builds a listening-drill session.
 *
 * - Questions are randomised but ordered by exercise difficulty, then contrast difficulty, so a
 *   session warms up with word recognition and ends with transcription and IPA-to-audio.
 * - Contrasts rotate and no target word repeats within a session (avoids rote answers).
 * - With [focus] symbols (weak or due sounds), contrasts and target-sound items involving them
 *   are preferred.
 */
class DrillGenerator(
    private val contrasts: List<DrillContrast>,
    /** Example words per phoneme (from the lessons), used for target-sound questions. */
    private val examples: Map<String, List<DrillWord>>,
    private val symbols: Collection<String>,
    /** Frequently confused phonemes per phoneme, for extra transcription distractors. */
    private val confusable: Map<String, List<String>>,
    private val random: Random = Random.Default,
) {
    fun session(size: Int, focus: Set<String> = emptySet(), only: String? = null, types: List<DrillType> = DrillType.entries): List<DrillQuestion> {
        val pool = contrasts.filter { only == null || it.id == only }
        require(pool.isNotEmpty()) { "no contrasts" }
        val preferred = pool.filter { it.a in focus || it.b in focus }
        // Focus contrasts get two of every three slots when present.
        val rest = (pool - preferred.toSet()).shuffled(random)
        val ordered = if (preferred.isEmpty()) rest else preferred.shuffled(random) + preferred.shuffled(random) + rest
        val usedWords = HashSet<String>()
        val out = ArrayList<DrillQuestion>()
        // Spread types evenly over the session, in difficulty order.
        val plan = List(size) { i -> types[(i * types.size) / size] }
        var ci = 0
        for (type in plan) {
            var q: DrillQuestion? = null
            var tries = 0
            while (q == null && tries < pool.size * 3) {
                val c = ordered[ci % ordered.size]
                ci++
                tries++
                q = build(type, c, usedWords, focus)
            }
            if (q != null) {
                out += q
                q.answerWord?.let { usedWords += it.word }
            }
        }
        // Sounds without a minimal-pair contrast (e.g. /h/, /ɔː/) are practised as target-sound items.
        val uncovered = focus.filter { f -> pool.none { it.a == f || it.b == f } }
        if (uncovered.isNotEmpty()) {
            val extra = ArrayList<DrillQuestion>()
            repeat(size / 2) { i -> targetSound(uncovered[i % uncovered.size], usedWords, null)?.let { q -> extra += q; usedWords += q.answerId } }
            if (extra.isNotEmpty()) {
                out.subList(0, minOf(extra.size, out.size)).clear()
                out.addAll(extra)
            }
        }
        // Within the same type, easier contrasts first.
        val levels = contrasts.associate { it.id to it.level }
        return out.sortedWith(compareBy({ it.type.ordinal }, { levels[it.contrastId] ?: 2 }))
    }

    /** A fresh variant of [q] for the retry round: same target and contrast, reshuffled options. */
    fun retry(q: DrillQuestion): DrillQuestion = q.copy(options = q.options.shuffled(random))

    private fun pickPair(c: DrillContrast, used: Set<String>): Pair<DrillWord, DrillWord>? {
        val free = c.pairs.filter { it.first.word !in used && it.second.word !in used }
        return (free.ifEmpty { c.pairs }).randomOrNull(random)
    }

    private fun build(type: DrillType, c: DrillContrast, used: Set<String>, focus: Set<String>): DrillQuestion? {
        val pair = pickPair(c, used) ?: return null
        // Prefer the focus sound as the spoken side when there is one.
        val spokenIsA = when {
            c.a in focus && c.b !in focus -> true
            c.b in focus && c.a !in focus -> false
            else -> random.nextBoolean()
        }
        val (spoken, other) = if (spokenIsA) pair.first to pair.second else pair.second to pair.first
        val target = if (spokenIsA) c.a else c.b
        val otherSym = if (spokenIsA) c.b else c.a
        return when (type) {
            DrillType.WordRecognition -> {
                val extra = c.pairs.flatMap { listOf(it.first, it.second) }
                    .filter { it.word != spoken.word && it.word != other.word }.shuffled(random).take(2)
                val options = (listOf(spoken, other) + extra).shuffled(random).map { DrillOption(it.word, it.word) }
                DrillQuestion(type, spoken.word, null, options, spoken.word, target, c.id, other, spoken)
            }
            DrillType.MinimalPair -> {
                val options = listOf(pair.first, pair.second).map { DrillOption(it.word, "${it.word}  ${it.ipa}") }
                DrillQuestion(type, spoken.word, null, options, spoken.word, target, c.id, other, spoken)
            }
            DrillType.SoundRecognition -> {
                val options = listOf(c.a, c.b).shuffled(random).map { DrillOption(it, "/$it/") }
                DrillQuestion(type, spoken.word, null, options, target, target, c.id, other, spoken)
            }
            DrillType.IpaToAudio -> {
                val options = listOf(spoken, other).shuffled(random).mapIndexed { i, w -> DrillOption(w.word, "${i + 1}", audio = w.word) }
                DrillQuestion(type, null, spoken.ipa, options, spoken.word, target, c.id, other, spoken)
            }
            DrillType.WordToIpa -> {
                val distractors = LinkedHashSet<String>()
                distractors += other.ipa.takeIf { other.word != spoken.word } ?: return null
                // A second wrong transcription: swap the target sound for another sound learners confuse it with.
                for (alt in (confusable[target].orEmpty() - otherSym).shuffled(random)) {
                    val swapped = IpaText.substitute(spoken.ipa, symbols, target, alt) ?: continue
                    if (swapped != spoken.ipa && swapped != other.ipa) { distractors += swapped; break }
                }
                // The partner's transcription is the real word "other"; make sure it isn't identical by accident.
                val options = (listOf(spoken.ipa) + distractors).distinct().shuffled(random).map { DrillOption(it, it) }
                if (options.size < 2) return null
                DrillQuestion(type, spoken.word, spoken.word, options, spoken.ipa, target, c.id, other, spoken)
            }
            DrillType.TargetSound -> targetSound(target, used, c)
        }
    }

    /** "Which word contains /θ/?" — one word with the sound, three without (checked on the IPA). */
    private fun targetSound(target: String, used: Set<String>, c: DrillContrast?): DrillQuestion? {
        val withTarget = examples[target].orEmpty().filter { target in IpaText.tokens(it.ipa, symbols) && it.word !in used }
        val answer = withTarget.randomOrNull(random) ?: return null
        val candidates = (confusable[target].orEmpty() + listOfNotNull(c?.a, c?.b) - target).ifEmpty { examples.keys.filter { it != target } }.distinct()
            .flatMap { examples[it].orEmpty() }
            .filter { target !in IpaText.tokens(it.ipa, symbols) && it.word != answer.word }
            .distinctBy { it.word }
            .shuffled(random)
            .take(3)
        if (candidates.size < 2) return null
        val options = (candidates + answer).shuffled(random).map { DrillOption(it.word, it.word, audio = it.word) }
        return DrillQuestion(DrillType.TargetSound, null, target, options, answer.word, target, c?.id, null, answer)
    }
}
