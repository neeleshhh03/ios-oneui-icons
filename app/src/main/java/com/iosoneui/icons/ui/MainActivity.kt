package com.iosoneui.icons.ui

import android.content.ContentValues
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iosoneui.icons.config.ProviderContract
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.StyleRepository
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.ui.theme.IosOneUiIconsTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = StyleRepository(this)
        repository.ensureInitialized()
        setContent {
            IosOneUiIconsTheme {
                ThemeScreen(repository)
            }
        }
    }
}

private val TINT_PRESETS = listOf(
    "#4F7DF3", // Default blue
    "#0A84FF", // iOS blue
    "#34C759", // Green
    "#FF9F0A", // Amber
    "#FF375F", // Pink
    "#AF52DE", // Purple
    "#5AC8FA", // Cyan
    "#8E8E93"  // Graphite
)

private val TINT_PATTERN = Regex("^#?[0-9a-fA-F]{6}$")

@Composable
private fun ThemeScreen(repository: StyleRepository) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var snapshot by remember { mutableStateOf(repository.snapshot()) }
    val config = snapshot.config
    var tintInput by remember(snapshot.config.tintHex) { mutableStateOf(snapshot.config.tintHex) }
    var opacityDraft by remember(snapshot.config.glassOpacity) {
        mutableFloatStateOf(snapshot.config.glassOpacity)
    }

    fun applyConfig(updated: ThemeConfig) {
        val normalized = updated.normalized()
        val values = ContentValues().apply {
            put(ProviderContract.COL_MODE, normalized.mode.id)
            put(ProviderContract.COL_TINT_HEX, normalized.tintHex)
            put(ProviderContract.COL_GLASS_OPACITY, ThemeConfig.formatOpacity(normalized.glassOpacity))
            put(ProviderContract.COL_SECOND_HAND, normalized.secondHand.toString())
        }
        try {
            context.contentResolver.update(ProviderContract.CONFIG_URI, values, null, null)
        } catch (_: Throwable) {
            repository.save(normalized)
        }
        snapshot = repository.snapshot()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Header(config)

            PreviewCard(config)

            SectionTitle("Style mode")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleMode.entries.forEach { mode ->
                    ModeRow(
                        mode = mode,
                        selected = config.mode == mode,
                        onClick = { applyConfig(config.copy(mode = mode)) }
                    )
                }
            }

            SectionTitle("Accent tint")
            TintRow(
                selectedHex = config.tintHex,
                onSelect = { hex -> applyConfig(config.copy(tintHex = hex)) }
            )
            OutlinedTextField(
                value = tintInput,
                onValueChange = { raw ->
                    tintInput = raw
                    if (TINT_PATTERN.matches(raw.trim())) {
                        applyConfig(config.copy(tintHex = raw))
                    }
                },
                label = { Text("Tint hex") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Glass opacity")
            Text(
                text = "${(opacityDraft * 100f).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = opacityDraft,
                onValueChange = { opacityDraft = it },
                onValueChangeFinished = {
                    applyConfig(config.copy(glassOpacity = opacityDraft))
                },
                valueRange = ThemeConfig.MIN_OPACITY..ThemeConfig.MAX_OPACITY,
                steps = 15,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Second hand", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tick live clock icons every second when enabled; otherwise every minute.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = config.secondHand,
                    onCheckedChange = { checked ->
                        applyConfig(config.copy(secondHand = checked))
                    }
                )
            }

            SectionTitle("Apply")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        try {
                            context.contentResolver.call(
                                ProviderContract.CONFIG_URI,
                                ProviderContract.METHOD_FLUSH_CACHES,
                                null,
                                null
                            )
                        } catch (_: Throwable) {
                        }
                        snapshot = repository.snapshot()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Flush icon caches")
                }
            }

            Footer(snapshot)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Header(config: ThemeConfig) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "iOS One UI Icons",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "One UI Home 8.0 / 8.5 / 9.0 \u2022 adaptive tiles, live Clock & Calendar, " +
                "native mask and padding preserved",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Active mode: ${config.mode.displayName}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun PreviewCard(config: ThemeConfig) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val fluxState = remember(config.mode) { WallpaperTone.state(context) }
    val palette = remember(config, fluxState) {
        StylePalettes.resolve(
            config,
            fluxDarkForWallpaper = fluxState.fluxDark,
            wallpaperColor = fluxState.primaryColor.takeIf { it != 0 }
        )
    }
    val tileShape = RoundedCornerShape(26.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Preview",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(tileShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(palette.tileColorTop),
                                Color(palette.tileColor)
                            )
                        )
                    )
                    .border(BorderStroke(1.dp, Color(palette.rimColor)), tileShape),
                contentAlignment = Alignment.Center
            ) {
                val glyph = if (config.isDefault) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    Color(palette.glyphColor)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(glyph)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (config.isDefault) {
                        "Native One UI icons (no changes applied)"
                    } else {
                        "${config.mode.displayName} \u2022 ${config.tintHex}"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Opacity ${(config.glassOpacity * 100).toInt()}% \u2022 " +
                        "Second hand ${if (config.secondHand) "on" else "off"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (config.mode == StyleMode.FLUX) {
                    Text(
                        text = "Wallpaper ${if (fluxState.fluxDark) "dark" else "light"} \u2022 " +
                            String.format(Locale.US, "#%06X", palette.tileColor and 0xFFFFFF),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun ModeRow(mode: StyleMode, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    }
    Surface(
        onClick = onClick,
        shape = shape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = mode.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = mode.description,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun TintRow(selectedHex: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TINT_PRESETS.forEach { hex ->
            val selected = selectedHex.equals(ThemeConfig.normalizeTint(hex), ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(ThemeConfig.parseTint(hex)))
                    .border(
                        BorderStroke(
                            if (selected) 3.dp else 1.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            }
                        ),
                        CircleShape
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}

@Composable
private fun Footer(snapshot: StyleRepository.Snapshot) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Style hash",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = snapshot.config.styleHash.take(24) + "\u2026",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Flush token: ${snapshot.flushToken.take(12)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
