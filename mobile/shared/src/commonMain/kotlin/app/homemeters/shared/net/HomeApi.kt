package app.homemeters.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Cloudflare Worker API (src/index.js): /api/register, /api/login, /api/state. */
class HomeApi(
    private val baseUrl: String,
    clientFactory: (HttpClientConfig<*>.() -> Unit) -> HttpClient = { config -> httpClient(config) },
) {
    private val json = Json { ignoreUnknownKeys = true }
    val client: HttpClient = clientFactory {
        expectSuccess = false
    }

    suspend fun register(login: String, password: String): AuthResult = authCall("/api/register", login, password)
    suspend fun login(login: String, password: String): AuthResult = authCall("/api/login", login, password)

    private suspend fun authCall(path: String, login: String, password: String): AuthResult {
        val r = try {
            client.post(baseUrl + path) {
                headers[HttpHeaders.ContentType] = "application/json"
                setBody(buildJsonObject {
                    put("login", login)
                    put("password", password)
                }.toString())
            }
        } catch (e: Exception) {
            return AuthResult.Failure(0, e.message ?: "network error")
        }
        val text = r.bodyAsText()
        return when (r.status.value) {
            200 -> {
                val token = json.parseToJsonElement(text).jsonObject["token"]?.jsonPrimitive?.content
                if (token != null) AuthResult.Ok(token) else AuthResult.Failure(r.status.value, "no token")
            }
            else -> AuthResult.Failure(r.status.value, text)
        }
    }

    suspend fun logout(token: String?) {
        runCatching {
            client.post(baseUrl + "/api/logout") { auth(token) }
        }
    }

    suspend fun getState(token: String?): StateResult {
        val r = try {
            client.get(baseUrl + "/api/state") { auth(token) }
        } catch (e: Exception) {
            return StateResult.Error(0, e.message ?: "network error")
        }
        val text = r.bodyAsText()
        return when (r.status.value) {
            200 -> {
                val o = json.parseToJsonElement(text).jsonObject
                StateResult.Ok(
                    rev = o.getValue("rev").jsonPrimitive.int,
                    updatedAt = o.getValue("updatedAt").jsonPrimitive.content,
                    data = o.getValue("data").toString(),
                )
            }
            404 -> StateResult.Empty
            401 -> StateResult.Unauthorized
            else -> StateResult.Error(r.status.value, text)
        }
    }

    /**
     * [schema] is the highest state version this client can write without losing fields
     * (sent as X-State-Schema; the worker refuses a write that would downgrade the state).
     */
    suspend fun putState(token: String?, rev: Int, data: JsonObject, schema: Int = 2): PutResult {
        val r = try {
            client.put(baseUrl + "/api/state") {
                auth(token)
                headers[HttpHeaders.ContentType] = "application/json"
                headers["X-State-Schema"] = schema.toString()
                setBody(buildJsonObject {
                    put("rev", rev)
                    put("data", data)
                }.toString())
            }
        } catch (e: Exception) {
            return PutResult.Error(0, e.message ?: "network error")
        }
        val text = r.bodyAsText()
        return when (r.status.value) {
            200 -> {
                val o = json.parseToJsonElement(text).jsonObject
                PutResult.Ok(o.getValue("rev").jsonPrimitive.int, o.getValue("updatedAt").jsonPrimitive.content)
            }
            409 -> {
                val o = json.parseToJsonElement(text).jsonObject
                if (o["error"]?.jsonPrimitive?.content == "upgrade_required") {
                    PutResult.UpgradeRequired(o["v"]?.jsonPrimitive?.int ?: 0)
                } else {
                    PutResult.Conflict(o["rev"]?.jsonPrimitive?.int ?: 0)
                }
            }
            401 -> PutResult.Unauthorized
            else -> PutResult.Error(r.status.value, text)
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.auth(token: String?) {
        if (token != null) headers[HttpHeaders.Authorization] = "Bearer $token"
    }
}

sealed interface AuthResult {
    data class Ok(val token: String) : AuthResult
    data class Failure(val status: Int, val body: String) : AuthResult
}

sealed interface StateResult {
    data class Ok(val rev: Int, val updatedAt: String, val data: String) : StateResult
    data object Empty : StateResult
    data object Unauthorized : StateResult
    data class Error(val status: Int, val body: String) : StateResult
}

sealed interface PutResult {
    data class Ok(val rev: Int, val updatedAt: String) : PutResult
    data class Conflict(val serverRev: Int) : PutResult
    /** The server holds a newer state format than this app can write. Nothing was saved. */
    data class UpgradeRequired(val storedVersion: Int) : PutResult
    data object Unauthorized : PutResult
    data class Error(val status: Int, val body: String) : PutResult
}
