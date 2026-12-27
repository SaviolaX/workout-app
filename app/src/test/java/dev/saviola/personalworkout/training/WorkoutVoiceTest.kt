package dev.saviola.personalworkout.training

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import dev.saviola.personalworkout.domain.Phase
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "uk")
class WorkoutVoiceTest {
    @Test fun speaksWorkoutEventsInTheAppLanguage() {
        val app = RuntimeEnvironment.getApplication()
        fun prompt(phase: Phase, starting: Boolean = false) =
            voicePrompt(app, phase, "Моя вправа", starting)
        assertEquals("Тренування розпочато.", prompt(Phase.Preparation, true))
        assertEquals("Тренування розпочато. Вправа: Моя вправа.", prompt(Phase.RepWork, true))
        assertEquals("Вправа: Моя вправа.", prompt(Phase.TimedWork))
        assertEquals("Час відпочити.", prompt(Phase.Rest))
        assertEquals("Тренування завершено", prompt(Phase.Completed))
        assertEquals("Тренування зупинено", prompt(Phase.Cancelled))
    }

    @Test fun selectsOnlyInstalledOfflineVoicesInTheRequestedLanguage() {
        val uk = Locale.forLanguageTag("uk-UA")
        val local = Voice("local", uk, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, emptySet())
        val others = setOf(
            Voice("cloud", uk, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, true, emptySet()),
            Voice("download", uk, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                setOf(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)),
            Voice("other", Locale.US, Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false, emptySet())
        )
        assertNull(offlineVoice(others, uk))
        assertEquals(local, offlineVoice(others + local, uk))
    }
}
