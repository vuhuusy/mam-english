package app.mamenglish.data.dictionary.pack

import android.content.ContentResolver
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

/**
 * Owns the offline dictionary pack file: install (download or import of a .sqlite / .sqlite.gz),
 * validation, replacement and deletion. The pack is a read-only SQLite DB built by
 * scripts/dictionary/build_dict.py; it is copied into app storage so it survives the source file.
 *
 * Installs write to a temp file and are swapped in with an atomic rename only after the schema is
 * validated, so a failed or cancelled install never breaks a working pack.
 */
class DictionaryPackManager(
    filesDir: File,
    private val resolver: ContentResolver,
    private val http: () -> OkHttpClient,
    private val io: CoroutineDispatcher,
    private val scope: CoroutineScope,
) {
    sealed interface State {
        data object Checking : State
        data object NotInstalled : State
        data class Working(val stage: Stage, val progress: Float?) : State
        data class Ready(val info: PackInfo) : State
        data class Failed(val reason: Failure, val detail: String?) : State
    }

    enum class Stage { Downloading, Installing }
    enum class Failure { Network, NotFound, NotAPack, IncompatibleVersion, NoSpace, Unknown }

    private val dir = File(filesDir, "dictionary").apply { mkdirs() }
    val dbFile = File(dir, "mam-dict.sqlite")
    private val tmpFile = File(dir, "mam-dict.sqlite.part")

    private val _state = MutableStateFlow<State>(State.Checking)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Bumped whenever the file on disk changes, so readers can reopen their handle. */
    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    private val mutex = Mutex()
    private var job: Job? = null

    init {
        scope.launch(io) { refresh() }
    }

    private suspend fun refresh() = mutex.withLock {
        tmpFile.delete()
        _state.value = if (dbFile.exists()) {
            runCatching { readInfo(dbFile) }.fold(
                onSuccess = { State.Ready(it) },
                onFailure = {
                    Log.w(TAG, "Installed pack unreadable, removing", it)
                    dbFile.delete()
                    State.NotInstalled
                },
            )
        } else {
            State.NotInstalled
        }
    }

    fun importFrom(uri: Uri) = start {
        val size = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
        }
        val input = resolver.openInputStream(uri) ?: throw PackException(Failure.NotFound, uri.toString())
        install(input, size, Stage.Installing)
    }

    fun download(url: String) = start {
        val response = http().newCall(Request.Builder().url(url).build()).execute()
        if (response.code == 404) {
            response.close()
            throw PackException(Failure.NotFound, "HTTP 404")
        }
        if (!response.isSuccessful) {
            response.close()
            throw PackException(Failure.Network, "HTTP ${response.code}")
        }
        val body = response.body ?: throw PackException(Failure.Network, "empty body")
        body.use { install(it.byteStream(), it.contentLength().takeIf { n -> n > 0 }, Stage.Downloading) }
    }

    fun cancel() {
        job?.cancel()
    }

    fun delete() {
        scope.launch(io) {
            mutex.withLock {
                dbFile.delete()
                File(dir, "mam-dict.sqlite-journal").delete()
                _generation.value++
                _state.value = State.NotInstalled
            }
        }
    }

    private fun start(block: suspend () -> Unit) {
        if (_state.value is State.Working) return
        job = scope.launch(io) {
            val previous = _state.value
            try {
                block()
            } catch (e: PackException) {
                tmpFile.delete()
                _state.value = State.Failed(e.reason, e.message)
            } catch (e: IOException) {
                tmpFile.delete()
                val noSpace = e.message?.contains("ENOSPC") == true || e.message?.contains("No space") == true
                _state.value = State.Failed(if (noSpace) Failure.NoSpace else Failure.Network, e.message)
            } catch (e: kotlinx.coroutines.CancellationException) {
                tmpFile.delete()
                _state.value = previous.takeIf { it is State.Ready } ?: State.NotInstalled
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pack install failed", e)
                tmpFile.delete()
                _state.value = State.Failed(Failure.Unknown, e.message)
            }
        }
    }

    private suspend fun install(source: InputStream, compressedSize: Long?, stage: Stage) = withContext(io) {
        _state.value = State.Working(stage, if (compressedSize != null) 0f else null)
        // Uncompressed packs are ~3-4x the gzip size; refuse early rather than fill the disk.
        if (compressedSize != null && dir.usableSpace < compressedSize * 5) {
            throw PackException(Failure.NoSpace, "${dir.usableSpace / 1_000_000} MB free")
        }
        val counting = CountingInputStream(BufferedInputStream(source, 1 shl 16))
        counting.use { input ->
            input.mark(2)
            val gzip = input.read() == 0x1f && input.read() == 0x8b
            input.reset()
            val stream: InputStream = if (gzip) GZIPInputStream(input, 1 shl 16) else input
            tmpFile.outputStream().buffered(1 shl 16).use { out ->
                val buf = ByteArray(1 shl 16)
                var lastEmit = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = stream.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (compressedSize != null && counting.count - lastEmit > 512 * 1024) {
                        lastEmit = counting.count
                        _state.value = State.Working(stage, (counting.count.toFloat() / compressedSize).coerceIn(0f, 1f))
                    }
                }
            }
        }
        _state.value = State.Working(Stage.Installing, null)
        val info = try {
            readInfo(tmpFile)
        } catch (e: PackException) {
            throw e
        } catch (e: Exception) {
            throw PackException(Failure.NotAPack, e.message)
        }
        mutex.withLock {
            dbFile.delete()
            if (!tmpFile.renameTo(dbFile)) throw IOException("rename failed")
            _generation.value++
            _state.value = State.Ready(info.copy(sizeBytes = dbFile.length()))
        }
    }

    private fun readInfo(file: File): PackInfo {
        val db = SQLiteDatabase.openDatabase(
            file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        )
        db.use {
            val meta = HashMap<String, String>()
            it.rawQuery("SELECT key, value FROM meta", null).use { c ->
                while (c.moveToNext()) meta[c.getString(0)] = c.getString(1)
            }
            val schema = meta["schema_version"]?.toIntOrNull()
                ?: throw PackException(Failure.NotAPack, "missing schema_version")
            if (schema != SUPPORTED_SCHEMA) throw PackException(Failure.IncompatibleVersion, "schema $schema")
            return PackInfo(
                version = meta["version"].orEmpty(),
                builtAt = meta["built_at"].orEmpty(),
                headwords = meta["count_headwords"]?.toIntOrNull() ?: 0,
                sentences = meta["count_sentences"]?.toIntOrNull() ?: 0,
                sizeBytes = file.length(),
                sources = meta.filterKeys { k -> k.startsWith("source_") }.toSortedMap().values.toList(),
            )
        }
    }

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
            private set
        private var mark = 0L

        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
        override fun mark(readlimit: Int) {
            super.mark(readlimit)
            mark = count
        }
        override fun reset() {
            super.reset()
            count = mark
        }
    }

    class PackException(val reason: Failure, message: String?) : Exception(message)

    private companion object {
        const val TAG = "DictPack"
        const val SUPPORTED_SCHEMA = 1
    }
}
