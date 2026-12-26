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

// Keep this ID resolvable for saved programs, history, checkpoints and backups.
internal const val LEGACY_REVERSE_LUNGE_ID = "builtin:reverse_lunge"

internal val catalog = listOf(
    CatalogItem("squat", R.string.squat, R.string.squat_cue),
    CatalogItem("lunge", R.string.lunge, R.string.lunge_cue),
    CatalogItem("calf", R.string.calf, R.string.calf_cue),
    CatalogItem("wall_sit", R.string.wall_sit, R.string.wall_sit_cue, equipment = R.string.wall, hold = true),
    CatalogItem("plank", R.string.plank, R.string.plank_cue, R.string.core, hold = true),
    CatalogItem("side_plank", R.string.side_plank, R.string.side_plank_cue, R.string.core, hold = true),
    CatalogItem("bridge", R.string.bridge, R.string.bridge_cue),
    CatalogItem("bird_dog", R.string.bird_dog, R.string.bird_dog_cue, R.string.core),
    CatalogItem("dead_bug", R.string.dead_bug, R.string.dead_bug_cue, R.string.core),
    CatalogItem("push_up", R.string.push_up, R.string.push_up_cue),
    CatalogItem("jumping_jack", R.string.jumping_jack, R.string.jumping_jack_cue, R.string.cardio),
    CatalogItem("high_knees", R.string.high_knees, R.string.high_knees_cue, R.string.cardio),
    CatalogItem("mountain_climber", R.string.mountain_climber, R.string.mountain_climber_cue, R.string.cardio),
    CatalogItem("curl", R.string.curl, R.string.curl_cue, equipment = R.string.dumbbells),
    CatalogItem("press", R.string.press, R.string.press_cue, equipment = R.string.dumbbells),
    CatalogItem("raise", R.string.raise, R.string.raise_cue, equipment = R.string.dumbbells),
    CatalogItem("wall_push_up", R.string.wall_push_up, R.string.wall_push_up_cue, equipment = R.string.wall),
    CatalogItem("shoulder_tap", R.string.shoulder_tap, R.string.shoulder_tap_cue, R.string.core),
    CatalogItem("march_in_place", R.string.march_in_place, R.string.march_in_place_cue, R.string.cardio),
    CatalogItem("side_leg_raise", R.string.side_leg_raise, R.string.side_leg_raise_cue),
    CatalogItem("knee_push_up", R.string.knee_push_up, R.string.knee_push_up_cue),
    CatalogItem("sumo_squat", R.string.sumo_squat, R.string.sumo_squat_cue),
    CatalogItem("crunch", R.string.crunch, R.string.crunch_cue, R.string.core),
    CatalogItem("butt_kicks", R.string.butt_kicks, R.string.butt_kicks_cue, R.string.cardio),
    CatalogItem("goblet_squat", R.string.goblet_squat, R.string.goblet_squat_cue, equipment = R.string.dumbbells),
    CatalogItem("floor_press", R.string.floor_press, R.string.floor_press_cue, equipment = R.string.dumbbells),
    CatalogItem("bent_over_row", R.string.bent_over_row, R.string.bent_over_row_cue, equipment = R.string.dumbbells),
    CatalogItem("romanian_deadlift", R.string.romanian_deadlift, R.string.romanian_deadlift_cue, equipment = R.string.dumbbells),
    CatalogItem("single_leg_stand", R.string.single_leg_stand, R.string.single_leg_stand_cue, hold = true),
    CatalogItem("tandem_stand", R.string.tandem_stand, R.string.tandem_stand_cue, hold = true),
    CatalogItem("bear_hover", R.string.bear_hover, R.string.bear_hover_cue, R.string.core, hold = true),
    CatalogItem("bridge_hold", R.string.bridge_hold, R.string.bridge_hold_cue, hold = true),
    CatalogItem("reverse_lunge", R.string.reverse_lunge, R.string.reverse_lunge_cue),
    CatalogItem("lateral_lunge", R.string.lateral_lunge, R.string.lateral_lunge_cue),
    CatalogItem("split_squat", R.string.split_squat, R.string.split_squat_cue),
    CatalogItem("single_leg_calf_raise", R.string.single_leg_calf_raise, R.string.single_leg_calf_raise_cue),
    CatalogItem("step_jack", R.string.step_jack, R.string.step_jack_cue, R.string.cardio),
    CatalogItem("step_touch", R.string.step_touch, R.string.step_touch_cue, R.string.cardio),
    CatalogItem("heel_dig", R.string.heel_dig, R.string.heel_dig_cue, R.string.cardio),
    CatalogItem("standing_cross_crunch", R.string.standing_cross_crunch, R.string.standing_cross_crunch_cue, R.string.core),
    CatalogItem("clamshell", R.string.clamshell, R.string.clamshell_cue),
    CatalogItem("side_lying_leg_lift", R.string.side_lying_leg_lift, R.string.side_lying_leg_lift_cue),
    CatalogItem("quadruped_hip_extension", R.string.quadruped_hip_extension, R.string.quadruped_hip_extension_cue),
    CatalogItem("quadruped_hip_abduction", R.string.quadruped_hip_abduction, R.string.quadruped_hip_abduction_cue),
)
