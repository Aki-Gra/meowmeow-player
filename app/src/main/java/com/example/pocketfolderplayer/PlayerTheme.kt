package com.example.pocketfolderplayer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private data class Accent(val lightInk: Color, val darkTint: Color)

private fun PlayerThemeChoice.accent(): Accent = when (this) {
    PlayerThemeChoice.PURPLE -> Accent(Color(0xFF6246A3), Color(0xFFD5C1FF))
    PlayerThemeChoice.PINK -> Accent(Color(0xFF99446A), Color(0xFFFFB8D5))
    PlayerThemeChoice.FOREST -> Accent(Color(0xFF286446), Color(0xFF9DE2B9))
    PlayerThemeChoice.COFFEE -> Accent(Color(0xFF805135), Color(0xFFEFC4A4))
    PlayerThemeChoice.NAVY -> Accent(Color(0xFF315481), Color(0xFFABCBFB))
}

internal fun PlayerThemeChoice.swatch(dark: Boolean): Color =
    accent().let { if (dark) it.darkTint else it.lightInk }

private fun lightScheme(accent: Accent) = with(accent) {
    fun wash(amount: Float) = lerp(Color.White, darkTint, amount)
    lightColorScheme(
        primary = lightInk, onPrimary = Color.White,
        primaryContainer = wash(.62f), onPrimaryContainer = Color(0xFF201A28),
        inversePrimary = darkTint,
        secondary = lightInk, onSecondary = Color.White,
        secondaryContainer = wash(.41f), onSecondaryContainer = Color(0xFF211C28),
        tertiary = lightInk, onTertiary = Color.White,
        tertiaryContainer = wash(.48f), onTertiaryContainer = Color(0xFF201A28),
        background = wash(.12f), onBackground = Color(0xFF211E26),
        surface = wash(.12f), onSurface = Color(0xFF211E26), surfaceTint = lightInk,
        surfaceVariant = wash(.44f), onSurfaceVariant = Color(0xFF554D5D),
        surfaceContainerLowest = Color.White, surfaceContainerLow = wash(.19f),
        surfaceContainer = wash(.29f), surfaceContainerHigh = wash(.39f),
        surfaceContainerHighest = wash(.48f), surfaceDim = wash(.55f), surfaceBright = wash(.10f),
        inverseSurface = Color(0xFF332D3C), inverseOnSurface = Color(0xFFF7F0FC),
        outline = Color(0xFF766E7D), outlineVariant = Color(0xFFCFC5D5)
    )
}

private fun darkScheme(accent: Accent) = with(accent) {
    fun shade(amount: Float) = lerp(Color(0xFF121017), lightInk, amount)
    darkColorScheme(
        primary = darkTint, onPrimary = Color(0xFF221A30),
        primaryContainer = shade(.70f), onPrimaryContainer = Color(0xFFFFF6FF),
        inversePrimary = lightInk,
        secondary = darkTint, onSecondary = Color(0xFF221A30),
        secondaryContainer = shade(.44f), onSecondaryContainer = Color(0xFFF6F0FC),
        tertiary = darkTint, onTertiary = Color(0xFF221A30),
        tertiaryContainer = shade(.55f), onTertiaryContainer = Color(0xFFF6F0FC),
        background = shade(.08f), onBackground = Color(0xFFF1ECF6),
        surface = shade(.08f), onSurface = Color(0xFFF1ECF6), surfaceTint = darkTint,
        surfaceVariant = shade(.40f), onSurfaceVariant = Color(0xFFD0C8DA),
        surfaceContainerLowest = Color(0xFF100E14), surfaceContainerLow = shade(.14f),
        surfaceContainer = shade(.23f), surfaceContainerHigh = shade(.30f),
        surfaceContainerHighest = shade(.40f), surfaceDim = shade(.04f), surfaceBright = shade(.47f),
        inverseSurface = Color(0xFFF1ECF6), inverseOnSurface = Color(0xFF332D3C),
        outline = Color(0xFFAA9EB5), outlineVariant = Color(0xFF5A5064)
    )
}

@Composable
internal fun PlayerTheme(choice: PlayerThemeChoice, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = remember(choice, dark) {
        if (dark) darkScheme(choice.accent()) else lightScheme(choice.accent())
    }
    MaterialTheme(colorScheme = colors, content = content)
}
