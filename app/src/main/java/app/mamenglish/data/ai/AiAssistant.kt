package app.mamenglish.data.ai

/**
 * Seam for optional LLM features (explanations, personalised examples, sentence feedback).
 * The app is fully functional offline without it; screens check [available] and say plainly when
 * AI feedback isn't configured instead of pretending to evaluate. A backend-backed implementation
 * should return structured, schema-validated output and cache results per word, so opening a word
 * never triggers a network call by itself.
 */
interface AiAssistant {
    val available: Boolean

    /** Feedback on a learner's sentence using [word], or null if unavailable. */
    suspend fun sentenceFeedback(word: String, sentence: String): SentenceFeedback?
}

data class SentenceFeedback(
    val grammar: String?,
    val wordChoice: String?,
    val collocation: String?,
    val naturalness: String?,
    val corrected: String?,
)

/** Default: no provider configured. */
object NoAiAssistant : AiAssistant {
    override val available = false
    override suspend fun sentenceFeedback(word: String, sentence: String): SentenceFeedback? = null
}
