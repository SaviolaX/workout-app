package dev.saviola.personalworkout.training

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Run only against the side-by-side QA installation. Preserve unrelated programs and sessions. */
class OfflineWorkoutTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext.applicationContext as WorkoutApplication
    private val training get() = app.training
    private val recoveryId = "qa:offline-recovery"

    private fun launch() {
        assumeTrue(app.packageName.endsWith(".testbuild"))
        assertEquals(1, Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON))
        runner.startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("checkpoint read") { training.ready }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 15_000
        do {
            var ok = false
            runner.runOnMainSync { ok = condition() }
            if (ok) return
            SystemClock.sleep(40)
        } while (SystemClock.elapsedRealtime() < end)
        fail("Timed out waiting for $description")
    }

    private fun start(id: String, vararg modes: WorkMode) {
        val entries = modes.mapIndexed { index, mode ->
            ProgramEntry("step-$index", "builtin:squat", mode, if (mode == WorkMode.Timed) 2 else 8, 1, 0)
        }
        val program = WorkoutProgram(ProgramDetails(id, "Offline device check", 0, 1, 0, 0), entries)
        runner.runOnMainSync {
            assertNull("Another workout is active", training.engine)
            training.start(program, emptyList())
        }
        await("saved start") { training.engine?.plan?.program?.id == id }
    }

    private fun send(action: PlayerAction) = runner.runOnMainSync {
        val engine = checkNotNull(training.engine)
        training.dispatch(engine, engine.state.revision, action)
    }

    private fun result(status: SessionStatus): SessionRecord {
        await("finalization") { training.current?.finished == true }
        lateinit var id: String
        runner.runOnMainSync { id = checkNotNull(training.sessionId); training.close() }
        return runBlocking {
            assertNull(app.workouts.activeWorkout())
            checkNotNull(app.workouts.session(id)).also { assertEquals(status, it.details.status) }
        }
    }

    @Test fun timedRepsAndCancellation() {
        launch()
        start(UUID.randomUUID().toString(), WorkMode.Timed)
        val timed = result(SessionStatus.Completed).steps.single()
        assertEquals(2000L, timed.elapsedMillis)
        assertEquals(StepStatus.Completed, timed.status)
        start(UUID.randomUUID().toString(), WorkMode.Repetitions)
        send(PlayerAction.Confirm(6, 2.5))
        val reps = result(SessionStatus.Completed).steps.single()
        assertEquals(6, reps.actualReps)
        assertEquals(2.5, reps.actualWeightKg!!, 0.0)
        start(UUID.randomUUID().toString(), WorkMode.Repetitions)
        send(PlayerAction.Cancel)
        await("cancelled without history") { training.current?.finished == true }
        lateinit var cancelledId: String
        runner.runOnMainSync { cancelledId = checkNotNull(training.sessionId); training.close() }
        runBlocking {
            assertNull(app.workouts.session(cancelledId))
            assertNull(app.workouts.activeWorkout())
        }
    }

    /** Short hands-free run for listening on a device with offline speech installed. */
    @Test fun preparationAndTimedCountdown() {
        launch()
        val program = WorkoutProgram(ProgramDetails("qa:countdown", "Countdown check", 5, 1, 0, 0),
            listOf(ProgramEntry("march", "builtin:gentle_march", WorkMode.Timed, 6, 1, 0)))
        runner.runOnMainSync {
            assertNull("Another workout is active", training.engine)
            training.start(program, emptyList())
        }
        await("saved start") { training.engine?.plan?.program?.id == program.details.id }
        assertEquals(6000L, result(SessionStatus.Completed).steps.single().elapsedMillis)
    }

    /** Physical-device acceptance: requires an installed offline voice and an idle audio output. */
    @Test fun timedNarrationOnlyStartsIfTheWholeClipFits() {
        launch()
        val audio = app.getSystemService(AudioManager::class.java)
        lateinit var speaker: WorkoutVoice
        runner.runOnMainSync { speaker = WorkoutVoice(app) {} }
        fun playsWithBudget(millis: Long): Boolean {
            val started = CountDownLatch(1)
            val ended = CountDownLatch(1)
            val listener = object : AudioManager.AudioPlaybackCallback() {
                override fun onPlaybackConfigChanged(configs: List<android.media.AudioPlaybackConfiguration>) {
                    if (configs.any { it.audioAttributes.contentType == AudioAttributes.CONTENT_TYPE_SPEECH }) {
                        started.countDown()
                    } else if (started.count == 0L) ended.countDown()
                }
            }
            audio.registerAudioPlaybackCallback(listener, Handler(Looper.getMainLooper()))
            return try {
                runner.runOnMainSync {
                    speaker.announce(Phase.TimedWork, "custom:qa", "Slow alternating shoulder rotation",
                        finished = false, deadlineMillis = SystemClock.elapsedRealtime() + millis)
                }
                val played = started.await(millis + 1000, TimeUnit.MILLISECONDS)
                if (played) assertTrue("Speech playback did not finish", ended.await(millis, TimeUnit.MILLISECONDS))
                played
            } finally {
                audio.unregisterAudioPlaybackCallback(listener)
            }
        }
        try {
            assertTrue("A phrase with ample time never played", playsWithBudget(10000))
            assertFalse("A long phrase started in a one-second window", playsWithBudget(1000))
        } finally {
            runner.runOnMainSync { speaker.close() }
        }
    }

    /** Host runs prepare → am force-stop → resume/interrupt, in separate app processes. */
    @Test fun coldRecovery() {
        val stage = InstrumentationRegistry.getArguments().getString("recovery")
        assumeTrue(stage in listOf("prepare", "resume", "interrupt"))
        launch()
        if (stage == "prepare") {
            start(recoveryId, WorkMode.Timed, WorkMode.Repetitions)
            await("durable rep phase") { training.current?.phase == Phase.RepWork }
            return
        }
        runner.runOnMainSync {
            assertEquals(recoveryId, training.engine?.plan?.program?.id)
            assertTrue(training.recovering)
            assertTrue(training.current!!.paused)
            assertEquals(Phase.RepWork, training.current!!.phase)
        }
        val record = if (stage == "resume") {
            send(PlayerAction.Resume)
            await("explicit resume") { training.current?.paused == false }
            send(PlayerAction.Confirm(5, null))
            result(SessionStatus.Completed)
        } else {
            send(PlayerAction.FinishInterrupted)
            result(SessionStatus.Interrupted)
        }
        assertEquals(2000L, record.steps.first().elapsedMillis)
        assertEquals(if (stage == "resume") listOf(null, 5) else listOf(null), record.steps.map { it.actualReps })
    }
}
