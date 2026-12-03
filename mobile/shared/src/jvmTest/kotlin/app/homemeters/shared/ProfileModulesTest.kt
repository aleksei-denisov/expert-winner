package app.homemeters.shared

import app.homemeters.shared.model.Contract
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Meters
import app.homemeters.shared.model.Mortgage
import app.homemeters.shared.model.PaymentAccount
import app.homemeters.shared.model.Payment
import app.homemeters.shared.model.Profile
import app.homemeters.shared.model.Reading
import app.homemeters.shared.model.decodeHomeState
import app.homemeters.shared.model.toWire
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Profile, modules, contracts and mortgage in the v3 format (docs/data-model.md). Same vectors as tools/test_web_migration.mjs. */
class ProfileModulesTest {
    private val v3Keys = listOf("heating", "profile", "modules", "contracts", "mortgage")

    private val existing = HomeState(
        meters = Meters(power = Meter(name = "Электричество", unit = "кВт·ч", readings = listOf(Reading("2026-10-01", 100.0)))),
        rent = PaymentAccount(monthly = 1200.0, payments = listOf(Payment(d = "2026-11-01", eur = 1200.0))),
    )

    @Test fun v2WireNeverCarriesV3Keys() {
        val rich = existing.copy(
            profile = Profile(housing = "rent"),
            modules = listOf("power"),
            contracts = listOf(Contract(id = "c1", target = "power")),
            mortgage = Mortgage(lender = "Bank"),
        )
        val wire = rich.toWire(heatingV3 = false)
        for (k in v3Keys) assertFalse(k in wire, "v2 must not carry $k")
    }

    @Test fun newAccountHasNoModulesChosenYet() {
        val wire = HomeState().toWire(heatingV3 = true)
        assertFalse("modules" in wire)
        assertEquals("", wire["profile"]!!.jsonObject["housing"]!!.jsonPrimitive.content)
    }

    @Test fun existingAccountKeepsItsScreensWhenV3IsSwitchedOn() {
        val decoded = decodeHomeState(existing.toWire(heatingV3 = true).toString())
        assertEquals(listOf("power", "rent"), decoded.modules)
        assertEquals("rent", decoded.profile.housing)
    }

    @Test fun chosenModulesAreKept() {
        val chosen = existing.copy(modules = listOf("heating"), profile = Profile(housing = "own"))
        val decoded = decodeHomeState(chosen.toWire(heatingV3 = true).toString())
        assertEquals(listOf("heating"), decoded.modules)
        assertEquals("own", decoded.profile.housing)
    }

    @Test fun heatTypesSurviveASave() {
        val chosen = existing.copy(modules = listOf("heating"), profile = Profile(housing = "own", heatTypes = listOf("gas", "pellets")))
        val decoded = decodeHomeState(chosen.toWire(heatingV3 = true).toString())
        assertEquals(listOf("gas", "pellets"), decoded.profile.heatTypes)
    }

    @Test fun contractsAndMortgageRoundTrip() {
        val s = HomeState(
            profile = Profile(housing = "mortgage", showHouse = true),
            contracts = listOf(
                Contract(id = "c1", target = "power", provider = "Stadtwerke", end = "2027-03-31", noticeDays = 42, autoRenew = true),
                Contract(id = "c2", target = "mortgage", end = "2031-12-31", remindDays = listOf(90, 30)),
            ),
            mortgage = Mortgage(lender = "Bank", principal = 300000.0, balance = 250000.0, balanceDate = "2026-12-01", rate = 3.1, monthly = 1500.0, payDay = 3, fixedUntil = "2031-12-31"),
        )
        val wire = s.toWire(heatingV3 = true)
        assertEquals(2, wire["contracts"]!!.jsonArray.size)
        val decoded = decodeHomeState(wire.toString())
        assertEquals(s.contracts, decoded.contracts)
        assertEquals(s.mortgage, decoded.mortgage)
        assertTrue(decoded.profile.showHouse)
    }

    @Test fun oldDocumentsWithoutTheKeysDecodeToDefaults() {
        val decoded = decodeHomeState("""{"v":2,"meters":{},"oil":{},"nk":{},"rent":{}}""")
        assertNull(decoded.modules)
        assertNull(decoded.mortgage)
        assertEquals("", decoded.profile.housing)
        assertTrue(decoded.contracts.isEmpty())
    }
}
