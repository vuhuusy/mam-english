package app.mamenglish.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import app.mamenglish.data.settings.Accent
import app.mamenglish.data.voice.VoicePacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** "Listen slowly": three-quarter speed stays natural; slower than that starts to sound robotic. */
const val SLOW_FACTOR = 0.75f

/**
 * Speaks English. Prefers the natural-voice pack (pre-rendered clips, see [VoicePacks]); text the
 * pack doesn't cover goes to the system TextToSpeech engine, using the best offline voice the
 * device has for the accent (never a network voice, which can stutter on a weak connection).
 *
 * App-scoped: the TTS engine takes ~0.5–1 s to bind, so it is created once and kept.
 */
class Speaker(context: Context, private val packs: VoicePacks, private val scope: CoroutineScope) {

    enum class Status { Initializing, Ready, MissingVoice, Unavailable }

    /** The system voice chosen for an accent, for Settings: name and whether it's high quality. */
    data class SystemVoice(val name: String, val highQuality: Boolean)

    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)

    private val _status = MutableStateFlow(Status.Initializing)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _speaking = MutableStateFlow(false)

    /** True while an utterance is playing. */
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private val _systemVoices = MutableStateFlow<Map<Accent, SystemVoice>>(emptyMap())
    val systemVoices: StateFlow<Map<Accent, SystemVoice>> = _systemVoices.asStateFlow()

    private val speech: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    // Other apps' audio ducks while a word is spoken, so it is heard clearly.
    private val focus: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(speech)
        .build()

    private var currentAccent: Accent? = null
    private val bestVoice = HashMap<Accent, Voice?>()

    /** Id of the latest utterance; with QUEUE_FLUSH, callbacks for older ones may arrive late. */
    @Volatile private var current: String? = null
    private var counter = 0
    private var player: MediaPlayer? = null
    private var pending: Job? = null

    private fun finished(utteranceId: String?) {
        if (utteranceId == current) {
            _speaking.value = false
            audio.abandonAudioFocusRequest(focus)
        }
    }

    private val tts: TextToSpeech = TextToSpeech(app) { code ->
        _status.value = if (code == TextToSpeech.SUCCESS) Status.Ready else Status.Unavailable
        if (code == TextToSpeech.SUCCESS) {
            pickVoices()
            applyAccent(Accent.US)
        }
    }.apply {
        setAudioAttributes(speech)
        // Callbacks arrive on a binder thread; MutableStateFlow is thread-safe.
        setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { if (utteranceId == current) _speaking.value = true }
            override fun onDone(utteranceId: String?) = finished(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)
        })
    }

    /** Best installed offline voice per accent: highest quality, then lowest latency. */
    private fun pickVoices() {
        val voices = runCatching { tts.voices }.getOrNull().orEmpty()
        val chosen = Accent.entries.associateWith { accent ->
            val locale = locale(accent)
            voices.asSequence()
                .filter { it.locale.language == "en" && it.locale.country == locale.country }
                .filter { !it.isNetworkConnectionRequired }
                .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
                .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.latency })
                .firstOrNull()
        }
        bestVoice.putAll(chosen)
        _systemVoices.value = chosen.mapNotNull { (a, v) -> v?.let { a to SystemVoice(it.name, it.quality >= Voice.QUALITY_HIGH) } }.toMap()
    }

    private fun applyAccent(accent: Accent): Boolean {
        if (currentAccent == accent) return true
        val voice = bestVoice[accent]
        val ok = if (voice != null) {
            tts.setVoice(voice) == TextToSpeech.SUCCESS
        } else {
            val result = tts.setLanguage(locale(accent))
            result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        }
        if (ok) currentAccent = accent else _status.value = Status.MissingVoice
        return ok
    }

    /**
     * Speaks [text], interrupting anything already playing. [rate] 1.0 is normal speed; clips
     * are time-stretched (pitch kept) for slower or faster playback.
     */
    fun speak(text: String, accent: Accent, rate: Float) {
        stopPlayback()
        val id = "u${++counter}"
        current = id
        // Main thread: MediaPlayer and the TTS engine are driven from one thread, so no races.
        pending = scope.launch(Dispatchers.Main.immediate) {
            val clip = withContext(Dispatchers.IO) { packs.clip(accent, text) }
            if (current != id) return@launch
            if (clip != null && playClip(id, clip, rate)) return@launch
            speakSystem(id, text, accent, rate)
        }
    }

    private fun speakSystem(id: String, text: String, accent: Accent, rate: Float) {
        if (_status.value == Status.Initializing || _status.value == Status.Unavailable) return
        if (!applyAccent(accent)) return
        tts.setSpeechRate(rate)
        audio.requestAudioFocus(focus)
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (result == TextToSpeech.ERROR) {
            Log.w(TAG, "TTS speak failed for '$text'")
            finished(id)
        }
    }

    private fun playClip(id: String, clip: ByteArray, rate: Float): Boolean = try {
        val mp = MediaPlayer()
        mp.setAudioAttributes(speech)
        mp.setDataSource(ByteSource(clip))
        mp.prepare()
        val speed = rate.coerceIn(0.5f, 1.5f)
        if (speed != 1f) mp.playbackParams = PlaybackParams().setSpeed(speed).setPitch(1f)
        mp.setOnCompletionListener {
            it.release()
            if (player === it) player = null
            finished(id)
        }
        player = mp
        audio.requestAudioFocus(focus)
        _speaking.value = true
        mp.start()
        true
    } catch (e: Exception) {
        Log.w(TAG, "clip playback failed, using system voice", e)
        player?.release()
        player = null
        false
    }

    private fun stopPlayback() {
        pending?.cancel()
        player?.let {
            runCatching { it.stop() }
            it.release()
        }
        player = null
        tts.stop()
    }

    fun stop() {
        stopPlayback()
        _speaking.value = false
        audio.abandonAudioFocusRequest(focus)
    }

    private class ByteSource(private val bytes: ByteArray) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= bytes.size) return -1
            val n = minOf(size, bytes.size - position.toInt())
            System.arraycopy(bytes, position.toInt(), buffer, offset, n)
            return n
        }
        override fun getSize(): Long = bytes.size.toLong()
        override fun close() = Unit
    }

    private companion object {
        const val TAG = "Speaker"
        fun locale(accent: Accent): Locale = if (accent == Accent.UK) Locale.UK else Locale.US
    }
}
