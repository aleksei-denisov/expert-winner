package app.homemeters.shared.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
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
    /** State version 3: how the person lives and what they track (docs/data-model.md). */
    val profile: Profile = Profile(),
    /** State version 3: ids of the modules switched on (see [MODULE_IDS]); null = not chosen yet. */
    val modules: List<String>? = null,
    /** State version 3: supplier contracts and their end dates. */
    val contracts: List<Contract> = emptyList(),
    /** State version 3: mortgage figures entered by the person (only when housing is `mortgage`). */
    val mortgage: Mortgage? = null,
    /** State version 4: things that happened, to compare consumption before and after. */
    val events: List<Event> = emptyList(),
)

/** [target] is a module id or "" for the whole home. */
@Serializable
data class Event(val id: String, val d: String, val target: String = "", val label: String = "")

/** Price per unit (in the meter's price unit) and Grundpreis per year, valid from [d]. */
@Serializable
data class TariffEntry(val d: String, val price: Double, val base: Double = 0.0)

/** Monthly Abschlag in euros, valid from [d]. */
@Serializable
data class AbschlagEntry(val d: String, val eur: Double)

/** Modules the person can switch on. `heating` covers every heating source (oil, gas, pellets, ...). */
val MODULE_IDS = listOf("power", "water", "heating", "rent", "nk")

/**
 * [housing]: "" = not chosen yet, "none" = no housing expenses (meters only), "rent", "own" (no payments) or "mortgage".
 * [showHouse]: draw the house on the summary screen (off by default).
 * [heatTypes]: heating types the person uses, ids from the web list (oil, gas, pellets, heatpump, district,
 * allocators, other). Null = not chosen yet. Kept here so that saving from the phone does not drop it.
 */
@Serializable
data class Profile(
    val housing: String = "",
    val showHouse: Boolean = false,
    val heatTypes: List<String>? = null,
    /** State version 4: facts about the home, null = not told. [plz] gives the rough place. */
    val areaM2: Double? = null,
    val persons: Int? = null,
    val hotWaterFromHeating: Boolean? = null,
    val plz: String? = null,
)

/**
 * A supplier contract. [target] is a module id ("power", "water", "heating"...) or "mortgage" for the end of
 * the fixed interest period. Dates are ISO (`2027-03-31`). [noticeDays]: cancellation period before [end].
 * [remindDays]: how many days before the deadline to remind (the deadline is [end] minus [noticeDays]).
 */
@Serializable
data class Contract(
    val id: String,
    val target: String,
    val provider: String = "",
    val tariff: String = "",
    val start: String = "",
    val end: String = "",
    val noticeDays: Int = 0,
    val autoRenew: Boolean = false,
    val remindDays: List<Int> = listOf(28, 7),
    val note: String = "",
)

/** Everything the person types in; nothing is calculated (docs/data-model.md). */
@Serializable
data class Mortgage(
    val lender: String = "",
    val principal: Double = 0.0,
    val balance: Double = 0.0,
    val balanceDate: String = "",
    /** Interest rate, percent per year. */
    val rate: Double = 0.0,
    val monthly: Double = 0.0,
    val payDay: Int = 0,
    val start: String = "",
    /** End of the fixed interest period (Zinsbindung). */
    val fixedUntil: String = "",
    /** Expected date of the last payment. */
    val end: String = "",
)

@Serializable
data class Meters(
    val power: Meter = Meter(name = "Электричество", unit = "кВт·ч", priceUnit = "ct"),
    val water: Meter = Meter(name = "Вода (холодная)", unit = "м³", priceUnit = "eur", nk = true),
)

@OptIn(ExperimentalSerializationApi::class)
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
    /** State version 4: dated tariffs and Abschlag; empty = [price], [base] and [abs] apply to all time. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val tariffs: List<TariffEntry> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val abschlags: List<AbschlagEntry> = emptyList(),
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
@OptIn(ExperimentalSerializationApi::class)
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
    /** State version 4: dated tariffs and Abschlag; empty = [price], [base] and [abs] apply to all time. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val tariffs: List<TariffEntry> = emptyList(),
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val abschlags: List<AbschlagEntry> = emptyList(),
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
