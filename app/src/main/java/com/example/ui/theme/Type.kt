package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.preferences.AppFontOption

/**
 * Each bundled .ttf is a static Regular (400) face.
 * Registering ONLY FontWeight.Normal ensures Android Compose + Skia applies true bold synthesis
 * (FontSynthesis.All) whenever FontWeight.SemiBold / Bold / ExtraBold is requested.
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal)
)

val RobotoFontFamily = FontFamily(
    Font(R.font.roboto, FontWeight.Normal)
)

val OpenSansFontFamily = FontFamily(
    Font(R.font.open_sans, FontWeight.Normal)
)

val DmSansFontFamily = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal)
)

val LatoFontFamily = FontFamily(
    Font(R.font.lato, FontWeight.Normal)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

fun fontFamilyFor(option: AppFontOption): FontFamily = when (option) {
    AppFontOption.INTER -> InterFontFamily
    AppFontOption.PLUS_JAKARTA -> PlusJakartaFontFamily
    AppFontOption.DM_SANS -> DmSansFontFamily
    AppFontOption.ROBOTO -> RobotoFontFamily
    AppFontOption.OPEN_SANS -> OpenSansFontFamily
    AppFontOption.LATO -> LatoFontFamily
}

/** Crisp bold tabular numeral style that inherits the active brand font with vertical digit alignment */
val TabularNumberStyle = TextStyle(
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.Bold,
    fontSynthesis = FontSynthesis.All,
    letterSpacing = (-0.2).sp
)

fun buildDhanVaultTypography(fontOption: AppFontOption): Typography {
    val family = fontFamilyFor(fontOption)
    return Typography(
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 32.sp,
            lineHeight = 38.sp,
            letterSpacing = (-0.6).sp,
            fontFeatureSettings = "tnum"
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = (-0.3).sp,
            fontFeatureSettings = "tnum"
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            fontFeatureSettings = "tnum"
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.15).sp,
            fontFeatureSettings = "tnum"
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 15.5.sp,
            lineHeight = 21.sp,
            fontFeatureSettings = "tnum"
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSynthesis = FontSynthesis.All,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            fontFeatureSettings = "tnum"
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSynthesis = FontSynthesis.All,
            fontSize = 13.5.sp,
            lineHeight = 19.5.sp,
            fontFeatureSettings = "tnum"
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSynthesis = FontSynthesis.All,
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            fontFeatureSettings = "tnum"
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 13.5.sp,
            lineHeight = 18.sp,
            fontFeatureSettings = "tnum"
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            fontFeatureSettings = "tnum"
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSynthesis = FontSynthesis.All,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontFeatureSettings = "tnum"
        )
    )
}
