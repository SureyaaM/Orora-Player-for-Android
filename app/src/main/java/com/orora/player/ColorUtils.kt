package com.orora.player

import androidx.compose.ui.graphics.Color

fun hexToColor(hex: String): Color {
    var s = hex.trim().removePrefix("#")
    if (s.length == 3) s = s.map { "$it$it" }.joinToString("")
    if (s.length != 6) return Color(0xFF00E5FF)
    val v = s.toLongOrNull(16) ?: return Color(0xFF00E5FF)
    val r = ((v shr 16) and 0xFF) / 255f
    val g = ((v shr 8) and 0xFF) / 255f
    val b = (v and 0xFF) / 255f
    return Color(r, g, b)
}

fun isHexColor(s: String): Boolean {
    var t = s.trim()
    if (t.startsWith("#")) t = t.drop(1)
    if (t.length != 3 && t.length != 6) return false
    return t.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
}

fun normalizedHex(s: String): String {
    var t = s.trim().uppercase()
    if (t.startsWith("#")) t = t.drop(1)
    if (t.isEmpty()) return ""
    if (t.length == 3) t = t.map { "$it$it" }.joinToString("")
    return "#$t"
}

fun Color.toHex(): String {
    fun c(x: Float) = (Math.min(1f, Math.max(0f, x)) * 255).toInt()
    return "#%02X%02X%02X".format(c(red), c(green), c(blue))
}
