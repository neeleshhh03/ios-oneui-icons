package com.iosoneui.icons.ui.components

import android.app.WallpaperManager
import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.iosoneui.icons.core.WallpaperTone
import java.util.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen frosted wallpaper backdrop.
 *
 * Draws the user's current wallpaper through the native API 33+
 * [RenderEffect.createBlurEffect], with a dynamic fallback gradient derived
 * from [WallpaperTone.State] when the wallpaper drawable is unavailable.
 * A frosted tint and fine paper grain sit on top.
 */
@Composable
fun WallpaperBackdrop(
    state: WallpaperTone.State,
    darkScrim: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var wallpaperDrawable by remember { mutableStateOf<Drawable?>(null) }

    LaunchedEffect(Unit) {
        val appContext = context.applicationContext
        val loaded = withContext(Dispatchers.IO) {
            try {
                WallpaperManager.getInstance(appContext).drawable
            } catch (_: Throwable) {
                null
            }
        }
        wallpaperDrawable = loaded
    }

    Box(modifier = modifier) {
        // Dynamic fallback gradient (also fills behind the wallpaper while it loads).
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val primary = Color(state.primaryColor)
            val secondary = Color(state.secondaryColor)
            val tertiary = Color(state.tertiaryColor)
            val baseA = lerp(
                if (state.isDark) Color(0xFF0A171A) else Color(0xFFFAF2EA),
                primary,
                if (state.isDark) 0.42f else 0.32f
            )
            val baseB = lerp(
                if (state.isDark) Color(0xFF0D1C20) else Color(0xFFF4EEF7),
                secondary,
                if (state.isDark) 0.46f else 0.38f
            )
            val baseC = lerp(
                if (state.isDark) Color(0xFF131B1E) else Color(0xFFEDF4FB),
                tertiary,
                if (state.isDark) 0.46f else 0.34f
            )
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(baseA, baseB, baseC),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(w * 0.18f, h * 0.16f),
                    radius = w * 0.95f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = 0.50f), Color.Transparent),
                    center = Offset(w * 0.85f, h * 0.72f),
                    radius = h * 0.55f
                )
            )
        }

        val drawable = wallpaperDrawable
        if (drawable != null) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }
                },
                update = { view ->
                    if (view.drawable !== drawable) {
                        view.setImageDrawable(drawable)
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        try {
                            view.setRenderEffect(
                                RenderEffect.createBlurEffect(
                                    42f,
                                    42f,
                                    Shader.TileMode.CLAMP
                                )
                            )
                        } catch (_: Throwable) {
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.08f)
            )
        }

        // Harmonising wallpaper-tone wash over the blurred wallpaper.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(state.primaryColor).copy(alpha = 0.20f),
                        Color(state.secondaryColor).copy(alpha = 0.13f),
                        Color(state.tertiaryColor).copy(alpha = 0.18f)
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                )
            )
            // Subtle centre glow to keep the preview crisp but calm.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (state.isDark) 0.07f else 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.26f),
                    radius = h * 0.55f
                )
            )
        }

        // Frosted paper grain overlay.
        val grain = remember { grainBrush() }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(brush = grain)
        }

        // Preview brightness / dark-preview scrim.
        Box(
            Modifier
                .fillMaxSize()
                .background(if (darkScrim) Color(0x5C000000) else Color(0x14FFFFFF))
        )
    }
}

private fun grainBrush(): ShaderBrush {
    val size = 160
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val pixels = IntArray(size * size)
    val random = Random(20270101L)
    for (i in pixels.indices) {
        val light = random.nextBoolean()
        val alpha = 8 + random.nextInt(20)
        val rgb = if (light) 0xFFFFFF else 0x000000
        pixels[i] = (alpha shl 24) or rgb
    }
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    val image: ImageBitmap = bitmap.asImageBitmap()
    return ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
}
