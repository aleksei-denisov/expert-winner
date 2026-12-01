package app.homemeters.android

import app.homemeters.android.ui.isoDaysAgo
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.Meter
import app.homemeters.shared.model.Meters
import app.homemeters.shared.model.Oil
import app.homemeters.shared.model.OilEntry
import app.homemeters.shared.model.Payment
import app.homemeters.shared.model.PaymentAccount
import app.homemeters.shared.model.Reading
import java.util.Calendar
import java.util.Locale

/**
 * Sample household for the demo account: about a year of readings, oil entries and
 * payments, with dates relative to today so the numbers always look current.
 * Values are plausible, not real — nothing here is sent to the server.
 */
object DemoData {

    fun state(): HomeState = HomeState(
        meters = Meters(
            power = Meter(
                name = "Электричество",
                unit = "кВт·ч",
                price = 34.2,
                priceUnit = "ct",
                base = 96.0,
                norm = 2200.0,
                abs = 45.0,
                nk = false,
                readings = (0..12).map { i ->
                    // one reading a month, growing by ~215 kWh with a little variation
                    Reading(isoDaysAgo(360 - i * 30), 41200.0 + i * 215.0 + (i % 3) * 12.0)
                },
            ),
            water = Meter(
                name = "Вода (холодная)",
                unit = "м³",
                price = 4.1,
                priceUnit = "eur",
                base = 36.0,
                norm = 40.0,
                abs = 18.0,
                nk = true,
                readings = (0..12).map { i ->
                    Reading(isoDaysAgo(360 - i * 30), 312.4 + i * 2.1 + (i % 2) * 0.4)
                },
            ),
        ),
        oil = Oil(
            tankL = 3000.0,
            heightCm = 150.0,
            nk = false,
            entries = listOf(
                OilEntry(d = isoDaysAgo(300), l = 1180.0, eur = 1070.0),
                OilEntry(d = isoDaysAgo(295), cm = 68.0),
                OilEntry(d = isoDaysAgo(260), cm = 52.0),
                OilEntry(d = isoDaysAgo(170), l = 1120.0, eur = 1168.0),
                OilEntry(d = isoDaysAgo(120), cm = 84.0),
                OilEntry(d = isoDaysAgo(40), cm = 66.0),
                OilEntry(d = isoDaysAgo(25), l = 980.0, eur = 1010.0),
                OilEntry(d = isoDaysAgo(3), cm = 92.0),
            ),
        ),
        rent = PaymentAccount(
            monthly = 780.0,
            since = monthsAgo(11),
            payments = listOf(
                Payment(d = isoDaysAgo(90), eur = 120.0, note = "Nachzahlung Heizkosten"),
            ),
        ),
        nk = PaymentAccount(
            monthly = 210.0,
            since = "",
            payments = listOf(
                Payment(d = isoDaysAgo(60), eur = 210.0, note = "Vorauszahlung"),
                Payment(d = isoDaysAgo(30), eur = 210.0, note = "Vorauszahlung"),
            ),
        ),
    )

    /** "YYYY-MM" for `months` months ago, the format the rent "since" field uses. */
    private fun monthsAgo(months: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.MONTH, -months) }
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }
}
