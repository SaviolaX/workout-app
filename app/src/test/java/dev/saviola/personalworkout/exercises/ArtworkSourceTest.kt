package dev.saviola.personalworkout.exercises

import dev.saviola.personalworkout.R
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkSourceTest {
    @Test fun builtInAndCustomOriginalsFollowThePrivateReplacement() {
        val replacement = ArtworkSource.PrivateFile("replacement.png")
        val original = ArtworkSource.PrivateFile("original.png")
        val resource = ArtworkSource.Bundled(R.drawable.exercise_gentle_march)
        assertEquals(listOf(replacement, resource), artworkSources("builtin:gentle_march", null, replacement.key))
        assertEquals(listOf(resource), artworkSources("builtin:gentle_march", null))
        assertEquals(listOf(replacement, original), artworkSources("custom:test", original.key, replacement.key))
        assertEquals(listOf(original), artworkSources("custom:test", original.key))
        assertEquals(emptyList<ArtworkSource>(), artworkSources("custom:test", null))
    }
}
