package com.bassouda.etude

import android.content.SharedPreferences
import android.graphics.Color

/** Thèmes (nuit, clair, noir) et couleur principale au choix. */
object Theme {
    var mode = 0
    var accentIdx = 0
    val NAMES = listOf("Bleu", "Violet", "Vert", "Orange", "Rose")
    private val ACC = longArrayOf(0xFF2F80ED, 0xFF7C4DFF, 0xFF1E9E63, 0xFFE67E00, 0xFFE91E63)
    private val ACC2_DARK = longArrayOf(0xFF00D4FF, 0xFFB388FF, 0xFF69F0AE, 0xFFFFB74D, 0xFFFF80AB)
    private val ACC2_LIGHT = longArrayOf(0xFF0277BD, 0xFF5E35B1, 0xFF00796B, 0xFFE65100, 0xFFC2185B)

    fun load(p: SharedPreferences) {
        mode = p.getInt("th_mode", 0).coerceIn(0, 2)
        accentIdx = p.getInt("th_acc", 0).coerceIn(0, 4)
    }

    fun save(p: SharedPreferences) { p.edit().putInt("th_mode", mode).putInt("th_acc", accentIdx).apply() }

    val light: Boolean get() = mode == 1
    fun accentOf(i: Int): Int = ACC[i].toInt()
    val accent: Int get() = ACC[accentIdx].toInt()
    val accent2: Int get() = (if (light) ACC2_LIGHT[accentIdx] else ACC2_DARK[accentIdx]).toInt()

    val bg: Int get() = when (mode) { 1 -> 0xFFF3F6FC.toInt(); 2 -> 0xFF000000.toInt(); else -> 0xFF08122B.toInt() }
    val card: Int get() = when (mode) { 1 -> 0xFFE6ECF8.toInt(); 2 -> 0xFF1A1A20.toInt(); else -> 0xFF12224A.toInt() }
    val card2: Int get() = when (mode) { 1 -> 0xFFFFFFFF.toInt(); 2 -> 0xFF0C0C10.toInt(); else -> 0xFF0C1838.toInt() }
    val text: Int get() = if (light) 0xFF14213D.toInt() else Color.WHITE
    val hint: Int get() = when (mode) { 1 -> 0xFF4A5E85.toInt(); 2 -> 0xFF9AA7C7.toInt(); else -> 0xFF8FB8FF.toInt() }
    val hintEdit: Int get() = if (light) 0xFF7A8AAA.toInt() else 0xFF8899BB.toInt()
    val nav: Int get() = when (mode) { 1 -> 0xFFFFFFFF.toInt(); 2 -> 0xFF050507.toInt(); else -> 0xFF0A1534.toInt() }
    val panelTop: Int get() = when (mode) { 1 -> 0xFFFFFFFF.toInt(); 2 -> 0xFF18181D.toInt(); else -> 0xFF16275A.toInt() }
    val panelBottom: Int get() = when (mode) { 1 -> 0xFFE9EFFB.toInt(); 2 -> 0xFF050507.toInt(); else -> 0xFF0A1330.toInt() }
    val stroke: Int get() = if (light) 0x22000000 else 0x26FFFFFF
    val overlay: Int get() = if (light) 0x14000000 else 0x22FFFFFF
    val graphBg: Int get() = when (mode) { 1 -> 0xFFFFFFFF.toInt(); 2 -> 0xFF000000.toInt(); else -> 0xFF0B1A3F.toInt() }
    val grid: Int get() = if (light) 0x22000000 else 0x33FFFFFF

    /** Couleur de texte lisible sur un fond donné. */
    fun onColor(c: Int): Int {
        val l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
        return if (l > 0.62) 0xFF14213D.toInt() else Color.WHITE
    }

    private fun hex(c: Int): String = String.format("#%06X", c and 0xFFFFFF)

    /** Règles CSS ajoutées aux réponses (résumés, tableaux, bulles) selon le thème et la couleur choisis. */
    fun css(): String {
        val ac = hex(accent)
        val ac2 = hex(accent2)
        if (light) {
            return "body{color:" + hex(text) + "}b{color:#000}h3{color:" + ac + "}h4{color:" + hex(hint) + "}hr{border-top-color:#C9D3E8}" +
                "code{background:#E3EAF8}.t{border-color:#C5D0E8}th{background:" + ac + ";color:#fff;border-bottom-color:" + ac2 + "}" +
                "td{border-top-color:#D5DDEE}tr:nth-child(even) td{background:#F0F4FB}.ot{background:#E3EAF8;color:" + hex(text) + "}" +
                ".me{background:" + ac + ";color:#fff}.n{color:" + ac + "}"
        }
        return "h3{color:" + ac2 + "}th{background:" + ac + ";border-bottom-color:" + ac2 + "}.me{background:" + ac + "}.n{color:" + ac2 + "}"
    }
}
