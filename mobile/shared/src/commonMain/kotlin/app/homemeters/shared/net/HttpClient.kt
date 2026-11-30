package app.homemeters.shared.net

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** Platform HTTP engine: OkHttp on Android/JVM, Darwin on iOS later. */
expect fun httpClient(block: HttpClientConfig<*>.() -> Unit = {}): HttpClient
