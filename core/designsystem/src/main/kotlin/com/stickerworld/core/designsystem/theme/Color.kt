package com.stickerworld.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val BrandPurple = Color(0xFF6C4DF6)
val BrandPurpleLight = Color(0xFF9B85FF)
val BrandTeal = Color(0xFF00B8AD)
val BrandTealLight = Color(0xFF3EE0D4)
val BrandAmber = Color(0xFFFFB020)
val BrandAmberLight = Color(0xFFFFC55C)

val GradientStart = Color(0xFF6C4DF6)
val GradientEnd = Color(0xFF00D4C8)

val LightBackground = Color(0xFFFBFAFF)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF0EDFF)
val LightOnBackground = Color(0xFF14121F)

val DarkBackground = Color(0xFF0B0B12)
val DarkSurface = Color(0xFF15151F)
val DarkSurfaceVariant = Color(0xFF1F1F2E)
val DarkOnBackground = Color(0xFFF5F3FF)

val ErrorLight = Color(0xFFD92D20)
val ErrorDark = Color(0xFFFF5A5F)

internal val LightColorScheme =
    lightColorScheme(
        primary = BrandPurple,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE8E2FF),
        onPrimaryContainer = Color(0xFF211050),
        inversePrimary = BrandPurpleLight,
        secondary = BrandTeal,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFC9F5F1),
        onSecondaryContainer = Color(0xFF00201D),
        tertiary = BrandAmber,
        onTertiary = Color(0xFF3A2500),
        tertiaryContainer = Color(0xFFFFE7BF),
        onTertiaryContainer = Color(0xFF2B1A00),
        background = LightBackground,
        onBackground = LightOnBackground,
        surface = LightSurface,
        onSurface = LightOnBackground,
        surfaceVariant = LightSurfaceVariant,
        onSurfaceVariant = Color(0xFF5A5570),
        inverseSurface = Color(0xFF2F2C3D),
        inverseOnSurface = Color(0xFFF3F0FF),
        error = ErrorLight,
        onError = Color.White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF410002),
        outline = Color(0xFF8B86A3),
        outlineVariant = Color(0xFFD9D4EE),
        scrim = Color.Black,
    )

internal val DarkColorScheme =
    darkColorScheme(
        primary = BrandPurpleLight,
        onPrimary = Color(0xFF2A1663),
        primaryContainer = Color(0xFF43318C),
        onPrimaryContainer = Color(0xFFE8E2FF),
        inversePrimary = BrandPurple,
        secondary = BrandTealLight,
        onSecondary = Color(0xFF003733),
        secondaryContainer = Color(0xFF00504A),
        onSecondaryContainer = Color(0xFFC9F5F1),
        tertiary = BrandAmberLight,
        onTertiary = Color(0xFF3F2B00),
        tertiaryContainer = Color(0xFF5A4000),
        onTertiaryContainer = Color(0xFFFFE7BF),
        background = DarkBackground,
        onBackground = DarkOnBackground,
        surface = DarkSurface,
        onSurface = DarkOnBackground,
        surfaceVariant = DarkSurfaceVariant,
        onSurfaceVariant = Color(0xFFC9C3E0),
        inverseSurface = Color(0xFFE6E1F5),
        inverseOnSurface = Color(0xFF1C1A27),
        error = ErrorDark,
        onError = Color(0xFF410002),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF8F89A8),
        outlineVariant = Color(0xFF3A3648),
        scrim = Color.Black,
    )
