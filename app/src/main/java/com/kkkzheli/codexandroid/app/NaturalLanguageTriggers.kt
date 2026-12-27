// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.app

/** Natural-language shortcuts for the two built-in built-in MCPs (no slash needed). */
sealed interface NaturalTrigger {
    data class KzldiveStart(val instruction: String) : NaturalTrigger
    data object KzldiveStop : NaturalTrigger
    data class PhoneUse(val instruction: String) : NaturalTrigger
}

object NaturalLanguageTriggers {
    private val kzldiveStop = Regex(
        "(停止|关闭|退出|结束|停用).{0,10}(kzldive|实时监听|实时模式|实时操控|实时语音|语音操控)" +
            "|kzldive.{0,8}(停止|关闭|退出|结束|停用)" +
            "|(stop|turn\\s+off|disable|end).{0,14}(kzldive|live\\s+listen\\w*|realtime\\s+listen\\w*|live\\s+mode)" +
            "|kzldive.{0,8}(stop|turn\\s+off|disable|end)",
        RegexOption.IGNORE_CASE,
    )
    private val kzldiveStart = Regex(
        "kzldive" +
            "|(开启|启动|打开|开始|进入|启用).{0,8}(实时监听|实时模式|实时操控|实时语音|语音操控|实时控制)" +
            "|(start|enable|open|enter|turn\\s+on).{0,16}(live\\s+listen\\w*|realtime\\s+listen\\w*|live\\s+mode|real-?time\\s+listen\\w*)",
        RegexOption.IGNORE_CASE,
    )
    private val phoneUse = Regex(
        "kzlphoneuse" +
            "|(操作|操控|控制).{0,4}(我的)?(手机|本机|安卓手机)" +
            "|用(我的)?手机.{0,8}(操作|操控|点击|点开|打开|滑动|输入|控制)" +
            "|(帮我|请).{0,4}(点击|点开|滑动|输入).{0,12}(屏幕|界面|手机)" +
            "|(operate|control|use).{0,14}(my\\s+phone|this\\s+phone|the\\s+phone|phone\\s+use)" +
            "|phone\\s*use",
        RegexOption.IGNORE_CASE,
    )

    fun parse(input: String): NaturalTrigger? {
        val text = input.trim()
        if (text.isEmpty() || text.startsWith("/")) return null
        if (kzldiveStop.containsMatchIn(text)) return NaturalTrigger.KzldiveStop
        if (kzldiveStart.containsMatchIn(text)) return NaturalTrigger.KzldiveStart(text)
        if (phoneUse.containsMatchIn(text)) return NaturalTrigger.PhoneUse(text)
        return null
    }
}
