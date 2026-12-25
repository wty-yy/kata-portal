package io.katastack.portal.webview

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.katastack.portal.R
import io.katastack.portal.service.KeepAliveForegroundService
import java.util.concurrent.ConcurrentHashMap

/**
 * Native Android notification channel & dispatch helper backing the WebView
 * `window.Notification` polyfill bridge. Completely separate from the silent
 * low-priority [KeepAliveForegroundService] channel.
 */
object WebNotificationHelper {
    const val CHANNEL_WEB_ALERTS = "kata_portal_web_alerts"
    const val ACTION_OPEN_WEB_NOTIFICATION = "io.katastack.portal.ACTION_OPEN_WEB_NOTIFICATION"
    const val EXTRA_SERVICE_ID = "extra_service_id"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private const val DEFAULT_CHANNEL_NAME = "Service Alerts"
    private const val DEFAULT_CHANNEL_DESC = "Notifications pushed by running Kata Portal web services."
    private const val MAIN_ACTIVITY_CLASS = "io.katastack.portal.MainActivity"

    fun ensureWebAlertsChannel(
        context: Context,
        name: String = DEFAULT_CHANNEL_NAME,
        description: String = DEFAULT_CHANNEL_DESC,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_WEB_ALERTS,
            name.ifBlank { DEFAULT_CHANNEL_NAME },
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            this.description = description.ifBlank { DEFAULT_CHANNEL_DESC }
            enableVibration(true)
            enableLights(true)
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return true
    }

    /**
     * Computes a stable positive Android notification ID so notifications sharing a `tag`
     * (e.g. Agent Monitor's `tag: "am-<paneKey>"`) update cleanly in place without spamming,
     * and never collide with [KeepAliveForegroundService.NOTIFICATION_ID].
     */
    fun computeNotificationId(
        serviceId: String,
        tag: String?,
        notifId: String,
    ): Int {
        val cleanTag = tag?.trim().orEmpty()
        val key = if (cleanTag.isNotEmpty()) {
            "$serviceId:tag:$cleanTag"
        } else {
            "$serviceId:id:$notifId"
        }
        val positive = key.hashCode() and 0x7FFFFFFF
        return if (positive == 0 || positive == KeepAliveForegroundService.NOTIFICATION_ID) {
            positive + 10_000
        } else {
            positive
        }
    }

    @SuppressLint("MissingPermission")
    fun showWebNotification(
        context: Context,
        serviceId: String,
        serviceName: String,
        notifId: String,
        title: String,
        body: String,
        tag: String?,
        silent: Boolean,
    ): Boolean {
        val appCtx = context.applicationContext
        val notifManager = appCtx.getSystemService(NotificationManager::class.java)
        if (notifManager?.getNotificationChannel(CHANNEL_WEB_ALERTS) == null) {
            ensureWebAlertsChannel(appCtx)
        }
        if (!hasNotificationPermission(appCtx)) {
            return false
        }

        val androidNotifId = computeNotificationId(serviceId, tag, notifId)
        val launchIntent = Intent(ACTION_OPEN_WEB_NOTIFICATION).apply {
            setClassName(appCtx.packageName, MAIN_ACTIVITY_CLASS)
            addFlags(
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK,
            )
            putExtra(EXTRA_SERVICE_ID, serviceId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }

        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            androidNotifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cleanTitle = title.trim().ifEmpty { serviceName.ifBlank { "Kata Portal" } }
        val cleanBody = body.trim()

        val builder = NotificationCompat.Builder(appCtx, CHANNEL_WEB_ALERTS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(cleanTitle)
            .setAutoCancel(true)
            .setPriority(if (silent) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setSilent(silent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        if (serviceName.isNotBlank()) {
            builder.setSubText(serviceName)
        }
        if (cleanBody.isNotEmpty()) {
            builder.setContentText(cleanBody)
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody))
        }

        return runCatching {
            NotificationManagerCompat.from(appCtx).notify(androidNotifId, builder.build())
            true
        }.getOrDefault(false)
    }

    fun cancelWebNotification(
        context: Context,
        serviceId: String,
        tag: String?,
        notifId: String,
    ) {
        val androidNotifId = computeNotificationId(serviceId, tag, notifId)
        runCatching {
            NotificationManagerCompat.from(context.applicationContext).cancel(androidNotifId)
        }
    }
}

/**
 * `@JavascriptInterface` bridge wired into every pooled WebView under `"__kataPortalNotify"`.
 */
class KataPortalNotifyBridge(
    private val context: Context,
    private val serviceId: String,
    private val serviceNameProvider: () -> String,
    private val isExplicitlyDeniedProvider: () -> Boolean,
    private val onPermissionRequested: (requestId: String) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val tagByNotifId = ConcurrentHashMap<String, String>()

    @JavascriptInterface
    fun getPermission(): String {
        if (WebNotificationHelper.hasNotificationPermission(context)) {
            return "granted"
        }
        return if (isExplicitlyDeniedProvider()) "denied" else "default"
    }

    @JavascriptInterface
    fun requestPermission(reqId: String?) {
        val cleanReqId = reqId?.trim().orEmpty()
        if (cleanReqId.isEmpty()) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onPermissionRequested(cleanReqId)
        } else {
            mainHandler.post { onPermissionRequested(cleanReqId) }
        }
    }

    @JavascriptInterface
    fun showNotification(
        notifId: String?,
        title: String?,
        body: String?,
        tag: String?,
        silent: Boolean,
    ): Boolean {
        val cleanId = notifId?.trim().orEmpty().ifEmpty { System.nanoTime().toString() }
        val cleanTag = tag?.trim().orEmpty()
        if (cleanTag.isNotEmpty()) {
            if (tagByNotifId.size > 128) {
                tagByNotifId.clear()
            }
            tagByNotifId[cleanId] = cleanTag
        }
        return WebNotificationHelper.showWebNotification(
            context = context,
            serviceId = serviceId,
            serviceName = serviceNameProvider(),
            notifId = cleanId,
            title = title.orEmpty(),
            body = body.orEmpty(),
            tag = cleanTag.ifEmpty { null },
            silent = silent,
        )
    }

    @JavascriptInterface
    fun closeNotification(notifId: String?) {
        val cleanId = notifId?.trim().orEmpty()
        if (cleanId.isEmpty()) return
        val tag = tagByNotifId.remove(cleanId)
        WebNotificationHelper.cancelWebNotification(
            context = context,
            serviceId = serviceId,
            tag = tag,
            notifId = cleanId,
        )
    }

    companion object {
        const val JS_INTERFACE_NAME = "__kataPortalNotify"
    }
}

/**
 * Standards-compliant W3C `window.Notification` polyfill injected at document start
 * so React/Vite web apps detect `window.Notification` immediately on boot.
 */
object WebNotificationPolyfillJs {
    val SCRIPT: String = """
        (function() {
          if (window.Notification && window.Notification.__kataPortalPolyfill) return;
          var seq = 0;
          var notifs = window.__kataPortalNotifs = window.__kataPortalNotifs || {};
          var notifOrder = window.__kataPortalNotifOrder = window.__kataPortalNotifOrder || [];
          var permResolvers = window.__kataPortalNotifyPermResolvers = window.__kataPortalNotifyPermResolvers || {};

          function getBridge() {
            return window.__kataPortalNotify || null;
          }

          function KataNotification(title, options) {
            if (!(this instanceof KataNotification)) {
              throw new TypeError("Failed to construct 'Notification': Please use the 'new' operator.");
            }
            var opts = options || {};
            var id = 'kp_n_' + (++seq) + '_' + Date.now();
            this._kpId = id;
            this._listeners = {};
            this.title = title == null ? '' : String(title);
            this.body = opts.body != null ? String(opts.body) : '';
            this.tag = opts.tag != null ? String(opts.tag) : '';
            this.icon = opts.icon != null ? String(opts.icon) : '';
            this.badge = opts.badge != null ? String(opts.badge) : '';
            this.dir = opts.dir != null ? String(opts.dir) : 'auto';
            this.lang = opts.lang != null ? String(opts.lang) : '';
            this.data = opts.data !== undefined ? opts.data : null;
            this.silent = Boolean(opts.silent);
            this.requireInteraction = Boolean(opts.requireInteraction);
            this.renotify = Boolean(opts.renotify);
            this.timestamp = typeof opts.timestamp === 'number' ? opts.timestamp : Date.now();
            this.onclick = null;
            this.onclose = null;
            this.onshow = null;
            this.onerror = null;

            notifs[id] = this;
            notifOrder.push(id);
            while (notifOrder.length > 64) {
              var evicted = notifOrder.shift();
              if (evicted && evicted !== id) delete notifs[evicted];
            }

            var self = this;
            var bridge = getBridge();
            var shown = false;
            if (bridge && typeof bridge.showNotification === 'function') {
              try {
                shown = Boolean(bridge.showNotification(id, self.title, self.body, self.tag, self.silent));
              } catch (e) {
                shown = false;
              }
            }
            setTimeout(function() {
              self._emit(shown ? 'show' : 'error');
            }, 0);
          }

          KataNotification.prototype._emit = function(type) {
            var evt = {
              type: type,
              target: this,
              currentTarget: this,
              preventDefault: function() {},
              stopPropagation: function() {}
            };
            var prop = this['on' + type];
            if (typeof prop === 'function') {
              try { prop.call(this, evt); } catch (e) {}
            }
            var list = this._listeners[type];
            if (list && list.length) {
              var copy = list.slice();
              for (var i = 0; i < copy.length; i++) {
                try { copy[i].call(this, evt); } catch (e) {}
              }
            }
          };

          KataNotification.prototype.addEventListener = function(type, listener) {
            if (typeof listener !== 'function') return;
            var key = String(type || '');
            if (!this._listeners[key]) this._listeners[key] = [];
            if (this._listeners[key].indexOf(listener) === -1) {
              this._listeners[key].push(listener);
            }
          };

          KataNotification.prototype.removeEventListener = function(type, listener) {
            var list = this._listeners[String(type || '')];
            if (!list) return;
            var idx = list.indexOf(listener);
            if (idx !== -1) list.splice(idx, 1);
          };

          KataNotification.prototype.dispatchEvent = function(event) {
            if (event && event.type) this._emit(String(event.type));
            return true;
          };

          KataNotification.prototype.close = function() {
            var id = this._kpId;
            delete notifs[id];
            var bridge = getBridge();
            if (bridge && typeof bridge.closeNotification === 'function') {
              try { bridge.closeNotification(id); } catch (e) {}
            }
            this._emit('close');
          };

          Object.defineProperty(KataNotification, 'permission', {
            get: function() {
              var bridge = getBridge();
              if (!bridge || typeof bridge.getPermission !== 'function') return 'denied';
              try {
                var p = String(bridge.getPermission() || 'default');
                return (p === 'granted' || p === 'denied' || p === 'default') ? p : 'default';
              } catch (e) {
                return 'default';
              }
            },
            configurable: true,
            enumerable: true
          });

          KataNotification.maxActions = 0;
          KataNotification.requestPermission = function(callback) {
            return new Promise(function(resolve) {
              var done = function(perm) {
                var val = (perm === 'granted' || perm === 'denied' || perm === 'default') ? perm : 'denied';
                if (typeof callback === 'function') {
                  try { callback(val); } catch (e) {}
                }
                resolve(val);
              };
              var bridge = getBridge();
              if (!bridge || typeof bridge.requestPermission !== 'function') {
                done('denied');
                return;
              }
              var reqId = 'kp_perm_' + (++seq) + '_' + Date.now();
              permResolvers[reqId] = done;
              try {
                bridge.requestPermission(reqId);
              } catch (e) {
                delete permResolvers[reqId];
                done('denied');
              }
            });
          };

          KataNotification.__kataPortalPolyfill = true;

          window.__kataPortalNotifyResolvePerm = function(reqId, perm) {
            var fn = permResolvers[reqId];
            if (fn) {
              delete permResolvers[reqId];
              fn(perm);
            }
          };

          window.__kataPortalNotifyClick = function(notifId) {
            try { window.dispatchEvent(new Event('focus')); } catch (e) {}
            var n = notifs[notifId];
            if (!n) return false;
            n._emit('click');
            return true;
          };

          try {
            Object.defineProperty(window, 'Notification', {
              value: KataNotification,
              configurable: true,
              writable: true
            });
          } catch (e) {
            window.Notification = KataNotification;
          }
        })();
    """.trimIndent()
}
