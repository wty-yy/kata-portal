package io.katastack.portal.model

import kotlinx.serialization.Serializable

val PORTAL_VALID_GROUPS: List<String> = listOf("core", "tools", "desktop", "other")

val PORTAL_VALID_ICONS: List<String> = listOf(
    "terminal",
    "activity",
    "chart",
    "calendar",
    "mail",
    "monitor",
    "globe",
    "server",
    "cpu",
    "database",
    "code",
    "folder",
    "wrench",
)

@Serializable
data class ServiceStatus(
    val online: Boolean = false,
    val statusCode: Int? = null,
    val latencyMs: Int? = null,
    val probeType: String = "http",
)

@Serializable
data class PortalService(
    val id: String,
    val name: String,
    val description: String = "",
    val port: Int = 80,
    val path: String = "/",
    val protocol: String = "http",
    val group: String = "tools",
    val icon: String = "globe",
    val pinned: Boolean = false,
    val embeddable: Boolean = true,
    val customUrl: String? = null,
    val status: ServiceStatus = ServiceStatus(),
) {
    val isCustomUrl: Boolean
        get() = !customUrl.isNullOrBlank()

    fun toServiceInput(pinnedOverride: Boolean = pinned): ServiceInput = ServiceInput(
        name = name,
        description = description,
        port = if (isCustomUrl) null else port,
        path = path,
        protocol = protocol,
        group = group,
        icon = icon,
        pinned = pinnedOverride,
        embeddable = embeddable,
        customUrl = customUrl,
    )
}

@Serializable
data class NetworkInterfaceInfo(
    val iface: String = "",
    val address: String = "",
    val kind: String = "other",
    val label: String = "",
    val priority: Int = 50,
    val portalUrl: String = "",
)

@Serializable
data class SystemStats(
    val hostname: String = "",
    val uptimeSec: Long = 0L,
    val cpus: Int = 0,
    val load1: Double = 0.0,
    val load5: Double = 0.0,
    val memUsedGB: Double = 0.0,
    val memTotalGB: Double = 0.0,
    val memPercent: Int = 0,
    val portalPort: Int = 1109,
)

@Serializable
data class PortalBootstrapPayload(
    val title: String = "Kata Portal",
    val subtitle: String = "",
    val services: List<PortalService> = emptyList(),
    val networkInterfaces: List<NetworkInterfaceInfo> = emptyList(),
    val system: SystemStats? = null,
    val checkedAt: String = "",
)

@Serializable
data class PortalHealthResponse(
    val ok: Boolean = false,
    val port: Int = 1109,
    val ts: Long = 0L,
)

@Serializable
data class PortalPairingPayload(
    val version: Int = 1,
    val title: String = "Kata Portal",
    val subtitle: String = "",
    val port: Int = 1109,
    val endpoints: List<NetworkInterfaceInfo> = emptyList(),
    val pairingUri: String = "",
)

@Serializable
data class DiscoveredPort(
    val port: Int,
    val processName: String = "service",
    val bind: String = "",
    val isHttp: Boolean = true,
    val statusCode: Int? = null,
    val title: String? = null,
    val embeddable: Boolean = true,
    val latencyMs: Int? = null,
)

@Serializable
data class DiscoverResponse(
    val discovered: List<DiscoveredPort> = emptyList(),
    val checkedAt: String = "",
)

@Serializable
data class ServiceInput(
    val name: String,
    val description: String = "",
    val port: Int? = null,
    val path: String = "/",
    val protocol: String = "http",
    val group: String = "tools",
    val icon: String = "globe",
    val pinned: Boolean = false,
    val embeddable: Boolean = true,
    val customUrl: String? = null,
)

@Serializable
data class ServiceMutationResponse(
    val service: PortalService? = null,
    val title: String = "Kata Portal",
    val subtitle: String = "",
    val services: List<PortalService> = emptyList(),
    val networkInterfaces: List<NetworkInterfaceInfo> = emptyList(),
    val system: SystemStats? = null,
    val checkedAt: String = "",
) {
    fun toBootstrapPayload(): PortalBootstrapPayload = PortalBootstrapPayload(
        title = title,
        subtitle = subtitle,
        services = services,
        networkInterfaces = networkInterfaces,
        system = system,
        checkedAt = checkedAt,
    )
}

@Serializable
enum class RouteKind(val defaultPriority: Int, val wireName: String) {
    EASYTIER(8, "easytier"),
    ZEROTIER(10, "zerotier"),
    TAILSCALE(15, "tailscale"),
    LAN(20, "lan"),
    CUSTOM(50, "custom");

    companion object {
        fun fromWire(raw: String?): RouteKind = when (raw?.trim()?.lowercase()) {
            "easytier" -> EASYTIER
            "zerotier" -> ZEROTIER
            "tailscale" -> TAILSCALE
            "lan" -> LAN
            else -> CUSTOM
        }
    }
}

@Serializable
data class PortalRoute(
    val id: String,
    val url: String,
    val label: String = "",
    val kind: RouteKind = RouteKind.CUSTOM,
    val priority: Int = kind.defaultPriority,
    val autoDiscovered: Boolean = false,
    val lastLatencyMs: Long? = null,
    val reachable: Boolean? = null,
    val lastCheckedAt: Long = 0L,
) {
    fun effectivePriority(): Int = if (priority > 0) priority else kind.defaultPriority

    fun displayLabel(): String = label.ifBlank {
        when (kind) {
            RouteKind.EASYTIER -> "EasyTier"
            RouteKind.ZEROTIER -> "ZeroTier"
            RouteKind.TAILSCALE -> "Tailscale"
            RouteKind.LAN -> "LAN"
            RouteKind.CUSTOM -> "Custom"
        }
    }
}

@Serializable
enum class RouteSelectionMode {
    AUTO,
    MANUAL,
}

@Serializable
data class PortalProfile(
    val id: String,
    val name: String = "Kata Portal",
    val routes: List<PortalRoute> = emptyList(),
    val selectionMode: RouteSelectionMode = RouteSelectionMode.AUTO,
    val pinnedRouteId: String? = null,
    val activeRouteId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun resolveActiveRoute(): PortalRoute? {
        if (routes.isEmpty()) return null
        if (selectionMode == RouteSelectionMode.MANUAL && pinnedRouteId != null) {
            routes.firstOrNull { it.id == pinnedRouteId }?.let { return it }
        }
        if (activeRouteId != null) {
            routes.firstOrNull { it.id == activeRouteId }?.let { return it }
        }
        return routes.firstOrNull { it.reachable == true } ?: routes.first()
    }
}

@Serializable
data class ServiceLocalPrefs(
    val openExternal: Boolean = false,
    val preferFullscreen: Boolean = false,
    val preferLandscape: Boolean = false,
    val keepActiveInBackground: Boolean = false,
)

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Serializable
enum class AppLanguage {
    SYSTEM,
    ZH,
    EN,
}

@Serializable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val maxKeepAliveCount: Int = DEFAULT_KEEP_ALIVE_COUNT,
    val autoReloadOnRouteSwitch: Boolean = false,
    val keepAliveNotificationEnabled: Boolean = false,
    val defaultOpenFullscreen: Boolean = false,
    val pauseBackgroundWebViews: Boolean = true,
    val autoCheckUpdates: Boolean = true,
    val updateMirrorPrefix: String = "",
    val lastUpdateCheckAt: Long = 0L,
    val ignoredUpdateVersion: String = "",
) {
    companion object {
        const val MIN_KEEP_ALIVE_COUNT = 2
        const val MAX_KEEP_ALIVE_COUNT = 12
        const val DEFAULT_KEEP_ALIVE_COUNT = 6
    }
}

data class WebViewSessionInfo(
    val serviceId: String,
    val serviceName: String,
    val icon: String = "globe",
    val loadedHost: String,
    val currentUrl: String,
    val pageTitle: String = "",
    val progress: Int = 100,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isLoading: Boolean = false,
    val needsRouteReload: Boolean = false,
    val lastUsedAt: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isCustomUrl: Boolean = false,
    val pageBackgroundColor: Int? = null,
    val keepActiveInBackground: Boolean = false,
)

data class WebNotificationPermissionRequest(
    val requestId: String,
    val serviceId: String,
)

data class SslPromptRequest(
    val id: String,
    val serviceId: String,
    val host: String,
    val url: String,
    val sha256Fingerprint: String,
    val subjectDn: String = "",
    val issuerDn: String = "",
    val validFrom: String = "",
    val validUntil: String = "",
    val primaryError: Int = 0,
    val errorDescription: String = "",
)

enum class SslTrustDecision {
    TRUST_ONCE,
    TRUST_PERMANENTLY,
    CANCEL,
}

@Serializable
data class TrustedCertRecord(
    val host: String,
    val sha256Fingerprint: String,
    val subjectDn: String = "",
    val trustedAt: Long = System.currentTimeMillis(),
)

data class RouteProbeResult(
    val route: PortalRoute,
    val reachable: Boolean,
    val latencyMs: Long?,
    val checkedAt: Long = System.currentTimeMillis(),
)

data class PairingData(
    val title: String? = null,
    val urls: List<String>,
    val routes: List<PortalRoute>,
)

sealed interface DownloadEvent {
    data class Started(val fileName: String) : DownloadEvent
    data class Failed(val message: String) : DownloadEvent
}
