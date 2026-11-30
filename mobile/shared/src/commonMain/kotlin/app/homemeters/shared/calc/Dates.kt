package app.homemeters.shared.calc

import kotlin.math.abs
import kotlin.math.roundToLong

/** UTC day arithmetic, ported 1:1 from the web app (DAY = 864e5, pd/ym/dim/nowK). */
object Dates {
    const val DAY_MS: Long = 86_400_000L

    /** "2026-11-30" -> epoch ms of that UTC day (JS `pd`). */
    fun parseUtc(date: String): Long {
        val (y, m, d) = date.split('-').map { it.toInt() }
        return utc(y, m, d)
    }

    fun utc(year: Int, month1: Int, day: Int): Long {
        var y = year.toLong()
        val m = month1.toLong()
        if (m <= 2) y -= 1
        val era = Math.floorDiv(y, 400)
        val yoe = y - era * 400
        val mp = Math.floorMod(m + 9, 12).toLong()
        val doy = (153 * mp + 2) / 5
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val days = era * 146097 + doe + day - 1 - 719468
        return days * DAY_MS
    }

    /** Local calendar date as "YYYY-MM-DD" (JS `today()`). */
    fun today(): String = todayLocalIso()

    /** UTC year*12 + month (0-based) for an epoch-ms instant (JS `ym`). */
    fun ym(t: Long): Int {
        val days = Math.floorDiv(t, DAY_MS) + 719468
        val era = Math.floorDiv(days, 146097)
        val doe = days - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        val year = if (m <= 2) y + 1 else y
        return (year.toInt() * 12 + (m.toInt() - 1))
    }

    /** Days in the month of a ym key (JS `dim`). */
    fun dim(k: Int): Int {
        val year = Math.floorDiv(k, 12)
        val month = Math.floorMod(k, 12) + 1
        val leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            else -> if (leap) 29 else 28
        }
    }

    fun nowK(): Int = ym(System.currentTimeMillis())

    fun isoDateOf(t: Long): String {
        val k = ym(t)
        val year = Math.floorDiv(k, 12)
        val month = Math.floorMod(k, 12) + 1
        val day = ((Math.floorDiv(t, DAY_MS) + 719468) - dayNumberOfMonthStart(k)) + 1
        return "%04d-%02d-%02d".format(year, month, day)
    }

    private fun dayNumberOfMonthStart(k: Int): Long {
        val t = utc(Math.floorDiv(k, 12), Math.floorMod(k, 12) + 1, 1)
        return Math.floorDiv(t, DAY_MS) + 719468
    }

    fun ymToDate(k: Int, day: Int = 1): String {
        val year = Math.floorDiv(k, 12)
        val month = Math.floorMod(k, 12) + 1
        return "%04d-%02d-%02d".format(year, month, day)
    }
}

val MON = listOf("Янв", "Фев", "Мар", "Апр", "Май", "Июн", "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек")
val MONF = listOf(
    "январь", "февраль", "март", "апрель", "май", "июнь",
    "июль", "август", "сентябрь", "октябрь", "ноябрь", "декабрь",
)

/** "Янв 26" (JS `ymLabel`). */
fun ymLabel(k: Int): String = MON[k % 12] + " " + String.format("%02d", Math.floorDiv(k, 12) % 100)

/** Labels for chart axes: full label on the first and on January (JS `shortLabels`). */
fun shortLabels(keys: List<Int>): List<String> =
    keys.mapIndexed { i, k -> MON[k % 12] + (if (i == 0 || k % 12 == 0) " " + String.format("%02d", Math.floorDiv(k, 12) % 100) else "") }

/** Russian plural forms (JS `plural`): plural(5, "день", "дня", "дней") = "дней". */
fun plural(n: Int, a: String, b: String, c: String): String {
    val n2 = abs(n) % 100
    val m = n2 % 10
    return if (n2 > 10 && n2 < 20) c else if (m == 1) a else if (m in 2..4) b else c
}

fun daysG(n: Int): String = plural(n, "день", "дня", "дней")

/** Round-trip formatting used when comparing with JS fixtures. */
fun Double.round6(): Double {
    val r = (this * 1e6).roundToLong() / 1e6
    return if (r == 0.0) 0.0 else r
}

/** Local calendar date as "YYYY-MM-DD" — platform actual (JS `today()`). */
expect fun todayLocalIso(): String
