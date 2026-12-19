package dev.saviola.personalworkout

import android.app.Application
import dev.saviola.personalworkout.data.AppearanceSettings
import dev.saviola.personalworkout.data.LocalWorkouts
import dev.saviola.personalworkout.domain.AppearanceRepository

class WorkoutApplication : Application() {
    internal val appearance: AppearanceRepository by lazy { AppearanceSettings(this) }
    internal val workouts by lazy { LocalWorkouts(this) }
}
