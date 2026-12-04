package app.homemeters.shared.calc

import app.homemeters.shared.model.AbschlagEntry
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.TariffEntry

/*
 * Dated tariffs (docs/data-model.md). Same rules as entryOn/applyTariff in public/index.html.
 * An entry applies from its date until the next one; the first one also applies before its date.
 */
const val HISTORY_START = "2000-01-01"

private fun <T> entryOn(list: List<T>, t: Long, date: (T) -> String): T? {
    val sorted = list.sortedBy { Dates.parseUtc(date(it)) }
    return sorted.lastOrNull { Dates.parseUtc(date(it)) <= t } ?: sorted.firstOrNull()
}

fun Meter.tariffOn(t: Long): TariffEntry = entryOn(tariffs, t) { it.d } ?: TariffEntry("", price, base)

fun Meter.absOn(t: Long): Double = entryOn(abschlags, t) { it.d }?.eur ?: abs

private fun <T> setDated(
    list: List<T>,
    date: (T) -> String,
    make: (String) -> T,
    previous: T,
    had: Boolean,
    since: String,
    fix: Boolean,
    now: Long,
): List<T> {
    if (fix) {
        val current = entryOn(list, now, date) ?: return list
        return list.map { if (it == current) make(date(current)) else it }
    }
    if (list.isEmpty() && !had) return list
    val start = list.ifEmpty { listOf(previous) }
    return (start.filter { date(it) != since } + make(since)).sortedBy { Dates.parseUtc(date(it)) }
}

/** Keeps price, base and abs equal to the values in force today. */
private fun Meter.synced(now: Long): Meter {
    val t = entryOn(tariffs, now) { it.d }
    val a = entryOn(abschlags, now) { it.d }
    return copy(price = t?.price ?: price, base = t?.base ?: base, abs = a?.eur ?: abs)
}

/**
 * Saves a tariff form. [since] is the date the new values apply from; [fix] corrects the current
 * values (and with them the past) instead of starting a new period.
 */
fun Meter.withTariff(
    price: Double,
    base: Double,
    abs: Double,
    since: String,
    fix: Boolean,
    today: String = Dates.today(),
): Meter {
    val now = Dates.parseUtc(today)
    val current = tariffOn(now)
    val currentAbs = absOn(now)
    var out = this
    if (price != current.price || base != current.base) {
        val list = setDated(
            tariffs, { it.d }, { TariffEntry(it, price, base) },
            TariffEntry(HISTORY_START, current.price, current.base),
            current.price != 0.0 || current.base != 0.0, since, fix, now,
        )
        out = if (list.isEmpty()) out.copy(price = price, base = base) else out.copy(tariffs = list)
    }
    if (abs != currentAbs) {
        val list = setDated(
            abschlags, { it.d }, { AbschlagEntry(it, abs) },
            AbschlagEntry(HISTORY_START, currentAbs), currentAbs != 0.0, since, fix, now,
        )
        out = if (list.isEmpty()) out.copy(abs = abs) else out.copy(abschlags = list)
    }
    return out.synced(now)
}

fun Meter.withoutTariff(date: String, today: String = Dates.today()): Meter =
    copy(tariffs = tariffs.filter { it.d != date }).synced(Dates.parseUtc(today))

fun Meter.withoutAbschlag(date: String, today: String = Dates.today()): Meter =
    copy(abschlags = abschlags.filter { it.d != date }).synced(Dates.parseUtc(today))
