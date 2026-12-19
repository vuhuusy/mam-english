package app.mamenglish.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.mamenglish.data.content.ExplainLang
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

enum class Accent { US, UK }
enum class ThemeMode { SYSTEM, LIGHT, DARK }


data class UserSettings(
    val explainLang: ExplainLang = ExplainLang.VI,
    val accent: Accent = Accent.US,
    val speechRate: Float = 1.0f,
    /** Cards per review session (0 = all due cards). */
    val reviewSessionSize: Int = 20,
    /** New vocabulary items introduced per study session. */
    val newPerSession: Int = 10,
    val desiredRetention: Float = 0.9f,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val soundEffects: Boolean = true,
    /** The Home card offering the natural voice pack was dismissed. */
    val voicePromptDismissed: Boolean = false,
)

class SettingsRepository(private val store: DataStore<Preferences>) {

    val settings: Flow<UserSettings> = store.data.map { p ->
        val d = UserSettings()
        UserSettings(
            explainLang = p[LANG]?.let { runCatching { ExplainLang.valueOf(it) }.getOrNull() } ?: d.explainLang,
            accent = p[ACCENT]?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: d.accent,
            speechRate = p[RATE] ?: d.speechRate,
            reviewSessionSize = p[LIMIT] ?: d.reviewSessionSize,
            newPerSession = p[NEW_PER_SESSION] ?: d.newPerSession,
            desiredRetention = p[RETENTION] ?: d.desiredRetention,
            themeMode = p[THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            dynamicColor = p[DYNAMIC] ?: d.dynamicColor,
            soundEffects = p[SFX] ?: d.soundEffects,
            voicePromptDismissed = p[VOICE_PROMPT] ?: false,
        )
    }.distinctUntilChanged()

    suspend fun setExplainLang(v: ExplainLang) = store.edit { it[LANG] = v.name }
    suspend fun setAccent(v: Accent) = store.edit { it[ACCENT] = v.name }
    suspend fun setSpeechRate(v: Float) = store.edit { it[RATE] = v.coerceIn(0.5f, 1.2f) }
    suspend fun setReviewSessionSize(v: Int) = store.edit { it[LIMIT] = v.coerceIn(0, 500) }
    suspend fun setNewPerSession(v: Int) = store.edit { it[NEW_PER_SESSION] = v.coerceIn(3, 50) }
    suspend fun setDesiredRetention(v: Float) = store.edit { it[RETENTION] = v.coerceIn(0.8f, 0.95f) }
    suspend fun setThemeMode(v: ThemeMode) = store.edit { it[THEME] = v.name }
    suspend fun setDynamicColor(v: Boolean) = store.edit { it[DYNAMIC] = v }
    suspend fun setSoundEffects(v: Boolean) = store.edit { it[SFX] = v }
    suspend fun dismissVoicePrompt() = store.edit { it[VOICE_PROMPT] = true }

    private companion object {
        val LANG = stringPreferencesKey("explain_lang")
        val ACCENT = stringPreferencesKey("accent")
        val RATE = floatPreferencesKey("speech_rate")
        val LIMIT = intPreferencesKey("daily_review_limit") // key kept for existing installs
        val NEW_PER_SESSION = intPreferencesKey("new_per_session")
        val RETENTION = floatPreferencesKey("desired_retention")
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val SFX = booleanPreferencesKey("sound_effects")
        val VOICE_PROMPT = booleanPreferencesKey("voice_prompt_dismissed")
    }
}
