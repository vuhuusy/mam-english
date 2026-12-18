package app.mamenglish.domain.phonics

/**
 * Tokenising, normalising and syllabifying phonemic transcriptions in the app's notation
 * (General American, Cambridge US symbols). Pure functions; mirrors scripts/content/ipa_text.py
 * and scripts/content/ipa_normalize.py.
 */
object IpaText {

    private val BOUNDARIES = setOf('/', 'ˈ', 'ˌ', '.', ' ')

    /** Splits [ipa] into chart [symbols], longest match first; stress marks and dots are boundaries. */
    fun tokens(ipa: String, symbols: Collection<String>): List<String> {
        val ordered = symbols.distinct().sortedByDescending { it.length }
        val out = ArrayList<String>()
        for (chunk in chunks(ipa)) {
            var i = 0
            while (i < chunk.length) {
                val sym = ordered.firstOrNull { chunk.startsWith(it, i) }
                if (sym != null) {
                    out += sym
                    i += sym.length
                } else {
                    i++
                }
            }
        }
        return out
    }

    /** Character ranges of each phoneme in [ipa] (for highlighting), in order. */
    fun spans(ipa: String, symbols: Collection<String>): List<Pair<IntRange, String>> {
        val ordered = symbols.distinct().sortedByDescending { it.length }
        val out = ArrayList<Pair<IntRange, String>>()
        var i = 0
        while (i < ipa.length) {
            if (ipa[i] in BOUNDARIES) { i++; continue }
            val sym = ordered.firstOrNull { ipa.startsWith(it, i) }
            if (sym == null) { i++; continue }
            out += (i until i + sym.length) to sym
            i += sym.length
        }
        return out
    }

    private fun chunks(ipa: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in ipa) {
            if (ch in BOUNDARIES) {
                if (cur.isNotEmpty()) out += cur.toString()
                cur.clear()
            } else {
                cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    /** Replaces the first occurrence of phoneme [from] with [to] (token-wise), keeping stress and dots. */
    fun substitute(ipa: String, symbols: Collection<String>, from: String, to: String): String? {
        val ordered = symbols.distinct().sortedByDescending { it.length }
        val sb = StringBuilder()
        var i = 0
        var done = false
        while (i < ipa.length) {
            val ch = ipa[i]
            if (ch in BOUNDARIES) {
                sb.append(ch)
                i++
                continue
            }
            val sym = ordered.firstOrNull { ipa.startsWith(it, i) }
            if (sym == null) {
                sb.append(ch)
                i++
                continue
            }
            sb.append(if (!done && sym == from) to.also { done = true } else sym)
            i += sym.length
        }
        return if (done) sb.toString() else null
    }

    // ------------------------------------------------------------------------------- normalising

    private val VOWELS = "aeiouæɑɒɔəɚɛɝɜɪʊʌɐ".toSet()

    /**
     * Converts Wiktionary-style General American IPA (as stored in the offline dictionary) to the
     * app's phonemic notation. Best effort: the source mixes phonetic detail and variants.
     */
    fun normalize(raw: String): String {
        var s = raw.trim().trim('/', '[', ']')
        // Keep only the first variant ("bæθ~beəθ", "a, b").
        s = s.split('~', ',', ';').first().trim()
        s = s.replace("\u0361", "").replace("\u032F", "").replace("(", "").replace(")", "")
        s = s.replace(Regex("([nlm])\u0329"), "ə$1")
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() || it == 'ː' }
        for ((a, b) in REPLACEMENTS) s = s.replace(a, b)
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            val next = s.getOrNull(i + 1)
            when {
                ch in "ɑɔuɝ" && next != 'ː' -> {
                    if (ch == 'ɔ' && next == 'ɪ') { out.append("ɔɪ"); i += 2; continue }
                    out.append(ch).append('ː')
                }
                ch == 'o' -> {
                    when (next) {
                        'ʊ' -> { out.append("oʊ"); i += 2; continue }
                        'r' -> out.append("ɔː")
                        else -> out.append("oʊ")
                    }
                }
                ch == 'a' && next != 'ɪ' && next != 'ʊ' -> out.append("ɑː")
                ch == 'i' && next != 'ː' -> {
                    // Stressed if no vowel stands between the last stress mark and this i (same syllable).
                    val m = Regex("[ˈˌ]([^.ˈˌ]*)$").find(out)
                    val stressed = m != null && m.groupValues[1].none { it in VOWELS }
                    val beforeConsonant = next != null && next !in VOWELS && next !in ".ˈˌ"
                    out.append(if (stressed || beforeConsonant) "iː" else "i")
                }
                ch == 'ə' && next == 'r' && (i + 2 >= s.length || s[i + 2] !in VOWELS) -> {
                    out.append('ɚ'); i += 2; continue
                }
                else -> out.append(ch)
            }
            i++
        }
        return "/$out/"
    }

    private val REPLACEMENTS = listOf(
        "ɹ" to "r", "ɾ" to "t", "ɫ" to "l", "ɛ" to "e", "ɐ" to "ə", "ɒ" to "ɑ", "ʍ" to "w", "ʔ" to "t",
        "g" to "ɡ", "ɜr" to "ɝ", "ɝr" to "ɝ", "ɜ" to "ɝ", "ɨ" to "ɪ", "ä" to "ɑ", "ɵ" to "oʊ",
    )

    // ------------------------------------------------------------------------------- syllables

    data class Syllable(val phonemes: List<String>, val stress: Stress)

    enum class Stress { None, Primary, Secondary }

    /**
     * Syllables of a transcription. Uses the dots and stress marks when present; otherwise splits
     * by maximal onset (the longest consonant cluster that can begin an English word).
     */
    fun syllables(ipa: String, symbols: Collection<String>, vowels: Set<String>): List<Syllable> {
        val body = ipa.trim().trim('/')
        val marked = body.contains('.') || body.count { it == 'ˈ' || it == 'ˌ' } > 1 ||
            (body.contains('ˈ') && !body.startsWith('ˈ'))
        val raw = if (marked) splitMarked(body) else listOf(body)
        val result = ArrayList<Syllable>()
        for (part in raw) {
            val stress = when {
                part.startsWith('ˈ') -> Stress.Primary
                part.startsWith('ˌ') -> Stress.Secondary
                else -> Stress.None
            }
            val toks = tokens(part, symbols)
            if (toks.isEmpty()) continue
            val nuclei = toks.count { it in vowels }
            if (nuclei <= 1) {
                result += Syllable(toks, stress)
            } else {
                val split = splitByOnset(toks, vowels)
                split.forEachIndexed { idx, s -> result += Syllable(s, if (idx == 0) stress else Stress.None) }
            }
        }
        // A single-syllable word is implicitly stressed.
        if (result.size == 1 && result[0].stress == Stress.None) return listOf(result[0].copy(stress = Stress.Primary))
        return result
    }

    private fun splitMarked(body: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in body) {
            when (ch) {
                '.' -> { if (cur.isNotEmpty()) out += cur.toString(); cur.clear() }
                'ˈ', 'ˌ' -> { if (cur.isNotEmpty()) out += cur.toString(); cur.clear(); cur.append(ch) }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    /** Legal English onsets (phonemes), used for maximal-onset syllabification. */
    private val ONSETS: Set<List<String>> = buildSet {
        val singles = listOf("p", "b", "t", "d", "k", "ɡ", "f", "v", "θ", "ð", "s", "z", "ʃ", "ʒ", "h", "tʃ", "dʒ", "m", "n", "l", "r", "j", "w")
        singles.forEach { add(listOf(it)) }
        listOf("p", "b", "k", "ɡ", "f").forEach { c -> add(listOf(c, "l")); add(listOf(c, "r")) }
        listOf("t", "d", "θ", "ʃ").forEach { c -> add(listOf(c, "r")) }
        listOf("t", "d", "k", "ɡ", "s", "θ").forEach { c -> add(listOf(c, "w")) }
        listOf("p", "b", "t", "d", "k", "ɡ", "f", "v", "m", "n", "h", "l", "s").forEach { c -> add(listOf(c, "j")) }
        listOf("p", "t", "k", "m", "n", "l", "w", "f").forEach { c -> add(listOf("s", c)) }
        listOf(listOf("s", "p", "r"), listOf("s", "t", "r"), listOf("s", "k", "r"), listOf("s", "p", "l"), listOf("s", "k", "w"),
            listOf("s", "k", "j"), listOf("s", "p", "j")).forEach { add(it) }
    }

    private fun splitByOnset(toks: List<String>, vowels: Set<String>): List<List<String>> {
        val nucleusIdx = toks.indices.filter { toks[it] in vowels }
        val cuts = ArrayList<Int>()
        for (k in 0 until nucleusIdx.size - 1) {
            val from = nucleusIdx[k] + 1
            val to = nucleusIdx[k + 1] // exclusive: consonants between two nuclei
            var cut = to
            for (start in from..to) {
                val cluster = toks.subList(start, to)
                if (cluster.isEmpty() || cluster in ONSETS) { cut = start; break }
            }
            cuts += cut
        }
        val out = ArrayList<List<String>>()
        var prev = 0
        for (c in cuts) { out += toks.subList(prev, c); prev = c }
        out += toks.subList(prev, toks.size)
        return out.filter { it.isNotEmpty() }
    }
}
