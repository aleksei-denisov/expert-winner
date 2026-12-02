package app.homemeters.shared

import app.homemeters.shared.calc.Cat
import app.homemeters.shared.calc.summaryCalc
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.PaymentAccount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SummaryModulesTest {
    private val state = HomeState(
        rent = PaymentAccount(since = "2026-01", monthly = 500.0),
        nk = PaymentAccount(since = "2026-01", monthly = 100.0),
    )
    private val now = 2026 * 12 + 5

    @Test
    fun everythingCountsByDefault() {
        val c = summaryCalc(state, now)
        assertEquals(600.0, c.avgTotal, 0.001)
    }

    @Test
    fun switchedOffModulesLeaveTotals() {
        val c = summaryCalc(state, now) { it != "nk" }
        assertEquals(500.0, c.avgTotal, 0.001)
        assertTrue(c.months.all { it[Cat.nk] == null })
    }

    @Test
    fun nothingLeftMeansEmpty() {
        assertTrue(summaryCalc(state, now) { false }.months.isEmpty())
    }
}
