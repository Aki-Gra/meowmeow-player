package com.example.pocketfolderplayer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// A warm, mostly neutral palette; amber is reserved for playback and selection.
private val LightPlayerColors = lightColorScheme(
    primary = Color(0xFF874508), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDDBD), onPrimaryContainer = Color(0xFF3A1900),
    inversePrimary = Color(0xFFFFB970),
    secondary = Color(0xFF705945), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4E7DA), onSecondaryContainer = Color(0xFF33261B),
    tertiary = Color(0xFF53634A), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD7E8CA), onTertiaryContainer = Color(0xFF1B2917),
    background = Color(0xFFFFFAF5), onBackground = Color(0xFF211A16),
    surfaceTint = Color(0xFF874508), surface = Color(0xFFFFFAF5), onSurface = Color(0xFF211A16),
    surfaceVariant = Color(0xFFF0E3D8), onSurfaceVariant = Color(0xFF53463C),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAF2EA),
    surfaceContainer = Color(0xFFF5EDE5), surfaceContainerHigh = Color(0xFFEFE7DE),
    surfaceContainerHighest = Color(0xFFEAE1D9), surfaceDim = Color(0xFFE5D8CC),
    surfaceBright = Color(0xFFFFFAF5),
    inverseSurface = Color(0xFF382E28), inverseOnSurface = Color(0xFFFBEFE5),
    outline = Color(0xFF827468), outlineVariant = Color(0xFFD5C5B8)
)

private val DarkPlayerColors = darkColorScheme(
    primary = Color(0xFFFFB970), onPrimary = Color(0xFF492500),
    primaryContainer = Color(0xFF613912), onPrimaryContainer = Color(0xFFFFDDBD),
    inversePrimary = Color(0xFF874508),
    secondary = Color(0xFFDCC4AF), onSecondary = Color(0xFF392D22),
    secondaryContainer = Color(0xFF49392D), onSecondaryContainer = Color(0xFFF9DFC8),
    tertiary = Color(0xFFB8CCAC), onTertiary = Color(0xFF233321),
    tertiaryContainer = Color(0xFF3A4B32), onTertiaryContainer = Color(0xFFD7E8CA),
    background = Color(0xFF191411), onBackground = Color(0xFFF2E8DF),
    surfaceTint = Color(0xFFFFB970), surface = Color(0xFF191411), onSurface = Color(0xFFF2E8DF),
    surfaceVariant = Color(0xFF3C3128), onSurfaceVariant = Color(0xFFD6C6B9),
    surfaceContainerLowest = Color(0xFF140F0C), surfaceContainerLow = Color(0xFF211A16),
    surfaceContainer = Color(0xFF281F19), surfaceContainerHigh = Color(0xFF312720),
    surfaceContainerHighest = Color(0xFF3C3128), surfaceDim = Color(0xFF191411),
    surfaceBright = Color(0xFF44372E),
    inverseSurface = Color(0xFFF2E8DF), inverseOnSurface = Color(0xFF382E28),
    outline = Color(0xFFA99A8D), outlineVariant = Color(0xFF55473C)
)

@Composable
internal fun PlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkPlayerColors else LightPlayerColors, content = content)
}
