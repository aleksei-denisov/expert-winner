package app.homemeters.shared

import app.homemeters.shared.model.mergeState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals

/** Offline records must survive when the server state changed meanwhile. */
class StateMergeTest {
    private fun j(s: String): JsonElement = Json.parseToJsonElement(s)
    private fun merge(base: String?, server: String, pending: String) =
        mergeState(base?.let { j(it) }, j(server), j(pending))

    @Test
    fun offlineReadingIsAddedToServerReadings() {
        val base = """{"meters":{"power":{"readings":[["2026-10-01",100]]}}}"""
        val server = """{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-15",150]]}}}"""
        val pending = """{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-20",170]]}}}"""
        assertEquals(
            j("""{"meters":{"power":{"readings":[["2026-10-01",100],["2026-10-15",150],["2026-10-20",170]]}}}"""),
            merge(base, server, pending),
        )
    }

    @Test
    fun offlineChangeWinsWhereServerDidNotChange() {
        val base = """{"a":{"price":30,"base":5},"oil":{"tankL":3000}}"""
        val server = """{"a":{"price":30,"base":5},"oil":{"tankL":3500}}"""
        val pending = """{"a":{"price":32,"base":5},"oil":{"tankL":3000}}"""
        assertEquals(j("""{"a":{"price":32,"base":5},"oil":{"tankL":3500}}"""), merge(base, server, pending))
    }

    @Test
    fun conflictingScalarKeepsServerValue() {
        val base = """{"price":30}"""
        assertEquals(j("""{"price":31}"""), merge(base, """{"price":31}""", """{"price":32}"""))
    }

    @Test
    fun entryDeletedOfflineIsRemoved() {
        val base = """{"oil":{"entries":[{"d":"2026-01-01","l":500},{"d":"2026-02-01","l":600}]}}"""
        val server = """{"oil":{"entries":[{"d":"2026-01-01","l":500},{"d":"2026-02-01","l":600},{"d":"2026-03-01","l":700}]}}"""
        val pending = """{"oil":{"entries":[{"d":"2026-02-01","l":600}]}}"""
        assertEquals(
            j("""{"oil":{"entries":[{"d":"2026-02-01","l":600},{"d":"2026-03-01","l":700}]}}"""),
            merge(base, server, pending),
        )
    }

    @Test
    fun editedEntryIsReplacedNotDuplicated() {
        val base = """{"p":[{"d":"2026-01-01","eur":100}]}"""
        val server = """{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-05","eur":50}]}"""
        val pending = """{"p":[{"d":"2026-01-01","eur":110}]}"""
        assertEquals(
            j("""{"p":[{"d":"2026-01-01","eur":110},{"d":"2026-01-05","eur":50}]}"""),
            merge(base, server, pending),
        )
    }

    @Test
    fun withoutBaseListsAreUnited() {
        val server = """{"p":[{"d":"2026-01-01","eur":100}]}"""
        val pending = """{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-09","eur":20}]}"""
        assertEquals(
            j("""{"p":[{"d":"2026-01-01","eur":100},{"d":"2026-01-09","eur":20}]}"""),
            merge(null, server, pending),
        )
    }

    @Test
    fun unchangedOfflineReturnsServer() {
        val s = """{"x":[1,2]}"""
        assertEquals(j("""{"x":[1,2,3]}"""), merge(s, """{"x":[1,2,3]}""", s))
    }

    @Test
    fun sourceEditedOnBothSidesIsNotDuplicated() {
        val base = """{"heating":{"sources":[{"id":"gas","price":1,"readings":[["2026-01-01",1]]}]}}"""
        val server = """{"heating":{"sources":[{"id":"gas","price":2,"readings":[["2026-01-01",1],["2026-02-01",2]]}]}}"""
        val pending = """{"heating":{"sources":[{"id":"gas","price":1,"readings":[["2026-01-01",1],["2026-03-01",3]]}]}}"""
        assertEquals(j("""{"heating":{"sources":[{"id":"gas","price":2,"readings":[["2026-01-01",1],["2026-02-01",2],["2026-03-01",3]]}]}}"""), merge(base, server, pending))
    }

    @Test
    fun removedRecordStaysOnlyIfTheOtherSideChangedIt() {
        val base = """{"events":[{"id":"a","label":"x"},{"id":"b","label":"y"}]}"""
        val server = """{"events":[{"id":"a","label":"x"},{"id":"b","label":"z"}]}"""
        val pending = """{"events":[]}"""
        assertEquals(j("""{"events":[{"id":"b","label":"z"}]}"""), merge(base, server, pending))
    }

    @Test
    fun oneTariffEntryPerDate() {
        val base = """{"tariffs":[{"d":"2026-01-01","price":30}]}"""
        val server = """{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":40}]}"""
        val pending = """{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":41}]}"""
        assertEquals(j("""{"tariffs":[{"d":"2026-01-01","price":30},{"d":"2026-05-01","price":40}]}"""), merge(base, server, pending))
    }
}
