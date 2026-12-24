package io.katastack.portal.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteProbeResult
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce

class RouteProber(
    private val context: Context? = null,
    private val probeUrlFn: suspend (url: String, timeoutMs: Long) -> Result<Long>,
) {
    constructor(
        context: Context,
        apiClient: PortalApiClient,
    ) : this(
        context = context.applicationContext,
        probeUrlFn = { url, timeoutMs ->
            apiClient.checkHealth(url, timeoutMs).map { it.second }
        },
    )

    companion object {
        const val DEFAULT_PROBE_TIMEOUT_MS = 2200L
        const val DEFAULT_TIE_THRESHOLD_MS = 20L

        /**
         * Selects the best reachable route:
         * 1. Fastest reachable route wins when latency difference exceeds [tieThresholdMs].
         * 2. Among near-tied fastest routes (within [tieThresholdMs]), breaks ties by route priority:
         *    easytier (8) > zerotier (10) > tailscale (15) > lan (20) > custom (50).
         */
        fun selectBestRoute(
            results: List<RouteProbeResult>,
            tieThresholdMs: Long = DEFAULT_TIE_THRESHOLD_MS,
        ): RouteProbeResult? {
            val reachable = results.filter { it.reachable }
            if (reachable.isEmpty()) return null
            val minLatency = reachable.minOf { it.latencyMs ?: Long.MAX_VALUE }
            val threshold = minLatency.saturatingAdd(tieThresholdMs.coerceAtLeast(0L))
            val contenders = reachable.filter { (it.latencyMs ?: Long.MAX_VALUE) <= threshold }
            return contenders.minWithOrNull(
                compareBy<RouteProbeResult>(
                    { it.route.effectivePriority() },
                    { it.latencyMs ?: Long.MAX_VALUE },
                    { it.route.url },
                ),
            )
        }

        /**
         * Ranks probe results with the winning best route first, followed by remaining
         * reachable routes (fastest/highest priority first) and unreachable routes last.
         */
        fun rankProbeResults(
            results: List<RouteProbeResult>,
            tieThresholdMs: Long = DEFAULT_TIE_THRESHOLD_MS,
        ): List<RouteProbeResult> {
            val best = selectBestRoute(results, tieThresholdMs)
            val rest = results
                .filterNot { best != null && it.route.id == best.route.id }
                .sortedWith(
                    compareBy<RouteProbeResult>(
                        { !it.reachable },
                        { it.latencyMs ?: Long.MAX_VALUE },
                        { it.route.effectivePriority() },
                        { it.route.url },
                    ),
                )
            return if (best != null) listOf(best) + rest else rest
        }

        private fun Long.saturatingAdd(other: Long): Long =
            if (this > Long.MAX_VALUE - other) Long.MAX_VALUE else this + other
    }

    suspend fun probeAll(
        routes: List<PortalRoute>,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    ): List<RouteProbeResult> = coroutineScope {
        if (routes.isEmpty()) return@coroutineScope emptyList()
        routes.map { route ->
            async {
                val now = System.currentTimeMillis()
                val res = probeUrlFn(route.url, timeoutMs)
                val latency = res.getOrNull()
                RouteProbeResult(
                    route = route.copy(
                        reachable = res.isSuccess,
                        lastLatencyMs = latency,
                        lastCheckedAt = now,
                    ),
                    reachable = res.isSuccess,
                    latencyMs = latency,
                    checkedAt = now,
                )
            }
        }.awaitAll()
    }

    suspend fun probeAndSelectBest(
        routes: List<PortalRoute>,
        timeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
        tieThresholdMs: Long = DEFAULT_TIE_THRESHOLD_MS,
    ): Pair<RouteProbeResult?, List<RouteProbeResult>> {
        val results = probeAll(routes, timeoutMs)
        val ranked = rankProbeResults(results, tieThresholdMs)
        val best = selectBestRoute(ranked, tieThresholdMs)
        return best to ranked
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Emits a timestamp whenever Android Wi-Fi, cellular, or VPN (EasyTier/ZeroTier/Tailscale)
     * connectivity changes, debounced to coalesce rapid multi-interface transitions.
     */
    @OptIn(FlowPreview::class)
    fun observeNetworkChanges(debounceMs: Long = 650L): Flow<Long> = callbackFlow {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            close()
            return@callbackFlow
        }

        // Remove NET_CAPABILITY_NOT_VPN so Android VpnService overlays (EasyTier/Tailscale/ZeroTier) trigger callbacks
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()

        var initialized = false
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (initialized) {
                    trySend(System.currentTimeMillis())
                } else {
                    initialized = true
                }
            }

            override fun onLost(network: Network) {
                initialized = true
                trySend(System.currentTimeMillis())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                if (initialized) {
                    trySend(System.currentTimeMillis())
                } else {
                    initialized = true
                }
            }
        }

        val registered = runCatching {
            cm.registerNetworkCallback(request, callback)
            true
        }.getOrDefault(false)

        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }.debounce(debounceMs)
}
