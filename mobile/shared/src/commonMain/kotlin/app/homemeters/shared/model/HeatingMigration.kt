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
 * - [heatingV3]=true: v3, with `oil` kept and `heating` mirroring it.
 */
fun HomeState.toWire(heatingV3: Boolean): JsonObject {
    val full = HomeJson.encodeToJsonElement(
        HomeState.serializer(),
        if (heatingV3) {
            copy(v = STATE_V3, heating = Heating(listOfNotNull(oil.asSourceOrNull()) + heating.sources.filter { it.type != "oil" }))
        } else {
            copy(v = STATE_V2, heating = Heating())
        },
    ).jsonObject
    return if (heatingV3) full else JsonObject(full.filterKeys { it != "heating" })
}

/** Decodes a state from JSON text and upgrades it to the in-memory shape. */
fun decodeHomeState(text: String): HomeState =
    HomeJson.decodeFromString(HomeState.serializer(), text).upgraded()
