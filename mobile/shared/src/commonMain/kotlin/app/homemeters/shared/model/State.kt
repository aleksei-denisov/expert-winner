package app.homemeters.shared.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double

/**
 * Mirrors the JSON schema of the web app (public/index.html):
 * {"v":2,"meters":{"power":...,"water":...},"oil":...,"nk":...,"rent":...}
 */

@Serializable
data class HomeState(
    val v: Int = 2,
    val meters: Meters = Meters(),
    val oil: Oil = Oil(),
    val nk: PaymentAccount = PaymentAccount(),
    val rent: PaymentAccount = PaymentAccount(),
    /** State version 3: all heating sources. Phase 1 mirrors `oil` here; see HeatingMigration.kt. */
    val heating: Heating = Heating(),
)

@Serializable
data class Meters(
    val power: Meter = Meter(name = "Электричество", unit = "кВт·ч", priceUnit = "ct"),
    val water: Meter = Meter(name = "Вода (холодная)", unit = "м³", priceUnit = "eur", nk = true),
)

@Serializable
data class Meter(
    val name: String = "",
    val unit: String = "",
    val price: Double = 0.0,
    val priceUnit: String = "ct",
    val base: Double = 0.0,
    val norm: Double = 0.0,
    val abs: Double = 0.0,
    val nk: Boolean = false,
    @SerialName("readings")
    val readings: List<Reading> = emptyList(),
)

/** A meter reading: ["2026-10-31", 5052] on the wire. */
@Serializable(with = ReadingSerializer::class)
data class Reading(val date: String, val value: Double)

object ReadingSerializer : KSerializer<Reading> {
    private val list = ListSerializer(JsonElement.serializer())
    override val descriptor: SerialDescriptor = list.descriptor
    override fun serialize(encoder: Encoder, value: Reading) {
        encoder.encodeSerializableValue(list, listOf(JsonPrimitive(value.date), JsonPrimitive(value.value)))
    }
    override fun deserialize(decoder: Decoder): Reading {
        val arr = decoder.decodeSerializableValue(list)
        require(arr.size == 2) { "reading must be [date, value]" }
        return Reading(arr[0].jsonPrimitiveContent(), arr[1].jsonPrimitiveDouble())
    }
}

private fun JsonElement.jsonPrimitiveContent(): String = (this as JsonPrimitive).content
private fun JsonElement.jsonPrimitiveDouble(): Double = (this as JsonPrimitive).double

@Serializable
data class Oil(
    val tankL: Double = 3000.0,
    val heightCm: Double = 150.0,
    val nk: Boolean = false,
    val entries: List<OilEntry> = emptyList(),
)

/** Either a dipstick measurement {d, cm} or a fill-up {d, l, eur?}. */
@Serializable
data class OilEntry(
    val d: String,
    val cm: Double? = null,
    val l: Double? = null,
    val eur: Double? = null,
) {
    val isMeasurement: Boolean get() = cm != null
    val isFill: Boolean get() = cm == null
}

@Serializable
data class PaymentAccount(
    val monthly: Double = 0.0,
    val since: String = "",
    val payments: List<Payment> = emptyList(),
)

@Serializable
data class Payment(
    val d: String,
    val eur: Double,
    val note: String = "",
    val auto: Boolean = false,
)

/**
 * Default state for a brand-new account: named meters with zero tariffs and
 * no readings. In multi-user mode nothing is pre-seeded — real data arrives
 * either from the server or via the one-time LEGACY_LOGIN migration.
 */
fun defaultState() = HomeState()

/** Heating sources (state version 3, docs/heating-plan.md). */
@Serializable
data class Heating(
    val sources: List<HeatingSource> = emptyList(),
)

/**
 * One heating source. Engines (docs/heating-plan.md, section 2):
 *  - `tank` (oil): the tank fields mirror [Oil] and `entries`.
 *  - `meter` (gas, district heating, other; heat pump electricity): `readings`, tariff fields.
 *  - `delivery` (pellets): `deliveries`, `checks` (optional stock), `capacity`.
 *  - `units` (radiator allocators): `readings` (total units), `statements`.
 * Heat pumps also keep the heat-meter readings in `heat`.
 */
@Serializable
data class HeatingSource(
    val id: String,
    val type: String,
    val engine: String = "tank",
    val name: String = "",
    val nk: Boolean = false,
    val kwhPerUnit: Double = 0.0,
    val unit: String = "l",
    val tankL: Double = 3000.0,
    val heightCm: Double = 150.0,
    val entries: List<OilEntry> = emptyList(),
    val price: Double = 0.0,
    val priceUnit: String = "eur",
    val base: Double = 0.0,
    val norm: Double = 0.0,
    val abs: Double = 0.0,
    val readings: List<Reading> = emptyList(),
    val heat: List<Reading> = emptyList(),
    val capacity: Double = 0.0,
    val deliveries: List<Delivery> = emptyList(),
    val checks: List<StockCheck> = emptyList(),
    val statements: List<UnitStatement> = emptyList(),
)

/** Pellet delivery: amount in kg and what it cost. */
@Serializable
data class Delivery(val d: String, val kg: Double, val eur: Double)

/** Pellet stock measured on a date (kg left in the store). */
@Serializable
data class StockCheck(val d: String, val kg: Double)

/** Yearly radiator-allocator statement: units billed and the euros for them. */
@Serializable
data class UnitStatement(val d: String, val periodFrom: String = "", val periodTo: String = "", val units: Double, val eur: Double)

/** Shared JSON settings: keep parity with what the web app writes. */
val HomeJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}
