// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

import java.util.Locale

/** Chooses UI copy in the device language: Simplified Chinese, Traditional Chinese, or English. */
object L10n {
    enum class Lang { ZH_CN, ZH_TW, EN }

    fun current(): Lang {
        val locale = Locale.getDefault()
        if (locale.language == "zh") {
            val script = locale.script
            val country = locale.country
            return if (script.contains("Hant") || country == "TW" || country == "HK" || country == "MO") Lang.ZH_TW else Lang.ZH_CN
        }
        return Lang.EN
    }

    fun pick(lang: Lang, zh: String, tw: String, en: String): String = when (lang) {
        Lang.ZH_CN -> zh
        Lang.ZH_TW -> tw
        Lang.EN -> en
    }

    fun t(zh: String, tw: String, en: String): String = pick(current(), zh, tw, en)

    fun format(lang: Lang, zh: String, tw: String, en: String, vararg args: Any): String =
        String.format(localeFor(lang), pick(lang, zh, tw, en), *args)

    fun format(zh: String, tw: String, en: String, vararg args: Any): String =
        format(current(), zh, tw, en, *args)

    fun localeFor(lang: Lang): Locale = when (lang) {
        Lang.ZH_CN -> Locale.SIMPLIFIED_CHINESE
        Lang.ZH_TW -> Locale.TRADITIONAL_CHINESE
        Lang.EN -> Locale.ENGLISH
    }
}
