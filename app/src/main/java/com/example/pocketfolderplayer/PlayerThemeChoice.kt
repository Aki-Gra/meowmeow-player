package com.example.pocketfolderplayer

internal enum class PlayerThemeChoice(val key: String, val title: String) {
    PURPLE("purple", "Purple"),
    PINK("pink", "Pink"),
    FOREST("forest", "Forest"),
    COFFEE("coffee", "Coffee"),
    NAVY("navy", "Navy");

    companion object {
        fun fromKey(value: String?): PlayerThemeChoice = entries.firstOrNull { it.key == value } ?: PURPLE
    }
}
