package com.fytcan.core.assistant

import java.text.Normalizer

/** Chuẩn hóa chữ tiếng Việt để so khớp: chữ thường, bỏ dấu, đ → d, gộp khoảng trắng. */
object Vn {
    private val marks = Regex("\\p{Mn}+")
    private val nonWord = Regex("[^a-z0-9]+")

    fun fold(s: String): String {
        val lower = s.lowercase().replace('đ', 'd').replace('Đ', 'd')
        val noMarks = marks.replace(Normalizer.normalize(lower, Normalizer.Form.NFD), "")
        return nonWord.replace(noMarks, " ").trim()
    }

    fun words(s: String): List<String> = fold(s).split(' ').filter { it.isNotEmpty() }
}
