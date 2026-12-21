package dev.saviola.personalworkout.training

import android.content.Context
import android.media.*
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import dev.saviola.personalworkout.domain.CuePreferences

internal class PhaseSignals(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private var focus: AudioFocusRequest? = null
    private var tone: ToneGenerator? = null
    private val release = Runnable { stopSound() }

    fun play(cues: CuePreferences) {
        if (cues.vibration && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE), attributes)
        }
        if (!cues.sound || audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        stopSound()
        lateinit var request: AudioFocusRequest
        request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes).setOnAudioFocusChangeListener { change ->
                if (change < 0 && focus === request) stopSound()
            }.build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        focus = request
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, 65)
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            handler.postDelayed(release, 160)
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

    fun close() {
        stopSound()
        vibrator.cancel()
    }
}
