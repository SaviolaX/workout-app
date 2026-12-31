package dev.saviola.personalworkout.exercises

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.saviola.personalworkout.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

@RequiresApi(28)
@Composable
internal fun AnimatedArtwork(file: File, workoutPaused: Boolean, poster: @Composable () -> Unit) {
    var motionPaused by rememberSaveable(file.path) { mutableStateOf(false) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!lifecycle.isAtLeast(Lifecycle.State.STARTED)) return poster()
    val decoded by produceState<AnimatedImageDrawable?>(null, file) {
        value = withContext(Dispatchers.IO) {
            try {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) as? AnimatedImageDrawable
            } catch (_: IOException) {
                null // Keep the already decoded poster.
            }
        }
    }
    val animation = decoded ?: return poster()
    DisposableEffect(animation) {
        animation.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        onDispose { animation.stop() }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context -> ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.setImageDrawable(null) },
            update = { view ->
                if (view.drawable !== animation) view.setImageDrawable(animation)
                if (motionPaused || workoutPaused) animation.stop()
                else if (!animation.isRunning) animation.start()
            },
        )
        Button(onClick = { motionPaused = !motionPaused }, modifier = Modifier.align(Alignment.BottomEnd)) {
            Text(stringResource(if (motionPaused) R.string.resume_artwork else R.string.pause_artwork))
        }
    }
}
