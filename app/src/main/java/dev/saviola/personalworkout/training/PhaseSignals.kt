package dev.saviola.personalworkout.training

import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import dev.saviola.personalworkout.domain.CuePreferences
import dev.saviola.personalworkout.domain.WorkoutTone

internal class PhaseSignals(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private var focus: AudioFocusRequest? = null
    private var tone: ToneGenerator? = null
    private val release = Runnable { stopSound() }
    private var speechAfter = 0L
    private var pendingSpeech: Runnable? = null

    fun cancelPendingSpeech() {
        pendingSpeech?.let(handler::removeCallbacks)
        pendingSpeech = null
    }

    fun afterTone(speak: () -> Unit) {
        cancelPendingSpeech()
        if (SystemClock.uptimeMillis() >= speechAfter) speak() else {
            val pending = Runnable { pendingSpeech = null; speak() }
            pendingSpeech = pending
            handler.postAtTime(pending, speechAfter)
        }
    }

    fun play(cues: CuePreferences, signal: WorkoutTone?, vibrate: Boolean, silenceVoice: () -> Unit = {}) {
        if (vibrate && cues.vibration && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE), attributes)
        }
        if (signal == null || !cues.sound || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        stopSound()
        lateinit var request: AudioFocusRequest
        request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setOnAudioFocusChangeListener { change ->
                if ((change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
                    && focus === request) stopSound()
            }.build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        focus = request
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, 98)
            silenceVoice()
            if (tone?.startTone(ToneGenerator.TONE_SUP_DIAL, signal.durationMillis) == true) {
                val gap = if (signal == WorkoutTone.Boundary) 300L else 50L
                speechAfter = SystemClock.uptimeMillis() + signal.durationMillis + gap
                pendingSpeech?.let {
                    handler.removeCallbacks(it)
                    handler.postAtTime(it, speechAfter)
                }
            }
            handler.postDelayed(release, signal.durationMillis + 40L)
        } catch (_: RuntimeException) {
            // A busy/unavailable audio output must not interrupt the workout.
            stopSound()
        }
    }

    private fun stopSound() {
        handler.removeCallbacks(release)
        tone?.release()
        tone = null
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }
}
