package io.github.diegomsg.tickstrip.ui.theme

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// High-contrast fallback palettes, used whenever Material You dynamic colour is not
// available (Android 8-11) or when the user enabled high-contrast text on Android 14+.
private val NeonMint = Color(0xFF5FF3D0)
private val Ink = Color(0xFF05070A)
private val SurfaceInk = Color(0xFF0C1116)

private val FallbackDark = darkColorScheme(
    primary = NeonMint,
    onPrimary = Color(0xFF00130E),
    primaryContainer = Color(0xFF00382E),
    onPrimaryContainer = Color(0xFFB5FFEE),
    secondary = Color(0xFFFFD166),
    onSecondary = Color(0xFF241A00),
    tertiary = Color(0xFF9FB8FF),
    background = Ink,
    onBackground = Color(0xFFF4F8FA),
    surface = Ink,
    onSurface = Color(0xFFF4F8FA),
    surfaceVariant = SurfaceInk,
    onSurfaceVariant = Color(0xFFC3CFD6),
    surfaceContainer = SurfaceInk,
    surfaceContainerHigh = Color(0xFF131B22),
    surfaceContainerHighest = Color(0xFF18222A),
    outline = Color(0xFF7C8C96),
    outlineVariant = Color(0xFF2A353D),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0000),
)

private val FallbackLight = lightColorScheme(
    primary = Color(0xFF00695C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB2F5E6),
    onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF8A6A00),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFF3D5BA9),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0A0F12),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0A0F12),
    surfaceVariant = Color(0xFFE4ECF0),
    onSurfaceVariant = Color(0xFF2C363D),
    surfaceContainer = Color(0xFFF1F6F8),
    surfaceContainerHigh = Color(0xFFEAF0F3),
    surfaceContainerHighest = Color(0xFFE2E9ED),
    outline = Color(0xFF4E5A62),
    outlineVariant = Color(0xFFBFCAD1),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
)

private fun isHighContrastRequested(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    // The public constant is not exposed by the SDK, but the global setting is stable
    // since Android 14.
    return Settings.Global.getInt(
        context.contentResolver,
        "high_text_contrast_enabled",
        0,
    ) == 1
}

@Composable
fun TickStripTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val highContrast = remember(context) { isHighContrastRequested(context) }
    val scheme: ColorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !highContrast ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)

        darkTheme -> FallbackDark
        else -> FallbackLight
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = TickStripTypography,
        content = content,
    )
}
