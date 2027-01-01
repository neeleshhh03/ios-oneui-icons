package com.iosoneui.icons.ui

import android.app.Activity
import android.content.ContentValues
import android.content.ContextWrapper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.iosoneui.icons.config.ProviderContract
import com.iosoneui.icons.config.StyleMode
import com.iosoneui.icons.config.StylePalettes
import com.iosoneui.icons.config.ThemeConfig
import com.iosoneui.icons.core.StyleRepository
import com.iosoneui.icons.core.WallpaperTone
import com.iosoneui.icons.ui.components.CustomHexDialog
import com.iosoneui.icons.ui.components.CustomizeSheet
import com.iosoneui.icons.ui.components.HomePreview
import com.iosoneui.icons.ui.components.ModeFamily
import com.iosoneui.icons.ui.components.Polarity
import com.iosoneui.icons.ui.components.WallpaperBackdrop
import com.iosoneui.icons.ui.components.colorToHex
import com.iosoneui.icons.ui.components.initialPolarity
import com.iosoneui.icons.ui.components.resolveMode
import com.iosoneui.icons.ui.components.toModeFamily
import com.iosoneui.icons.ui.components.tintFromHueFraction
import com.iosoneui.icons.ui.theme.IosOneUiIconsTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = StyleRepository(this)
        repository.ensureInitialized()
        setContent {
            IosOneUiIconsTheme {
                CustomizeScreen(repository)
            }
        }
    }
}

@Composable
private fun CustomizeScreen(repository: StyleRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val wallpaperState = remember { WallpaperTone.state(context) }

    var snapshot by remember { mutableStateOf(repository.snapshot()) }
    var draftConfig by remember { mutableStateOf(snapshot.config) }
    var polarity by remember { mutableStateOf(initialPolarity(snapshot.config.mode)) }
    var previewDark by remember { mutableStateOf(wallpaperState.isDark) }
    var showHexDialog by remember { mutableStateOf(false) }

    val palette = remember(draftConfig, wallpaperState) {
        StylePalettes.resolve(draftConfig, wallpaper = wallpaperState)
    }
    val family = draftConfig.mode.toModeFamily()

    fun commitConfig(updated: ThemeConfig, message: String? = null) {
        val normalized = updated.normalized()
        val values = ContentValues().apply {
            put(ProviderContract.COL_MODE, normalized.mode.id)
            put(ProviderContract.COL_TINT_HEX, normalized.tintHex)
            put(
                ProviderContract.COL_GLASS_OPACITY,
                ThemeConfig.formatOpacity(normalized.glassOpacity)
            )
            put(ProviderContract.COL_SECOND_HAND, normalized.secondHand.toString())
        }
        try {
            context.contentResolver.update(ProviderContract.CONFIG_URI, values, null, null)
        } catch (_: Throwable) {
            repository.save(normalized)
        }
        val snap = repository.snapshot()
        snapshot = snap
        draftConfig = snap.config
        if (message != null) {
            scope.launch { snackbarHostState.showSnackbar(message) }
        }
    }

    // Auto polarity for Clear / Tinted follows wallpaper luminance.
    LaunchedEffect(polarity, family, wallpaperState.isDark) {
        if (polarity == Polarity.AUTO &&
            (family == ModeFamily.CLEAR || family == ModeFamily.TINTED)
        ) {
            val desired = family.resolveMode(Polarity.AUTO, wallpaperState.isDark)
            if (draftConfig.mode != desired) {
                val updated = draftConfig.copy(mode = desired)
                draftConfig = updated
                commitConfig(updated)
            }
        }
    }

    // Keep the status / navigation icon contrast in sync with the preview.
    val view = LocalView.current
    SideEffect {
        try {
            val activity = generateSequence(view.context as android.content.Context) { ctx ->
                (ctx as? ContextWrapper)?.baseContext
            }.filterIsInstance<Activity>().firstOrNull()
            val window = activity?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !previewDark
            controller.isAppearanceLightNavigationBars = !previewDark
        } catch (_: Throwable) {
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperBackdrop(
            state = wallpaperState,
            darkScrim = previewDark,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            HomePreview(
                config = draftConfig,
                palette = palette,
                state = wallpaperState,
                mode = draftConfig.mode,
                previewDark = previewDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.47f)
            )
            CustomizeSheet(
                config = draftConfig,
                draftConfig = draftConfig,
                palette = palette,
                state = wallpaperState,
                family = family,
                polarity = polarity,
                dark = previewDark,
                onFamilyClick = { item ->
                    val newPolarity = when (item) {
                        ModeFamily.DEFAULT -> Polarity.AUTO
                        ModeFamily.DARK -> Polarity.DARK
                        ModeFamily.FLUX -> Polarity.AUTO
                        ModeFamily.CLEAR, ModeFamily.TINTED -> polarity
                    }
                    polarity = newPolarity
                    val newMode = item.resolveMode(newPolarity, wallpaperState.isDark)
                    val updated = draftConfig.copy(mode = newMode)
                    draftConfig = updated
                    commitConfig(updated)
                },
                onPolarityClick = { option ->
                    when (family) {
                        ModeFamily.CLEAR, ModeFamily.TINTED -> {
                            polarity = option
                            val newMode = family.resolveMode(option, wallpaperState.isDark)
                            val updated = draftConfig.copy(mode = newMode)
                            draftConfig = updated
                            commitConfig(updated)
                        }
                        ModeFamily.FLUX -> {
                            polarity = Polarity.AUTO
                            if (draftConfig.mode != StyleMode.FLUX) {
                                val updated = draftConfig.copy(mode = StyleMode.FLUX)
                                draftConfig = updated
                                commitConfig(updated)
                            }
                        }
                        else -> Unit
                    }
                },
                onHueChange = { fraction ->
                    val hex = colorToHex(tintFromHueFraction(fraction))
                    draftConfig = draftConfig.copy(tintHex = hex)
                },
                onHueCommit = { commitConfig(draftConfig) },
                onOpacityChange = { fraction ->
                    val opacity = (
                        ThemeConfig.MIN_OPACITY +
                            fraction * (ThemeConfig.MAX_OPACITY - ThemeConfig.MIN_OPACITY)
                        ).coerceIn(ThemeConfig.MIN_OPACITY, ThemeConfig.MAX_OPACITY)
                    draftConfig = draftConfig.copy(glassOpacity = opacity)
                },
                onOpacityCommit = { commitConfig(draftConfig) },
                onAutoMatch = {
                    val hex = colorToHex(wallpaperState.accentColor)
                    val updated = draftConfig.copy(tintHex = hex)
                    draftConfig = updated
                    commitConfig(updated, "Matched wallpaper accent $hex")
                },
                onResetFlush = {
                    val defaults = ThemeConfig()
                    commitConfig(defaults)
                    try {
                        context.contentResolver.call(
                            ProviderContract.CONFIG_URI,
                            ProviderContract.METHOD_FLUSH_CACHES,
                            null,
                            null
                        )
                    } catch (_: Throwable) {
                        try {
                            repository.requestFlush()
                        } catch (_: Throwable) {
                        }
                    }
                    val snap = repository.snapshot()
                    snapshot = snap
                    draftConfig = snap.config
                    polarity = Polarity.AUTO
                    scope.launch {
                        snackbarHostState.showSnackbar("Reset to Default and flushed launcher cache")
                    }
                },
                onSecondHandToggle = {
                    val updated = draftConfig.copy(secondHand = !draftConfig.secondHand)
                    draftConfig = updated
                    commitConfig(updated)
                },
                onBrightnessToggle = { previewDark = !previewDark },
                onCustomHexClick = { showHexDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.53f)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(20.dp),
                containerColor = Color(0xE61B1E23),
                contentColor = Color.White
            )
        }

        if (showHexDialog) {
            CustomHexDialog(
                initialHex = draftConfig.tintHex,
                accentHex = colorToHex(wallpaperState.accentColor),
                dark = previewDark,
                onDismiss = { showHexDialog = false },
                onApply = { hex ->
                    showHexDialog = false
                    val normalized = ThemeConfig.normalizeTint(hex)
                    val updated = draftConfig.copy(tintHex = normalized)
                    draftConfig = updated
                    commitConfig(updated, "Tint set to $normalized")
                }
            )
        }
    }
}
