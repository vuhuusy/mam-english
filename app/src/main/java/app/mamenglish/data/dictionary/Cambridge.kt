package app.mamenglish.data.dictionary

import android.net.Uri
import app.mamenglish.data.content.ExplainLang
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Cambridge Dictionary integration.
 *
 * Two tiers, by licence:
 *  1. Web lookup (always available): opens the public entry page in a Custom Tab. No content is
 *     copied into the app, so no data licence is needed.
 *  2. Official API (optional): Cambridge only grants keys on application, and the default grant is
 *     for evaluation. Enabled when CAMBRIDGE_API_KEY is set at build time. We deliberately do NOT
 *     scrape the website: it violates their terms and breaks on every markup change.
 */
object CambridgeLinks {
    private const val BASE = "https://dictionary.cambridge.org/dictionary"

    fun entryUrl(word: String, lang: ExplainLang): Uri {
        val dict = if (lang == ExplainLang.VI) "english-vietnamese" else "english"
        val slug = word.trim().lowercase().replace(Regex("\\s+"), "-")
        return Uri.parse(BASE).buildUpon().appendPath(dict).appendPath(slug).build()
    }
}

@Serializable
data class CambridgeEntry(
    val entryId: String? = null,
    val entryLabel: String? = null,
    val entryUrl: String? = null,
    val entryContent: String? = null,
    val format: String? = null,
)

class CambridgeApiClient(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val dictCode: String,
    private val io: CoroutineDispatcher,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val isEnabled: Boolean get() = apiKey.isNotBlank()

    /** Returns the first matching entry as HTML, null when nothing matches. */
    suspend fun searchFirst(query: String): Result<CambridgeEntry?> = withContext(io) {
        runCatching {
            check(isEnabled) { "Cambridge API key not configured" }
            val url = "$API_BASE/dictionaries/$dictCode/search/first/".toHttpUrl().newBuilder()
                .addQueryParameter("q", query.trim())
                .addQueryParameter("format", "html")
                .build()
            val request = Request.Builder().url(url)
                .header("accessKey", apiKey)
                .header("Accept", "application/json")
                .build()
            http.newCall(request).execute().use { resp ->
                when {
                    resp.code == 404 -> null
                    !resp.isSuccessful -> throw IOException("Cambridge API HTTP ${resp.code}")
                    else -> json.decodeFromString(CambridgeEntry.serializer(), resp.body!!.string())
                }
            }
        }
    }

    private companion object {
        const val API_BASE = "https://dictionary.cambridge.org/api/v1"
    }
}
