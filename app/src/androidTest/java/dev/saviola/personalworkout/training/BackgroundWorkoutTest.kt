package dev.saviola.personalworkout.training

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import org.junit.Assert.*
import org.junit.Test

/** Device-only: exercises actual notification PendingIntents and switches off the display. */
class BackgroundWorkoutTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val training = (context.applicationContext as WorkoutApplication).training

    private fun waitFor(message: String, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 12_000
        while (SystemClock.elapsedRealtime() < deadline) {
            var ready = false
            instrumentation.runOnMainSync { ready = condition() }
            if (ready) return
            SystemClock.sleep(25)
        }
        fail(message)
    }

    private fun screen(key: String) {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand("input keyevent KEYCODE_$key")).use { it.readBytes() }
    }

    @Test fun notificationControlsAndTimedPhaseWithDisplayOff() {
        val activity = instrumentation.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val manual = ProgramEntry("entry1", "builtin:squat", WorkMode.Repetitions, 8, 1, 0)
        val timed = manual.copy(id = "entry2", mode = WorkMode.Timed, target = 5)
        val program = WorkoutProgram(ProgramDetails("test", "Timer test", 0, 1, 0, 0),
            listOf(manual, timed, manual.copy(id = "entry3")))
        val notifications = context.getSystemService(NotificationManager::class.java)
        fun actions() = notifications.activeNotifications.single { it.tag == null && it.id == 1 }.notification.actions
        val power = context.getSystemService(PowerManager::class.java)
        try {
            instrumentation.runOnMainSync { training.start(program, emptyList()) }
            waitFor("Foreground service did not post the workout controls") {
                training.serviceAttached && notifications.activeNotifications.any { it.id == 1 }
            }
            val pause = actions()[0].actionIntent
            pause.send()
            waitFor("Notification did not pause the player") { training.current?.paused == true && actions().size == 1 }
            actions().first().actionIntent.send()
            waitFor("Notification did not resume the player") { training.current?.paused == false && actions().size == 2 }
            pause.send() // Stale phase revision.
            screen("SLEEP")
            waitFor("Display did not switch off") { !power.isInteractive }
            val start = SystemClock.elapsedRealtime()
            actions()[1].actionIntent.send()
            waitFor("Timed step did not start") { training.current?.phase == Phase.TimedWork }
            waitFor("Timed step did not finish with display off") { training.current?.index == 2 }
            val actual = SystemClock.elapsedRealtime() - start
            assertTrue("5-second phase observed after $actual ms", actual in 5000..6000)
            android.util.Log.i("WorkoutTimingTest", "5-second phase observed after $actual ms")
            assertFalse(power.isInteractive)
            instrumentation.runOnMainSync {
                val session = training.engine!!
                training.dispatch(session, session.state.revision, PlayerAction.Confirm(8, null))
            }
            waitFor("Notification not removed on completion") {
                training.current?.phase == Phase.Completed && notifications.activeNotifications.none { it.id == 1 }
            }
        } finally {
            screen("WAKEUP")
            instrumentation.runOnMainSync {
                training.engine?.let { training.dispatch(it, it.state.revision, PlayerAction.Cancel) }
                training.close()
                activity.finish()
            }
        }
    }
}
