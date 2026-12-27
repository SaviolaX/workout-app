package dev.saviola.personalworkout.training

import android.media.AudioManager
import android.os.Looper
import android.os.Vibrator
import dev.saviola.personalworkout.domain.CuePreferences
import dev.saviola.personalworkout.domain.WorkoutTone
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToneGenerator
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class PhaseSignalsTest {
    @Test fun speechWaitsForBoundaryAndGapAndPauseCancelsPendingSpeech() {
        val app = RuntimeEnvironment.getApplication()
        val audio = app.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        val signals = PhaseSignals(app)
        val events = mutableListOf<String>()
        signals.play(CuePreferences(), WorkoutTone.Boundary, false) { events.add("stop speech") }
        signals.afterTone { events.add("obsolete") }
        signals.afterTone { events.add("exercise") }
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(749))
        assertEquals(listOf("stop speech"), events)
        looper.idleFor(Duration.ofMillis(1))
        assertEquals(listOf("stop speech", "exercise"), events)
        signals.play(CuePreferences(), WorkoutTone.Short, false) { events.add("interrupt") }
        signals.afterTone { events.add("cancelled") }
        signals.cancelPendingSpeech()
        looper.idleFor(Duration.ofSeconds(1))
        assertEquals(listOf("stop speech", "exercise", "interrupt"), events)
    }

    @Test fun cuesRespectPreferencesAndFocusDenialAndReleaseFocusAfterPlayback() {
        val app = RuntimeEnvironment.getApplication()
        val audio = app.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val vibrator = shadowOf(app.getSystemService(Vibrator::class.java))
        vibrator.setHasVibrator(true)
        val signals = PhaseSignals(app)
        signals.play(CuePreferences(false, false), WorkoutTone.Boundary, vibrate = true)
        assertFalse(vibrator.isVibrating)
        assertNull(shadowOf(audio).lastAudioFocusRequest)
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        signals.play(CuePreferences(), WorkoutTone.Boundary, vibrate = true)
        assertTrue(vibrator.isVibrating)
        assertTrue(ShadowToneGenerator.getPlayedTones().isEmpty())
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        signals.play(CuePreferences(sound = true, vibration = false, voice = false), WorkoutTone.Short, vibrate = false)
        assertEquals(1, ShadowToneGenerator.getPlayedTones().size)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertNotNull(shadowOf(audio).lastAbandonedAudioFocusRequest)
    }
}
