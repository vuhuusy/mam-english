package app.mamenglish.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import androidx.annotation.RawRes
import app.mamenglish.R
import app.mamenglish.data.settings.MusicTrack
import app.mamenglish.data.settings.SettingsRepository
import app.mamenglish.data.settings.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Background music + short sound effects.
 *
 * Music plays only while the app is in the foreground and nothing needs the learner's ears:
 * it ducks while TTS speaks and stops for speech recognition (see [hold]). It requests audio
 * focus, so it pauses for calls and other media and lets the user's own music take over.
 *
 * All MediaPlayer work happens on the main thread ([reconcile] is the single place that starts,
 * stops and re-levels playback from the combined state).
 */
class SoundManager(
    context: Context,
    settings: SettingsRepository,
    speaker: Speaker,
    scope: CoroutineScope,
) {
    enum class Effect { Correct, Wrong, Complete }

    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)

    private val musicAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val sfxAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    // ------------------------------------------------------------------ effects

    private val pool: SoundPool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(sfxAttributes).build()
    private val effectIds = mapOf(
        Effect.Correct to pool.load(app, R.raw.sfx_correct, 1),
        Effect.Wrong to pool.load(app, R.raw.sfx_wrong, 1),
        Effect.Complete to pool.load(app, R.raw.sfx_complete, 1),
    )

    @Volatile private var effectsOn = true

    fun play(effect: Effect) {
        if (!effectsOn) return
        effectIds[effect]?.let { pool.play(it, EFFECT_VOLUME, EFFECT_VOLUME, 1, 0, 1f) }
    }

    // ------------------------------------------------------------------ music

    private data class Inputs(
        val settings: UserSettings = UserSettings(),
        val foreground: Boolean = false,
        val holds: Int = 0,
        val speaking: Boolean = false,
    )

    private enum class Focus { None, Granted, Ducked, Paused }

    private val foreground = MutableStateFlow(false)
    private val holds = MutableStateFlow(0)
    private var player: MediaPlayer? = null
    private var playerTrack: MusicTrack? = null
    private var focus = Focus.None
    /** Set when another app took focus for good; cleared when the app returns to the foreground. */
    private var focusLost = false
    private var inputs = Inputs()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(musicAttributes)
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener { change ->
            focus = when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> Focus.Granted
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> Focus.Ducked
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> Focus.Paused
                // Permanent loss (another app started music): stay quiet until the app comes back.
                else -> Focus.None.also { focusLost = true }
            }
            reconcile()
        }
        .build()

    init {
        scope.launch(Dispatchers.Main.immediate) {
            combine(settings.settings, foreground, holds, speaker.speaking) { s, fg, h, sp -> Inputs(s, fg, h, sp) }
                .collect {
                    inputs = it
                    effectsOn = it.settings.soundEffects
                    reconcile()
                }
        }
    }

    /** Called from the activity's onStart/onStop. */
    fun setForeground(value: Boolean) {
        if (!value) abandonFocus() // a fresh session in the foreground asks again
        if (value) focusLost = false
        foreground.value = value
    }

    /** Silences music while something needs the microphone or full attention (e.g. shadowing). */
    fun hold() = holds.update { it + 1 }

    fun release() = holds.update { (it - 1).coerceAtLeast(0) }

    private fun reconcile() {
        val s = inputs.settings
        val wanted = s.musicEnabled && inputs.foreground && inputs.holds == 0
        if (!wanted) {
            if (!s.musicEnabled || !inputs.foreground) {
                releasePlayer()
                abandonFocus()
            } else {
                player?.takeIf { it.isPlaying }?.pause()
            }
            return
        }
        if (focus == Focus.None && (focusLost || !requestFocus())) {
            player?.takeIf { it.isPlaying }?.pause()
            return
        }
        if (focus == Focus.Paused) {
            player?.takeIf { it.isPlaying }?.pause()
            return
        }
        val p = ensurePlayer(s.musicTrack) ?: return
        val duck = if (inputs.speaking || focus == Focus.Ducked) DUCK else 1f
        val volume = s.musicVolume * duck
        p.setVolume(volume, volume)
        if (!p.isPlaying) p.start()
    }

    private fun ensurePlayer(track: MusicTrack): MediaPlayer? {
        if (player != null && playerTrack == track) return player
        releasePlayer()
        return try {
            MediaPlayer().apply {
                setAudioAttributes(musicAttributes)
                app.resources.openRawResourceFd(resFor(track)).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                isLooping = true
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "music error $what/$extra")
                    releasePlayer()
                    true
                }
                prepare() // a small local OGG: fast enough to prepare synchronously
            }.also {
                player = it
                playerTrack = track
            }
        } catch (e: Exception) {
            Log.w(TAG, "cannot play music", e)
            null
        }
    }

    private fun releasePlayer() {
        player?.release()
        player = null
        playerTrack = null
    }

    private fun requestFocus(): Boolean {
        val granted = audio.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        focus = if (granted) Focus.Granted else Focus.None
        return granted
    }

    private fun abandonFocus() {
        if (focus != Focus.None) audio.abandonAudioFocusRequest(focusRequest)
        focus = Focus.None
    }

    private companion object {
        const val TAG = "SoundManager"
        const val DUCK = 0.2f
        const val EFFECT_VOLUME = 0.7f

        @RawRes
        fun resFor(track: MusicTrack) = when (track) {
            MusicTrack.LOFI -> R.raw.music_lofi
            MusicTrack.PIANO -> R.raw.music_piano
            MusicTrack.AMBIENT -> R.raw.music_ambient
        }
    }
}
