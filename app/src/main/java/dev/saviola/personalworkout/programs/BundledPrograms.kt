package dev.saviola.personalworkout.programs

import android.content.res.Resources
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.CatalogItem
import dev.saviola.personalworkout.exercises.dumbbellExercises
import dev.saviola.personalworkout.exercises.morningExercises

internal data class ProgramTemplate(val id: String, val title: Int, val exercises: List<CatalogItem>) {
    fun program(resources: Resources) = WorkoutProgram(
        ProgramDetails(id, resources.getString(title), preparationSeconds = 10, rounds = 1,
            createdAtMillis = 0, updatedAtMillis = 0),
        exercises.mapIndexed { index, exercise ->
            ProgramEntry("$id:$index", exercise.id, WorkMode.Timed, target = 30, sets = 1, restSeconds = 20)
        },
    )
}

internal val programTemplates = listOf(
    ProgramTemplate("template:morning_low_impact", R.string.program_morning_low_impact, morningExercises),
    ProgramTemplate("template:dumbbell_home", R.string.program_dumbbell_home, dumbbellExercises),
)
