package dev.saviola.personalworkout.training

import android.media.AudioManager
import android.os.Looper
import android.os.Vibrator
import dev.saviola.personalworkout.domain.CuePreferences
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
    @Test fun cuesRespectPreferencesAndFocusDenialAndReleaseFocusAfterPlayback() {
        val app = RuntimeEnvironment.getApplication()
        val audio = app.getSystemService(AudioManager::class.java)
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        val vibrator = shadowOf(app.getSystemService(Vibrator::class.java))
        vibrator.setHasVibrator(true)
        val signals = PhaseSignals(app)
        signals.play(CuePreferences(false, false))
        assertFalse(vibrator.isVibrating)
        assertNull(shadowOf(audio).lastAudioFocusRequest)
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        signals.play(CuePreferences())
        assertTrue(vibrator.isVibrating)
        assertTrue(ShadowToneGenerator.getPlayedTones().isEmpty())
        shadowOf(audio).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        signals.play(CuePreferences(sound = true, vibration = false))
        assertEquals(1, ShadowToneGenerator.getPlayedTones().size)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
        assertNotNull(shadowOf(audio).lastAbandonedAudioFocusRequest)
        signals.close()
    }
}
