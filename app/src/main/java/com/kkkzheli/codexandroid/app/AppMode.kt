// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

enum class AppMode(val stored: String) {
    CHATGPT("chatgpt"),
    CODEX("codex"),
    ;

    companion object {
        fun fromStored(value: String?): AppMode =
            entries.firstOrNull { it.stored == value } ?: CODEX
    }
}

enum class ChatGptTab { CHAT, WORK }
