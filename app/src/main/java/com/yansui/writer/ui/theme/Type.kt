package com.yansui.writer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.yansui.writer.R

val ReadingFontFamily = FontFamily(
    Font(R.font.lxgw_wenkai_regular, weight = FontWeight.Normal),
    Font(R.font.lxgw_wenkai_medium, weight = FontWeight.Medium)
)

val HarmonyOSFontFamily = FontFamily(
    Font(R.font.harmonyos_sans_sc_regular, weight = FontWeight.Normal),
    Font(R.font.harmonyos_sans_sc_bold, weight = FontWeight.Bold)
)

val CodeFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, weight = FontWeight.Normal)
)

val OpenMonoFontFamily = FontFamily(
    Font(R.font.openmono_medium, weight = FontWeight.Medium)
)

val OpenMonoKinkyFontFamily = FontFamily(
    Font(R.font.openmono_kinky_medium, weight = FontWeight.Medium)
)

/**
 * The Material type scale with the reader's chosen family applied to every body role.
 *
 * Titles and labels deliberately stay on the system sans: they are app chrome, not reading text.
 * The body roles are what the settings preview, home screen, settings rows and empty states draw,
 * and all of them used to be pinned to LXGW regardless of the stored preference.
 */
fun typographyFor(readingFamily: FontFamily): Typography = Typography(
    displayLarge = DefaultTypography.displayLarge,
    displayMedium = DefaultTypography.displayMedium,
    displaySmall = DefaultTypography.displaySmall,
    headlineLarge = DefaultTypography.headlineLarge,
    headlineMedium = DefaultTypography.headlineMedium,
    headlineSmall = DefaultTypography.headlineSmall,
    titleLarge = DefaultTypography.titleLarge,
    titleMedium = DefaultTypography.titleMedium,
    titleSmall = DefaultTypography.titleSmall,
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = readingFamily),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = readingFamily),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = readingFamily),
    labelLarge = DefaultTypography.labelLarge,
    labelMedium = DefaultTypography.labelMedium,
    labelSmall = DefaultTypography.labelSmall
)

val DefaultTypography = Typography(
    // Display — hero / landing text (system sans-serif)
    displayLarge = TextStyle(
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp,
        fontWeight = FontWeight.Normal
    ),
    displayMedium = TextStyle(
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    // Headline — section headings (system sans-serif)
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Normal
    ),
    // Title — toolbar, card titles (system sans-serif)
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
        fontWeight = FontWeight.Medium
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
        fontWeight = FontWeight.Medium
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Medium
    ),
    // Body — reading content (HarmonyOS Sans SC by default)
    bodyLarge = TextStyle(
        fontFamily = HarmonyOSFontFamily,
        fontSize = 18.sp,
        lineHeight = 28.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = HarmonyOSFontFamily,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodySmall = TextStyle(
        fontFamily = HarmonyOSFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    // Label — buttons, chips, navigation (system sans-serif)
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.Medium
    )
)
