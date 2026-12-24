package io.katastack.portal.data

import android.content.Context
import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.DiscoveredPort
import io.katastack.portal.model.NetworkInterfaceInfo
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.RouteKind
import io.katastack.portal.model.RouteProbeResult
import io.katastack.portal.model.RouteSelectionMode
import io.katastack.portal.model.ServiceInput
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.TrustedCertRecord
import io.katastack.portal.qr.PairingParser
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class PairResult(
    val profile: PortalProfile,
    val activeRoute: PortalRoute,
    val bootstrap: PortalBootstrapPayload,
)

data class RouteProbeSummary(
    val profile: PortalProfile,
    val activeRoute: PortalRoute?,
    val previousRoute: PortalRoute?,
    val routeChanged: Boolean,
    val results: List<RouteProbeResult>,
)

data class BootstrapRefreshResult(
    val payload: PortalBootstrapPayload,
    val profile: PortalProfile,
    val activeRoute: PortalRoute,
    val previousRoute: PortalRoute?,
    val routeChanged: Boolean,
)

class PortalRepository(
    val preferencesStore: PortalPreferencesStore,
    val apiClient: PortalApiClient,
    val routeProber: RouteProber,
) {
    constructor(context: Context) : this(
        appContext = context.applicationContext,
        sharedApiClient = PortalApiClient(),
    )

    private constructor(
        appContext: Context,
        sharedApiClient: PortalApiClient,
    ) : this(
        preferencesStore = PortalPreferencesStore(appContext),
        apiClient = sharedApiClient,
        routeProber = RouteProber(appContext, sharedApiClient),
    )

    companion object {
        /**
         * Merges `/api/bootstrap` `networkInterfaces` into a profile's candidate route list.
         * - Preserves all manually-added routes.
         * - Upserts auto-discovered routes keyed by normalized URL, enriching label/kind/priority.
         * - Keeps last probe latency/reachability metadata for matching URLs.
         */
        fun mergeDiscoveredInterfaces(
            existingRoutes: List<PortalRoute>,
            interfaces: List<NetworkInterfaceInfo>,
        ): List<PortalRoute> {
            val byUrl = LinkedHashMap<String, PortalRoute>()
            existingRoutes.forEach { route ->
                val norm = PortalUrlBuilder.normalizeBaseUrl(route.url) ?: route.url
                byUrl[norm] = route.copy(id = norm, url = norm)
            }

            val discoveredUrls = HashSet<String>()
            interfaces.forEach { iface ->
                val norm = PortalUrlBuilder.normalizeBaseUrl(iface.portalUrl) ?: return@forEach
                discoveredUrls.add(norm)
                val kind = RouteKind.fromWire(iface.kind)
                val priority = if (iface.priority > 0) iface.priority else kind.defaultPriority
                val existing = byUrl[norm]
                if (existing != null) {
                    byUrl[norm] = existing.copy(
                        label = iface.label.ifBlank { existing.label },
                        kind = kind,
                        priority = priority,
                    )
                } else {
                    byUrl[norm] = PortalRoute(
                        id = norm,
                        url = norm,
                        label = iface.label.ifBlank { kind.wireName },
                        kind = kind,
                        priority = priority,
                        autoDiscovered = true,
                    )
                }
            }

            // Drop stale auto-discovered routes that disappeared from server networkInterfaces
            val merged = byUrl.values.filter { route ->
                !route.autoDiscovered || route.url in discoveredUrls
            }

            return merged.sortedWith(
                compareBy<PortalRoute>({ it.effectivePriority() }, { it.url }),
            )
        }
    }

    val profiles: Flow<List<PortalProfile>> = preferencesStore.profilesFlow
    val activeProfile: Flow<PortalProfile?> = preferencesStore.activeProfileFlow
    val appSettings: Flow<AppSettings> = preferencesStore.appSettingsFlow
    val servicePrefsMap: Flow<Map<String, ServiceLocalPrefs>> = preferencesStore.servicePrefsMapFlow
    val trustedCerts: Flow<List<TrustedCertRecord>> = preferencesStore.trustedCertsFlow
    val activeCachedBootstrap: Flow<PortalBootstrapPayload?> = preferencesStore.activeCachedBootstrapFlow
    val networkChanges: Flow<Long> = routeProber.observeNetworkChanges()

    fun getActiveRoute(profile: PortalProfile?): PortalRoute? = profile?.resolveActiveRoute()

    fun resolveServiceUrl(service: PortalService, activeRouteUrl: String?): String? {
        if (service.isCustomUrl) return service.customUrl?.trim()
        val base = activeRouteUrl ?: return null
        return runCatching { PortalUrlBuilder.buildServiceUrl(service, base) }.getOrNull()
    }

    suspend fun pairFromInput(
        rawInput: String,
        profileNameOverride: String? = null,
        replaceActiveProfile: Boolean = true,
    ): Result<PairResult> {
        val parsed = PairingParser.parse(rawInput).getOrElse { return Result.failure(it) }
        val (bestProbe, rankedProbes) = routeProber.probeAndSelectBest(parsed.routes)

        val candidatesToTry = buildList {
            if (bestProbe != null) add(bestProbe.route)
            rankedProbes.filter { it.reachable && it.route.id != bestProbe?.route?.id }.forEach { add(it.route) }
            // Also try un-probed fallback in case /api/health timed out briefly on first connection
            if (isEmpty()) addAll(parsed.routes)
        }

        var chosenRoute: PortalRoute? = null
        var payload: PortalBootstrapPayload? = null
        var lastError: Throwable? = null

        for (candidate in candidatesToTry) {
            val res = apiClient.fetchBootstrap(candidate.url, fresh = true)
            if (res.isSuccess) {
                chosenRoute = candidate
                payload = res.getOrThrow()
                break
            } else {
                lastError = res.exceptionOrNull()
            }
        }

        if (chosenRoute == null || payload == null) {
            return Result.failure(
                lastError ?: PortalApiException(null, "Unable to reach Kata Portal on any candidate address"),
            )
        }

        val probedRoutes = rankedProbes.map { it.route }.ifEmpty { parsed.routes }
        val mergedRoutes = mergeDiscoveredInterfaces(probedRoutes, payload.networkInterfaces)
            .map { route ->
                if (route.id == chosenRoute.id) {
                    route.copy(reachable = true, lastCheckedAt = System.currentTimeMillis())
                } else {
                    route
                }
            }

        val resolvedActiveRoute = mergedRoutes.firstOrNull { it.id == chosenRoute.id } ?: mergedRoutes.first()
        val existingActive = if (replaceActiveProfile) preferencesStore.getActiveProfileSnapshot() else null

        val profile = PortalProfile(
            id = existingActive?.id ?: UUID.randomUUID().toString(),
            name = profileNameOverride?.trim()?.takeIf { it.isNotEmpty() }
                ?: parsed.title
                ?: payload.title.takeIf { it.isNotBlank() }
                ?: "Kata Portal",
            routes = mergedRoutes,
            selectionMode = RouteSelectionMode.AUTO,
            pinnedRouteId = null,
            activeRouteId = resolvedActiveRoute.id,
            createdAt = existingActive?.createdAt ?: System.currentTimeMillis(),
        )

        preferencesStore.upsertProfile(profile, makeActive = true)
        preferencesStore.saveCachedBootstrap(profile.id, payload)

        return Result.success(
            PairResult(
                profile = profile,
                activeRoute = resolvedActiveRoute,
                bootstrap = payload,
            ),
        )
    }

    suspend fun probeActiveProfileRoutes(): RouteProbeSummary? {
        val current = preferencesStore.getActiveProfileSnapshot() ?: return null
        if (current.routes.isEmpty()) return null

        val previousRoute = current.resolveActiveRoute()
        val (bestProbe, rankedResults) = routeProber.probeAndSelectBest(current.routes)
        val resultById = rankedResults.associateBy { it.route.id }

        val updatedRoutes = current.routes.map { route ->
            resultById[route.id]?.route ?: route
        }.sortedWith(compareBy<PortalRoute>({ it.effectivePriority() }, { it.url }))

        val nextActiveId = when (current.selectionMode) {
            RouteSelectionMode.MANUAL -> current.pinnedRouteId?.takeIf { id -> updatedRoutes.any { it.id == id } }
                ?: bestProbe?.route?.id
                ?: current.activeRouteId
            RouteSelectionMode.AUTO -> bestProbe?.route?.id
                ?: current.activeRouteId?.takeIf { id -> updatedRoutes.any { it.id == id } }
                ?: updatedRoutes.firstOrNull()?.id
        }

        val saved = preferencesStore.updateActiveProfile {
            it.copy(
                routes = updatedRoutes,
                activeRouteId = nextActiveId,
            )
        } ?: current.copy(routes = updatedRoutes, activeRouteId = nextActiveId)

        val nextRoute = saved.resolveActiveRoute()
        val routeChanged = previousRoute?.url != null && nextRoute?.url != null && previousRoute.url != nextRoute.url
        return RouteProbeSummary(
            profile = saved,
            activeRoute = nextRoute,
            previousRoute = previousRoute,
            routeChanged = routeChanged,
            results = rankedResults,
        )
    }

    suspend fun refreshBootstrap(
        forceFresh: Boolean = true,
        reprobeIfFailed: Boolean = true,
    ): Result<BootstrapRefreshResult> {
        var profile = preferencesStore.getActiveProfileSnapshot()
            ?: return Result.failure(IllegalStateException("No Portal profile configured"))
        val previousRoute = profile.resolveActiveRoute()
        var targetRoute = previousRoute
            ?: return Result.failure(IllegalStateException("No Portal routes configured"))

        var fetchResult = apiClient.fetchBootstrap(targetRoute.url, fresh = forceFresh)
        if (fetchResult.isFailure && reprobeIfFailed && profile.selectionMode == RouteSelectionMode.AUTO) {
            val probeSummary = probeActiveProfileRoutes()
            if (probeSummary != null) {
                profile = probeSummary.profile
                val probedBest = probeSummary.activeRoute
                if (probedBest != null && probedBest.url != targetRoute.url) {
                    targetRoute = probedBest
                    fetchResult = apiClient.fetchBootstrap(targetRoute.url, fresh = forceFresh)
                }
            }
        }

        val payload = fetchResult.getOrElse { return Result.failure(it) }
        val mergedRoutes = mergeDiscoveredInterfaces(profile.routes, payload.networkInterfaces).map { route ->
            if (route.id == targetRoute.id) {
                route.copy(reachable = true, lastCheckedAt = System.currentTimeMillis())
            } else {
                route
            }
        }

        val updatedProfile = preferencesStore.updateActiveProfile { current ->
            current.copy(
                name = if (current.name.isBlank()) payload.title.ifBlank { "Kata Portal" } else current.name,
                routes = mergedRoutes,
                activeRouteId = targetRoute.id,
            )
        } ?: profile.copy(routes = mergedRoutes, activeRouteId = targetRoute.id)

        preferencesStore.saveCachedBootstrap(updatedProfile.id, payload)
        val activeRoute = updatedProfile.resolveActiveRoute() ?: targetRoute
        val routeChanged = previousRoute?.url != null && previousRoute.url != activeRoute.url

        return Result.success(
            BootstrapRefreshResult(
                payload = payload,
                profile = updatedProfile,
                activeRoute = activeRoute,
                previousRoute = previousRoute,
                routeChanged = routeChanged,
            ),
        )
    }

    suspend fun setRouteSelectionMode(
        mode: RouteSelectionMode,
        pinnedRouteId: String? = null,
    ): PortalProfile? {
        return preferencesStore.updateActiveProfile { current ->
            val resolvedPin = when (mode) {
                RouteSelectionMode.AUTO -> null
                RouteSelectionMode.MANUAL -> pinnedRouteId
                    ?: current.pinnedRouteId
                    ?: current.activeRouteId
                    ?: current.routes.firstOrNull()?.id
            }
            current.copy(
                selectionMode = mode,
                pinnedRouteId = resolvedPin,
                activeRouteId = resolvedPin ?: current.activeRouteId,
            )
        }
    }

    suspend fun selectManualRoute(routeId: String): PortalProfile? =
        setRouteSelectionMode(RouteSelectionMode.MANUAL, pinnedRouteId = routeId)

    suspend fun addRoute(
        rawUrl: String,
        label: String? = null,
        kind: RouteKind = RouteKind.CUSTOM,
    ): Result<PortalProfile> {
        val normalized = PortalUrlBuilder.normalizeBaseUrl(rawUrl)
            ?: return Result.failure(IllegalArgumentException("Invalid Portal URL: $rawUrl"))
        val updated = preferencesStore.updateActiveProfile { current ->
            val filtered = current.routes.filterNot { it.url == normalized }
            val added = PortalRoute(
                id = normalized,
                url = normalized,
                label = label?.trim().orEmpty(),
                kind = kind,
                priority = kind.defaultPriority,
                autoDiscovered = false,
            )
            current.copy(
                routes = (filtered + added).sortedWith(compareBy({ it.effectivePriority() }, { it.url })),
            )
        } ?: return Result.failure(IllegalStateException("No active profile"))
        return Result.success(updated)
    }

    suspend fun removeRoute(routeId: String): PortalProfile? {
        return preferencesStore.updateActiveProfile { current ->
            val remaining = current.routes.filterNot { it.id == routeId }
            val nextPin = current.pinnedRouteId?.takeIf { id -> remaining.any { it.id == id } }
            val nextActive = current.activeRouteId?.takeIf { id -> remaining.any { it.id == id } }
                ?: remaining.firstOrNull()?.id
            current.copy(
                routes = remaining,
                pinnedRouteId = nextPin,
                selectionMode = if (current.selectionMode == RouteSelectionMode.MANUAL && nextPin == null) {
                    RouteSelectionMode.AUTO
                } else {
                    current.selectionMode
                },
                activeRouteId = nextActive,
            )
        }
    }

    suspend fun switchProfile(profileId: String) = preferencesStore.setActiveProfileId(profileId)

    suspend fun renameProfile(profileId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        preferencesStore.updateProfile(profileId) { it.copy(name = trimmed) }
    }

    suspend fun deleteProfile(profileId: String) = preferencesStore.deleteProfile(profileId)

    suspend fun discoverPorts(): Result<List<DiscoveredPort>> {
        val baseUrl = activeBaseUrl()
            ?: return Result.failure(IllegalStateException("No active Portal route"))
        return apiClient.discoverPorts(baseUrl).map { it.discovered }
    }

    suspend fun createService(input: ServiceInput): Result<PortalBootstrapPayload> {
        val (profile, baseUrl) = activeProfileAndUrl()
            ?: return Result.failure(IllegalStateException("No active Portal route"))
        return apiClient.createService(baseUrl, input).map { response ->
            val payload = response.toBootstrapPayload()
            preferencesStore.saveCachedBootstrap(profile.id, payload)
            payload
        }
    }

    suspend fun updateService(serviceId: String, input: ServiceInput): Result<PortalBootstrapPayload> {
        val (profile, baseUrl) = activeProfileAndUrl()
            ?: return Result.failure(IllegalStateException("No active Portal route"))
        return apiClient.updateService(baseUrl, serviceId, input).map { response ->
            val payload = response.toBootstrapPayload()
            preferencesStore.saveCachedBootstrap(profile.id, payload)
            payload
        }
    }

    suspend fun deleteService(serviceId: String): Result<PortalBootstrapPayload> {
        val (profile, baseUrl) = activeProfileAndUrl()
            ?: return Result.failure(IllegalStateException("No active Portal route"))
        return apiClient.deleteService(baseUrl, serviceId).onSuccess { payload ->
            preferencesStore.saveCachedBootstrap(profile.id, payload)
        }
    }

    suspend fun reorderServices(ids: List<String>): Result<PortalBootstrapPayload> {
        val (profile, baseUrl) = activeProfileAndUrl()
            ?: return Result.failure(IllegalStateException("No active Portal route"))
        return apiClient.reorderServices(baseUrl, ids).onSuccess { payload ->
            preferencesStore.saveCachedBootstrap(profile.id, payload)
        }
    }

    suspend fun updateServiceLocalPrefs(
        serviceId: String,
        transform: (ServiceLocalPrefs) -> ServiceLocalPrefs,
    ): ServiceLocalPrefs = preferencesStore.updateServiceLocalPrefs(serviceId, transform)

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings): AppSettings =
        preferencesStore.updateAppSettings(transform)

    suspend fun setAutoCheckUpdates(enabled: Boolean): AppSettings =
        preferencesStore.setAutoCheckUpdates(enabled)

    suspend fun setUpdateMirrorPrefix(prefix: String): AppSettings =
        preferencesStore.setUpdateMirrorPrefix(prefix)

    suspend fun setLastUpdateCheckAt(timestampMs: Long): AppSettings =
        preferencesStore.setLastUpdateCheckAt(timestampMs)

    suspend fun setIgnoredUpdateVersion(version: String): AppSettings =
        preferencesStore.setIgnoredUpdateVersion(version)

    suspend fun removeTrustedCert(host: String, sha256Fingerprint: String? = null) =
        preferencesStore.removeTrustedCert(host, sha256Fingerprint)

    private suspend fun activeBaseUrl(): String? =
        preferencesStore.getActiveProfileSnapshot()?.resolveActiveRoute()?.url

    private suspend fun activeProfileAndUrl(): Pair<PortalProfile, String>? {
        val profile = preferencesStore.getActiveProfileSnapshot() ?: return null
        val url = profile.resolveActiveRoute()?.url ?: return null
        return profile to url
    }
}
