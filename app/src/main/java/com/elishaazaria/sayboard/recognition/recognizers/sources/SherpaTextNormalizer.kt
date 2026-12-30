package com.elishaazaria.sayboard.recognition.recognizers.sources

import java.util.Locale

object SherpaTextNormalizer {
    private val cjk = "\\u4e00-\\u9fff\\u3400-\\u4dbf"
    private val cjkPunct = "，。？！、：；（）《》【】“”‘’—…"

    // Remove spaces between two CJK characters
    private val spaceBetweenCjk = Regex("(?<=[$cjk])\\s+(?=[$cjk])")
    // Remove spaces before or after CJK punctuation
    private val spaceBeforeCjkPunct = Regex("\\s+(?=[$cjkPunct])")
    private val spaceAfterCjkPunct = Regex("(?<=[$cjkPunct])\\s+")
    // Collapse repeated spaces left between English tokens
    private val multiSpace = Regex(" {2,}")
    // Also remove space before ASCII comma/period/question/exclamation when preceded by CJK
    private val cjkSpaceAsciiPunct = Regex("(?<=[$cjk])\\s+(?=[,.?!:;])")

    fun normalize(raw: String, locale: Locale?): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val isZh = locale?.language == "zh" || locale?.language == "ja"
        if (!isZh) {
            return trimmed.replace(multiSpace, " ")
        }
        return trimmed
            .replace(spaceBetweenCjk, "")
            .replace(spaceBeforeCjkPunct, "")
            .replace(spaceAfterCjkPunct, "")
            .replace(cjkSpaceAsciiPunct, "")
            .replace(multiSpace, " ")
            .trim()
    }
}
