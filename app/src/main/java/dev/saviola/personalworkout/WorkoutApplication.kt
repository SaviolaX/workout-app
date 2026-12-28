package dev.saviola.personalworkout

import android.app.Application
import dev.saviola.personalworkout.data.AppearanceSettings
import dev.saviola.personalworkout.data.LocalWorkouts
import dev.saviola.personalworkout.domain.AppearanceRepository
import dev.saviola.personalworkout.updates.UpdateChecks
import dev.saviola.personalworkout.updates.ApkDownload

open class WorkoutApplication : Application() {
    internal open suspend fun loadCatalog(resources: android.content.res.Resources) = workouts.loadBundledCatalog(
        dev.saviola.personalworkout.exercises.catalog.map { it.definition(resources) },
        dev.saviola.personalworkout.programs.programTemplates.map { it.program(resources) },
    )

    internal val training by lazy { dev.saviola.personalworkout.training.TrainingState(this, workouts) }
    internal open val apkDownload by lazy { ApkDownload.forApp(this) }
    internal open val updateChecks by lazy { UpdateChecks(this, BuildConfig.VERSION_CODE) }
    internal val appearance: AppearanceRepository by lazy { AppearanceSettings(this) }
    internal val workouts by lazy { LocalWorkouts(this) }
}
