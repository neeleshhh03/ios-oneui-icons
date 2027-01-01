package com.iosoneui.icons.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Specular diagonal rim: #66FFFFFF top-left to #14FFFFFF bottom-right. */
val RIM_START = Color(0x66FFFFFF)
val RIM_END = Color(0x14FFFFFF)

fun rimBrush(): Brush = Brush.linearGradient(
    colors = listOf(RIM_START, RIM_END),
    start = Offset.Zero,
    end = Offset.Infinite
)

data class GlassColors(
    val dark: Boolean,
    val sheetTop: Color,
    val sheetBottom: Color,
    val card: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val button: Color,
    val activeCapsule: Color,
    val pillTrackBorder: Color
)

fun glassColors(dark: Boolean): GlassColors = if (dark) {
    GlassColors(
        dark = true,
        sheetTop = Color(0xFF12161B).copy(alpha = 0.64f),
        sheetBottom = Color(0xFF0B0E12).copy(alpha = 0.82f),
        card = Color(0x1FFFFFFF),
        textPrimary = Color(0xFFF5F7FA),
        textSecondary = Color(0xB8FFFFFF),
        textTertiary = Color(0x85FFFFFF),
        button = Color(0x22FFFFFF),
        activeCapsule = Color(0x3AFFFFFF),
        pillTrackBorder = Color(0x3DFFFFFF)
    )
} else {
    GlassColors(
        dark = false,
        sheetTop = Color.White.copy(alpha = 0.60f),
        sheetBottom = Color.White.copy(alpha = 0.78f),
        card = Color.White.copy(alpha = 0.38f),
        textPrimary = Color(0xFF1D1A17),
        textSecondary = Color(0xAA1D1A17),
        textTertiary = Color(0x771D1A17),
        button = Color.White.copy(alpha = 0.52f),
        activeCapsule = Color.White.copy(alpha = 0.88f),
        pillTrackBorder = Color(0x66FFFFFF)
    )
}

/** Translucent rounded glass card with soft elevation and 1dp rim. */
@Composable
fun FrostedSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color = Color.White.copy(alpha = 0.36f),
    elevation: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(color)
            .border(BorderStroke(1.dp, rimBrush()), shape),
        content = content
    )
}
