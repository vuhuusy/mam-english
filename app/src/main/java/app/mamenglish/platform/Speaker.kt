package app.mamenglish.platform

import android.content.Context
import android.speech.tts.TextToSpeech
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

    private var currentAccent: Accent? = null

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { code ->
        _status.value = if (code == TextToSpeech.SUCCESS) Status.Ready else Status.Unavailable
        if (code == TextToSpeech.SUCCESS) applyAccent(Accent.US)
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
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
        if (result == TextToSpeech.ERROR) Log.w(TAG, "TTS speak failed for '$text'")
    }

    fun stop() {
        tts.stop()
    }

    private companion object {
        const val TAG = "Speaker"
    }
}
