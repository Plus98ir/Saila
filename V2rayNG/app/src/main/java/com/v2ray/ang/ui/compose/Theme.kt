package com.v2ray.ang.ui.compose

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import java.util.Locale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.handler.MmkvManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val LightColor = lightColorScheme(
    primary = Color(0xFF000000), // Black
    onPrimary = Color(0xFFFFFFFF), // White
    primaryContainer = Color(0xFFE0E0E0), // Light Gray
    onPrimaryContainer = Color(0xFF000000), // Black
    secondary = Color(0xFFf97910), // Orange
    onSecondary = Color(0xFFFFFFFF), // White
    secondaryContainer = Color(0xFFFFE8D6), // Pale Orange
    onSecondaryContainer = Color(0xFF2B1700), // Dark Brown
    tertiary = Color(0xFF009966), // Green
    onTertiary = Color(0xFFFFFFFF), // White
    tertiaryContainer = Color(0xFFA0F2D0), // Light Green
    onTertiaryContainer = Color(0xFF00201A), // Dark Teal
    error = Color(0xFFBA1A1A), // Red
    errorContainer = Color(0xFFFFDAD6), // Light Red
    onError = Color(0xFFFFFFFF), // White
    onErrorContainer = Color(0xFF410002), // Dark Red
    background = Color(0xFFFFFFFF), // White
    onBackground = Color(0xFF1C1B1F), // Near Black
    surface = Color(0xFFFFFFFF), // White
    onSurface = Color(0xFF1C1B1F), // Near Black
    surfaceVariant = Color(0xFFE7E0EC), // Light Purple Gray
    onSurfaceVariant = Color(0xFF49454F), // Dark Gray
    outline = Color(0xFF79747E), // Medium Gray
    outlineVariant = Color(0xFFCAC4D0), // Light Gray
    inverseSurface = Color(0xFF313033), // Dark Gray
    inverseOnSurface = Color(0xFFF4EFF4), // Very Light Gray
    inversePrimary = Color(0xFFC0C0C0), // Silver Gray
    scrim = Color(0xFF000000), // Black
    surfaceTint = Color(0xFF000000), // Black
    surfaceContainerLowest = Color(0xFFFFFFFF), // White
    surfaceContainerLow = Color(0xFFF7F7F7), // Very Light Gray
    surfaceContainer = Color(0xFFF1F1F1), // Light Gray
    surfaceContainerHigh = Color(0xFFEBEBEB), // Light Gray
    surfaceContainerHighest = Color(0xFFE5E5E5), // Light Gray
)

private val DarkColor = darkColorScheme(
    primary = Color(0xFFC0C0C0), // Silver Gray
    onPrimary = Color(0xFF303030), // Dark Gray
    primaryContainer = Color(0xFF474747), // Gray
    onPrimaryContainer = Color(0xFFE0E0E0), // Light Gray
    secondary = Color(0xFFf97910), // Orange
    onSecondary = Color(0xFF4E2600), // Dark Brown
    secondaryContainer = Color(0xFF6F3800), // Brown
    onSecondaryContainer = Color(0xFFFFE8D6), // Pale Orange
    tertiary = Color(0xFF83D6B5), // Mint Green
    onTertiary = Color(0xFF00382E), // Dark Teal
    tertiaryContainer = Color(0xFF005143), // Teal
    onTertiaryContainer = Color(0xFFA0F2D0), // Light Green
    error = Color(0xFFFFB4AB), // Light Red
    errorContainer = Color(0xFF93000A), // Dark Red
    onError = Color(0xFF690005), // Deep Red
    onErrorContainer = Color(0xFFFFDAD6), // Light Red
    background = Color(0xFF1C1B1F), // Near Black
    onBackground = Color(0xFFE6E1E5), // Light Gray
    surface = Color(0xFF1C1B1F), // Near Black
    onSurface = Color(0xFFE6E1E5), // Light Gray
    surfaceVariant = Color(0xFF49454F), // Dark Gray
    onSurfaceVariant = Color(0xFFCAC4D0), // Light Gray
    outline = Color(0xFF938F99), // Grayish Purple
    outlineVariant = Color(0xFF49454F), // Dark Gray
    inverseSurface = Color(0xFFE6E1E5), // Light Gray
    inverseOnSurface = Color(0xFF1C1B1F), // Near Black
    inversePrimary = Color(0xFF000000), // Black
    scrim = Color(0xFF000000), // Black
    surfaceTint = Color(0xFFC0C0C0), // Silver Gray
    surfaceContainerLowest = Color(0xFF0F0F12), // Near Black
    surfaceContainerLow = Color(0xFF1A191D), // Dark Gray
    surfaceContainer = Color(0xFF1E1D21), // Dark Gray
    surfaceContainerHigh = Color(0xFF282729), // Dark Gray
    surfaceContainerHighest = Color(0xFF333234), // Dark Gray
)

// Semantic Colors
val colorPing = Color(0xFF009966) // Green
val colorPingRed = Color(0xFFFF0099) // Pink Red
val colorConfigType = Color(0xFFf97910) // Orange
val colorFabActive = Color(0xFFf97910) // Orange
val colorFabInactiveLight = Color(0xFF9C9C9C) // Gray
val colorFabInactiveDark = Color(0xFF646464) // Dark Gray
val dividerColorLight = Color(0xFFE0E0E0) // Light Gray
val dividerColorDark = Color(0xFF424242) // Dark Gray

// Toast Colors 85%
val toastNormalBgLight = Color(0xD9353A3E) // Dark Gray
val toastNormalBgDark = Color(0xD94A4F54) // Darker Gray
val toastSuccessBg = Color(0xD9388E3C) // Green
val toastErrorBg = Color(0xD9D50000) // Red
val toastInfoBg = Color(0xD93F51B5) // Indigo Blue
val toastIconCircleBg = Color(0x33FFFFFF) // Semi-transparent White
val toastTextColor = Color.White // White

/** Saila accent colors, the same seven the panel offers, so app and panel match. */
// Vivid dark-look colours, the same as Windows 0.1.9-b1 (Sadeq 2026-12-03: the pastel ones looked
// washed out). Custom = any colour the user picked, stored in PREF_ACCENT_CUSTOM.
enum class SailaAccent(val light: Color, val dark: Color) {
    Red(Color(0xFFDC2626), Color(0xFFEF4444)),
    Pink(Color(0xFFDB2777), Color(0xFFEC4899)),
    Orange(Color(0xFFEA6A0C), Color(0xFFF97316)),
    Yellow(Color(0xFFC49000), Color(0xFFEAB308)),
    Green(Color(0xFF16A34A), Color(0xFF22C55E)),
    Blue(Color(0xFF1E6FE8), Color(0xFF3B82F6)),
    Purple(Color(0xFF7C3AED), Color(0xFFA855F7)),
    Custom(Color.Unspecified, Color.Unspecified);

    fun color(isDark: Boolean) = if (this == Custom) ThemeManager.customAccent.value else if (isDark) dark else light

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: Blue
    }
}

private fun ColorScheme.withAccent(accent: Color, dark: Boolean): ColorScheme {
    val onAccent = if (dark) Color(0xFF101114) else Color.White
    val container = accent.copy(alpha = if (dark) 0.28f else 0.16f).compositeOver(background)
    return copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = container,
        onPrimaryContainer = onBackground,
        secondary = accent,
        onSecondary = onAccent,
        secondaryContainer = container,
        onSecondaryContainer = onBackground,
        surfaceTint = accent,
    )
}

/** Saila looks: glass (follows light/dark), Nexus (navy glass, dark), black and white. */
enum class SailaStyle { Glass, Nexus, Black, White;
    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: Glass
    }
}

val LocalSailaStyle = compositionLocalOf { SailaStyle.Glass }

/** Opaque menu/dialog surfaces in the tone of the current look, tinted with the accent. */
private fun ColorScheme.withStyleSurfaces(style: SailaStyle, dark: Boolean): ColorScheme {
    val base = when (style) {
        SailaStyle.Nexus -> Color(0xFF111A33)
        SailaStyle.Black -> Color(0xFF16171B)
        SailaStyle.White -> Color(0xFFFFFFFF)
        SailaStyle.Glass -> if (dark) Color(0xFF1A2036) else Color(0xFFFFFFFF)
    }
    val tint = when (style) {
        SailaStyle.Glass -> if (dark) 0.26f else 0.08f
        SailaStyle.Nexus -> 0.10f
        else -> if (dark) 0.06f else 0.03f
    }
    fun level(extra: Float) = primary.copy(alpha = tint + extra).compositeOver(base)
    return copy(
        surface = level(0f),
        surfaceContainerLowest = level(0f),
        surfaceContainerLow = level(0.01f),
        surfaceContainer = level(0.02f),
        surfaceContainerHigh = level(0.04f),
        surfaceContainerHighest = level(0.06f),
        surfaceVariant = level(0.08f),
    )
}

object ThemeManager {
    private val _style = MutableStateFlow(
        SailaStyle.from(MmkvManager.decodeSettingsString(AppConfig.PREF_THEME_STYLE))
    )
    val style: StateFlow<SailaStyle> = _style.asStateFlow()

    fun setStyle(style: SailaStyle) {
        MmkvManager.encodeSettings(AppConfig.PREF_THEME_STYLE, style.name)
        _style.value = style
    }

    private val _themeMode = MutableStateFlow(
        MmkvManager.decodeSettingsString(AppConfig.PREF_UI_MODE_NIGHT, "0") ?: "0"
    )
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _dynamicColorEnabled = MutableStateFlow(
        MmkvManager.decodeSettingsBool(AppConfig.PREF_DYNAMIC_COLOR, false)
    )
    val dynamicColorEnabled: StateFlow<Boolean> = _dynamicColorEnabled.asStateFlow()

    private val _accent = MutableStateFlow(
        SailaAccent.from(MmkvManager.decodeSettingsString(AppConfig.PREF_ACCENT_COLOR))
    )
    val accent: StateFlow<SailaAccent> = _accent.asStateFlow()

    private val _customAccent = MutableStateFlow(parseHex(MmkvManager.decodeSettingsString(AppConfig.PREF_ACCENT_CUSTOM)))
    val customAccent: StateFlow<Color> = _customAccent.asStateFlow()

    /** Picks any colour; it becomes the "Custom" accent. */
    fun setCustomAccent(color: Color) {
        val argb = color.toArgb()
        MmkvManager.encodeSettings(AppConfig.PREF_ACCENT_CUSTOM, "#%06X".format(Locale.US, argb and 0xFFFFFF))
        _customAccent.value = color
        setAccent(SailaAccent.Custom)
    }

    fun parseHex(hex: String?): Color =
        hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)
            ?.let { Color(0xFF000000 or it) } ?: Color(0xFFEF4444)

    fun setAccent(accent: SailaAccent) {
        MmkvManager.encodeSettings(AppConfig.PREF_ACCENT_COLOR, accent.name)
        _accent.value = accent
    }

    fun setThemeMode(mode: String) {
        MmkvManager.encodeSettings(AppConfig.PREF_UI_MODE_NIGHT, mode)
        _themeMode.value = mode
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        MmkvManager.encodeSettings(AppConfig.PREF_DYNAMIC_COLOR, enabled)
        _dynamicColorEnabled.value = enabled
    }

    fun refresh() {
        _themeMode.value =
            MmkvManager.decodeSettingsString(AppConfig.PREF_UI_MODE_NIGHT, "0") ?: "0"
        _dynamicColorEnabled.value =
            MmkvManager.decodeSettingsBool(AppConfig.PREF_DYNAMIC_COLOR, false)
        _accent.value = SailaAccent.from(MmkvManager.decodeSettingsString(AppConfig.PREF_ACCENT_COLOR))
        _customAccent.value = parseHex(MmkvManager.decodeSettingsString(AppConfig.PREF_ACCENT_CUSTOM))
        _style.value = SailaStyle.from(MmkvManager.decodeSettingsString(AppConfig.PREF_THEME_STYLE))
    }
}

@Composable
fun resolveDarkTheme(): Boolean {
    val mode by ThemeManager.themeMode.collectAsState()
    val style by ThemeManager.style.collectAsState()
    if (style == SailaStyle.Nexus || style == SailaStyle.Black) return true
    if (style == SailaStyle.White) return false
    return when (mode) {
        "1" -> false
        "2" -> true
        else -> isSystemInDarkTheme()
    }
}

val LocalDarkTheme = compositionLocalOf { false }

@Composable
fun AppTheme(
    darkTheme: Boolean = resolveDarkTheme(),
    content: @Composable () -> Unit
) {
    // Saila always uses its own accent colors (matching the panel), never the wallpaper colors.
    val accent by ThemeManager.accent.collectAsState()
    val customAccent by ThemeManager.customAccent.collectAsState()
    val style by ThemeManager.style.collectAsState()
    val accentColor = if (accent == SailaAccent.Custom) customAccent else accent.color(darkTheme)
    val colorScheme = if (darkTheme) {
        DarkColor.withAccent(accentColor, true)
    } else {
        LightColor.withAccent(accentColor, false)
    }.withStyleSurfaces(style, darkTheme)
    val snackbarController = rememberAppSnackbarController()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? Activity ?: return@SideEffect
            val window = activity.window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalSailaStyle provides style,
        LocalAppSnackbar provides snackbarController
    ) {
        // Screens are transparent and sit on Saila's glass backdrop; menus and dialogs stay opaque.
        MaterialTheme(
            colorScheme = colorScheme.copy(background = Color.Transparent),
            shapes = Shapes(
                extraSmall = RoundedCornerShape(16.dp),
                small = RoundedCornerShape(14.dp),
                medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp),
            )
        ) {
            SailaBackground {
                AppSnackbarBridge(controller = snackbarController)
                content()
                AppSnackbarHost(hostState = snackbarController.hostState)
            }
        }
    }
}
