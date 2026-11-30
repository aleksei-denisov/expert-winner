package app.homemeters.shared

import app.homemeters.shared.calc.Dates
import app.homemeters.shared.calc.MeterCalc
import app.homemeters.shared.calc.OilCalc
import app.homemeters.shared.calc.SERIES
import app.homemeters.shared.calc.SummaryCalc
import app.homemeters.shared.calc.allPayments
import app.homemeters.shared.calc.meterCalc
import app.homemeters.shared.calc.oilCalc
import app.homemeters.shared.calc.round6
import app.homemeters.shared.calc.summaryCalc
import app.homemeters.shared.model.HomeJson
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.OilEntry
import app.homemeters.shared.model.Payment
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Compares the Kotlin calculation port against fixtures produced by the real
 * web-app JS code (tools/make_fixtures.mjs). Any divergence in numbers,
 * labels or month bucketing fails the build.
 */
class CalcParityTest {

    @Test fun defaultFixture() = check("default")
    @Test fun richFixture() = check("rich")
    @Test fun emptyFixture() = check("empty")

    private fun check(name: String) {
        val text = javaClass.classLoader.getResourceAsStream("fixtures/$name.json")!!
            .readBytes().decodeToString()
        val fixture = Json.parseToJsonElement(text).jsonObject
        val state = HomeJson.decodeFromString(
            HomeState.serializer(),
            fixture.getValue("state").toString(),
        )
        val nowK = fixture.getValue("nowK").jsonPrimitive.int

        val actual = buildJsonObject {
            put("nowK", nowK)
            put("power", meterJson(meterCalc(state.meters.power)))
            put("water", meterJson(meterCalc(state.meters.water)))
            put("oil", oilJson(oilCalc(state.oil)))
            put("rent", paymentsJson(allPayments(state.rent, nowK)))
            put("nk", paymentsJson(allPayments(state.nk, nowK)))
            put("summary", summaryJson(summaryCalc(state, nowK)))
        }

        val expected = JsonObject(fixture.filterKeys { it != "state" })

        val problems = compare(expected, actual, "$")
        assertTrue(problems.isEmpty(), "fixture $name mismatches:\n${problems.joinToString("\n")}")
    }

    // ---------- builders (shape mirrors tools/make_fixtures.mjs) ----------

    private fun num(x: Double): JsonPrimitive = JsonPrimitive(x.round6())

    private fun meterJson(c: MeterCalc): JsonObject = buildJsonObject {
        put("r", JsonArray(c.r.map { JsonArray(listOf(JsonPrimitive(it.date), num(it.value))) }))
        put("ppu", num(c.ppu))
        put("months", monthsJson(c.months))
        c.days?.let { put("days", num(it)) }
        c.used?.let { put("used", num(it)) }
        c.daily?.let { put("daily", num(it)) }
        c.year?.let { put("year", num(it)) }
        c.lastRate?.let { put("lastRate", num(it)) }
        c.costTotal?.let { put("costTotal", num(it)) }
        c.yearCost?.let { put("yearCost", num(it)) }
        c.paid?.let { put("paid", num(it)) }
    }

    private fun monthsJson(months: List<app.homemeters.shared.calc.MonthBucket>): JsonArray = buildJsonArray {
        months.forEach { m ->
            add(buildJsonObject {
                put("key", m.key)
                put("label", m.label)
                put("qty", num(m.qty))
                put("days", m.days)
                put("fc", m.fc)
                if (m.fc) put("fcQty", num(m.fcQty!!))
                put("dim", m.dim)
                put("partial", m.partial)
                m.cost?.let { put("cost", num(it)) }
                m.norm?.let { put("norm", num(it)) }
            })
        }
    }

    private fun oilJson(c: OilCalc): JsonObject = buildJsonObject {
        put(
            "e",
            HomeJson.encodeToJsonElement(ListSerializer(OilEntry.serializer()), c.entries.map { it.entry }),
        )
        put("ppl", c.ppl?.let { num(it) } ?: JsonNull)
        c.nowL?.let { put("nowL", num(it)) }
        c.nowD?.let { put("nowD", it) }
        c.used?.let { put("used", num(it)) }
        c.days?.let { put("days", num(it)) }
        c.daily?.let { put("daily", num(it)) }
        c.recent?.let { put("recent", num(it)) }
        c.daysLeft?.let { put("daysLeft", num(it)) }
        put("months", monthsJson(c.months))
    }

    private fun paymentsJson(payments: List<Payment>): JsonArray = buildJsonArray {
        payments.forEach { p ->
            add(buildJsonObject {
                put("d", p.d)
                put("eur", num(p.eur))
                if (p.note.isNotEmpty()) put("note", p.note)
                if (p.auto) put("auto", true)
            })
        }
    }

    private fun summaryJson(c: SummaryCalc): JsonObject = if (c.months.isEmpty()) {
        buildJsonObject { put("months", buildJsonArray { }) }
    } else {
        buildJsonObject {
            put("months", buildJsonArray {
            c.months.forEach { m ->
                add(buildJsonObject {
                    put("key", m.key)
                    put("label", m.label)
                    put("power", m.power?.let { num(it) } ?: JsonNull)
                    put("water", m.water?.let { num(it) } ?: JsonNull)
                    put("oil", m.oil?.let { num(it) } ?: JsonNull)
                    put("rent", m.rent?.let { num(it) } ?: JsonNull)
                    put("nk", m.nk?.let { num(it) } ?: JsonNull)
                    put("total", num(m.total))
                })
            }
        })
        put("full", JsonArray(c.full.map { JsonPrimitive(it.key) }))
        put("avg", buildJsonObject {
            SERIES.forEach { c.avg[it]?.let { v -> put(it.name, num(v)) } }
            put("total", num(c.avgTotal))
        })
        put("span", buildJsonObject {
            c.span.forEach { (k, v) -> put(k.name, v) }
        })
        }
    }

    // ---------- structural comparison with numeric tolerance ----------

    private fun compare(expected: JsonElement, actual: JsonElement, path: String): List<String> = when {
        expected is JsonObject && actual is JsonObject -> {
            val problems = mutableListOf<String>()
            val eKeys = expected.keys
            val aKeys = actual.keys
            if (eKeys != aKeys) {
                problems += "$path keys differ: expected=$eKeys actual=$aKeys"
            } else {
                for (k in eKeys) problems += compare(expected.getValue(k), actual.getValue(k), "$path.$k")
            }
            problems
        }
        expected is JsonArray && actual is JsonArray -> {
            if (expected.size != actual.size) {
                listOf("$path size differs: expected=${expected.size} actual=${actual.size}")
            } else {
                expected.zip(actual).flatMapIndexed { i, (e, a) -> compare(e, a, "$path[$i]") }
            }
        }
        expected is JsonNull && actual is JsonNull -> emptyList()
        expected is JsonPrimitive && actual is JsonPrimitive &&
            !expected.isString && !actual.isString -> {
            val e = expected.content
            val a = actual.content
            if (e == "true" || e == "false" || a == "true" || a == "false") {
                if (e == a) emptyList() else listOf("$path: expected=$e actual=$a")
            } else {
                val ev = e.toDoubleOrNull()
                val av = a.toDoubleOrNull()
                if (ev != null && av != null && Math.abs(ev - av) <= 1e-5) emptyList()
                else listOf("$path: expected=$e actual=$a")
            }
        }
        expected is JsonPrimitive && actual is JsonPrimitive ->
            if (expected.content == actual.content) emptyList()
            else listOf("$path: expected='${expected.content}' actual='${actual.content}'")
        else -> listOf("$path: type mismatch expected=${expected::class.simpleName} actual=${actual::class.simpleName}")
    }
}
