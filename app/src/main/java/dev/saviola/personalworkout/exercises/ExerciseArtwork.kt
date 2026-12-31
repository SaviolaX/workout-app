package dev.saviola.personalworkout.exercises

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.data.ExerciseImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal sealed interface ArtworkSource {
    data class Bundled(val resource: Int) : ArtworkSource
    data class PrivateFile(val key: String) : ArtworkSource
    data class Draft(val key: String) : ArtworkSource
}

internal val LocalArtworkOverrides = compositionLocalOf<Map<String, String>> { emptyMap() }

internal fun artworkSources(exerciseId: String, original: String?, replacement: String? = null): List<ArtworkSource> =
    listOfNotNull(replacement?.let(ArtworkSource::PrivateFile),
        catalog.find { it.id == exerciseId }?.let { ArtworkSource.Bundled(it.picture) }
            ?: original?.let(ArtworkSource::PrivateFile)).distinct()

@Composable
internal fun ExerciseThumbnail(exerciseId: String, media: String?) =
    ExerciseArtwork(exerciseId, media, thumbnail = true)

@Composable
internal fun ExercisePicture(key: String?, exerciseId: String, draft: String? = null) =
    ExerciseArtwork(exerciseId, key, thumbnail = false, draft = draft)

@Composable
private fun ExerciseArtwork(exerciseId: String, media: String?, thumbnail: Boolean, draft: String? = null) {
    val context = LocalContext.current
    val modifier = if (thumbnail) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(180.dp)
    BoxWithConstraints(modifier) {
        val sources = if (draft == null) artworkSources(exerciseId, media, LocalArtworkOverrides.current[exerciseId])
            else listOf(ArtworkSource.Draft(draft))
        key(context, exerciseId, sources, constraints.maxWidth, constraints.maxHeight, thumbnail) {
            val bitmap by produceState<Bitmap?>(null) {
                value = withContext(Dispatchers.IO) {
                    sources.firstNotNullOfOrNull { source ->
                        when (source) {
                            is ArtworkSource.Bundled -> BitmapFactory.decodeResource(context.resources, source.resource,
                                BitmapFactory.Options().apply { inSampleSize = if (thumbnail) 2 else 1 })
                            is ArtworkSource.PrivateFile -> ExerciseImages(context).read(source.key)
                            is ArtworkSource.Draft -> ExerciseImages(context).readDraft(source.key)
                        }
                    }
                }
            }
            val image = bitmap
            if (image == null) ExercisePlaceholder()
            else Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}
