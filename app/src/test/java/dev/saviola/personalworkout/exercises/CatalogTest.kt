package dev.saviola.personalworkout.exercises

import android.content.res.Configuration
import dev.saviola.personalworkout.R
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class CatalogTest {
    @Test fun balanceAndCoreHoldsUseTimeOnly() {
        val resources = RuntimeEnvironment.getApplication().resources
        for (key in listOf("single_leg_stand", "tandem_stand", "bear_hover", "bridge_hold")) {
            val definition = catalog.single { it.key == key }.definition(resources)
            assertTrue(key, definition.isStatic && definition.supportsTime)
            assertFalse(key, definition.supportsReps)
        }
    }

    @Test fun definitionsHaveUniqueIdsLocalizedTextAndLocaleIndependentMetadata() {
        val context = RuntimeEnvironment.getApplication()
        fun resources(language: String) = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        ).resources
        val en = resources("en")
        val uk = resources("uk")
        assertEquals(catalog.size, catalog.map { it.id }.distinct().size)
        for (item in catalog) {
            val definition = item.definition(en)
            assertEquals(item.id, definition, item.definition(uk))
            assertEquals(definition.name, en.getResourceEntryName(item.name))
            assertEquals(definition.instructions, en.getResourceEntryName(item.cue))
            for (resource in listOf(item.name, item.cue)) {
                assertTrue(item.id, en.getString(resource).isNotBlank() && uk.getString(resource).isNotBlank())
                assertNotEquals(item.id, en.getString(resource), uk.getString(resource))
            }
        }
        val newExercises = mapOf("wall_push_up" to R.string.wall, "shoulder_tap" to R.string.bodyweight,
            "march_in_place" to R.string.bodyweight, "side_leg_raise" to R.string.bodyweight,
            "goblet_squat" to R.string.dumbbells, "floor_press" to R.string.dumbbells,
            "bent_over_row" to R.string.dumbbells, "romanian_deadlift" to R.string.dumbbells)
        for ((key, equipment) in newExercises) {
            val item = catalog.single { it.id == "builtin:$key" }
            assertEquals(equipment, item.equipment)
            assertTrue(item.definition(en).supportsTime && item.definition(en).supportsReps)
        }
    }
}
