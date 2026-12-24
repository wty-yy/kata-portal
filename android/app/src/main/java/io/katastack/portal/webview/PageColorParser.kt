package io.katastack.portal.webview

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure Kotlin CSS color parser (unit-testable without Android runtime).
 * Converts CSS hex / rgb() / rgba() / basic named colors into opaque ARGB Ints
 * suitable for seamless display-cutout edge blending, returning `null` for
 * transparent or near-transparent (alpha < 0.15) values.
 */
object PageColorParser {
    private const val MIN_VISIBLE_ALPHA = 0.15f
    private val RGB_FUNC_REGEX = Regex("""^rgba?\(\s*(.+?)\s*\)$""", RegexOption.IGNORE_CASE)

    fun parseCssColorToArgb(raw: String?): Int? {
        val text = raw?.trim()?.lowercase(Locale.ROOT) ?: return null
        if (text.isEmpty() || text == "transparent" || text == "none" ||
            text == "inherit" || text == "initial" || text == "unset"
        ) {
            return null
        }

        if (text == "white") return 0xFFFFFFFF.toInt()
        if (text == "black") return 0xFF000000.toInt()

        if (text.startsWith("#")) {
            return parseHexColor(text.substring(1))
        }

        val funcMatch = RGB_FUNC_REGEX.matchEntire(text)
        if (funcMatch != null) {
            return parseRgbFunction(funcMatch.groupValues[1])
        }

        return null
    }

    private fun parseHexColor(hex: String): Int? {
        if (!hex.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return when (hex.length) {
            3 -> {
                val r = hex[0].digitToInt(16) * 17
                val g = hex[1].digitToInt(16) * 17
                val b = hex[2].digitToInt(16) * 17
                opaqueArgb(r, g, b)
            }
            4 -> {
                // CSS Color 4 #RGBA
                val r = hex[0].digitToInt(16) * 17
                val g = hex[1].digitToInt(16) * 17
                val b = hex[2].digitToInt(16) * 17
                val a = (hex[3].digitToInt(16) * 17) / 255f
                if (a < MIN_VISIBLE_ALPHA) null else opaqueArgb(r, g, b)
            }
            6 -> {
                val r = hex.substring(0, 2).toInt(16)
                val g = hex.substring(2, 4).toInt(16)
                val b = hex.substring(4, 6).toInt(16)
                opaqueArgb(r, g, b)
            }
            8 -> {
                // Standard CSS #RRGGBBAA (last byte is alpha)
                val r = hex.substring(0, 2).toInt(16)
                val g = hex.substring(2, 4).toInt(16)
                val b = hex.substring(4, 6).toInt(16)
                val a = hex.substring(6, 8).toInt(16) / 255f
                if (a < MIN_VISIBLE_ALPHA) null else opaqueArgb(r, g, b)
            }
            else -> null
        }
    }

    private fun parseRgbFunction(body: String): Int? {
        val colorTokens: List<String>
        val alphaToken: String?

        if (body.contains(',')) {
            val parts = body.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size != 3 && parts.size != 4) return null
            colorTokens = parts.subList(0, 3)
            alphaToken = parts.getOrNull(3)
        } else {
            val slashParts = body.split('/')
            if (slashParts.size > 2) return null
            colorTokens = slashParts[0].trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
            if (colorTokens.size != 3) return null
            alphaToken = slashParts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        }

        val r = parseChannel(colorTokens[0]) ?: return null
        val g = parseChannel(colorTokens[1]) ?: return null
        val b = parseChannel(colorTokens[2]) ?: return null
        val alpha = if (alphaToken != null) parseAlpha(alphaToken) ?: return null else 1f
        if (alpha < MIN_VISIBLE_ALPHA) return null

        return opaqueArgb(r, g, b)
    }

    private fun parseChannel(token: String): Int? {
        return if (token.endsWith("%")) {
            val pct = token.dropLast(1).toFloatOrNull() ?: return null
            if (!pct.isFinite()) return null
            (pct / 100f * 255f).roundToInt().coerceIn(0, 255)
        } else {
            val value = token.toFloatOrNull() ?: return null
            if (!value.isFinite()) return null
            value.roundToInt().coerceIn(0, 255)
        }
    }

    private fun parseAlpha(token: String): Float? {
        return if (token.endsWith("%")) {
            val pct = token.dropLast(1).toFloatOrNull() ?: return null
            if (!pct.isFinite()) return null
            (pct / 100f).coerceIn(0f, 1f)
        } else {
            val value = token.toFloatOrNull() ?: return null
            if (!value.isFinite()) return null
            value.coerceIn(0f, 1f)
        }
    }

    private fun opaqueArgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}

/**
 * Lightweight `@JavascriptInterface` bridge receiving sampled top-edge page colors from
 * pooled WebViews. Marshals updates back onto the Android main thread safely.
 */
class KataPortalChromeBridge(
    private val onEdgeColorParsed: (Int) -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onEdgeColor(cssColor: String?) {
        val argb = PageColorParser.parseCssColorToArgb(cssColor) ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onEdgeColorParsed(argb)
        } else {
            mainHandler.post { onEdgeColorParsed(argb) }
        }
    }

    companion object {
        const val JS_INTERFACE_NAME = "__kataPortalColor"
    }
}

object EdgeColorSamplerJs {
    val SCRIPT: String = """
        (function() {
          var bridge = window.__kataPortalColor;
          if (!bridge || typeof bridge.onEdgeColor !== 'function') return;

          function isOpaqueEnough(c) {
            if (!c) return false;
            var s = String(c).trim().toLowerCase();
            if (!s || s === 'transparent' || s === 'none') return false;
            var m = s.match(/^rgba?\(([^)]+)\)$/);
            if (m) {
              var body = m[1];
              var alpha = 1;
              if (body.indexOf('/') !== -1) {
                var aStr = body.split('/')[1].trim();
                alpha = aStr.endsWith('%') ? parseFloat(aStr) / 100 : parseFloat(aStr);
              } else {
                var parts = body.split(',');
                if (parts.length >= 4) {
                  var aPart = parts[3].trim();
                  alpha = aPart.endsWith('%') ? parseFloat(aPart) / 100 : parseFloat(aPart);
                }
              }
              if (isNaN(alpha) || alpha < 0.15) return false;
            }
            return true;
          }

          function pickFromElement(el) {
            var cur = el;
            var hops = 0;
            while (cur && hops < 24) {
              if (cur.nodeType === 1) {
                try {
                  var bg = window.getComputedStyle(cur).backgroundColor;
                  if (isOpaqueEnough(bg)) return bg;
                } catch (e) {}
              }
              cur = cur.parentElement;
              hops++;
            }
            return null;
          }

          function sample() {
            var color = null;
            try {
              var w = Math.max(window.innerWidth || 0, 1);
              var pts = [[Math.floor(w / 2), 2], [4, 2]];
              for (var i = 0; i < pts.length && !color; i++) {
                var el = document.elementFromPoint(pts[i][0], pts[i][1]);
                if (el) color = pickFromElement(el);
              }
              if (!color && document.body) color = pickFromElement(document.body);
              if (!color && document.documentElement) color = pickFromElement(document.documentElement);
              if (!color) {
                var metas = document.querySelectorAll('meta[name="theme-color"]');
                for (var j = 0; j < metas.length; j++) {
                  var mc = metas[j].getAttribute('content');
                  if (isOpaqueEnough(mc)) { color = mc; break; }
                }
              }
            } catch (e) {}
            if (color) {
              try { bridge.onEdgeColor(color); } catch (e) {}
            }
          }

          window.__kataPortalSampleEdgeColor = sample;
          sample();

          if (!window.__kataPortalColorObs && typeof MutationObserver !== 'undefined') {
            var timer = null;
            var schedule = function() {
              if (timer) clearTimeout(timer);
              timer = setTimeout(sample, 120);
            };
            var obs = new MutationObserver(schedule);
            try {
              if (document.documentElement) {
                obs.observe(document.documentElement, {
                  attributes: true,
                  attributeFilter: ['class', 'style', 'data-theme', 'data-color-scheme']
                });
              }
              if (document.body) {
                obs.observe(document.body, {
                  attributes: true,
                  attributeFilter: ['class', 'style', 'data-theme', 'data-color-scheme']
                });
              }
              window.__kataPortalColorObs = obs;
            } catch (e) {}
          }
        })();
    """.trimIndent()
}
