package io.katastack.portal.data

import io.katastack.portal.model.DiscoverResponse
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.model.PortalHealthResponse
import io.katastack.portal.model.PortalPairingPayload
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceInput
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.ServiceMutationResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

class PortalApiException(
    val statusCode: Int?,
    override val message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

object PortalUrlBuilder {
    fun normalizeBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port
        val formattedHost = if (host.contains(':') && !host.startsWith('[')) "[$host]" else host
        val isDefaultPort = (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
        val portPart = if (port > 0 && !isDefaultPort) ":$port" else ""
        return "$scheme://$formattedHost$portPart"
    }

    fun extractHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val withScheme = if (url.contains("://")) url.trim() else "http://${url.trim()}"
        val host = runCatching { URI(withScheme).host }.getOrNull() ?: return null
        return host.trim().lowercase().removeSurrounding("[", "]").takeIf { it.isNotBlank() }
    }

    fun extractPort(url: String?): Int {
        if (url.isNullOrBlank()) return 80
        val withScheme = if (url.contains("://")) url.trim() else "http://${url.trim()}"
        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return 80
        if (uri.port > 0) return uri.port
        return if (uri.scheme.equals("https", ignoreCase = true)) 443 else 80
    }

    /**
     * Builds the target URL for a Kata Portal service.
     * - If the service specifies [PortalService.customUrl], returns that exact URL.
     * - Otherwise combines the active Portal route's host with the service's protocol, port, and path.
     */
    fun buildServiceUrl(service: PortalService, activePortalBaseUrl: String): String {
        val custom = service.customUrl?.trim()
        if (!custom.isNullOrEmpty()) {
            return custom
        }
        val normalizedBase = normalizeBaseUrl(activePortalBaseUrl)
            ?: throw IllegalArgumentException("Invalid Portal base URL: $activePortalBaseUrl")
        val uri = URI(normalizedBase)
        val host = uri.host ?: throw IllegalArgumentException("Missing host in Portal base URL: $activePortalBaseUrl")
        val formattedHost = if (host.contains(':') && !host.startsWith('[')) "[$host]" else host
        val proto = if (service.protocol.equals("https", ignoreCase = true)) "https" else "http"
        val isDefaultPort = (proto == "http" && service.port == 80) || (proto == "https" && service.port == 443)
        val portPart = if (service.port in 1..65535 && !isDefaultPort) ":${service.port}" else ""
        val rawPath = service.path.trim().ifEmpty { "/" }
        val normalizedPath = if (rawPath.startsWith('/')) rawPath else "/$rawPath"
        return "$proto://$formattedHost$portPart$normalizedPath"
    }

    /**
     * Rewrites the host of [originalUrl] to the host of [newPortalBaseUrl] while keeping
     * scheme, port, path, query, and fragment intact for seamless route migration reloads.
     */
    fun replaceHost(originalUrl: String, newPortalBaseUrl: String): String? {
        val orig = runCatching { URI(originalUrl) }.getOrNull() ?: return null
        val targetHost = extractHost(newPortalBaseUrl) ?: return null
        val scheme = orig.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val formattedHost = if (targetHost.contains(':') && !targetHost.startsWith('[')) "[$targetHost]" else targetHost
        val isDefaultPort = (scheme == "http" && orig.port == 80) || (scheme == "https" && orig.port == 443)
        val portPart = if (orig.port > 0 && !isDefaultPort) ":${orig.port}" else ""
        val path = orig.rawPath?.ifEmpty { "/" } ?: "/"
        val query = orig.rawQuery?.let { "?$it" } ?: ""
        val fragment = orig.rawFragment?.let { "#$it" } ?: ""
        return "$scheme://$formattedHost$portPart$path$query$fragment"
    }

    /**
     * In the Android app, every service opens inside the keep-alive WebView by default
     * regardless of web-iframe `embeddable`, unless the user explicitly enables
     * [ServiceLocalPrefs.openExternal].
     */
    fun shouldOpenExternal(service: PortalService, localPrefs: ServiceLocalPrefs?): Boolean =
        localPrefs?.openExternal == true
}

@Serializable
private data class ApiErrorEnvelope(
    val error: String? = null,
)

@Serializable
private data class ReorderServicesRequest(
    val ids: List<String>,
)

class PortalApiClient(
    private val baseClient: OkHttpClient = defaultOkHttpClient(),
    private val json: Json = PortalJson,
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun checkHealth(
        baseUrl: String,
        timeoutMs: Long = 2200L,
    ): Result<Pair<PortalHealthResponse, Long>> = withContext(Dispatchers.IO) {
        val normalized = PortalUrlBuilder.normalizeBaseUrl(baseUrl)
            ?: return@withContext Result.failure(PortalApiException(null, "Invalid base URL: $baseUrl"))

        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs + 300L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()

        val request = Request.Builder()
            .url("$normalized/api/health")
            .get()
            .header("Accept", "application/json")
            .build()

        runCatching {
            val startNs = System.nanoTime()
            client.newCall(request).execute().use { response ->
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw PortalApiException(response.code, parseErrorMessage(body, response.code))
                }
                val parsed = json.decodeFromString<PortalHealthResponse>(body)
                if (!parsed.ok) {
                    throw PortalApiException(response.code, "Portal health endpoint returned ok=false")
                }
                parsed to elapsedMs
            }
        }
    }

    suspend fun fetchBootstrap(
        baseUrl: String,
        fresh: Boolean = true,
    ): Result<PortalBootstrapPayload> {
        val suffix = if (fresh) "/api/bootstrap?fresh=1" else "/api/bootstrap"
        return executeJsonRequest(baseUrl, suffix, method = "GET")
    }

    suspend fun fetchPairing(baseUrl: String): Result<PortalPairingPayload> =
        executeJsonRequest(baseUrl, "/api/pairing", method = "GET")

    suspend fun discoverPorts(baseUrl: String): Result<DiscoverResponse> =
        executeJsonRequest(baseUrl, "/api/discover", method = "GET", readTimeoutSec = 15L)

    suspend fun createService(
        baseUrl: String,
        input: ServiceInput,
    ): Result<ServiceMutationResponse> =
        executeJsonRequest(
            baseUrl = baseUrl,
            path = "/api/services",
            method = "POST",
            bodyJson = json.encodeToString(input),
        )

    suspend fun updateService(
        baseUrl: String,
        serviceId: String,
        input: ServiceInput,
    ): Result<ServiceMutationResponse> =
        executeJsonRequest(
            baseUrl = baseUrl,
            path = "/api/services/$serviceId",
            method = "PUT",
            bodyJson = json.encodeToString(input),
        )

    suspend fun deleteService(
        baseUrl: String,
        serviceId: String,
    ): Result<PortalBootstrapPayload> =
        executeJsonRequest(
            baseUrl = baseUrl,
            path = "/api/services/$serviceId",
            method = "DELETE",
        )

    suspend fun reorderServices(
        baseUrl: String,
        ids: List<String>,
    ): Result<PortalBootstrapPayload> =
        executeJsonRequest(
            baseUrl = baseUrl,
            path = "/api/services/reorder",
            method = "POST",
            bodyJson = json.encodeToString(ReorderServicesRequest(ids)),
        )

    private suspend inline fun <reified T> executeJsonRequest(
        baseUrl: String,
        path: String,
        method: String,
        bodyJson: String? = null,
        readTimeoutSec: Long = 8L,
    ): Result<T> = withContext(Dispatchers.IO) {
        val normalized = PortalUrlBuilder.normalizeBaseUrl(baseUrl)
            ?: return@withContext Result.failure(PortalApiException(null, "Invalid base URL: $baseUrl"))

        val client = if (readTimeoutSec != 8L) {
            baseClient.newBuilder()
                .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
                .build()
        } else {
            baseClient
        }

        val reqBuilder = Request.Builder()
            .url("$normalized$path")
            .header("Accept", "application/json")

        when (method) {
            "GET" -> reqBuilder.get()
            "DELETE" -> reqBuilder.delete()
            "POST" -> reqBuilder.post((bodyJson ?: "{}").toRequestBody(JSON_MEDIA_TYPE))
            "PUT" -> reqBuilder.put((bodyJson ?: "{}").toRequestBody(JSON_MEDIA_TYPE))
            else -> reqBuilder.method(method, bodyJson?.toRequestBody(JSON_MEDIA_TYPE))
        }

        runCatching {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw PortalApiException(response.code, parseErrorMessage(rawBody, response.code))
                }
                json.decodeFromString<T>(rawBody)
            }
        }
    }

    private fun parseErrorMessage(body: String, statusCode: Int): String {
        val parsed = runCatching { json.decodeFromString<ApiErrorEnvelope>(body).error }.getOrNull()
        return parsed?.takeIf { it.isNotBlank() } ?: "HTTP $statusCode"
    }
}
