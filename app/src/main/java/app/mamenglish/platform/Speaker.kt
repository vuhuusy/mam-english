package app.mamenglish.platform

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import app.mamenglish.data.settings.Accent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Thin wrapper over the system TextToSpeech engine. Offline as long as the device has an
 * English voice installed (Google TTS ships one by default on most devices).
 *
 * App-scoped: the engine takes ~0.5–1 s to bind, so we create it once and keep it.
 */
class Speaker(context: Context) {

    enum class Status { Initializing, Ready, MissingVoice, Unavailable }

    private val _status = MutableStateFlow(Status.Initializing)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _speaking = MutableStateFlow(false)

    /** True while an utterance is playing; background music ducks under it. */
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    private var currentAccent: Accent? = null

    /** Id of the latest utterance; with QUEUE_FLUSH, callbacks for older ones may arrive late. */
    @Volatile private var current: String? = null
    private var counter = 0

    private fun finished(utteranceId: String?) {
        if (utteranceId == current) _speaking.value = false
    }

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { code ->
        _status.value = if (code == TextToSpeech.SUCCESS) Status.Ready else Status.Unavailable
        if (code == TextToSpeech.SUCCESS) applyAccent(Accent.US)
    }.apply {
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

    private fun applyAccent(accent: Accent): Boolean {
        if (currentAccent == accent) return true
        val result = tts.setLanguage(if (accent == Accent.UK) Locale.UK else Locale.US)
        val ok = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        if (ok) currentAccent = accent else _status.value = Status.MissingVoice
        return ok
    }

    /** Speaks [text], interrupting anything already playing. [rate] 1.0 is normal speed. */
    fun speak(text: String, accent: Accent, rate: Float) {
        if (_status.value == Status.Initializing || _status.value == Status.Unavailable) return
        if (!applyAccent(accent)) return
        tts.setSpeechRate(rate)
        val id = "u${++counter}"
        current = id
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (result == TextToSpeech.ERROR) Log.w(TAG, "TTS speak failed for '$text'")
    }

    fun stop() {
        tts.stop()
        _speaking.value = false
    }

    private companion object {
        const val TAG = "Speaker"
    }
}
