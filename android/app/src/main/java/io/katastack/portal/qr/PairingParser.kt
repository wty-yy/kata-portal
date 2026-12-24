package io.katastack.portal.qr

import io.katastack.portal.data.PortalJson
import io.katastack.portal.data.PortalUrlBuilder
import io.katastack.portal.model.NetworkInterfaceInfo
import io.katastack.portal.model.PairingData
import io.katastack.portal.model.PortalPairingPayload
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

@Serializable
private data class GenericPairingJson(
    val title: String? = null,
    val urls: List<String> = emptyList(),
    val endpoints: List<NetworkInterfaceInfo> = emptyList(),
    val pairingUri: String? = null,
)

object PairingParser {
    private const val PAIRING_SCHEME = "kataportal"

    fun parse(rawInput: String): Result<PairingData> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pairing input is empty"))
        }

        if (trimmed.startsWith("$PAIRING_SCHEME://", ignoreCase = true)) {
            return parsePairingUri(trimmed)
        }

        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return parseJsonPayload(trimmed)
        }

        return parseRawUrls(trimmed)
    }

    private fun parsePairingUri(rawUri: String): Result<PairingData> {
        val uri = runCatching { URI(rawUri) }.getOrElse {
            return Result.failure(IllegalArgumentException("Malformed pairing URI: ${it.message}", it))
        }
        if (!uri.scheme.equals(PAIRING_SCHEME, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Unsupported URI scheme: ${uri.scheme}"))
        }

        val queryParams = parseQueryParams(uri.rawQuery)
        val title = queryParams["title"]?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

        val rawCandidates = mutableListOf<String>()
        queryParams["urls"]?.forEach { joined ->
            joined.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach(rawCandidates::add)
        }
        queryParams["url"]?.forEach { single ->
            single.trim().takeIf { it.isNotEmpty() }?.let(rawCandidates::add)
        }

        val routes = buildRoutesFromUrls(rawCandidates)
        if (routes.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid HTTP/HTTPS URLs found in pairing URI"))
        }

        return Result.success(
            PairingData(
                title = title,
                urls = routes.map { it.url },
                routes = routes,
            ),
        )
    }

    private fun parseJsonPayload(rawJson: String): Result<PairingData> {
        val element = runCatching { PortalJson.parseToJsonElement(rawJson) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid JSON pairing payload", it))
        }

        if (element is JsonArray) {
            val urls = element.mapNotNull { (it as? JsonPrimitive)?.content }
            val routes = buildRoutesFromUrls(urls)
            if (routes.isEmpty()) {
                return Result.failure(IllegalArgumentException("No valid HTTP/HTTPS URLs found in JSON array"))
            }
            return Result.success(PairingData(title = null, urls = routes.map { it.url }, routes = routes))
        }

        if (element !is JsonObject) {
            return Result.failure(IllegalArgumentException("Unsupported JSON pairing payload"))
        }

        val routeByUrl = LinkedHashMap<String, PortalRoute>()
        var title: String? = null

        val generic = runCatching { PortalJson.decodeFromString<GenericPairingJson>(rawJson) }.getOrNull()
        val pairingPayload = runCatching { PortalJson.decodeFromString<PortalPairingPayload>(rawJson) }.getOrNull()

        title = generic?.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: pairingPayload?.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: (element["name"] as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }

        val endpoints = generic?.endpoints.orEmpty().ifEmpty { pairingPayload?.endpoints.orEmpty() }
        endpoints.forEach { iface ->
            val normalized = PortalUrlBuilder.normalizeBaseUrl(iface.portalUrl) ?: return@forEach
            val kind = RouteKind.fromWire(iface.kind)
            routeByUrl.putIfAbsent(
                normalized,
                PortalRoute(
                    id = normalized,
                    url = normalized,
                    label = iface.label.ifBlank { kind.wireName },
                    kind = kind,
                    priority = if (iface.priority > 0) iface.priority else kind.defaultPriority,
                    autoDiscovered = true,
                ),
            )
        }

        generic?.pairingUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
            parsePairingUri(uriStr).getOrNull()?.let { uriData ->
                if (title == null) title = uriData.title
                uriData.routes.forEach { route ->
                    routeByUrl.putIfAbsent(route.url, route)
                }
            }
        }

        generic?.urls?.forEachIndexed { idx, rawUrl ->
            val normalized = PortalUrlBuilder.normalizeBaseUrl(rawUrl) ?: return@forEachIndexed
            routeByUrl.putIfAbsent(
                normalized,
                PortalRoute(
                    id = normalized,
                    url = normalized,
                    label = "",
                    kind = RouteKind.CUSTOM,
                    priority = RouteKind.CUSTOM.defaultPriority + idx,
                    autoDiscovered = false,
                ),
            )
        }

        (element["url"] as? JsonPrimitive)?.let { prim ->
            val normalized = PortalUrlBuilder.normalizeBaseUrl(prim.jsonPrimitive.content)
            if (normalized != null) {
                routeByUrl.putIfAbsent(
                    normalized,
                    PortalRoute(
                        id = normalized,
                        url = normalized,
                        kind = RouteKind.CUSTOM,
                        priority = RouteKind.CUSTOM.defaultPriority,
                        autoDiscovered = false,
                    ),
                )
            }
        }

        val routes = routeByUrl.values.sortedWith(compareBy<PortalRoute>({ it.effectivePriority() }, { it.url }))
        if (routes.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid endpoints found in JSON pairing payload"))
        }

        return Result.success(
            PairingData(
                title = title,
                urls = routes.map { it.url },
                routes = routes,
            ),
        )
    }

    private fun parseRawUrls(raw: String): Result<PairingData> {
        val tokens = raw.split(',', '\n', '\r', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val routes = buildRoutesFromUrls(tokens)
        if (routes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Could not parse a valid Portal URL from input"))
        }
        return Result.success(
            PairingData(
                title = null,
                urls = routes.map { it.url },
                routes = routes,
            ),
        )
    }

    private fun buildRoutesFromUrls(rawUrls: List<String>): List<PortalRoute> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<PortalRoute>()
        rawUrls.forEachIndexed { idx, raw ->
            val normalized = PortalUrlBuilder.normalizeBaseUrl(raw) ?: return@forEachIndexed
            if (seen.add(normalized)) {
                result.add(
                    PortalRoute(
                        id = normalized,
                        url = normalized,
                        label = "",
                        kind = RouteKind.CUSTOM,
                        priority = RouteKind.CUSTOM.defaultPriority + idx,
                        autoDiscovered = false,
                    ),
                )
            }
        }
        return result
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, List<String>> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<String, MutableList<String>>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isEmpty()) return@forEach
            val eqIdx = pair.indexOf('=')
            val key = decodeComponent(if (eqIdx >= 0) pair.substring(0, eqIdx) else pair)
            val value = if (eqIdx >= 0) decodeComponent(pair.substring(eqIdx + 1)) else ""
            if (key.isNotEmpty()) {
                map.getOrPut(key) { mutableListOf() }.add(value)
            }
        }
        return map
    }

    private fun decodeComponent(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
