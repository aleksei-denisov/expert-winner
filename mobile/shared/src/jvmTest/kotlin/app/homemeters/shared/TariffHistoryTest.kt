package app.homemeters.shared

import app.homemeters.shared.calc.meterCalc
import app.homemeters.shared.calc.withTariff
import app.homemeters.shared.calc.withoutTariff
import app.homemeters.shared.model.Event
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Meters
import app.homemeters.shared.model.Profile
import app.homemeters.shared.model.Reading
import app.homemeters.shared.model.TariffEntry
import app.homemeters.shared.model.decodeHomeState
import app.homemeters.shared.model.toWire
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Same numbers as tools/test_web_tariffs.mjs. */
class TariffHistoryTest {
    private val today = "2026-06-01"
    private val meter = Meter(
        price = 30.0, priceUnit = "ct", abs = 50.0,
        readings = listOf(Reading("2026-01-01", 0.0), Reading("2026-03-02", 600.0)),
    )

    private fun near(expected: Double, actual: Double) = assertEquals(expected, actual, 1e-6)

    @Test
    fun newTariffDoesNotChangeThePast() {
        val m = meter.withTariff(40.0, 0.0, 70.0, "2026-02-01", fix = false, today = today)
        assertEquals(listOf(TariffEntry("2000-01-01", 30.0), TariffEntry("2026-02-01", 40.0)), m.tariffs)
        val c = meterCalc(m, today)
        near(310 * 0.3, c.months[0].cost!!)
        near(280 * 0.4, c.months[1].cost!!)
        near(310 * 0.3 + 290 * 0.4, c.costTotal!!)
        near((31 * 50.0 + 29 * 70.0) / 30.4375, c.paid!!)
        assertEquals(40.0, m.price)
        assertEquals(70.0, c.abs)
    }

    @Test
    fun correctionRecalculatesThePast() {
        val m = meter.withTariff(35.0, 0.0, 50.0, "2026-02-01", fix = true, today = today)
        assertTrue(m.tariffs.isEmpty() && m.abschlags.isEmpty())
        near(600 * 0.35, meterCalc(m, today).costTotal!!)
    }

    @Test
    fun futureTariffAndRemoval() {
        val future = meter.withTariff(99.0, 0.0, 50.0, "2999-01-01", fix = false, today = today)
        assertEquals(30.0, future.price)
        val m = meter.withTariff(40.0, 0.0, 50.0, "2026-02-01", fix = false, today = today)
        assertEquals(30.0, m.withoutTariff("2026-02-01", today).price)
    }

    @Test
    fun newFieldsSurviveTheWireFormat() {
        val s = HomeState(
            meters = Meters(power = meter.withTariff(40.0, 0.0, 70.0, "2026-02-01", fix = false, today = today)),
            profile = Profile(areaM2 = 85.0, persons = 2, hotWaterFromHeating = true, plz = "50667"),
            events = listOf(Event("e1", "2026-02-10", "power", "Новый холодильник")),
        )
        val back = decodeHomeState(s.toWire(heatingV3 = true).toString())
        assertEquals(4, back.v)
        assertEquals(s.meters.power.tariffs, back.meters.power.tariffs)
        assertEquals(s.meters.power.abschlags, back.meters.power.abschlags)
        assertEquals(s.profile, back.profile)
        assertEquals(s.events, back.events)
        val old = s.toWire(heatingV3 = false).toString()
        assertTrue("tariffs" !in old && "events" !in old)
    }
}
