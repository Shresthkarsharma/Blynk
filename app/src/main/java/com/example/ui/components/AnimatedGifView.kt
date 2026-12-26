package com.example.ui.components

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.withTranslation
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.security.InputSanitizer
import com.example.ui.theme.Motion
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val DEFAULT_GIF_DECODE_DIM = 512

private sealed interface DecodedGifState {
    data object Loading : DecodedGifState
    data class Modern(val drawable: Drawable) : DecodedGifState
    @Suppress("DEPRECATION")
    data class Legacy(val movie: Movie) : DecodedGifState
    data object Failed : DecodedGifState
}

/**
 * Native, zero-dependency animated GIF renderer backed by [ImageDecoder]/[AnimatedImageDrawable]
 * on Android 9+ and [Movie] frame stepping on Android 7–8.
 *
 * Automatically pauses animation when the host [Lifecycle] stops to save CPU/GPU and battery,
 * and downsamples frames to [maxDecodeDim] to keep memory usage tight on thumbnails and grids.
 */
@Composable
fun AnimatedGifImage(
    uriString: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    centerCrop: Boolean = true,
    maxDecodeDim: Int = DEFAULT_GIF_DECODE_DIM,
    onError: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reducedMotion = rememberReducedMotion()
    val currentOnError by rememberUpdatedState(onError)

    var isLifecycleStarted by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isLifecycleStarted = true
                Lifecycle.Event.ON_STOP -> isLifecycleStarted = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldPlay = animate && !reducedMotion && isLifecycleStarted
    val clampedMaxDim = maxDecodeDim.coerceIn(96, 640)

    val decodedState by produceState<DecodedGifState>(
        initialValue = DecodedGifState.Loading,
        key1 = uriString,
        key2 = clampedMaxDim
    ) {
        value = withContext(Dispatchers.IO) {
            decodeGif(context, uriString, clampedMaxDim)
        }
    }

    LaunchedEffect(decodedState) {
        if (decodedState is DecodedGifState.Failed) {
            currentOnError()
        }
    }

    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    val isReady = decodedState is DecodedGifState.Modern || decodedState is DecodedGifState.Legacy
    val revealAlphaState = animateFloatAsState(
        targetValue = if (isReady) 1f else 0f,
        animationSpec = if (reducedMotion) Motion.fastTween() else Motion.standardTween(),
        label = "gif_reveal_alpha"
    )
    val revealScaleState = animateFloatAsState(
        targetValue = if (isReady || reducedMotion) 1f else 0.95f,
        animationSpec = if (reducedMotion) Motion.fastTween() else Motion.snappySpring(),
        label = "gif_reveal_scale"
    )

    Box(
        modifier = modifier
            .then(semanticsModifier)
            .graphicsLayer {
                alpha = revealAlphaState.value
                val s = revealScaleState.value
                scaleX = s
                scaleY = s
            }
    ) {
        when (val state = decodedState) {
            is DecodedGifState.Modern -> {
                val drawable = state.drawable
                DisposableEffect(drawable, shouldPlay) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
                        drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
                        if (shouldPlay) drawable.start() else drawable.stop()
                    }
                    onDispose {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
                            drawable.stop()
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            adjustViewBounds = false
                            scaleType = if (centerCrop) {
                                ImageView.ScaleType.CENTER_CROP
                            } else {
                                ImageView.ScaleType.FIT_CENTER
                            }
                            setImageDrawable(drawable)
                        }
                    },
                    update = { view ->
                        val desiredScale = if (centerCrop) {
                            ImageView.ScaleType.CENTER_CROP
                        } else {
                            ImageView.ScaleType.FIT_CENTER
                        }
                        if (view.scaleType != desiredScale) {
                            view.scaleType = desiredScale
                        }
                        if (view.drawable !== drawable) {
                            view.setImageDrawable(drawable)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && drawable is AnimatedImageDrawable) {
                            if (shouldPlay && !drawable.isRunning) {
                                drawable.start()
                            } else if (!shouldPlay && drawable.isRunning) {
                                drawable.stop()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            is DecodedGifState.Legacy -> {
                LegacyMovieCanvas(
                    movie = state.movie,
                    shouldPlay = shouldPlay,
                    centerCrop = centerCrop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            DecodedGifState.Loading,
            DecodedGifState.Failed -> Unit
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun LegacyMovieCanvas(
    movie: Movie,
    shouldPlay: Boolean,
    centerCrop: Boolean,
    modifier: Modifier = Modifier
) {
    val durationMs = remember(movie) { movie.duration().takeIf { it > 0 } ?: 1_000 }
    val frameTimeState = remember(movie) { mutableIntStateOf(0) }

    LaunchedEffect(movie, shouldPlay) {
        if (!shouldPlay) {
            frameTimeState.intValue = 0
            return@LaunchedEffect
        }
        val startNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            val elapsedMs = ((nowNanos - startNanos) / 1_000_000L)
            frameTimeState.intValue = (elapsedMs % durationMs).toInt()
        }
    }

    Canvas(modifier = modifier) {
        val mw = movie.width().toFloat()
        val mh = movie.height().toFloat()
        if (mw <= 0f || mh <= 0f) return@Canvas
        movie.setTime(frameTimeState.intValue)
        val scaleX = size.width / mw
        val scaleY = size.height / mh
        val scale = if (centerCrop) maxOf(scaleX, scaleY) else minOf(scaleX, scaleY)
        val dx = (size.width - mw * scale) / 2f
        val dy = (size.height - mh * scale) / 2f

        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.withTranslation(dx, dy) {
                scale(scale, scale)
                movie.draw(this, 0f, 0f)
            }
        }
    }
}

private fun decodeGif(context: Context, uriString: String, maxDecodeDim: Int): DecodedGifState {
    val safeUri = InputSanitizer.sanitizePhotoUri(uriString, context.filesDir)
        ?: return DecodedGifState.Failed
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(context, safeUri, maxDecodeDim)
        } else {
            decodeWithMovie(context, safeUri)
        }
    }.getOrDefault(DecodedGifState.Failed)
}

@RequiresApi(Build.VERSION_CODES.P)
private fun decodeWithImageDecoder(
    context: Context,
    uriString: String,
    maxDecodeDim: Int
): DecodedGifState {
    val source = when {
        uriString.startsWith("/") -> {
            val file = File(uriString)
            if (!file.exists()) return DecodedGifState.Failed
            ImageDecoder.createSource(file)
        }
        uriString.startsWith("file://", ignoreCase = true) -> {
            val path = uriString.toUri().path ?: return DecodedGifState.Failed
            val file = File(path)
            if (!file.exists()) return DecodedGifState.Failed
            ImageDecoder.createSource(file)
        }
        else -> {
            val uri = uriString.toUri()
            ImageDecoder.createSource(context.contentResolver, uri)
        }
    }
    val drawable = ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
        val w = info.size.width
        val h = info.size.height
        val maxSide = maxOf(w, h)
        if (maxSide > maxDecodeDim && w > 0 && h > 0) {
            val ratio = maxDecodeDim.toFloat() / maxSide.toFloat()
            decoder.setTargetSize(
                (w * ratio).toInt().coerceAtLeast(1),
                (h * ratio).toInt().coerceAtLeast(1)
            )
        }
    }
    return DecodedGifState.Modern(drawable)
}

@Suppress("DEPRECATION")
private fun decodeWithMovie(context: Context, uriString: String): DecodedGifState {
    val stream = when {
        uriString.startsWith("/") -> {
            val file = File(uriString)
            if (!file.exists()) return DecodedGifState.Failed
            file.inputStream()
        }
        uriString.startsWith("file://", ignoreCase = true) -> {
            val path = uriString.toUri().path ?: return DecodedGifState.Failed
            val file = File(path)
            if (!file.exists()) return DecodedGifState.Failed
            file.inputStream()
        }
        else -> {
            context.contentResolver.openInputStream(uriString.toUri())
                ?: return DecodedGifState.Failed
        }
    }
    val movie = stream.use { Movie.decodeStream(it) } ?: return DecodedGifState.Failed
    return DecodedGifState.Legacy(movie)
}
