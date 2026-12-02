package app.homemeters.shared.repo

import app.homemeters.shared.model.HomeJson
import app.homemeters.shared.model.decodeHomeState
import app.homemeters.shared.model.toWire
import app.homemeters.shared.model.HomeState
import app.homemeters.shared.model.mergeState
import app.homemeters.shared.net.AuthResult
import app.homemeters.shared.net.HomeApi
import app.homemeters.shared.net.PutResult
import app.homemeters.shared.net.StateResult
import com.russhwolf.settings.Settings
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val KEY_TOKEN = "home_token"
private const val KEY_STATE = "home_state"
private const val KEY_REV = "home_rev"
private const val KEY_PENDING = "home_pending"

/**
 * Mirrors the web app's sync behavior (source of truth: public/index.html `push/load`):
 * - optimistic local apply, then PUT with the known rev;
 * - 409 -> fetch fresh, re-apply the change once, PUT again;
 * - network failure -> keep the whole state locally, retry on demand/online.
 */
class StateRepository(
    private val api: HomeApi,
    private val storage: Settings,
    /**
     * Write state version 3 (with `heating`). Off until the web app reads v3 too:
     * until then real accounts keep writing the v2 format. See docs/heating-plan.md.
     */
    val heatingV3Enabled: Boolean = false,
) {
    var token: String?
        get() = storage.getStringOrNull(KEY_TOKEN)
        private set(value) {
            if (value == null) storage.remove(KEY_TOKEN) else storage.putString(KEY_TOKEN, value)
        }

    /** Called on every change of [state], so the UI can re-render at once. */
    var onChange: (() -> Unit)? = null

    var state: HomeState = HomeState()
        private set(value) {
            field = value
            onChange?.invoke()
        }
    var rev: Int = 0
        private set
    var loaded: Boolean = false
        private set

    fun isLoggedIn(): Boolean = token != null

    /**
     * Demo mode: the state lives only in memory. Nothing is sent to the server
     * and nothing is written to storage.
     */
    fun loadLocal(demo: HomeState) {
        state = demo
        loaded = true
    }

    fun applyLocal(mutate: (HomeState) -> HomeState) {
        state = mutate(state)
    }

    fun clearLocal() {
        state = HomeState()
        loaded = false
    }

    suspend fun login(login: String, password: String): AuthResult {
        val result = api.login(login, password)
        if (result is AuthResult.Ok) {
            token = result.token
            loaded = false
        }
        return result
    }

    suspend fun register(login: String, password: String): AuthResult {
        val result = api.register(login, password)
        if (result is AuthResult.Ok) {
            token = result.token
            loaded = false
        }
        return result
    }

    suspend fun logout() {
        api.logout(token)
        token = null
        loaded = false
        state = HomeState()
        rev = 0
        storage.remove(KEY_STATE)
        storage.remove(KEY_REV)
        storage.remove(KEY_PENDING)
    }

    sealed interface LoadResult {
        /** Fresh data from the server. */
        data class Fresh(val state: HomeState, val rev: Int) : LoadResult

        /** Nothing on the server yet; state holds the defaults. */
        data class Empty(val state: HomeState, val message: String) : LoadResult

        /** No connection; state holds the last cached copy. */
        data class Offline(val message: String) : LoadResult
        data object Unauthorized : LoadResult
        data class Error(val message: String) : LoadResult
    }

    suspend fun load(): LoadResult {
        val pending = pendingOrNull()
        // the last synced copy, read before the fresh state overwrites it: the base of the merge
        val base = cachedOrNull()
        return when (val r = api.getState(token)) {
            is StateResult.Ok -> {
                rev = r.rev
                state = decodeState(r.data)
                loaded = true
                cacheState(r.data, r.rev)
                if (pending != null) {
                    if (pending.first == r.rev) {
                        state = pending.second
                        when (val p = push()) {
                            is PushResult.Saved -> LoadResult.Fresh(state, rev)
                            is PushResult.ConflictStale -> LoadResult.Error(PENDING_STALE_MSG)
                            is PushResult.Offline -> LoadResult.Offline(OFFLINE_MSG)
                            is PushResult.Unauthorized -> LoadResult.Unauthorized
                            is PushResult.Error -> LoadResult.Error("Не удалось отправить записи, сделанные без связи.")
                        }
                    } else {
                        // another device saved while this one was offline: merge, never discard
                        val serverState = state
                        val baseState = base?.takeIf { it.first == pending.first }?.second
                        state = mergeStates(baseState, serverState, pending.second)
                        if (state == serverState) {
                            clearPending()
                            LoadResult.Fresh(state, rev)
                        } else {
                            keepPending()
                            when (val p = push()) {
                                is PushResult.Saved -> LoadResult.Fresh(state, rev)
                                is PushResult.ConflictStale -> LoadResult.Error(PENDING_STALE_MSG)
                                is PushResult.Offline -> LoadResult.Offline(OFFLINE_MSG)
                                is PushResult.Unauthorized -> LoadResult.Unauthorized
                                is PushResult.Error -> LoadResult.Error("Не удалось отправить записи, сделанные без связи.")
                            }
                        }
                    }
                } else {
                    LoadResult.Fresh(state, rev)
                }
            }
            StateResult.Empty -> {
                rev = 0
                state = if (pending != null && pending.first == 0) pending.second else HomeState()
                loaded = true
                LoadResult.Empty(
                    state,
                    "На сервере пока пусто. Внесите первое показание — при сохранении всё запишется.",
                )
            }
            StateResult.Unauthorized -> LoadResult.Unauthorized
            is StateResult.Error -> {
                val cached = cachedOrNull()
                if (cached != null) {
                    state = cached.second
                    rev = cached.first
                    loaded = true
                }
                LoadResult.Offline("Не удалось загрузить данные. Проверьте интернет и повторите попытку.")
            }
        }
    }

    sealed interface CommitResult {
        data class Saved(val rev: Int, val message: String) : CommitResult
        data class ConflictReloaded(val message: String) : CommitResult
        data class OfflineSaved(val message: String) : CommitResult
        data object Unauthorized : CommitResult
        data class Error(val message: String) : CommitResult
    }

    /**
     * Applies [mutate] to the local state optimistically (caller re-renders),
     * then pushes. On conflict: fetch fresh, re-apply once, push again.
     * On network error: keep the modified state locally as pending.
     */
    suspend fun commit(message: String, mutate: (HomeState) -> HomeState): CommitResult {
        state = mutate(state)
        return when (val p = push(mutate)) {
            is PushResult.Saved -> CommitResult.Saved(p.rev, "$message Сохранено.")
            is PushResult.ConflictStale -> CommitResult.ConflictReloaded(
                "Данные изменились на другом устройстве. Показаны свежие — проверьте последнюю запись.",
            )
            is PushResult.Offline -> CommitResult.OfflineSaved(
                "Нет связи. Запись сохранена на телефоне — отправлю, когда появится интернет.",
            )
            is PushResult.Unauthorized -> CommitResult.Unauthorized
            is PushResult.Error -> CommitResult.Error("Не удалось сохранить. Попробуйте ещё раз.")
        }
    }

    private sealed interface PushResult {
        data class Saved(val rev: Int) : PushResult
        data object ConflictStale : PushResult
        data object Offline : PushResult
        data object Unauthorized : PushResult
        data class Error(val message: String) : PushResult
    }

    private suspend fun push(mutate: ((HomeState) -> HomeState)? = null): PushResult {
        val data = stateToJson(state)
        return when (val r = api.putState(token, rev, data, schemaVersion())) {
            is PutResult.Ok -> {
                rev = r.rev
                clearPending()
                cacheState(HomeJson.encodeToString(HomeState.serializer(), state), r.rev)
                PushResult.Saved(r.rev)
            }
            is PutResult.Conflict -> {
                // changed on another device: take fresh data, re-apply this change once
                when (val g = api.getState(token)) {
                    is StateResult.Ok -> {
                        // the last synced copy is the base of a merge; read it before it is replaced
                        val syncedBase = cachedOrNull()?.takeIf { it.first == rev }?.second
                        rev = g.rev
                        cacheState(g.data, g.rev)
                        val ours = state
                        state = decodeState(g.data)
                        if (mutate != null) {
                            state = mutate(state)
                            return when (val r2 = api.putState(token, rev, stateToJson(state), schemaVersion())) {
                                is PutResult.Ok -> {
                                    rev = r2.rev
                                    clearPending()
                                    cacheState(HomeJson.encodeToString(HomeState.serializer(), state), r2.rev)
                                    PushResult.Saved(r2.rev)
                                }
                                is PutResult.Conflict -> {
                                    loadFresh()
                                    PushResult.ConflictStale
                                }
                                is PutResult.UpgradeRequired -> PushResult.Error(OUTDATED_MSG)
                                is PutResult.Unauthorized -> PushResult.Unauthorized
                                else -> {
                                    keepPending()
                                    PushResult.Offline
                                }
                            }
                        }
                        // no single change to re-apply (retry of offline records): merge them in, push once more
                        state = mergeStates(syncedBase, state, ours)
                        keepPending()
                        return when (val r2 = api.putState(token, rev, stateToJson(state), schemaVersion())) {
                            is PutResult.Ok -> {
                                rev = r2.rev
                                clearPending()
                                cacheState(HomeJson.encodeToString(HomeState.serializer(), state), r2.rev)
                                PushResult.Saved(r2.rev)
                            }
                            is PutResult.UpgradeRequired -> PushResult.Error(OUTDATED_MSG)
                            is PutResult.Unauthorized -> PushResult.Unauthorized
                            else -> PushResult.Offline
                        }
                    }
                    else -> {
                        keepPending()
                        PushResult.Offline
                    }
                }
            }
            is PutResult.UpgradeRequired -> PushResult.Error(OUTDATED_MSG)
            is PutResult.Unauthorized -> PushResult.Unauthorized
            is PutResult.Error -> when {
                r.status in 500..599 || r.status == 0 -> {
                    keepPending()
                    PushResult.Offline
                }
                                else -> PushResult.Error(r.body)
            }
        }
    }

    private suspend fun loadFresh() {
        val g = api.getState(token)
        if (g is StateResult.Ok) {
            rev = g.rev
            state = decodeState(g.data)
        }
    }

    /** The format this client writes: 3 once the heating format is switched on, else 2. */
    private fun schemaVersion(): Int = if (heatingV3Enabled) 3 else 2

    private fun stateToJson(s: HomeState): JsonObject = s.toWire(heatingV3Enabled)

    private fun decodeState(text: String): HomeState = decodeHomeState(text)

    /** Three-way merge on the canonical JSON of the three states (see [mergeState]). */
    private fun mergeStates(base: HomeState?, server: HomeState, pending: HomeState): HomeState {
        fun json(x: HomeState) = HomeJson.encodeToJsonElement(HomeState.serializer(), x)
        val merged = mergeState(base?.let { json(it) }, json(server), json(pending)) ?: return server
        return HomeJson.decodeFromJsonElement(HomeState.serializer(), merged)
    }

    private fun cacheState(text: String, rev: Int) {
        storage.putString(KEY_STATE, text)
        storage.putInt(KEY_REV, rev)
    }

    private fun keepPending() {
        storage.putString(
            KEY_PENDING,
            buildJsonObject {
                put("rev", rev)
                put("data", HomeJson.encodeToString(HomeState.serializer(), state))
            }.toString(),
        )
    }

    private fun pendingOrNull(): Pair<Int, HomeState>? {
        val text = storage.getStringOrNull(KEY_PENDING) ?: return null
        return runCatching {
            val o = HomeJson.parseToJsonElement(text).jsonObject
            o.getValue("rev").jsonPrimitive.int to decodeState(o.getValue("data").jsonObject.toString())
        }.getOrNull()
    }

    private fun cachedOrNull(): Pair<Int, HomeState>? {
        val text = storage.getStringOrNull(KEY_STATE) ?: return null
        return runCatching {
            storage.getInt(KEY_REV, 0) to decodeState(text)
        }.getOrNull()
    }

    private fun clearPending() {
        storage.remove(KEY_PENDING)
    }

    private companion object {
        const val OFFLINE_MSG = "Нет связи."
        const val OUTDATED_MSG =
            "Это приложение старое: на сервере уже данные новой версии. Установите актуальную сборку, чтобы сохранять."
        const val PENDING_STALE_MSG =
            "Записи, внесённые без связи, устарели: данные изменились на другом устройстве. Внесите их ещё раз."
    }
}
