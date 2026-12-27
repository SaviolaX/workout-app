package dev.saviola.personalworkout.training

import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.LocaleList
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.appcompat.app.AppCompatDelegate
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.Phase
import dev.saviola.personalworkout.exercises.catalog
import java.util.Locale

internal fun workoutContext(context: Context): Context {
    val locales = AppCompatDelegate.getApplicationLocales().unwrap() as? LocaleList
    return if (locales == null || locales.isEmpty) context else context.createConfigurationContext(
        Configuration(context.resources.configuration).apply { setLocales(locales) })
}

internal fun voicePrompt(context: Context, phase: Phase, name: String, starting: Boolean): String =
    when (phase) {
        Phase.Preparation -> context.getString(R.string.voice_start)
        Phase.TimedWork, Phase.RepWork ->
            context.getString(if (starting) R.string.voice_start_exercise else R.string.voice_exercise, name)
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
    private var terminal = false
    private var startPending = false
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
                        releaseFocus()
                        if (terminal) close()
                    }
                }
            }
            @Deprecated("Android callback")
            override fun onError(id: String?) { handler.post { if (synth != null && id == sequence.toString()) fail() } }
        })
        ready = true
        speakPending()
    }

    fun announce(phase: Phase, exerciseId: String, fallbackName: String, starting: Boolean, finished: Boolean) {
        if (synth == null) return
        val name = catalog.find { it.id == exerciseId }?.let { localized.getString(it.name) } ?: fallbackName
        if (starting) startPending = true
        pending = voicePrompt(localized, phase, name, startPending)
        terminal = finished
        sequence++
        if (finished) handler.postDelayed(release, 10_000)
        speakPending()
    }

    private fun speakPending() {
        if (!ready) return
        val text = pending ?: return
        pending = null
        startPending = false
        if (!hasFocus) hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasFocus) return
        if (synth?.speak(text.take(TextToSpeech.getMaxSpeechInputLength()), TextToSpeech.QUEUE_FLUSH,
                null, sequence.toString()) == TextToSpeech.ERROR) fail()
    }

    fun pause() {
        sequence++
        pending = null
        synth?.stop()
        releaseFocus()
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
        releaseFocus()
    }
}
