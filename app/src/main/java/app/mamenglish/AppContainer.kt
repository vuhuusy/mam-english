package app.mamenglish

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import app.mamenglish.data.dictionary.SearchHistory
import androidx.room.Room
import app.mamenglish.data.ai.AiAssistant
import app.mamenglish.data.ai.NoAiAssistant
import app.mamenglish.data.content.ContentRepository
import app.mamenglish.data.db.AppDatabase
import app.mamenglish.data.db.MIGRATION_1_2
import app.mamenglish.data.dictionary.pack.DictionaryPackManager
import app.mamenglish.data.dictionary.pack.OfflineDictionary
import app.mamenglish.data.phonics.PhonicsRepository
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.study.StudyRepository
import app.mamenglish.data.vocab.LexiconRepository
import app.mamenglish.data.vocab.VocabExtrasRepository
import app.mamenglish.data.vocab.VocabPrefs
import app.mamenglish.data.vocab.VocabRepository
import app.mamenglish.platform.SoundManager
import app.mamenglish.platform.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit

private val Context.settingsStore by preferencesDataStore(name = "settings")
private val Context.dictHistoryStore by preferencesDataStore(name = "dict_history")

/**
 * Manual DI. The graph is small (one DB, one DataStore, a few repositories), so a hand-written
 * container beats Hilt's build-time cost and annotation surface. Swap in Hilt when the backend /
 * LLM layer adds enough bindings (auth, API clients, per-feature scopes) to make it pay off.
 */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    private val io = Dispatchers.IO

    val clock: Clock = Clock.systemDefaultZone()

    /** Outlives screens: used for work like pack installs that must not die with a ViewModel. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: AppDatabase =
        Room.databaseBuilder(app, AppDatabase::class.java, "mam-english.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    val settings = SettingsRepository(app.settingsStore)
    val content = ContentRepository(app.assets, io)
    val study = StudyRepository(database.studyDao(), settings, clock)
    val phonics = PhonicsRepository(database.phonicsDao(), content, settings, clock)
    val vocab = VocabRepository(app, io)
    val vocabExtras = VocabExtrasRepository(app.assets, io)
    val vocabPrefs = VocabPrefs(app.settingsStore)

    /** Optional LLM features; none configured yet (see AiAssistant). */
    val ai: AiAssistant = NoAiAssistant
    val lexicon = LexiconRepository(content, vocab)
    val speaker = Speaker(app)
    val sound = SoundManager(app, settings, speaker, appScope)

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val dictionaryPack = DictionaryPackManager(app.filesDir, app.contentResolver, { http }, io, appScope)
    val offlineDictionary = OfflineDictionary(dictionaryPack, io)
    val dictionaryHistory = SearchHistory(app.dictHistoryStore)
}
