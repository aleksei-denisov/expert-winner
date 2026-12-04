package app.homemeters.shared.calc

import app.homemeters.shared.model.Delivery
import app.homemeters.shared.model.HeatingSource
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Reading
import app.homemeters.shared.model.StockCheck
import app.homemeters.shared.model.UnitStatement

/*
 * Calculations for the heating engines in docs/heating-plan.md, section 5.
 * The meter engine reuses meterCalc; the others are below. Numbers are pinned by HeatingCalcTest.
 */

/** Energy in kWh for a usage amount in the source's unit (gas: m³ × kWh per m³). */
fun energyKwh(usage: Double, kwhPerUnit: Double): Double = usage * kwhPerUnit

/** The meter engine's view of a source: same model and rules as the power and water meters. */
fun HeatingSource.asMeter(): Meter = Meter(
    name = name,
    unit = unit,
    price = price,
    priceUnit = priceUnit,
    base = base,
    norm = norm,
    abs = abs,
    nk = nk,
    readings = readings,
    tariffs = tariffs,
    abschlags = abschlags,
)

private fun days(from: String, to: String): Double =
    (Dates.parseUtc(to) - Dates.parseUtc(from)).toDouble() / Dates.DAY_MS

// ---------- heat pump: seasonal efficiency ----------

data class JazResult(val jaz: Double?, val heatKwh: Double?, val elecKwh: Double?)

/**
 * JAZ = heat delivered / electricity used, between the first and the last date where both
 * the electricity and the heat meter have a reading.
 */
fun jaz(elec: List<Reading>, heat: List<Reading>): JazResult {
    val e = elec.associate { it.date to it.value }
    val h = heat.associate { it.date to it.value }
    val common = e.keys.filter { it in h }.sorted()
    if (common.size < 2) return JazResult(null, null, null)
    val first = common.first()
    val last = common.last()
    val elecKwh = e.getValue(last) - e.getValue(first)
    val heatKwh = h.getValue(last) - h.getValue(first)
    if (elecKwh <= 0 || heatKwh < 0) return JazResult(null, heatKwh, elecKwh)
    return JazResult(heatKwh / elecKwh, heatKwh, elecKwh)
}

// ---------- pellets: delivery engine ----------

data class DeliveryPeriod(val from: String, val to: String, val kg: Double, val eur: Double, val days: Double)

data class DeliveryCalc(
    val periods: List<DeliveryPeriod>,
    /** Average price over all deliveries, € per kg. */
    val eurPerKg: Double?,
    val usedKg: Double?,
    val days: Double?,
    val dailyKg: Double?,
    val cost: Double?,
    /** Kg left at the last stock check, if there is one. */
    val remainingKg: Double?,
    val daysLeft: Double?,
    /** True when stock checks, not deliveries, decide the consumption. */
    val usesChecks: Boolean,
)

/**
 * Without stock checks: the fuel burned between two deliveries is the earlier delivery's amount
 * (the store is assumed refilled to the same level each time). With two or more checks the
 * consumption between checks is: stock at the first check + deliveries in between − stock at the second.
 */
fun deliveryCalc(deliveries: List<Delivery>, checks: List<StockCheck>): DeliveryCalc {
    val sortedD = deliveries.filter { it.kg > 0 }.sortedBy { Dates.parseUtc(it.d) }
    val totalKg = sortedD.sumOf { it.kg }
    val totalEur = sortedD.sumOf { it.eur }
    val eurPerKg = if (totalKg > 0) totalEur / totalKg else null

    val periods = mutableListOf<DeliveryPeriod>()
    val sortedC = checks.sortedBy { Dates.parseUtc(it.d) }
    val usesChecks = sortedC.size >= 2 && eurPerKg != null
    val priceNow = eurPerKg ?: 0.0

    if (usesChecks) {
        for (i in 1 until sortedC.size) {
            val c0 = sortedC[i - 1]
            val c1 = sortedC[i]
            val delivered = sortedD
                .filter { Dates.parseUtc(it.d) > Dates.parseUtc(c0.d) && Dates.parseUtc(it.d) <= Dates.parseUtc(c1.d) }
                .sumOf { it.kg }
            val used = (c0.kg + delivered - c1.kg).coerceAtLeast(0.0)
            val span = days(c0.d, c1.d)
            if (span > 0) periods += DeliveryPeriod(c0.d, c1.d, used, used * priceNow, span)
        }
    } else {
        for (i in 1 until sortedD.size) {
            val burned = sortedD[i - 1]
            val span = days(burned.d, sortedD[i].d)
            if (span > 0) periods += DeliveryPeriod(burned.d, sortedD[i].d, burned.kg, burned.eur, span)
        }
    }

    if (periods.isEmpty()) {
        return DeliveryCalc(periods, eurPerKg, null, null, null, null, sortedC.lastOrNull()?.kg, null, usesChecks)
    }
    val usedKg = periods.sumOf { it.kg }
    val spanDays = periods.sumOf { it.days }
    val daily = usedKg / spanDays
    val cost = periods.sumOf { it.eur }
    val remaining = sortedC.lastOrNull()?.kg
    return DeliveryCalc(
        periods = periods,
        // Price of the fuel actually burned (what the period cost ÷ what it used).
        eurPerKg = if (usedKg > 0) cost / usedKg else eurPerKg,
        usedKg = usedKg,
        days = spanDays,
        dailyKg = daily,
        cost = cost,
        remainingKg = remaining,
        daysLeft = remaining?.let { if (daily > 0) it / daily else null },
        usesChecks = usesChecks,
    )
}

// ---------- radiator allocators: units engine ----------

data class UnitsPeriod(val from: String, val to: String, val units: Double, val days: Double)

data class UnitsCalc(
    /** € per unit, from the latest yearly statement (eur ÷ units). Null until a statement exists. */
    val unitPrice: Double?,
    val usedUnits: Double?,
    val days: Double?,
    val perDay: Double?,
    val cost: Double?,
    /** Next 365 days at the current pace. */
    val yearUnits: Double?,
    val yearEur: Double?,
    val periods: List<UnitsPeriod>,
)

fun unitPriceFrom(statements: List<UnitStatement>): Double? =
    statements.filter { it.units > 0 }.maxByOrNull { Dates.parseUtc(it.d) }?.let { it.eur / it.units }

fun unitsCalc(readings: List<Reading>, statements: List<UnitStatement>): UnitsCalc {
    val sorted = readings.sortedBy { Dates.parseUtc(it.date) }
    val price = unitPriceFrom(statements)
    val periods = sorted.zipWithNext().mapNotNull { (a, b) ->
        val span = days(a.date, b.date)
        if (span <= 0) null else UnitsPeriod(a.date, b.date, b.value - a.value, span)
    }
    if (sorted.size < 2) return UnitsCalc(price, null, null, null, null, null, null, periods)

    val used = sorted.last().value - sorted.first().value
    val span = days(sorted.first().date, sorted.last().date)
    val perDay = if (span > 0) used / span else null
    val yearUnits = perDay?.times(365)
    return UnitsCalc(
        unitPrice = price,
        usedUnits = used,
        days = span,
        perDay = perDay,
        cost = price?.let { used * it },
        yearUnits = yearUnits,
        yearEur = if (yearUnits != null && price != null) yearUnits * price else null,
        periods = periods,
    )
}
