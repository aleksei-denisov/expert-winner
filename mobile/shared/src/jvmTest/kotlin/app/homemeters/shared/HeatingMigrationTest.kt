package app.homemeters.shared

import app.homemeters.shared.calc.oilCalc
import app.homemeters.shared.model.Heating
import app.homemeters.shared.model.HeatingSource
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.Oil
import app.homemeters.shared.model.OilEntry
import app.homemeters.shared.model.STATE_V2
import app.homemeters.shared.model.STATE_V3
import app.homemeters.shared.model.decodeHomeState
import app.homemeters.shared.model.toWire
import app.homemeters.shared.model.upgraded
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * State format migration (docs/heating-plan.md, section 6). Oil must behave exactly as before,
 * in both the v2 and the v3 wire format.
 */
class HeatingMigrationTest {

    private val withOil = HomeState(
        oil = Oil(
            entries = listOf(
                OilEntry(d = "2026-01-10", l = 1000.0, eur = 1020.0),
                OilEntry(d = "2026-02-01", cm = 90.0),
                OilEntry(d = "2026-03-01", cm = 60.0),
            ),
        ),
    )

    @Test fun v2WireHasNoHeatingBlock() {
        val wire = withOil.toWire(heatingV3 = false)
        assertEquals(STATE_V2, wire.getValue("v").jsonPrimitive.int)
        assertFalse(wire.containsKey("heating"))
        assertTrue(wire.containsKey("oil"))
    }

    @Test fun v3WireMirrorsOilIntoOneTankSource() {
        val wire = withOil.toWire(heatingV3 = true)
        assertEquals(STATE_V3, wire.getValue("v").jsonPrimitive.int)
        val sources = decodeHomeState(wire.toString()).heating.sources
        assertEquals(1, sources.size)
        assertEquals("oil", sources[0].type)
        assertEquals("tank", sources[0].engine)
        assertEquals(withOil.oil.entries, sources[0].entries)
    }

    @Test fun emptyOilHasNoSourcesInV3() {
        val wire = HomeState().toWire(heatingV3 = true)
        assertTrue(decodeHomeState(wire.toString()).heating.sources.isEmpty())
    }

    @Test fun v3RoundTripKeepsOilExactly() {
        val decoded = decodeHomeState(withOil.toWire(heatingV3 = true).toString())
        assertEquals(withOil.oil, decoded.oil)
    }

    @Test fun v2DocumentDecodesWithOil() {
        val decoded = decodeHomeState(withOil.toWire(heatingV3 = false).toString())
        assertEquals(withOil.oil, decoded.oil)
        assertTrue(decoded.heating.sources.isEmpty())
    }

    @Test fun oilCalculationIsUnchangedAfterRoundTrip() {
        val decoded = decodeHomeState(withOil.toWire(heatingV3 = true).toString())
        assertEquals(oilCalc(withOil.oil), oilCalc(decoded.oil))
    }

    @Test fun v3OilSourceWinsOverStaleOilField() {
        val state = HomeState(
            oil = Oil(tankL = 1.0),
            heating = Heating(
                listOf(HeatingSource(id = "oil", type = "oil", tankL = 2000.0, heightCm = 120.0)),
            ),
        )
        val upgraded = state.upgraded()
        assertEquals(2000.0, upgraded.oil.tankL)
        assertEquals(120.0, upgraded.oil.heightCm)
    }

    @Test fun nonOilSourcesDoNotTouchOil() {
        val state = HomeState(
            oil = withOil.oil,
            heating = Heating(listOf(HeatingSource(id = "gas1", type = "gas", engine = "meter"))),
        )
        assertEquals(withOil.oil, state.upgraded().oil)
    }
}
