package dev.saviola.personalworkout.exercises

import android.content.res.Resources
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.ExerciseDefinition

internal data class CatalogItem(
    val key: String, val name: Int, val cue: Int,
    val category: Int = R.string.strength, val equipment: Int = R.string.bodyweight,
    val hold: Boolean = false,
) {
    val id = "builtin:$key"
    fun definition(resources: Resources) = ExerciseDefinition(
        id, key, "${key}_cue", resources.getResourceEntryName(category), resources.getResourceEntryName(equipment),
        isStatic = hold, supportsTime = true, supportsReps = !hold, media = null,
    )
}

internal val catalog = emptyList<CatalogItem>()
internal val exerciseCategories = listOf(R.string.strength, R.string.core, R.string.cardio)
internal val exerciseEquipment = listOf(R.string.bodyweight, R.string.wall, R.string.dumbbells)
