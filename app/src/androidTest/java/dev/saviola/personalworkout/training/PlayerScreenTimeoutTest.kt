package dev.saviola.personalworkout.training

import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import org.junit.Assert.*
import org.junit.Test

/** Run on an unlocked test emulator with a 10 s screen timeout and charging stay-awake off. */
class PlayerScreenTimeoutTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val power = context.getSystemService(PowerManager::class.java)
    private val training = (context.applicationContext as WorkoutApplication).training

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
    }

    private fun wake() {
        shell("input keyevent KEYCODE_WAKEUP")
        shell("wm dismiss-keyguard")
    }

    private fun expectDisplay(label: String, awake: Boolean) {
        SystemClock.sleep(16_000)
        assertEquals(label, awake, power.isInteractive)
    }

    @Test fun visibleCountdownOwnsTheDisplay() {
        assertEquals(10_000, Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT))
        assertEquals(0, Settings.Global.getInt(context.contentResolver, Settings.Global.STAY_ON_WHILE_PLUGGED_IN))
        wake()
        val launch = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(launch)
        val timed = ProgramEntry("timed", "builtin:squat", WorkMode.Timed, 120, 1, 120)
        val manual = timed.copy(id = "manual", mode = WorkMode.Repetitions, target = 1)
        val program = WorkoutProgram(ProgramDetails("display", "Screen timeout", 120, 1, 0, 0), listOf(timed, manual))
        fun send(action: PlayerAction) = instrumentation.runOnMainSync {
            val engine = checkNotNull(training.engine)
            training.dispatch(engine, engine.state.revision, action)
        }
        try {
            expectDisplay("Home", false)
            wake()
            instrumentation.runOnMainSync { training.start(program, emptyList()) }
            expectDisplay("Preparation", true)
            send(PlayerAction.Skip)
            expectDisplay("Timed work", true)
            send(PlayerAction.Pause)
            expectDisplay("Paused", false)
            wake()
            send(PlayerAction.Resume)
            expectDisplay("Resumed", true)
            shell("input keyevent KEYCODE_HOME")
            expectDisplay("Player in background", false)
            wake()
            context.startActivity(launch)
            expectDisplay("Visible again", true)
            send(PlayerAction.Skip)
            expectDisplay("Rest", true)
            send(PlayerAction.Skip)
            expectDisplay("Manual repetitions", false)
            wake()
            send(PlayerAction.Confirm(1, null))
            expectDisplay("Completed", false)
            instrumentation.runOnMainSync { assertEquals(Phase.Completed, training.current?.phase) }
        } finally {
            wake()
            instrumentation.runOnMainSync {
                training.engine?.let { training.dispatch(it, it.state.revision, PlayerAction.Cancel) }
                training.close()
                activity.finish()
            }
        }
    }
}
