package io.katastack.portal.webview

import android.net.http.SslCertificate
import android.net.http.SslError
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.katastack.portal.data.PortalPreferencesStore
import io.katastack.portal.model.SslPromptRequest
import io.katastack.portal.model.SslTrustDecision
import io.katastack.portal.model.TrustedCertRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.DateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages user-confirmed per-host self-signed SSL certificate trust.
 * Never silently proceeds on an unrecognized certificate: untrusted errors are queued
 * into [pendingPrompt] until the user explicitly chooses Trust Once, Trust Permanently, or Cancel.
 */
class SslTrustStore(
    private val preferencesStore: PortalPreferencesStore,
) {
    private data class PendingEntry(
        val request: SslPromptRequest,
        val onProceed: () -> Unit,
        val onCancel: () -> Unit,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val persistentTrusted = ConcurrentHashMap<String, MutableSet<String>>()
    private val sessionTrusted = ConcurrentHashMap<String, MutableSet<String>>()

    private val queueLock = Any()
    private val pendingQueue = ArrayDeque<PendingEntry>()

    private val _pendingPrompt = MutableStateFlow<SslPromptRequest?>(null)
    val pendingPrompt: StateFlow<SslPromptRequest?> = _pendingPrompt.asStateFlow()

    private var observeJob: Job? = null

    fun startObserving(scope: CoroutineScope) {
        observeJob?.cancel()
        observeJob = scope.launch {
            preferencesStore.trustedCertsFlow.collect { records ->
                updatePersistedCertsSnapshot(records)
            }
        }
    }

    suspend fun loadPersistedCerts() {
        updatePersistedCertsSnapshot(preferencesStore.getTrustedCertsSnapshot())
    }

    fun updatePersistedCertsSnapshot(records: List<TrustedCertRecord>) {
        val grouped = HashMap<String, MutableSet<String>>()
        records.forEach { rec ->
            val host = rec.host.trim().lowercase(Locale.ROOT)
            val fp = rec.sha256Fingerprint.trim().uppercase(Locale.ROOT)
            if (host.isNotEmpty() && fp.isNotEmpty()) {
                grouped.getOrPut(host) { ConcurrentHashMap.newKeySet() }.add(fp)
            }
        }
        persistentTrusted.clear()
        persistentTrusted.putAll(grouped)
    }

    fun isTrusted(host: String, sha256Fingerprint: String): Boolean {
        val normalizedHost = host.trim().lowercase(Locale.ROOT)
        val normalizedFp = sha256Fingerprint.trim().uppercase(Locale.ROOT)
        if (normalizedHost.isEmpty() || normalizedFp.isEmpty()) return false
        return persistentTrusted[normalizedHost]?.contains(normalizedFp) == true ||
            sessionTrusted[normalizedHost]?.contains(normalizedFp) == true
    }

    fun requestDecision(
        serviceId: String,
        host: String,
        url: String,
        sslError: SslError,
        onProceed: () -> Unit,
        onCancel: () -> Unit,
    ) {
        val normalizedHost = host.trim().lowercase(Locale.ROOT)
        val cert = sslError.certificate
        val fingerprint = cert?.let { computeSha256Fingerprint(it) }.orEmpty()
        if (normalizedHost.isEmpty() || fingerprint.isEmpty()) {
            runOnMain(onCancel)
            return
        }

        if (isTrusted(normalizedHost, fingerprint)) {
            runOnMain(onProceed)
            return
        }

        val dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
        val request = SslPromptRequest(
            id = UUID.randomUUID().toString(),
            serviceId = serviceId,
            host = normalizedHost,
            url = url,
            sha256Fingerprint = fingerprint,
            subjectDn = cert?.issuedTo?.dName.orEmpty(),
            issuerDn = cert?.issuedBy?.dName.orEmpty(),
            validFrom = cert?.validNotBeforeDate?.let { dateFormat.format(it) }.orEmpty(),
            validUntil = cert?.validNotAfterDate?.let { dateFormat.format(it) }.orEmpty(),
            primaryError = sslError.primaryError,
            errorDescription = describeSslError(sslError.primaryError),
        )

        synchronized(queueLock) {
            // Re-check inside lock in case user just approved an identical prompt
            if (isTrusted(normalizedHost, fingerprint)) {
                runOnMain(onProceed)
                return
            }
            pendingQueue.addLast(PendingEntry(request, onProceed, onCancel))
            if (_pendingPrompt.value == null) {
                _pendingPrompt.value = pendingQueue.firstOrNull()?.request
            }
        }
    }

    suspend fun resolvePrompt(requestId: String, decision: SslTrustDecision) {
        val matchedEntries = mutableListOf<PendingEntry>()
        var targetRequest: SslPromptRequest? = null

        synchronized(queueLock) {
            val headIdx = pendingQueue.indexOfFirst { it.request.id == requestId }
            if (headIdx < 0) return
            val target = pendingQueue.removeAt(headIdx)
            targetRequest = target.request
            matchedEntries.add(target)

            val host = target.request.host
            val fp = target.request.sha256Fingerprint
            if (decision == SslTrustDecision.TRUST_ONCE || decision == SslTrustDecision.TRUST_PERMANENTLY) {
                sessionTrusted.getOrPut(host) { ConcurrentHashMap.newKeySet() }.add(fp)
            }
            if (decision == SslTrustDecision.TRUST_PERMANENTLY) {
                persistentTrusted.getOrPut(host) { ConcurrentHashMap.newKeySet() }.add(fp)
            }

            // Resolve any queued duplicate requests for the exact same (host, fingerprint)
            val iterator = pendingQueue.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                if (entry.request.host == host && entry.request.sha256Fingerprint == fp) {
                    matchedEntries.add(entry)
                    iterator.remove()
                }
            }

            _pendingPrompt.value = pendingQueue.firstOrNull()?.request
        }

        val resolved = targetRequest ?: return
        if (decision == SslTrustDecision.TRUST_PERMANENTLY) {
            preferencesStore.addTrustedCert(
                TrustedCertRecord(
                    host = resolved.host,
                    sha256Fingerprint = resolved.sha256Fingerprint,
                    subjectDn = resolved.subjectDn,
                    trustedAt = System.currentTimeMillis(),
                ),
            )
        }

        val proceed = decision != SslTrustDecision.CANCEL
        matchedEntries.forEach { entry ->
            runOnMain(if (proceed) entry.onProceed else entry.onCancel)
        }
    }

    suspend fun revokeTrustedCert(host: String, sha256Fingerprint: String? = null) {
        val normalizedHost = host.trim().lowercase(Locale.ROOT)
        if (sha256Fingerprint == null) {
            sessionTrusted.remove(normalizedHost)
            persistentTrusted.remove(normalizedHost)
        } else {
            val normalizedFp = sha256Fingerprint.trim().uppercase(Locale.ROOT)
            sessionTrusted[normalizedHost]?.remove(normalizedFp)
            persistentTrusted[normalizedHost]?.remove(normalizedFp)
        }
        preferencesStore.removeTrustedCert(normalizedHost, sha256Fingerprint)
    }

    fun clearSessionTrust() {
        sessionTrusted.clear()
    }

    fun cancelAllPending() {
        val toCancel = mutableListOf<PendingEntry>()
        synchronized(queueLock) {
            toCancel.addAll(pendingQueue)
            pendingQueue.clear()
            _pendingPrompt.value = null
        }
        toCancel.forEach { entry -> runOnMain(entry.onCancel) }
    }

    fun computeSha256Fingerprint(certificate: SslCertificate): String {
        val x509 = extractX509Certificate(certificate) ?: return ""
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256").digest(x509.encoded)
            digest.joinToString(":") { byte -> "%02X".format(Locale.ROOT, byte) }
        }.getOrDefault("")
    }

    private fun extractX509Certificate(certificate: SslCertificate): X509Certificate? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            certificate.x509Certificate?.let { return it }
        }
        val bundle = SslCertificate.saveState(certificate)
        val bytes = bundle.getByteArray("x509-certificate") ?: return null
        return runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            factory.generateCertificate(ByteArrayInputStream(bytes)) as? X509Certificate
        }.getOrNull()
    }

    private fun runOnMain(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action()
        } else {
            mainHandler.post(action)
        }
    }

    companion object {
        fun describeSslError(primaryError: Int): String = when (primaryError) {
            SslError.SSL_UNTRUSTED -> "Untrusted or self-signed certificate authority"
            SslError.SSL_EXPIRED -> "Certificate has expired"
            SslError.SSL_NOTYETVALID -> "Certificate is not yet valid"
            SslError.SSL_IDMISMATCH -> "Certificate hostname mismatch"
            SslError.SSL_DATE_INVALID -> "Certificate date is invalid"
            else -> "SSL certificate validation failed"
        }
    }
}
