package app.homemeters.shared

import app.homemeters.shared.calc.deliveryCalc
import app.homemeters.shared.calc.energyKwh
import app.homemeters.shared.calc.jaz
import app.homemeters.shared.calc.unitsCalc
import app.homemeters.shared.model.Delivery
import app.homemeters.shared.model.Reading
import app.homemeters.shared.model.StockCheck
import app.homemeters.shared.model.UnitStatement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Test vectors from docs/heating-plan.md, section 6. The web port must reproduce these numbers. */
class HeatingCalcTest {

    private fun close(expected: Double, actual: Double?, tol: Double = 0.005) {
        assertTrue(actual != null && kotlin.math.abs(actual - expected) <= tol, "expected $expected, got $actual")
    }

    @Test fun unitsVectorIs306EuroAnd3_913PerDay() {
        val readings = listOf(Reading("2025-10-01", 120.0), Reading("2026-01-01", 480.0))
        // Statement: 1000 units billed for 850 € → 0.85 € per unit.
        val statements = listOf(UnitStatement(d = "2025-06-30", units = 1000.0, eur = 850.0))
        val c = unitsCalc(readings, statements)
        assertEquals(0.85, c.unitPrice)
        assertEquals(360.0, c.usedUnits)
        assertEquals(92.0, c.days)
        close(3.913, c.perDay, 0.001)
        close(306.0, c.cost, 0.001)
    }

    @Test fun unitsWithoutStatementHaveNoEuros() {
        val c = unitsCalc(listOf(Reading("2025-10-01", 120.0), Reading("2026-01-01", 480.0)), emptyList())
        assertNull(c.unitPrice)
        assertNull(c.cost)
        close(3.913, c.perDay, 0.001)
    }

    @Test fun pelletsVectorWithoutChecks() {
        // Delivery 3,000 kg for 780 € on 2024-10-05, the next on 2025-10-01 (361 days later).
        val c = deliveryCalc(
            deliveries = listOf(
                Delivery(d = "2024-10-05", kg = 3000.0, eur = 780.0),
                Delivery(d = "2025-10-01", kg = 3200.0, eur = 830.0),
            ),
            checks = emptyList(),
        )
        assertEquals(1, c.periods.size)
        assertEquals(3000.0, c.usedKg)
        assertEquals(361.0, c.days)
        close(8.31, c.dailyKg, 0.01)
        close(0.26, c.eurPerKg, 0.0001)
        close(780.0, c.cost, 0.01)
        assertTrue(!c.usesChecks)
    }

    @Test fun pelletsWithStockChecksUseTheStockBalance() {
        // 1,000 kg in store on 2026-01-01, 2,400 kg delivered in January, 600 kg left on 2026-02-01:
        // burned 1000 + 2400 − 600 = 2800 kg in 31 days.
        val c = deliveryCalc(
            deliveries = listOf(
                Delivery(d = "2025-12-01", kg = 2000.0, eur = 520.0),
                Delivery(d = "2026-01-15", kg = 2400.0, eur = 624.0),
            ),
            checks = listOf(StockCheck("2026-01-01", 1000.0), StockCheck("2026-02-01", 600.0)),
        )
        assertTrue(c.usesChecks)
        assertEquals(2800.0, c.usedKg)
        assertEquals(31.0, c.days)
        assertEquals(600.0, c.remainingKg)
        close(600.0 / (2800.0 / 31.0), c.daysLeft, 0.01)
    }

    @Test fun heatPumpVectorJaz3_8() {
        val elec = listOf(Reading("2025-10-01", 12000.0), Reading("2026-01-01", 15000.0))
        val heat = listOf(Reading("2025-10-01", 40000.0), Reading("2026-01-01", 51400.0))
        val r = jaz(elec, heat)
        assertEquals(3000.0, r.elecKwh)
        assertEquals(11400.0, r.heatKwh)
        close(3.8, r.jaz, 0.0001)
    }

    @Test fun heatPumpWithoutHeatReadingsHasNoJaz() {
        val elec = listOf(Reading("2025-10-01", 12000.0), Reading("2026-01-01", 15000.0))
        assertNull(jaz(elec, emptyList()).jaz)
    }

    @Test fun gasConvertsCubicMetresToKilowattHours() {
        // 1000 → 1100 m³ at 10.5 kWh per m³.
        close(1050.0, energyKwh(1100.0 - 1000.0, 10.5), 0.0001)
    }
}
