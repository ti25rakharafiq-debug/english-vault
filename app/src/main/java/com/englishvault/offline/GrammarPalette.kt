package com.englishvault.offline

import android.graphics.Color

/** Palet warna Grammar: hijau lembut hangat, kontras tinggi untuk mode terang & gelap. */
class GrammarPalette private constructor(val dark: Boolean) {

    private fun pick(light: String, night: String): Int = Color.parseColor(if (dark) night else light)

    val sheetBg: Int = pick("#F3FAF4", "#0E1812")
    val headerStart: Int = pick("#BDEBCB", "#14532D")
    val headerEnd: Int = pick("#E6F7EA", "#0F3D22")
    val headerText: Int = pick("#0B3D20", "#ECFDF3")
    val headerSub: Int = pick("#1F5A38", "#B7E4C7")

    val card: Int = pick("#FFFFFF", "#15241B")
    val cardStroke: Int = pick("#CDE7D4", "#2C4A38")
    val textPrimary: Int = pick("#0F2A1B", "#F2FBF5")
    val textSecondary: Int = pick("#3C5848", "#B9D3C3")

    val accent: Int = pick("#15803D", "#4ADE80")
    val accentText: Int = pick("#166534", "#86EFAC")
    val accentSoft: Int = pick("#DDF5E3", "#1C3A2A")
    val onColor: Int = pick("#FFFFFF", "#052E16")

    val posFill: Int = pick("#E6F7EA", "#133123")
    val posStroke: Int = pick("#8FD5A6", "#2F7A4D")
    val posLabel: Int = pick("#166534", "#86EFAC")

    val negFill: Int = pick("#FDECEC", "#3A1B1D")
    val negStroke: Int = pick("#F2A5A5", "#8A3B40")
    val negLabel: Int = pick("#B42318", "#FCA5A5")

    val askFill: Int = pick("#FFF3D6", "#3A2F13")
    val askStroke: Int = pick("#EFC468", "#8A6C21")
    val askLabel: Int = pick("#8A4B05", "#FCD34D")

    val tipFill: Int = pick("#FFF8E1", "#2B2512")
    val tipStroke: Int = pick("#EBD28A", "#6F5C20")
    val tipLabel: Int = pick("#7A4A00", "#FDE68A")

    fun levelFill(level: String): Int {
        val ch = if (level.isNotEmpty()) level[0] else 'A'
        return when (ch) {
            'A', 'a' -> pick("#D8F3DF", "#14532D")
            'B', 'b' -> pick("#DCEBFF", "#1E3A6E")
            else -> pick("#EBE3FF", "#43287A")
        }
    }

    fun levelText(level: String): Int {
        val ch = if (level.isNotEmpty()) level[0] else 'A'
        return when (ch) {
            'A', 'a' -> pick("#14532D", "#BBF7D0")
            'B', 'b' -> pick("#1D3F8F", "#BFD8FF")
            else -> pick("#4C1D95", "#DDD1FF")
        }
    }

    companion object {
        fun of(dark: Boolean): GrammarPalette = GrammarPalette(dark)
    }
}
