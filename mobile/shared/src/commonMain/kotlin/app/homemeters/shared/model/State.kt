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

/** Default state shown before anything was saved on the server (mirrors norm() on the web). */
fun defaultState() = HomeState(
    meters = Meters(
        power = Meter(
            name = "Электричество", unit = "кВт·ч", price = 28.11, priceUnit = "ct",
            base = 190.11, norm = 3500.0, abs = 98.0, nk = false,
            readings = listOf(
                Reading("2026-06-23", 3845.0),
                Reading("2026-10-10", 4849.0),
                Reading("2026-10-31", 5052.0),
                Reading("2026-11-23", 5229.0),
            ),
        ),
        water = Meter(name = "Вода (холодная)", unit = "м³", price = 4.5, priceUnit = "eur", nk = true),
    ),
)

/** Shared JSON settings: keep parity with what the web app writes. */
val HomeJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}
