package app.homemeters.shared.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Three-way merge of the state, used when records were entered offline and the server state changed
 * meanwhile (another device saved first). Nothing entered offline is thrown away.
 *
 * - [base]: the state the offline edits started from (the last synced copy), or null if unknown;
 * - [server]: the current state on the server;
 * - [pending]: the state with the offline edits.
 *
 * Rules (the same algorithm lives in public/index.html as `mergeState`; keep them in step):
 * - only one side changed a value: that side wins;
 * - both are objects: merge key by key;
 * - both are lists: keep the server's items, add items the offline side added, drop items the
 *   offline side removed (an edit is a remove plus an add); lists of dated records stay sorted by date;
 * - lists of records with an identity (an `id`, or the date for `tariffs` and `abschlags`): records are matched
 *   by it and merged like objects, so one edited on both sides is not duplicated; a record removed on one side
 *   stays only if the other side changed it;
 * - two different scalar values: the server value stays (it is newer than the offline copy).
 *
 * Without a [base] nothing can be told as removed, so lists are simply united.
 */
fun mergeState(
    base: JsonElement?,
    server: JsonElement?,
    pending: JsonElement?,
    name: String? = null,
): JsonElement? {
    if (pending == base) return server
    if (server == base) return pending
    if (server == pending) return server
    if (server == null) return pending
    if (pending == null) return server
    if (server is JsonObject && pending is JsonObject) {
        val b = base as? JsonObject
        val out = LinkedHashMap<String, JsonElement>()
        for (k in server.keys + pending.keys) {
            val m = mergeState(b?.get(k), server[k], pending[k], k)
            if (m != null) out[k] = m
        }
        return JsonObject(out)
    }
    if (server is JsonArray && pending is JsonArray) {
        return mergeLists(base as? JsonArray, server, pending, name)
    }
    return server
}

private fun mergeLists(base: JsonArray?, server: JsonArray, pending: JsonArray, name: String?): JsonArray {
    val b = base ?: JsonArray(emptyList())
    val key = if (name == "tariffs" || name == "abschlags") "d" else "id"
    if ((server + pending).all { identity(it, key) != null }) {
        return JsonArray(sortedByDateIfDated(mergeKeyed(b, server, pending, key)))
    }
    val result = ArrayList<JsonElement>()
    for (item in server) {
        val removedOffline = item in b && item !in pending
        if (!removedOffline) result += item
    }
    for (item in pending) {
        if (item !in b && item !in result) result += item
    }
    return JsonArray(sortedByDateIfDated(result))
}

private fun identity(e: JsonElement, key: String): String? =
    ((e as? JsonObject)?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun mergeKeyed(base: JsonArray, server: JsonArray, pending: JsonArray, key: String): List<JsonElement> {
    fun JsonArray.find(item: JsonElement) = firstOrNull { identity(it, key) == identity(item, key) }
    val result = ArrayList<JsonElement>()
    for (item in server) {
        val offline = pending.find(item)
        val before = base.find(item)
        if (offline != null) {
            mergeState(before, item, offline)?.let { result += it }
        } else if (before != item) {
            // removed offline, unless the server changed it meanwhile
            result += item
        }
    }
    for (item in pending) {
        if (server.find(item) == null && base.find(item) != item) result += item
    }
    return result
}

/** Dated records: `["2026-10-31", 5052]` (readings) or `{"d": "2026-10-31", ...}`. Stable sort by date. */
private fun sortedByDateIfDated(items: List<JsonElement>): List<JsonElement> {
    if (items.isEmpty()) return items
    val keys = items.map { dateKey(it) }
    if (keys.any { it == null }) return items
    return items.indices.sortedWith(compareBy<Int>({ keys[it]!! }, { it })).map { items[it] }
}

private fun dateKey(e: JsonElement): String? {
    val raw: JsonElement? = when (e) {
        is JsonArray -> e.firstOrNull()
        is JsonObject -> e["d"]
        else -> null
    }
    val text = (raw as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    return text.takeIf { it.length >= 10 && it[4] == '-' }
}
