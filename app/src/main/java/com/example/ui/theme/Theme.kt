package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import com.example.data.preferences.AppFontOption
import com.example.data.preferences.ThemeMode

val DhanVaultShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DhanVaultTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentColor: Color = EmeraldDefault,
    fontOption: AppFontOption = AppFontOption.INTER,
    content: @Composable () -> Unit
) {
    val typography = remember(fontOption) { buildDhanVaultTypography(fontOption) }
    val onAccent = if (accentColor.luminance() > 0.45f) Color(0xFF0A1412) else Color.White

    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> {
            val primaryContainer = lerp(accentColor, Color.White, 0.82f)
            val onPrimaryContainer = lerp(accentColor, Color.Black, 0.55f)
            lightColorScheme(
                primary = accentColor,
                onPrimary = onAccent,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = GoldAccent,
                onSecondary = Color(0xFF1A1102),
                secondaryContainer = Color(0xFFFEF3C7),
                onSecondaryContainer = Color(0xFF78350F),
                tertiary = InfoIndigo,
                onTertiary = Color.White,
                background = LightBg,
                onBackground = LightOnBg,
                surface = LightSurface,
                onSurface = LightOnBg,
                surfaceVariant = LightSurfaceVariant,
                onSurfaceVariant = LightOnSurfaceMuted,
                outline = LightOutline,
                outlineVariant = Color(0xFFE4E8EE),
                error = LossRed,
                onError = Color.White
            )
        }
        ThemeMode.DARK -> {
            val primaryLight = lerp(accentColor, Color.White, 0.12f)
            val primaryContainer = lerp(accentColor, DarkSurface, 0.72f)
            val onPrimaryContainer = lerp(accentColor, Color.White, 0.75f)
            darkColorScheme(
                primary = primaryLight,
                onPrimary = if (primaryLight.luminance() > 0.48f) Color(0xFF061310) else Color.White,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = GoldAccent,
                onSecondary = Color(0xFF1F1402),
                secondaryContainer = Color(0xFF332610),
                onSecondaryContainer = Color(0xFFFDE68A),
                tertiary = InfoIndigo,
                onTertiary = Color.White,
                background = DarkBg,
                onBackground = DarkOnBg,
                surface = DarkSurface,
                onSurface = DarkOnBg,
                surfaceVariant = DarkSurfaceVariant,
                onSurfaceVariant = DarkOnSurfaceMuted,
                outline = DarkOutline,
                outlineVariant = Color(0xFF1F2D3D),
                error = LossRedSoft,
                onError = Color(0xFF280707)
            )
        }
        ThemeMode.AMOLED -> {
            val primaryLight = lerp(accentColor, Color.White, 0.14f)
            val primaryContainer = lerp(accentColor, Color.Black, 0.75f)
            val onPrimaryContainer = lerp(accentColor, Color.White, 0.80f)
            darkColorScheme(
                primary = primaryLight,
                onPrimary = if (primaryLight.luminance() > 0.48f) Color(0xFF050E0B) else Color.White,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = GoldAccent,
                onSecondary = Color(0xFF1A1102),
                secondaryContainer = Color(0xFF261C09),
                onSecondaryContainer = Color(0xFFFDE68A),
                tertiary = InfoIndigo,
                onTertiary = Color.White,
                background = AmoledBg,
                onBackground = DarkOnBg,
                surface = AmoledSurface,
                onSurface = DarkOnBg,
                surfaceVariant = AmoledSurfaceVariant,
                onSurfaceVariant = DarkOnSurfaceMuted,
                outline = AmoledOutline,
                outlineVariant = Color(0xFF171E26),
                error = LossRedSoft,
                onError = Color(0xFF280707)
            )
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = DhanVaultShapes,
        content = content
    )
}
