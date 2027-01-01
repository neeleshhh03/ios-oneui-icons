package com.iosoneui.icons.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalette
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.WallpaperTone
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun CustomizeSheet(
    config: ThemeConfig,
    draftConfig: ThemeConfig,
    palette: StylePalette,
    state: WallpaperTone.State,
    family: ModeFamily,
    polarity: Polarity,
    dark: Boolean,
    onFamilyClick: (ModeFamily) -> Unit,
    onPolarityClick: (Polarity) -> Unit,
    onHueChange: (Float) -> Unit,
    onHueCommit: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onOpacityCommit: () -> Unit,
    onAutoMatch: () -> Unit,
    onResetFlush: () -> Unit,
    onSecondHandToggle: () -> Unit,
    onBrightnessToggle: () -> Unit,
    onCustomHexClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = glassColors(dark)
    val sheetShape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)

    Box(
        modifier = modifier
            .shadow(
                elevation = 26.dp,
                shape = sheetShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.24f),
                spotColor = Color.Black.copy(alpha = 0.28f)
            )
            .clip(sheetShape)
            .background(
                Brush.verticalGradient(listOf(colors.sheetTop, colors.sheetBottom))
            )
            .border(BorderStroke(1.dp, rimBrush()), sheetShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SheetHeader(
                config = config,
                palette = palette,
                colors = colors,
                onBrightnessToggle = onBrightnessToggle,
                onSecondHandToggle = onSecondHandToggle
            )

            ModeRow(
                family = family,
                polarity = polarity,
                draftConfig = draftConfig,
                state = state,
                accent = Color(palette.accentColor),
                colors = colors,
                onFamilyClick = onFamilyClick
            )

            SlidersCard(
                draftConfig = draftConfig,
                palette = palette,
                colors = colors,
                onHueChange = onHueChange,
                onHueCommit = onHueCommit,
                onOpacityChange = onOpacityChange,
                onOpacityCommit = onOpacityCommit
            )

            QuickActionsRow(
                colors = colors,
                onAutoMatch = onAutoMatch,
                onResetFlush = onResetFlush,
                onCustomHexClick = onCustomHexClick
            )

            PolarityPill(
                family = family,
                polarity = polarity,
                colors = colors,
                onSelect = onPolarityClick
            )
        }
    }
}

@Composable
private fun SheetHeader(
    config: ThemeConfig,
    palette: StylePalette,
    colors: GlassColors,
    onBrightnessToggle: () -> Unit,
    onSecondHandToggle: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        CircleGlassButton(
            onClick = onBrightnessToggle,
            colors = colors,
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            UiIcon(UiGlyph.SUN, colors.textPrimary, Modifier.size(20.dp))
        }
        Text(
            text = "Customize",
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.Center)
        )
        CircleGlassButton(
            onClick = onSecondHandToggle,
            colors = colors,
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            UiIcon(
                glyph = UiGlyph.CLOCK,
                color = colors.textPrimary,
                modifier = Modifier.size(20.dp),
                detail = config.secondHand,
                accent = Color(palette.accentColor)
            )
        }
    }
}

@Composable
private fun CircleGlassButton(
    onClick: () -> Unit,
    colors: GlassColors,
    modifier: Modifier = Modifier,
    size: androidx.compose.ui.unit.Dp = 40.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                7.dp,
                CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(CircleShape)
            .background(colors.button)
            .border(1.dp, rimBrush(), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun ModeRow(
    family: ModeFamily,
    polarity: Polarity,
    draftConfig: ThemeConfig,
    state: WallpaperTone.State,
    accent: Color,
    colors: GlassColors,
    onFamilyClick: (ModeFamily) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        ModeFamily.entries.forEach { item ->
            val selected = item == family
            val miniMode = item.resolveMode(polarity, state.isDark)
            val miniPalette = StylePalettes.resolve(
                draftConfig.copy(mode = miniMode),
                wallpaper = state
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onFamilyClick(item) }
                    .padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SampleIcon(
                    kind = SampleKind.PHOTOS,
                    mode = miniMode,
                    palette = miniPalette,
                    iconSize = 46.dp
                )
                Text(
                    text = item.label,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .width(18.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) accent else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun SlidersCard(
    draftConfig: ThemeConfig,
    palette: StylePalette,
    colors: GlassColors,
    onHueChange: (Float) -> Unit,
    onHueCommit: () -> Unit,
    onOpacityChange: (Float) -> Unit,
    onOpacityCommit: () -> Unit
) {
    val hueFraction = hueFractionFromTint(draftConfig.tintHex)
    val tintColor = Color(ThemeConfig.parseTint(draftConfig.tintHex))
    val opacityFraction = (
        (draftConfig.glassOpacity - ThemeConfig.MIN_OPACITY) /
            (ThemeConfig.MAX_OPACITY - ThemeConfig.MIN_OPACITY)
        ).coerceIn(0f, 1f)
    val spectrum = listOf(
        Color(0xFFFF3B30),
        Color(0xFFFFCC00),
        Color(0xFF34C759),
        Color(0xFF32ADE6),
        Color(0xFF007AFF),
        Color(0xFFAF52DE),
        Color(0xFFFF2D55),
        Color(0xFFFF3B30)
    )
    @Suppress("UNUSED_VARIABLE")
    val unusedPalette = palette

    FrostedSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.card,
        elevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hue",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = ThemeConfig.normalizeTint(draftConfig.tintHex),
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            PillSlider(
                fraction = hueFraction,
                onFractionChange = onHueChange,
                onFractionChangeFinished = onHueCommit,
                trackBrush = Brush.horizontalGradient(spectrum),
                thumbFill = tintColor,
                hapticSteps = 36,
                trackBorder = colors.pillTrackBorder
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Tint Intensity",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${(draftConfig.glassOpacity * 100f).roundToInt()}%",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            PillSlider(
                fraction = opacityFraction,
                onFractionChange = onOpacityChange,
                onFractionChangeFinished = onOpacityCommit,
                trackBrush = Brush.horizontalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.92f),
                        Color(0xFFE9EDF5),
                        tintColor
                    )
                ),
                thumbFill = tintColor,
                hapticSteps = 20,
                trackBorder = colors.pillTrackBorder
            )
        }
    }
}

@Composable
private fun PillSlider(
    fraction: Float,
    onFractionChange: (Float) -> Unit,
    onFractionChangeFinished: () -> Unit,
    trackBrush: Brush,
    thumbFill: Color,
    hapticSteps: Int,
    trackBorder: Color,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentOnChange by rememberUpdatedState(onFractionChange)
    val currentOnFinish by rememberUpdatedState(onFractionChangeFinished)
    val widthPx = remember { mutableIntStateOf(1) }
    val lastTick = remember { mutableIntStateOf(-1) }
    val clamped = fraction.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { widthPx.intValue = max(1, it.width) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    fun setFromX(x: Float) {
                        val f = (x / widthPx.intValue.toFloat()).coerceIn(0f, 1f)
                        val tick = (f * hapticSteps).roundToInt()
                        if (tick != lastTick.intValue) {
                            lastTick.intValue = tick
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        currentOnChange(f)
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    setFromX(down.position.x)
                    drag(down.id) { change ->
                        setFromX(change.position.x)
                        change.consume()
                    }
                    currentOnFinish()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackH = 18.dp.toPx()
            val top = (size.height - trackH) / 2f
            val radius = CornerRadius(trackH / 2f, trackH / 2f)
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.12f),
                topLeft = Offset(0f, top + 2.dp.toPx()),
                size = Size(size.width, trackH),
                cornerRadius = radius
            )
            drawRoundRect(
                brush = trackBrush,
                topLeft = Offset(0f, top),
                size = Size(size.width, trackH),
                cornerRadius = radius
            )
            drawRoundRect(
                color = trackBorder,
                topLeft = Offset(0f, top),
                size = Size(size.width, trackH),
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx())
            )

            val thumbR = 14.dp.toPx()
            val cx = thumbR + (size.width - thumbR * 2f) * clamped
            val cy = size.height / 2f
            drawCircle(
                color = Color.Black.copy(alpha = 0.20f),
                radius = thumbR + 1.5.dp.toPx(),
                center = Offset(cx, cy + 2.dp.toPx())
            )
            drawCircle(color = Color.White, radius = thumbR, center = Offset(cx, cy))
            drawCircle(color = thumbFill, radius = thumbR - 4.5.dp.toPx(), center = Offset(cx, cy))
            drawCircle(
                color = Color.White.copy(alpha = 0.30f),
                radius = thumbR - 0.5.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

@Composable
private fun QuickActionsRow(
    colors: GlassColors,
    onAutoMatch: () -> Unit,
    onResetFlush: () -> Unit,
    onCustomHexClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        QuickAction("Auto-Match", UiGlyph.DROPLET, colors, onAutoMatch)
        QuickAction("Reset & Flush", UiGlyph.RESET, colors, onResetFlush)
        QuickAction("Custom Hex", UiGlyph.PALETTE, colors, onCustomHexClick)
    }
}

@Composable
private fun QuickAction(
    label: String,
    glyph: UiGlyph,
    colors: GlassColors,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CircleGlassButton(
            onClick = onClick,
            colors = colors,
            size = 50.dp
        ) {
            UiIcon(glyph, colors.textPrimary, Modifier.size(21.dp))
        }
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PolarityPill(
    family: ModeFamily,
    polarity: Polarity,
    colors: GlassColors,
    onSelect: (Polarity) -> Unit
) {
    val pill = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                10.dp,
                pill,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.18f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(pill)
            .background(
                if (colors.dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.38f)
            )
            .border(1.dp, rimBrush(), pill)
            .padding(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Polarity.entries.forEach { option ->
                val selectable = when (family) {
                    ModeFamily.CLEAR, ModeFamily.TINTED -> true
                    ModeFamily.FLUX -> option == Polarity.AUTO
                    else -> false
                }
                val active = when (family) {
                    ModeFamily.FLUX -> option == Polarity.AUTO
                    else -> option == polarity
                }
                val alpha = if (selectable) 1f else 0.42f
                val segShape = RoundedCornerShape(50)
                val segModifier = if (active) {
                    Modifier
                        .weight(1f)
                        .shadow(
                            6.dp,
                            segShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = 0.14f),
                            spotColor = Color.Black.copy(alpha = 0.18f)
                        )
                        .clip(segShape)
                        .background(colors.activeCapsule)
                        .border(1.dp, rimBrush(), segShape)
                } else {
                    Modifier
                        .weight(1f)
                        .clip(segShape)
                }
                Box(
                    modifier = segModifier
                        .clickable(enabled = selectable) { onSelect(option) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.label,
                        color = (if (active) colors.textPrimary else colors.textSecondary).copy(alpha = alpha),
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun CustomHexDialog(
    initialHex: String,
    accentHex: String,
    dark: Boolean,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    var text by remember { mutableStateOf(ThemeConfig.normalizeTint(initialHex)) }
    val colors = glassColors(dark)
    val valid = isValidHex(text)
    val previewColor = if (valid) Color(ThemeConfig.parseTint(text)) else Color.Transparent
    val shape = RoundedCornerShape(28.dp)

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    28.dp,
                    shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.34f)
                )
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            colors.sheetTop.copy(alpha = 0.97f),
                            colors.sheetBottom.copy(alpha = 0.98f)
                        )
                    )
                )
                .border(1.dp, rimBrush(), shape)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    text = "Custom hex color",
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, rimBrush(), CircleShape)
                    )
                    OutlinedTextField(
                        value = text,
                        onValueChange = { raw -> text = raw.take(7) },
                        singleLine = true,
                        label = { Text("Hex") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedBorderColor = colors.textSecondary,
                            unfocusedBorderColor = colors.textTertiary,
                            cursorColor = colors.textPrimary,
                            focusedLabelColor = colors.textSecondary,
                            unfocusedLabelColor = colors.textTertiary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TINT_PRESETS.forEach { hex ->
                        val selected = ThemeConfig.normalizeTint(hex)
                            .equals(ThemeConfig.normalizeTint(text), ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(ThemeConfig.parseTint(hex)))
                                .border(
                                    BorderStroke(
                                        if (selected) 3.dp else 1.dp,
                                        if (selected) colors.textPrimary else Color.White.copy(alpha = 0.45f)
                                    ),
                                    CircleShape
                                )
                                .clickable { text = ThemeConfig.normalizeTint(hex) }
                        )
                    }
                }
                TextButton(onClick = { text = ThemeConfig.normalizeTint(accentHex) }) {
                    Text(
                        text = "Use wallpaper accent  $accentHex",
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { onApply(text) },
                        enabled = valid,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.textPrimary,
                            contentColor = if (dark) Color(0xFF15181C) else Color.White
                        )
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
