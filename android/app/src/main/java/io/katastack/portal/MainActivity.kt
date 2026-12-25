package io.katastack.portal

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.katastack.portal.model.AppLanguage
import io.katastack.portal.model.ThemeMode
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.i18n.resolvePortalStrings
import io.katastack.portal.ui.screens.PortalAppRoot
import io.katastack.portal.ui.theme.KataPortalTheme
import io.katastack.portal.webview.WebNotificationHelper
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: PortalViewModel by viewModels()

    private var pendingFilePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebNotifRequestId: String? = null
    private var customFullscreenView: View? = null
    private var customFullscreenCallback: WebChromeClient.CustomViewCallback? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val callback = pendingFilePathCallback
        pendingFilePathCallback = null
        if (callback == null) return@registerForActivityResult

        val uris = extractSelectedUris(result.resultCode, result.data)
        callback.onReceiveValue(uris)
    }

    private val webNotifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val requestId = pendingWebNotifRequestId
        pendingWebNotifRequestId = null
        if (requestId != null) {
            viewModel.resolveWebNotificationPermission(requestId, granted)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        wireWebViewBridges()
        observeExternalUrls()
        observeWebNotificationPermissions()
        handleIncomingIntent(intent)

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.appSettings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val langCode = when (uiState.appSettings.language) {
                AppLanguage.SYSTEM -> null
                AppLanguage.ZH -> "zh-CN"
                AppLanguage.EN -> "en"
            }
            val portalStrings = resolvePortalStrings(langCode)

            CompositionLocalProvider(LocalPortalStrings provides portalStrings) {
                KataPortalTheme(darkTheme = darkTheme) {
                    PortalAppRoot(
                        viewModel = viewModel,
                        uiState = uiState,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegroundChanged(true)
    }

    override fun onStop() {
        viewModel.onAppForegroundChanged(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.onTrimMemory(level)
    }

    override fun onDestroy() {
        clearPendingFileCallback()
        hideCustomFullscreenView()
        viewModel.webViewPool.setFileChooserHandler(null)
        viewModel.webViewPool.setExternalIntentHandler(null)
        viewModel.webViewPool.setFullscreenVideoHandlers(null, null)
        super.onDestroy()
    }

    private fun wireWebViewBridges() {
        viewModel.webViewPool.setFileChooserHandler { filePathCallback, fileChooserParams ->
            clearPendingFileCallback()
            pendingFilePathCallback = filePathCallback
            val chooserIntent = runCatching {
                fileChooserParams.createIntent().apply {
                    if (fileChooserParams.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
            }.getOrElse {
                Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    if (fileChooserParams.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    }
                }
            }
            runCatching {
                fileChooserLauncher.launch(chooserIntent)
                true
            }.getOrElse {
                clearPendingFileCallback()
                false
            }
        }

        viewModel.webViewPool.setExternalIntentHandler { externalIntent ->
            runCatching {
                startActivity(externalIntent)
                true
            }.getOrDefault(false)
        }

        viewModel.webViewPool.setFullscreenVideoHandlers(
            onShow = { customView, callback ->
                hideCustomFullscreenView()
                val decor = window.decorView as? FrameLayout ?: return@setFullscreenVideoHandlers
                customFullscreenView = customView
                customFullscreenCallback = callback
                decor.addView(
                    customView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            },
            onHide = {
                hideCustomFullscreenView()
            },
        )
    }

    private fun observeExternalUrls() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.externalUrlEvents.collect { url ->
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }
            }
        }
    }

    private fun observeWebNotificationPermissions() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.pendingWebNotifPermissionRequest.collect { request ->
                    if (request == null) return@collect
                    if (WebNotificationHelper.hasNotificationPermission(this@MainActivity)) {
                        viewModel.resolveWebNotificationPermission(request.requestId, true)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (pendingWebNotifRequestId != request.requestId) {
                            pendingWebNotifRequestId = request.requestId
                            webNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        viewModel.resolveWebNotificationPermission(request.requestId, false)
                    }
                }
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == WebNotificationHelper.ACTION_OPEN_WEB_NOTIFICATION) {
            val serviceId = intent.getStringExtra(WebNotificationHelper.EXTRA_SERVICE_ID)
            val notifId = intent.getStringExtra(WebNotificationHelper.EXTRA_NOTIFICATION_ID).orEmpty()
            if (!serviceId.isNullOrBlank()) {
                viewModel.handleWebNotificationTap(serviceId, notifId)
            }
            return
        }
        val data = intent.data ?: return
        if (data.scheme.equals("kataportal", ignoreCase = true) &&
            data.host.equals("pair", ignoreCase = true)
        ) {
            viewModel.handleDeepLinkUri(data.toString())
        }
    }

    private fun clearPendingFileCallback() {
        pendingFilePathCallback?.onReceiveValue(null)
        pendingFilePathCallback = null
    }

    private fun hideCustomFullscreenView() {
        val view = customFullscreenView
        val decor = window.decorView as? FrameLayout
        if (view != null && decor != null) {
            decor.removeView(view)
        }
        customFullscreenView = null
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenCallback = null
    }

    private fun extractSelectedUris(resultCode: Int, data: Intent?): Array<Uri>? {
        if (resultCode != Activity.RESULT_OK || data == null) return null

        val clipData = data.clipData
        if (clipData != null && clipData.itemCount > 0) {
            val uris = ArrayList<Uri>(clipData.itemCount)
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i)?.uri?.let { uris.add(it) }
            }
            if (uris.isNotEmpty()) return uris.toTypedArray()
        }

        WebChromeClient.FileChooserParams.parseResult(resultCode, data)?.let { parsed ->
            if (parsed.isNotEmpty()) return parsed
        }

        val single = data.data ?: data.dataString?.let { Uri.parse(it) }
        return single?.let { arrayOf(it) }
    }
}
