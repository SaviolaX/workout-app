package dev.saviola.personalworkout.exercises

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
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
import androidx.lifecycle.repeatOnLifecycle
import dev.saviola.personalworkout.R
import com.github.penfeizhou.animation.gif.GifDrawable
import com.github.penfeizhou.animation.webp.WebPDrawable
import com.github.penfeizhou.animation.loader.ByteBufferLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

private class ArtworkPlayback(val drawable: Drawable, val play: (Boolean) -> Unit, val release: () -> Unit)

@RequiresApi(28)
private fun platformPlayback(file: File): ArtworkPlayback? {
    val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) as? AnimatedImageDrawable ?: return null
    drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
    return ArtworkPlayback(drawable, { enabled ->
        if (!enabled) drawable.stop() else if (!drawable.isRunning) drawable.start()
    }, drawable::stop)
}

private fun legacyPlayback(file: File): ArtworkPlayback? {
    val bytes = file.readBytes()
    val loader = object : ByteBufferLoader() {
        override fun getByteBuffer(): ByteBuffer = ByteBuffer.wrap(bytes)
    }
    val drawable = if (file.extension == "gif") GifDrawable(loader) else WebPDrawable(loader)
    drawable.setAutoPlay(false)
    drawable.setLoopLimit(0)
    val decoder = drawable.frameSeqDecoder
    if (decoder.bounds.isEmpty || decoder.frameCount < 2) return null
    return ArtworkPlayback(drawable, { enabled ->
        when {
            !enabled -> drawable.pause()
            !drawable.isRunning -> drawable.start()
            drawable.isPaused -> drawable.resume()
        }
    }, drawable::stop)
}

@Composable
internal fun AnimatedArtwork(file: File, workoutPaused: Boolean, poster: @Composable () -> Unit) {
    var motionPaused by rememberSaveable(file.path) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val decoded by produceState<ArtworkPlayback?>(null, file, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val playback = withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >= 28) platformPlayback(file) else legacyPlayback(file)
                } catch (_: IOException) {
                    null // Keep the already decoded poster.
                }
            } ?: return@repeatOnLifecycle
            value = playback
            try {
                awaitCancellation()
            } finally {
                playback.release()
                (playback.drawable.callback as? ImageView)?.setImageDrawable(null)
                value = null
            }
        }
    }
    val animation = decoded ?: return poster()
    Box(Modifier.fillMaxSize()) {
        val enabled = !motionPaused && !workoutPaused
        var played by remember(animation) { mutableStateOf(false) }
        if (!played && !enabled) poster() else AndroidView(
            factory = { context -> ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.setImageDrawable(null) },
            update = { view ->
                if (view.drawable !== animation.drawable) view.setImageDrawable(animation.drawable)
                if (enabled) played = true
                animation.play(enabled)
            },
        )
        Button(onClick = { motionPaused = !motionPaused }, modifier = Modifier.align(Alignment.BottomEnd)) {
            Text(stringResource(if (motionPaused) R.string.resume_artwork else R.string.pause_artwork))
        }
    }
}
