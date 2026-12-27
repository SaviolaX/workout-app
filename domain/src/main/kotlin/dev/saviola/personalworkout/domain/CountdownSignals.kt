package dev.saviola.personalworkout.domain

enum class WorkoutTone(val durationMillis: Int) { Short(100), Boundary(450) }

/** Sample only the current interval. A delayed tick never plays missed seconds in a burst. */
class CountdownSignals {
    private var index = -1
    private var phase: Phase? = null
    private var lastSecond: Long? = null

    fun sample(state: PlayerState, remainingMillis: Long?): WorkoutTone? {
        val entering = phase != state.phase || index != state.index
        phase = state.phase
        index = state.index
        val second = remainingMillis?.let { (it + 999) / 1000 }
        val changed = entering || second != lastSecond
        lastSecond = second
        if (state.paused) return null
        if (entering && (state.phase == Phase.Completed || state.phase == Phase.TimedWork ||
                state.phase == Phase.RepWork || state.phase == Phase.Rest)) return WorkoutTone.Boundary
        if (changed && second != null && second in 1..3) return WorkoutTone.Short
        return null
    }
}
