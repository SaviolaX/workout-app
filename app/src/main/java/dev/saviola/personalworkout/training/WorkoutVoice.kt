package dev.saviola.personalworkout.training

import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.LocaleList
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.appcompat.app.AppCompatDelegate
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.Phase
import dev.saviola.personalworkout.exercises.catalog
import java.util.Locale
import java.io.File
import java.io.IOException

// Allow for handing the prepared clip to Android's audio output.
internal fun fitsBeforeCountdown(durationMillis: Int, now: Long, deadline: Long): Boolean =
    durationMillis > 0 && deadline - now >= durationMillis + 250L

internal fun workoutContext(context: Context): Context {
    val locales = AppCompatDelegate.getApplicationLocales().unwrap() as? LocaleList
    return if (locales == null || locales.isEmpty) context else context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocales(locales) })
}

internal fun voicePrompt(context: Context, phase: Phase, name: String): String =
    when (phase) {
        Phase.Preparation -> context.getString(R.string.voice_prepare)
        Phase.TimedWork, Phase.RepWork -> context.getString(R.string.voice_exercise, name)
        Phase.Rest -> context.getString(R.string.voice_rest)
        Phase.Completed -> context.getString(R.string.player_complete)
        Phase.Cancelled -> context.getString(R.string.player_cancelled)
        Phase.Interrupted -> context.getString(R.string.player_interrupted)
    }

internal fun offlineVoice(voices: Set<Voice>, locale: Locale): Voice? =
    voices.filter { it.locale.language == locale.language && !it.isNetworkConnectionRequired &&
        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        .maxWithOrNull(compareBy<Voice> { it.locale.country == locale.country }.thenBy { it.quality })

/** One synthesizer per workout. While it initializes, retain only the current phase. */
internal class WorkoutVoice(context: Context, private val unavailable: () -> Unit) {
    private val localized = workoutContext(context)
    private val handler = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
        }.build()
    private var hasFocus = false
    private var ready = false
    private var sequence = 0L
    private var pending: String? = null
    private var deadline: Long? = null
    private var latestStart = Long.MAX_VALUE
    private var clip: File? = null
    private var player: MediaPlayer? = null
    private var terminal = false
    private val release = Runnable { close() }
    private var synth: TextToSpeech? = TextToSpeech(context.applicationContext) { status ->
        handler.post { initialize(status) }
    }

    private fun initialize(status: Int) {
        val engine = synth ?: return
        val locales = localized.resources.configuration.locales
        val locale = locales.getFirstMatch(arrayOf("uk", "en")) ?: Locale.ENGLISH
        val language = if (locale.language == "uk") locale else Locale.ENGLISH
        val voice = if (status == TextToSpeech.SUCCESS) offlineVoice(engine.voices.orEmpty(), language) else null
        if (voice == null || engine.setVoice(voice) != TextToSpeech.SUCCESS) {
            fail()
            return
        }
        engine.setAudioAttributes(attributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) {
                handler.post {
                    if (id == sequence.toString()) {
                        val file = clip
                        if (file != null) prepareClip(file) else {
                            releaseFocus()
                            if (terminal) close()
                        }
                    }
                }
            }
            @Deprecated("Android callback")
            override fun onError(id: String?) { handler.post { if (synth != null && id == sequence.toString()) fail() } }
        })
        ready = true
        speakPending()
    }

    fun announce(phase: Phase, exerciseId: String, fallbackName: String, finished: Boolean, deadlineMillis: Long?) {
        if (synth == null) return
        pause()
        deadline = deadlineMillis
        val name = catalog.find { it.id == exerciseId }?.let { localized.getString(it.name) } ?: fallbackName
        pending = voicePrompt(localized, phase, name)
        terminal = finished
        if (finished) handler.postDelayed(release, 10_000)
        speakPending()
    }

    fun announceHalfway(deadlineMillis: Long, latestStartMillis: Long) {
        if (!ready || synth == null || clip != null || pending != null || hasFocus) return
        if (SystemClock.elapsedRealtime() >= minOf(deadlineMillis, latestStartMillis)) return
        sequence++
        deadline = deadlineMillis
        latestStart = latestStartMillis
        pending = localized.getString(R.string.voice_halfway)
        speakPending()
    }

    private fun speakPending() {
        if (!ready) return
        val text = pending ?: return
        pending = null
        val end = deadline
        if (end != null) {
            if (text.length > TextToSpeech.getMaxSpeechInputLength() || SystemClock.elapsedRealtime() >= end) return
            try {
                val file = File.createTempFile("workout-voice-", ".wav", localized.cacheDir)
                clip = file
                if (synth?.synthesizeToFile(text, null, file, sequence.toString()) == TextToSpeech.ERROR) fail()
            } catch (_: IOException) { fail() }
            return
        }
        if (!hasFocus) hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasFocus) return
        if (synth?.speak(text.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH,
                null, sequence.toString()) == TextToSpeech.ERROR) fail()
    }

    private fun prepareClip(file: File) {
        val end = deadline ?: return
        try {
            val playback = MediaPlayer()
            player = playback
            playback.setAudioAttributes(attributes)
            playback.setOnPreparedListener {
                if (player !== playback) return@setOnPreparedListener
                if (fitsBeforeCountdown(playback.duration, SystemClock.elapsedRealtime(), end)) {
                    hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    val now = SystemClock.elapsedRealtime()
                    if (hasFocus && now < latestStart && fitsBeforeCountdown(playback.duration, now, end)) {
                        playback.start()
                        return@setOnPreparedListener
                    }
                }
                discardClip()
            }
            playback.setOnCompletionListener { if (player === playback) discardClip() }
            playback.setOnErrorListener { _, _, _ ->
                if (player === playback) fail()
                true
            }
            playback.setDataSource(file.absolutePath)
            playback.prepareAsync()
        } catch (_: IOException) { fail() }
        catch (_: IllegalStateException) { fail() }
    }

    private fun discardClip() {
        player?.release()
        player = null
        clip?.delete()
        clip = null
        releaseFocus()
    }

    fun pause() {
        sequence++
        latestStart = Long.MAX_VALUE
        pending = null
        synth?.stop()
        discardClip()
    }

    private fun releaseFocus() {
        if (hasFocus) audio.abandonAudioFocusRequest(focus)
        hasFocus = false
    }

    private fun fail() {
        close()
        unavailable()
    }

    fun close() {
        handler.removeCallbacks(release)
        pending = null
        synth?.stop()
        synth?.shutdown()
        synth = null
        discardClip()
    }
}
