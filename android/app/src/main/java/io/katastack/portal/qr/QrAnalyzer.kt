package io.katastack.portal.qr

import android.graphics.ImageFormat
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap

/**
 * Zero-GMS CameraX ImageAnalysis analyzer powered by ZXing MultiFormatReader.
 * Extracts the Y luminance plane respecting OEM rowStride/pixelStride padding
 * and decodes QR codes reliably across dark and bright displays.
 */
class QrAnalyzer(
    private val minIntervalMs: Long = 150L,
    private val onQrDetected: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val reader = MultiFormatReader().apply {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
            put(DecodeHintType.TRY_HARDER, true)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
        setHints(hints)
    }

    @Volatile
    private var lastAnalyzedAtMs: Long = 0L

    @Volatile
    private var lastDeliveredText: String? = null

    @Volatile
    private var lastDeliveredAtMs: Long = 0L

    private var reusableYBuffer: ByteArray = ByteArray(0)

    fun resetDeduplication() {
        lastDeliveredText = null
        lastDeliveredAtMs = 0L
    }

    override fun analyze(image: ImageProxy) {
        try {
            val now = SystemClock.elapsedRealtime()
            if (now - lastAnalyzedAtMs < minIntervalMs) return
            lastAnalyzedAtMs = now

            if (image.format != ImageFormat.YUV_420_888 &&
                image.format != ImageFormat.YUV_422_888 &&
                image.format != ImageFormat.YUV_444_888
            ) {
                return
            }

            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0) return

            val yBytes = extractContiguousYPlane(image, width, height)
            val source = PlanarYUVLuminanceSource(
                yBytes,
                width,
                height,
                0,
                0,
                width,
                height,
                false,
            )

            val decodedText = decodeWithFallback(source) ?: return
            if (decodedText == lastDeliveredText && now - lastDeliveredAtMs < 2000L) {
                return
            }
            lastDeliveredText = decodedText
            lastDeliveredAtMs = now
            onQrDetected(decodedText)
        } catch (_: Throwable) {
            // Swallow transient decode/buffer errors so camera stream stays smooth
        } finally {
            image.close()
        }
    }

    private fun decodeWithFallback(source: PlanarYUVLuminanceSource): String? {
        reader.reset()
        try {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))?.text
        } catch (_: NotFoundException) {
            // Fallback to GlobalHistogramBinarizer for high-contrast screens / glare
        }
        reader.reset()
        return try {
            reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source)))?.text
        } catch (_: NotFoundException) {
            null
        }
    }

    private fun extractContiguousYPlane(image: ImageProxy, width: Int, height: Int): ByteArray {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val requiredSize = width * height

        if (reusableYBuffer.size != requiredSize) {
            reusableYBuffer = ByteArray(requiredSize)
        }

        buffer.rewind()
        if (pixelStride == 1 && rowStride == width) {
            buffer.get(reusableYBuffer, 0, requiredSize)
            return reusableYBuffer
        }

        val rowBuffer = ByteArray(rowStride)
        var dstOffset = 0
        for (row in 0 until height) {
            val remaining = buffer.remaining()
            if (remaining <= 0) break
            val bytesToRead = minOf(rowStride, remaining)
            buffer.get(rowBuffer, 0, bytesToRead)
            if (pixelStride == 1) {
                System.arraycopy(rowBuffer, 0, reusableYBuffer, dstOffset, minOf(width, bytesToRead))
                dstOffset += width
            } else {
                var col = 0
                var srcIdx = 0
                while (col < width && srcIdx < bytesToRead) {
                    reusableYBuffer[dstOffset++] = rowBuffer[srcIdx]
                    srcIdx += pixelStride
                    col++
                }
            }
        }
        return reusableYBuffer
    }
}
