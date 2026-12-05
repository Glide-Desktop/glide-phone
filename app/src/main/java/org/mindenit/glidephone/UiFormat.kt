package org.mindenit.glidephone

import java.util.Locale

/** Plain-text formatting shared by the screens (kept free of Android for unit tests). */
internal object UiFormat {
    private val units = listOf("Б", "КБ", "МБ", "ГБ", "ТБ")
    private val locale = Locale.forLanguageTag("uk")

    private fun unitFor(bytes: Long): Int {
        var unit = 0
        var value = bytes.toDouble()
        while (value >= 1000 && unit < units.lastIndex) { value /= 1000; unit++ }
        return unit
    }

    private fun number(bytes: Long, unit: Int): String {
        if (unit == 0) return bytes.toString()
        var value = bytes.toDouble()
        repeat(unit) { value /= 1000 }
        return String.format(locale, "%.1f", value)
    }

    /** "3,1 з 4,8 МБ": both numbers in the unit of [total]. */
    fun progress(bytes: Long, total: Long): String {
        val unit = unitFor(total)
        return "${number(bytes.coerceIn(0, total), unit)} з ${number(total, unit)} ${units[unit]}"
    }

    /** Breadcrumbs of a path in the computer's home folder: label to path, home first. */
    fun breadcrumbs(path: String): List<Pair<String, String>> {
        val parts = path.split('/').filter { it.isNotEmpty() }
        return listOf("Домівка" to "") + parts.mapIndexed { i, name -> name to parts.take(i + 1).joinToString("/") }
    }
}
