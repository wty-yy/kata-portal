package io.katastack.portal.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.TrustedCertRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.portalDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kata_portal_preferences",
)

val PortalJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
    explicitNulls = false
}

class PortalPreferencesStore(
    private val dataStore: DataStore<Preferences>,
    private val json: Json = PortalJson,
) {
    constructor(context: Context) : this(context.applicationContext.portalDataStore)

    private object Keys {
        val PROFILES = stringPreferencesKey("profiles_json")
        val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
        val APP_SETTINGS = stringPreferencesKey("app_settings_json")
        val SERVICE_PREFS = stringPreferencesKey("service_local_prefs_json")
        val CACHED_BOOTSTRAPS = stringPreferencesKey("cached_bootstraps_json")
        val TRUSTED_CERTS = stringPreferencesKey("trusted_certs_json")
    }

    private val safePrefs: Flow<Preferences> = dataStore.data.catch { err ->
        if (err is IOException) {
            emit(emptyPreferences())
        } else {
            throw err
        }
    }

    val profilesFlow: Flow<List<PortalProfile>> = safePrefs.map { prefs ->
        decodeOrDefault(prefs[Keys.PROFILES], emptyList())
    }

    val activeProfileIdFlow: Flow<String?> = safePrefs.map { prefs ->
        prefs[Keys.ACTIVE_PROFILE_ID]
    }

    val activeProfileFlow: Flow<PortalProfile?> = combine(
        profilesFlow,
        activeProfileIdFlow,
    ) { profiles, activeId ->
        if (profiles.isEmpty()) {
            null
        } else {
            profiles.firstOrNull { it.id == activeId } ?: profiles.first()
        }
    }

    val appSettingsFlow: Flow<AppSettings> = safePrefs.map { prefs ->
        decodeOrDefault(prefs[Keys.APP_SETTINGS], AppSettings())
    }

    val servicePrefsMapFlow: Flow<Map<String, ServiceLocalPrefs>> = safePrefs.map { prefs ->
        decodeOrDefault(prefs[Keys.SERVICE_PREFS], emptyMap())
    }

    val trustedCertsFlow: Flow<List<TrustedCertRecord>> = safePrefs.map { prefs ->
        decodeOrDefault(prefs[Keys.TRUSTED_CERTS], emptyList())
    }

    private val cachedBootstrapsMapFlow: Flow<Map<String, PortalBootstrapPayload>> = safePrefs.map { prefs ->
        decodeOrDefault(prefs[Keys.CACHED_BOOTSTRAPS], emptyMap())
    }

    fun cachedBootstrapFlow(profileId: String): Flow<PortalBootstrapPayload?> =
        cachedBootstrapsMapFlow.map { it[profileId] }

    val activeCachedBootstrapFlow: Flow<PortalBootstrapPayload?> = combine(
        activeProfileFlow,
        cachedBootstrapsMapFlow,
    ) { profile, cacheMap ->
        profile?.let { cacheMap[it.id] }
    }

    suspend fun saveProfiles(profiles: List<PortalProfile>, activeProfileId: String? = null) {
        dataStore.edit { prefs ->
            prefs[Keys.PROFILES] = json.encodeToString(profiles)
            val resolvedActive = activeProfileId
                ?: prefs[Keys.ACTIVE_PROFILE_ID]?.takeIf { existing -> profiles.any { it.id == existing } }
                ?: profiles.firstOrNull()?.id
            if (resolvedActive != null) {
                prefs[Keys.ACTIVE_PROFILE_ID] = resolvedActive
            } else {
                prefs.remove(Keys.ACTIVE_PROFILE_ID)
            }
        }
    }

    suspend fun upsertProfile(profile: PortalProfile, makeActive: Boolean = false) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<PortalProfile>>(prefs[Keys.PROFILES], emptyList()).toMutableList()
            val idx = current.indexOfFirst { it.id == profile.id }
            if (idx >= 0) {
                current[idx] = profile
            } else {
                current.add(profile)
            }
            prefs[Keys.PROFILES] = json.encodeToString(current)
            if (makeActive || prefs[Keys.ACTIVE_PROFILE_ID].isNullOrBlank()) {
                prefs[Keys.ACTIVE_PROFILE_ID] = profile.id
            }
        }
    }

    suspend fun deleteProfile(profileId: String) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<PortalProfile>>(prefs[Keys.PROFILES], emptyList())
            val remaining = current.filterNot { it.id == profileId }
            prefs[Keys.PROFILES] = json.encodeToString(remaining)
            if (prefs[Keys.ACTIVE_PROFILE_ID] == profileId) {
                val nextId = remaining.firstOrNull()?.id
                if (nextId != null) {
                    prefs[Keys.ACTIVE_PROFILE_ID] = nextId
                } else {
                    prefs.remove(Keys.ACTIVE_PROFILE_ID)
                }
            }
            val caches = decodeOrDefault<Map<String, PortalBootstrapPayload>>(prefs[Keys.CACHED_BOOTSTRAPS], emptyMap())
                .toMutableMap()
            caches.remove(profileId)
            prefs[Keys.CACHED_BOOTSTRAPS] = json.encodeToString(caches)
        }
    }

    suspend fun setActiveProfileId(profileId: String) {
        dataStore.edit { prefs ->
            prefs[Keys.ACTIVE_PROFILE_ID] = profileId
        }
    }

    suspend fun updateProfile(
        profileId: String,
        transform: (PortalProfile) -> PortalProfile,
    ): PortalProfile? {
        var updated: PortalProfile? = null
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<PortalProfile>>(prefs[Keys.PROFILES], emptyList()).toMutableList()
            val idx = current.indexOfFirst { it.id == profileId }
            if (idx < 0) return@edit
            val next = transform(current[idx])
            current[idx] = next
            updated = next
            prefs[Keys.PROFILES] = json.encodeToString(current)
        }
        return updated
    }

    suspend fun updateActiveProfile(transform: (PortalProfile) -> PortalProfile): PortalProfile? {
        var updated: PortalProfile? = null
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<PortalProfile>>(prefs[Keys.PROFILES], emptyList()).toMutableList()
            if (current.isEmpty()) return@edit
            val activeId = prefs[Keys.ACTIVE_PROFILE_ID]
            val idx = current.indexOfFirst { it.id == activeId }.let { if (it >= 0) it else 0 }
            val next = transform(current[idx])
            current[idx] = next
            updated = next
            prefs[Keys.PROFILES] = json.encodeToString(current)
            prefs[Keys.ACTIVE_PROFILE_ID] = next.id
        }
        return updated
    }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        var result = AppSettings()
        dataStore.edit { prefs ->
            val current = decodeOrDefault(prefs[Keys.APP_SETTINGS], AppSettings())
            val next = transform(current).let { s ->
                s.copy(
                    maxKeepAliveCount = s.maxKeepAliveCount.coerceIn(
                        AppSettings.MIN_KEEP_ALIVE_COUNT,
                        AppSettings.MAX_KEEP_ALIVE_COUNT,
                    ),
                )
            }
            result = next
            prefs[Keys.APP_SETTINGS] = json.encodeToString(next)
        }
        return result
    }

    suspend fun setDefaultOpenFullscreen(enabled: Boolean): AppSettings =
        updateAppSettings { it.copy(defaultOpenFullscreen = enabled) }

    suspend fun setPauseBackgroundWebViews(enabled: Boolean): AppSettings =
        updateAppSettings { it.copy(pauseBackgroundWebViews = enabled) }

    suspend fun setAutoCheckUpdates(enabled: Boolean): AppSettings =
        updateAppSettings { it.copy(autoCheckUpdates = enabled) }

    suspend fun setUpdateMirrorPrefix(prefix: String): AppSettings =
        updateAppSettings { it.copy(updateMirrorPrefix = prefix.trim()) }

    suspend fun setLastUpdateCheckAt(timestampMs: Long): AppSettings =
        updateAppSettings { it.copy(lastUpdateCheckAt = timestampMs) }

    suspend fun setIgnoredUpdateVersion(version: String): AppSettings =
        updateAppSettings { it.copy(ignoredUpdateVersion = version.trim()) }

    suspend fun setServiceLocalPrefs(serviceId: String, servicePrefs: ServiceLocalPrefs) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<Map<String, ServiceLocalPrefs>>(prefs[Keys.SERVICE_PREFS], emptyMap())
                .toMutableMap()
            if (servicePrefs == ServiceLocalPrefs()) {
                current.remove(serviceId)
            } else {
                current[serviceId] = servicePrefs
            }
            prefs[Keys.SERVICE_PREFS] = json.encodeToString(current)
        }
    }

    suspend fun updateServiceLocalPrefs(
        serviceId: String,
        transform: (ServiceLocalPrefs) -> ServiceLocalPrefs,
    ): ServiceLocalPrefs {
        var result = ServiceLocalPrefs()
        dataStore.edit { prefs ->
            val current = decodeOrDefault<Map<String, ServiceLocalPrefs>>(prefs[Keys.SERVICE_PREFS], emptyMap())
                .toMutableMap()
            val next = transform(current[serviceId] ?: ServiceLocalPrefs())
            result = next
            if (next == ServiceLocalPrefs()) {
                current.remove(serviceId)
            } else {
                current[serviceId] = next
            }
            prefs[Keys.SERVICE_PREFS] = json.encodeToString(current)
        }
        return result
    }

    suspend fun saveCachedBootstrap(profileId: String, payload: PortalBootstrapPayload) {
        dataStore.edit { prefs ->
            val current = decodeOrDefault<Map<String, PortalBootstrapPayload>>(prefs[Keys.CACHED_BOOTSTRAPS], emptyMap())
                .toMutableMap()
            current[profileId] = payload
            prefs[Keys.CACHED_BOOTSTRAPS] = json.encodeToString(current)
        }
    }

    suspend fun getCachedBootstrap(profileId: String): PortalBootstrapPayload? =
        cachedBootstrapFlow(profileId).first()

    suspend fun addTrustedCert(record: TrustedCertRecord) {
        val normalizedHost = record.host.trim().lowercase()
        val normalizedFp = record.sha256Fingerprint.trim().uppercase()
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<TrustedCertRecord>>(prefs[Keys.TRUSTED_CERTS], emptyList())
                .filterNot {
                    it.host.equals(normalizedHost, ignoreCase = true) &&
                        it.sha256Fingerprint.equals(normalizedFp, ignoreCase = true)
                } + record.copy(host = normalizedHost, sha256Fingerprint = normalizedFp)
            prefs[Keys.TRUSTED_CERTS] = json.encodeToString(current)
        }
    }

    suspend fun removeTrustedCert(host: String, sha256Fingerprint: String? = null) {
        val normalizedHost = host.trim().lowercase()
        dataStore.edit { prefs ->
            val current = decodeOrDefault<List<TrustedCertRecord>>(prefs[Keys.TRUSTED_CERTS], emptyList())
            val remaining = current.filterNot { record ->
                record.host.equals(normalizedHost, ignoreCase = true) &&
                    (sha256Fingerprint == null || record.sha256Fingerprint.equals(sha256Fingerprint, ignoreCase = true))
            }
            prefs[Keys.TRUSTED_CERTS] = json.encodeToString(remaining)
        }
    }

    suspend fun clearTrustedCerts() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.TRUSTED_CERTS)
        }
    }

    suspend fun getTrustedCertsSnapshot(): List<TrustedCertRecord> = trustedCertsFlow.first()

    suspend fun getActiveProfileSnapshot(): PortalProfile? = activeProfileFlow.first()

    suspend fun getAppSettingsSnapshot(): AppSettings = appSettingsFlow.first()

    private inline fun <reified T> decodeOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(default)
    }
}
