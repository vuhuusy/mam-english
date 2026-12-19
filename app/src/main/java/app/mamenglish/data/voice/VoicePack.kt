package app.mamenglish.data.voice

import android.database.sqlite.SQLiteDatabase
import android.util.Log
import app.mamenglish.data.settings.Accent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.text.Normalizer
import kotlin.coroutines.coroutineContext

/**
 * Natural-voice audio packs, one per accent: pre-rendered clips (Kokoro, Opus/WebM) of everything
 * the app speaks, built by .github/workflows/voice-pack.yml. Lookup uses the same key as
 * scripts/voice/texts.py (whitespace collapsed, NFC), falling back to the lower-cased key.
 * Text without a clip is spoken by the system voice instead.
 */
class VoicePacks(
    filesDir: File,
    private val http: () -> OkHttpClient,
    private val io: CoroutineDispatcher,
    private val scope: CoroutineScope,
) {
    sealed interface State {
        data object NotInstalled : State
        data class Downloading(val progress: Float?) : State
        data class Ready(val clips: Int, val bytes: Long) : State
        data class Failed(val network: Boolean) : State
    }

    private val dir = File(filesDir, "voice").apply { mkdirs() }
    private val states = Accent.entries.associateWith { MutableStateFlow<State>(State.NotInstalled) }
    private val dbs = HashMap<Accent, SQLiteDatabase>()
    private val lock = Mutex()
    private val jobs = HashMap<Accent, Job>()

    fun state(accent: Accent): StateFlow<State> = states.getValue(accent).asStateFlow()

    init {
        scope.launch(io) { Accent.entries.forEach { refresh(it) } }
    }

    private fun file(accent: Accent) = File(dir, "voice-${accent.name.lowercase()}.sqlite")

    private suspend fun refresh(accent: Accent) = lock.withLock {
        val f = file(accent)
        states.getValue(accent).value = if (f.exists()) {
            runCatching { open(accent, f) }.fold(
                onSuccess = { db -> info(db, f) },
                onFailure = {
                    Log.w(TAG, "voice pack $accent unreadable, removing", it)
                    f.delete()
                    State.NotInstalled
                },
            )
        } else {
            State.NotInstalled
        }
    }

    private fun open(accent: Accent, f: File): SQLiteDatabase {
        dbs.remove(accent)?.close()
        val db = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
        val schema = db.rawQuery("SELECT v FROM meta WHERE k = 'schema'", null).use { if (it.moveToFirst()) it.getString(0).toIntOrNull() else null }
        if (schema != SCHEMA) {
            db.close()
            throw IOException("unsupported voice pack schema $schema")
        }
        dbs[accent] = db
        return db
    }

    private fun info(db: SQLiteDatabase, f: File): State.Ready {
        val clips = db.rawQuery("SELECT count(*) FROM clip", null).use { it.moveToFirst(); it.getInt(0) }
        return State.Ready(clips, f.length())
    }

    /** The clip for [text], or null when the pack isn't installed or doesn't cover it. Call off the main thread. */
    suspend fun clip(accent: Accent, text: String): ByteArray? = lock.withLock {
        val db = dbs[accent] ?: return@withLock null
        val k = key(text)
        runCatching {
            db.rawQuery("SELECT audio FROM clip WHERE key = ?", arrayOf(k)).use { if (it.moveToFirst()) return@withLock it.getBlob(0) }
            db.rawQuery("SELECT audio FROM clip WHERE key_lc = ? LIMIT 1", arrayOf(k.lowercase())).use { if (it.moveToFirst()) it.getBlob(0) else null }
        }.getOrNull()
    }

    fun download(accent: Accent) {
        if (states.getValue(accent).value is State.Downloading) return
        jobs[accent] = scope.launch(io) {
            val state = states.getValue(accent)
            val tmp = File(dir, "voice-${accent.name.lowercase()}.part")
            try {
                state.value = State.Downloading(0f)
                val response = http().newCall(Request.Builder().url(url(accent)).build()).execute()
                if (!response.isSuccessful) {
                    response.close()
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("empty body")
                val total = body.contentLength().takeIf { it > 0 }
                if (total != null && dir.usableSpace < total * 2) throw IOException("No space")
                body.use { b ->
                    b.byteStream().use { input ->
                        tmp.outputStream().buffered(1 shl 16).use { out ->
                            val buf = ByteArray(1 shl 16)
                            var done = 0L
                            var last = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                if (total != null && done - last > 256 * 1024) {
                                    last = done
                                    state.value = State.Downloading((done.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                lock.withLock {
                    dbs.remove(accent)?.close()
                    // Validate before replacing a working pack.
                    SQLiteDatabase.openDatabase(tmp.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                        db.rawQuery("SELECT count(*) FROM clip", null).use { it.moveToFirst() }
                    }
                    file(accent).delete()
                    if (!tmp.renameTo(file(accent))) throw IOException("rename failed")
                }
                refresh(accent)
            } catch (e: kotlinx.coroutines.CancellationException) {
                tmp.delete()
                refresh(accent)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "voice pack download failed", e)
                tmp.delete()
                state.value = State.Failed(network = e is IOException)
                refresh(accent).also { if (states.getValue(accent).value is State.NotInstalled) state.value = State.Failed(e is IOException) }
            }
        }
    }

    fun cancel(accent: Accent) {
        jobs[accent]?.cancel()
    }

    fun delete(accent: Accent) {
        scope.launch(io) {
            lock.withLock {
                dbs.remove(accent)?.close()
                file(accent).delete()
                states.getValue(accent).value = State.NotInstalled
            }
        }
    }

    companion object {
        private const val TAG = "VoicePacks"
        const val SCHEMA = 1
        const val VERSION = 1
        /** Approximate download size, shown before downloading. */
        const val APPROX_MB = 60

        fun url(accent: Accent) =
            "https://github.com/vuhuusy/mam-english/releases/download/voice-v$VERSION/mam-voice-${accent.name.lowercase()}-v$VERSION.sqlite"

        fun key(text: String): String = Normalizer.normalize(text.trim().split(Regex("\\s+")).joinToString(" "), Normalizer.Form.NFC)
    }

}
