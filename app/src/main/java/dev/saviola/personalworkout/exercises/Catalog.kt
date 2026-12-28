package dev.saviola.personalworkout.exercises

import android.content.res.Resources
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.ExerciseDefinition

internal data class CatalogItem(
    val key: String, val name: Int, val cue: Int, val picture: Int,
    val category: Int = R.string.strength, val equipment: Int = R.string.bodyweight,
    val hold: Boolean = false, val archived: Boolean = false,
) {
    val id = "builtin:$key"
    fun definition(resources: Resources) = ExerciseDefinition(
        id, key, "${key}_cue", resources.getResourceEntryName(category), resources.getResourceEntryName(equipment),
        isStatic = hold, supportsTime = true, supportsReps = !hold, media = null, archived = archived,
    )
}

internal val morningExercises = listOf(
    CatalogItem("gentle_march", R.string.gentle_march, R.string.gentle_march_cue,
        R.drawable.exercise_gentle_march, R.string.cardio, R.string.bodyweight),
    CatalogItem("neck_turns", R.string.neck_turns, R.string.neck_turns_cue,
        R.drawable.exercise_neck_turns, R.string.mobility, R.string.bodyweight),
    CatalogItem("shoulder_rolls_easy", R.string.shoulder_rolls_easy, R.string.shoulder_rolls_easy_cue,
        R.drawable.exercise_shoulder_rolls_easy, R.string.mobility, R.string.bodyweight),
    CatalogItem("seated_arm_reaches", R.string.seated_arm_reaches, R.string.seated_arm_reaches_cue,
        R.drawable.exercise_seated_arm_reaches, R.string.mobility, R.string.bodyweight),
    CatalogItem("seated_torso_turns", R.string.seated_torso_turns, R.string.seated_torso_turns_cue,
        R.drawable.exercise_seated_torso_turns, R.string.mobility, R.string.chair),
    CatalogItem("supported_mini_squat", R.string.supported_mini_squat, R.string.supported_mini_squat_cue,
        R.drawable.exercise_supported_mini_squat, R.string.strength, R.string.chair),
    CatalogItem("supported_heel_raises", R.string.supported_heel_raises, R.string.supported_heel_raises_cue,
        R.drawable.exercise_supported_heel_raises, R.string.strength, R.string.chair),
    CatalogItem("ankle_circles", R.string.ankle_circles, R.string.ankle_circles_cue,
        R.drawable.exercise_ankle_circles, R.string.mobility, R.string.chair),
)
internal val dumbbellExercises = listOf(
    CatalogItem("dumbbell_biceps_curl", R.string.dumbbell_biceps_curl, R.string.dumbbell_biceps_curl_cue,
        R.drawable.exercise_dumbbell_biceps_curl, equipment = R.string.dumbbells),
    CatalogItem("supported_dumbbell_row_right", R.string.supported_dumbbell_row_right, R.string.supported_dumbbell_row_right_cue,
        R.drawable.exercise_supported_dumbbell_row, equipment = R.string.dumbbells),
    CatalogItem("supported_dumbbell_row_left", R.string.supported_dumbbell_row_left, R.string.supported_dumbbell_row_left_cue,
        R.drawable.exercise_supported_dumbbell_row, equipment = R.string.dumbbells),
    CatalogItem("dumbbell_floor_press", R.string.dumbbell_floor_press, R.string.dumbbell_floor_press_cue,
        R.drawable.exercise_dumbbell_floor_press, equipment = R.string.dumbbells),
    CatalogItem("seated_dumbbell_press_light", R.string.seated_dumbbell_press_light, R.string.seated_dumbbell_press_light_cue,
        R.drawable.exercise_seated_dumbbell_press_light, equipment = R.string.dumbbells),
    CatalogItem("dumbbell_lateral_raise", R.string.dumbbell_lateral_raise, R.string.dumbbell_lateral_raise_cue,
        R.drawable.exercise_dumbbell_lateral_raise, equipment = R.string.dumbbells),
    CatalogItem("dumbbell_romanian_deadlift", R.string.dumbbell_romanian_deadlift, R.string.dumbbell_romanian_deadlift_cue,
        R.drawable.exercise_dumbbell_romanian_deadlift, equipment = R.string.dumbbells),
    CatalogItem("goblet_box_squat", R.string.goblet_box_squat, R.string.goblet_box_squat_cue,
        R.drawable.exercise_goblet_box_squat, equipment = R.string.dumbbells),
    CatalogItem("farmer_carry", R.string.farmer_carry, R.string.farmer_carry_cue,
        R.drawable.exercise_farmer_carry, equipment = R.string.dumbbells),
)
// Keep the original movement resolvable in edited programs, backups and history.
private val legacyRow = CatalogItem("supported_dumbbell_row", R.string.supported_dumbbell_row,
    R.string.supported_dumbbell_row_cue, R.drawable.exercise_supported_dumbbell_row,
    equipment = R.string.dumbbells, archived = true)
internal val catalog = morningExercises + dumbbellExercises + legacyRow
internal val exerciseCategories = listOf(R.string.strength, R.string.core, R.string.cardio, R.string.mobility)
internal val exerciseEquipment = listOf(R.string.bodyweight, R.string.wall, R.string.dumbbells, R.string.chair)
