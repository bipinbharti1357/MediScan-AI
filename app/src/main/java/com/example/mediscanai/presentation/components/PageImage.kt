package com.example.mediscanai.presentation.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun decodeSampled(maxSide: Int, decode: (BitmapFactory.Options) -> Bitmap?): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    return decode(BitmapFactory.Options().apply { inSampleSize = sample })
}

/** Loads a page off the main thread; null while loading or when it can't be read. */
@Composable
fun rememberPageBitmap(key: Any, maxSide: Int, load: suspend () -> Any?): Bitmap? =
    produceState<Bitmap?>(null, key, maxSide) {
        value = withContext(Dispatchers.IO) {
            when (val source = load()) {
                is String -> decodeSampled(maxSide) { BitmapFactory.decodeFile(source, it) }
                is ByteArray -> decodeSampled(maxSide) { BitmapFactory.decodeByteArray(source, 0, source.size, it) }
                else -> null
            }
        }
    }.value

/** Pinch or double-tap to zoom. One-finger pan is only taken over while zoomed in. */
@Composable
fun ZoomableImage(bitmap: Bitmap, description: String, modifier: Modifier = Modifier, rotation: Float = 0f) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    Box(
        modifier.clipToBounds()
            .pointerInput(bitmap) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2.5f
                    offset = Offset.Zero
                })
            }
            .transformable(transform, canPan = { scale > 1f }),
        Alignment.Center,
    ) {
        Image(
            bitmap.asImageBitmap(), description,
            Modifier.graphicsLayer {
                val limitX = size.width * (scale - 1) / 2
                val limitY = size.height * (scale - 1) / 2
                scaleX = scale
                scaleY = scale
                translationX = offset.x.coerceIn(-limitX, limitX)
                translationY = offset.y.coerceIn(-limitY, limitY)
                rotationZ = rotation
            },
            contentScale = ContentScale.Fit,
        )
    }
}
