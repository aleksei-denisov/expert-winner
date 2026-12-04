package app.homemeters.shared.model

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/*
 * State format versions (docs/heating-plan.md, section 3).
 *  - v2: `oil` only (what the web app writes today).
 *  - v3: adds `heating.sources`. In phase 1 `oil` stays the source of truth for the screens;
 *    v3 documents carry `oil` AND a `heating` block mirroring it, so the web app keeps working.
 */
const val STATE_V2 = 2
const val STATE_V3 = 3
/** v4: tariff and Abschlag history, home facts in `profile`, `events`. Written whenever the new format is on. */
const val STATE_V4 = 4

/** Keys that exist only in the v3 format; the v2 wire format never carries them. */
private val V3_ONLY_KEYS = setOf("heating", "profile", "modules", "contracts", "mortgage", "events")

/** Builds the heating source that mirrors the oil tank, or null if there is no oil data at all. */
private fun Oil.asSourceOrNull(): HeatingSource? {
    val hasData = entries.isNotEmpty() || nk || tankL != Oil().tankL || heightCm != Oil().heightCm
    if (!hasData) return null
    return HeatingSource(
        id = "oil",
        type = "oil",
        engine = "tank",
        name = "Масло",
        nk = nk,
        unit = "l",
        tankL = tankL,
        heightCm = heightCm,
        entries = entries,
    )
}

/** Tank fields of a source, as the [Oil] the screens use. */
fun HeatingSource.toOil(): Oil = Oil(tankL = tankL, heightCm = heightCm, nk = nk, entries = entries)

/**
 * Which modules an existing account already uses, so that switching the v3 format on changes nothing
 * on the screens: a module counts when it holds data. Null when nothing is in use yet (new account).
 */
fun HomeState.derivedModules(): List<String>? {
    val used = buildList {
        if (meters.power.readings.isNotEmpty() || meters.power.price > 0.0) add("power")
        if (meters.water.readings.isNotEmpty() || meters.water.price > 0.0) add("water")
        if (oil.entries.isNotEmpty() || oil.nk || heating.sources.isNotEmpty()) add("heating")
        if (rent.payments.isNotEmpty() || rent.monthly > 0.0) add("rent")
        if (nk.payments.isNotEmpty() || nk.monthly > 0.0) add("nk")
    }
    return used.ifEmpty { null }
}

/** The profile of an existing account: rent payments mean the person rents. */
private fun HomeState.derivedProfile(): Profile =
    if (profile.housing.isEmpty() && (rent.payments.isNotEmpty() || rent.monthly > 0.0)) profile.copy(housing = "rent")
    else profile

/**
 * Brings a decoded state to the in-memory shape the app uses. If a v3 document carries an oil
 * source, its tank data wins over the (possibly older) `oil` field.
 */
fun HomeState.upgraded(): HomeState {
    val oilSource = heating.sources.firstOrNull { it.type == "oil" && it.engine == "tank" }
    return if (oilSource != null) copy(oil = oilSource.toOil()) else this
}

/**
 * The JSON to store on the server.
 * - [heatingV3]=false: exactly the v2 format the web app reads (no `heating` key).
 * - [heatingV3]=true: the current format ([STATE_V4]), with `oil` kept and `heating` mirroring it.
 */
fun HomeState.toWire(heatingV3: Boolean): JsonObject {
    val full = HomeJson.encodeToJsonElement(
        HomeState.serializer(),
        if (heatingV3) {
            copy(
                v = STATE_V4,
                heating = Heating(listOfNotNull(oil.asSourceOrNull()) + heating.sources.filter { it.type != "oil" }),
                profile = derivedProfile(),
                modules = modules ?: derivedModules(),
            )
        } else {
            copy(
                v = STATE_V2, heating = Heating(), profile = Profile(), modules = null, contracts = emptyList(),
                mortgage = null, events = emptyList(),
                meters = Meters(
                    meters.power.copy(tariffs = emptyList(), abschlags = emptyList()),
                    meters.water.copy(tariffs = emptyList(), abschlags = emptyList()),
                ),
            )
        },
    ).jsonObject
    return if (heatingV3) full else JsonObject(full.filterKeys { it !in V3_ONLY_KEYS })
}

/** Decodes a state from JSON text and upgrades it to the in-memory shape. */
fun decodeHomeState(text: String): HomeState =
    HomeJson.decodeFromString(HomeState.serializer(), text).upgraded()
