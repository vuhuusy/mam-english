package app.mamenglish.platform

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The two interface languages. Learning content (English words, IPA, examples) never changes with it. */
enum class AppLanguage(val tag: String) {
    VI("vi"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage? = entries.firstOrNull { tag != null && tag.lowercase().startsWith(it.tag) }

        /**
         * First-run choice when the learner hasn't picked one: Vietnamese on a Vietnamese device
         * (the app's audience), otherwise English, which is also the resource fallback.
         */
        fun defaultFor(deviceTag: String?): AppLanguage = if (fromTag(deviceTag) == VI) VI else EN
    }
}

/**
 * Per-app interface language.
 *
 * - Android 13+: the platform per-app language API ([LocaleManager]); the system applies it to every
 *   context in the process (activities, widgets) and it also appears under Settings › Apps › Language.
 * - Android 8–12: the choice is stored in SharedPreferences (read synchronously, so it is available
 *   before the first frame), applied by wrapping the activity's base context, and the activity is
 *   recreated on change. Widgets build a localized context per update ([localized]).
 *
 * Only presentation changes: no database, FSRS or progress data is touched.
 */
object AppLocale {
    private const val PREFS = "app_locale"
    private const val KEY = "language"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The stored choice, or null if the learner never picked one. */
    fun stored(context: Context): AppLanguage? = AppLanguage.fromTag(prefs(context).getString(KEY, null))

    fun current(context: Context): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sys = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (sys != null && !sys.isEmpty) AppLanguage.fromTag(sys[0].toLanguageTag())?.let { return it }
        }
        return stored(context) ?: AppLanguage.defaultFor(deviceLocale().toLanguageTag())
    }

    fun set(activity: Activity, lang: AppLanguage) {
        if (current(activity) == lang && stored(activity) == lang) return
        prefs(activity).edit().putString(KEY, lang.tag).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system recreates the activity with the new configuration.
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(lang.tag)
        } else {
            activity.recreate()
        }
    }

    /**
     * Keeps the stored value in step with the platform (Android 13+, where the learner can also change
     * it in system settings) and, on first run, applies the default so both paths agree.
     */
    fun sync(context: Context) {
        val now = current(context)
        if (stored(context) != now) prefs(context).edit().putString(KEY, now.tag).apply()
    }

    /** Base-context wrapper for activities on Android 8–12 (no-op on 13+, where the platform does it). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        return localized(base)
    }

    /** A context whose resources use the app language; used by widgets and other non-activity UI. */
    fun localized(context: Context): Context {
        val locale = Locale.forLanguageTag(current(context).tag)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }

    private fun deviceLocale(): Locale =
        android.content.res.Resources.getSystem().configuration.locales.let { if (it.isEmpty) Locale.getDefault() else it[0] }
}
