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
    @Test fun onlyWholePreparedClipsFitBeforeTheFirstBeep() {
        val countdownStarts = 5000L
        assertTrue(fitsBeforeCountdown(1250, 3500, countdownStarts))
        assertFalse(fitsBeforeCountdown(1251, 3500, countdownStarts))
        assertFalse(fitsBeforeCountdown(1250, 4000, countdownStarts))
        assertFalse(fitsBeforeCountdown(100, 5100, countdownStarts))
        assertFalse(fitsBeforeCountdown(0, 3000, countdownStarts))
    }

    @Test fun speaksWorkoutEventsInTheAppLanguage() {
        val app = RuntimeEnvironment.getApplication()
        fun prompt(phase: Phase) = voicePrompt(app, phase, "Моя вправа")
        assertEquals("Підготовка.", prompt(Phase.Preparation))
        assertEquals("Вправа: Моя вправа.", prompt(Phase.RepWork))
        assertEquals("Вправа: Моя вправа.", prompt(Phase.TimedWork))
        assertEquals("Час відпочити.", prompt(Phase.Rest))
        assertEquals("Тренування завершено", prompt(Phase.Completed))
        assertEquals("Тренування зупинено", prompt(Phase.Cancelled))
    }

    @Test fun dumbbellRowsAnnounceTheWorkingArmInOrderAndShareTheIllustration() {
        val app = RuntimeEnvironment.getApplication()
        val template = dev.saviola.personalworkout.programs.programTemplates.single { it.id == "template:dumbbell_home" }
        val rows = template.program(app.resources).entries.subList(1, 3).map { entry ->
            dev.saviola.personalworkout.exercises.catalog.single { it.id == entry.exerciseId }
        }
        assertEquals(rows.first().picture, rows.last().picture)
        assertEquals(listOf("Вправа: Тяга гантелі з опорою правою рукою.",
            "Вправа: Тяга гантелі з опорою лівою рукою."), rows.map {
            voicePrompt(app, Phase.TimedWork, app.getString(it.name))
        })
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
