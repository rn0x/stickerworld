package com.stickerworld.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.stickerworld.core.designsystem.R

val ArabicFontFamily =
    FontFamily(
        Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
        Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
        Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold),
    )

val LatinFontFamily =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )

private fun brandStyle(
    fontFamily: FontFamily,
    weight: FontWeight,
    size: Int,
    lineHeight: Int,
): TextStyle =
    TextStyle(
        fontFamily = fontFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
    )

fun brandTypography(fontFamily: FontFamily): Typography =
    Typography(
        displayLarge = brandStyle(fontFamily, FontWeight.Bold, size = 40, lineHeight = 48),
        displayMedium = brandStyle(fontFamily, FontWeight.Bold, size = 34, lineHeight = 42),
        displaySmall = brandStyle(fontFamily, FontWeight.Bold, size = 32, lineHeight = 40),
        headlineLarge = brandStyle(fontFamily, FontWeight.Bold, size = 28, lineHeight = 36),
        headlineMedium = brandStyle(fontFamily, FontWeight.SemiBold, size = 24, lineHeight = 32),
        headlineSmall = brandStyle(fontFamily, FontWeight.SemiBold, size = 22, lineHeight = 30),
        titleLarge = brandStyle(fontFamily, FontWeight.SemiBold, size = 22, lineHeight = 30),
        titleMedium = brandStyle(fontFamily, FontWeight.Medium, size = 18, lineHeight = 26),
        titleSmall = brandStyle(fontFamily, FontWeight.Medium, size = 16, lineHeight = 24),
        bodyLarge = brandStyle(fontFamily, FontWeight.Normal, size = 16, lineHeight = 26),
        bodyMedium = brandStyle(fontFamily, FontWeight.Normal, size = 14, lineHeight = 22),
        bodySmall = brandStyle(fontFamily, FontWeight.Normal, size = 12, lineHeight = 18),
        labelLarge = brandStyle(fontFamily, FontWeight.Medium, size = 14, lineHeight = 20),
        labelMedium = brandStyle(fontFamily, FontWeight.Medium, size = 13, lineHeight = 18),
        labelSmall = brandStyle(fontFamily, FontWeight.Medium, size = 12, lineHeight = 16),
    )
