package com.example.pocketfolderplayer

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerThemeChoiceTest {
    @Test fun freshInstallAndUnknownValuesUsePurple() {
        assertEquals(PlayerThemeChoice.PURPLE, PlayerThemeChoice.fromKey(null))
        assertEquals(PlayerThemeChoice.PURPLE, PlayerThemeChoice.fromKey("unknown"))
    }

    @Test fun allFiveThemesRoundTripThroughPreferenceKeys() {
        assertEquals(setOf("purple", "pink", "forest", "coffee", "navy"),
            PlayerThemeChoice.entries.map { it.key }.toSet())
        PlayerThemeChoice.entries.forEach { assertEquals(it, PlayerThemeChoice.fromKey(it.key)) }
    }
}
