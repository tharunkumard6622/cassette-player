package com.example.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.example.ui.theme.CassetteFinishes
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object CassetteArtworkGenerator {
    fun generateCassetteGradientPng(
        cassetteColorHex: Long,
        size: Int = 256
    ): ByteArray {
        val safeSize = size.coerceAtLeast(32)
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bitmap)
            drawVerticalBackdropGradient(canvas, safeSize.toFloat(), cassetteColorHex)
            compressPng(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private fun drawVerticalBackdropGradient(
        canvas: Canvas,
        sizePx: Float,
        cassetteColorHex: Long
    ) {
        val rawColor = cassetteColorHex.toInt()
        val isLight = CassetteFinishes.isLightColor(cassetteColorHex)

        // Match Theme.kt vibrantizeColor (minSaturation = 0.82f, minValue = 0.90f) and +28 deg secondary
        val vibrantPrimary = vibrantizeColorInt(rawColor, minSaturation = 0.82f, minValue = 0.90f, hueShiftDeg = 0f)
        val vibrantSecondary = vibrantizeColorInt(vibrantPrimary, minSaturation = 0.78f, minValue = 0.92f, hueShiftDeg = 28f)

        val topHighlight = blendColors(
            baseColor = vibrantPrimary,
            targetColor = Color.WHITE,
            fraction = if (isLight) 0.18f else 0.24f
        )
        val midHarmonic = blendColors(
            baseColor = vibrantPrimary,
            targetColor = vibrantSecondary,
            fraction = 0.42f
        )
        val bottomShade = blendColors(
            baseColor = vibrantSecondary,
            targetColor = Color.rgb(12, 13, 18),
            fraction = if (isLight) 0.34f else 0.56f
        )

        val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, sizePx * 0.22f, sizePx,
                intArrayOf(topHighlight, vibrantPrimary, midHarmonic, bottomShade),
                floatArrayOf(0f, 0.36f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, sizePx, sizePx, gradientPaint)
    }

    private fun vibrantizeColorInt(
        colorInt: Int,
        minSaturation: Float,
        minValue: Float,
        hueShiftDeg: Float
    ): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(colorInt, hsv)
        hsv[0] = ((hsv[0] + hueShiftDeg) % 360f + 360f) % 360f
        if (hsv[1] > 0.14f) {
            hsv[1] = maxOf(hsv[1], minSaturation).coerceIn(0f, 0.96f)
        }
        hsv[2] = maxOf(hsv[2], minValue).coerceIn(0f, 1f)
        return Color.HSVToColor(hsv)
    }

    private fun compressPng(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream(16_384)
        bitmap.compress(Bitmap.CompressFormat.PNG, 90, stream)
        return stream.toByteArray()
    }

    private fun blendColors(baseColor: Int, targetColor: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val r = (Color.red(baseColor) * (1f - t) + Color.red(targetColor) * t).roundToInt().coerceIn(0, 255)
        val g = (Color.green(baseColor) * (1f - t) + Color.green(targetColor) * t).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(baseColor) * (1f - t) + Color.blue(targetColor) * t).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}

/**
 * Bounded in-memory LRU cache for live media notification artwork.
 * Uses the track's embedded thumbnail when available, and falls back to a vibrant
 * gradient image in the active theme color when no thumbnail exists.
 */
object CassetteArtworkCache {
    private const val MAX_CACHE_BYTES = 4 * 1024 * 1024
    private const val MAX_GRADIENT_ENTRIES = 24
    private const val MEDIA_ARTWORK_SIZE_PX = 320

    private val cache = object : LruCache<String, ByteArray>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ByteArray): Int = value.size.coerceAtLeast(1)
    }

    private val gradientCache = LruCache<Long, ByteArray>(MAX_GRADIENT_ENTRIES)

    fun getCachedNotificationArtwork(
        uriString: String,
        cassetteColorHex: Long
    ): ByteArray? {
        return cache.get("$uriString|$cassetteColorHex")
    }

    fun getOrGenerateGradientArtwork(cassetteColorHex: Long): ByteArray {
        gradientCache.get(cassetteColorHex)?.let { return it }
        val generated = CassetteArtworkGenerator.generateCassetteGradientPng(
            cassetteColorHex = cassetteColorHex,
            size = MEDIA_ARTWORK_SIZE_PX
        )
        gradientCache.put(cassetteColorHex, generated)
        return generated
    }

    fun getOrResolveNotificationArtwork(
        context: Context,
        uriString: String,
        cassetteColorHex: Long
    ): ByteArray {
        val key = "$uriString|$cassetteColorHex"
        cache.get(key)?.let { return it }

        val resolved = extractEmbeddedThumbnail(context, uriString, MEDIA_ARTWORK_SIZE_PX)
            ?: getOrGenerateGradientArtwork(cassetteColorHex)
        cache.put(key, resolved)
        return resolved
    }

    fun clear() {
        cache.evictAll()
        gradientCache.evictAll()
    }

    private fun extractEmbeddedThumbnail(
        context: Context,
        uriString: String,
        maxSizePx: Int
    ): ByteArray? {
        if (uriString.isBlank() || uriString.startsWith("android.resource://")) {
            return null
        }
        val retriever = MediaMetadataRetriever()
        val rawEmbedded = try {
            retriever.setDataSource(context, Uri.parse(uriString))
            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
        if (rawEmbedded == null || rawEmbedded.isEmpty()) {
            return null
        }

        return downscaleThumbnailBytes(rawEmbedded, maxSizePx)
    }

    internal fun downscaleThumbnailBytes(rawBytes: ByteArray, maxSizePx: Int): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null
        }

        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= maxSizePx &&
            bounds.outHeight / (sampleSize * 2) >= maxSizePx
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return null

        var scaled: Bitmap? = null
        return try {
            val maxDim = max(decoded.width, decoded.height)
            val targetBitmap = if (maxDim > maxSizePx) {
                val scale = maxSizePx.toFloat() / maxDim.toFloat()
                val targetW = max(1, (decoded.width * scale).roundToInt())
                val targetH = max(1, (decoded.height * scale).roundToInt())
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also { scaled = it }
            } else {
                decoded
            }
            val stream = ByteArrayOutputStream(16_384)
            targetBitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
            val output = stream.toByteArray()
            if (output.isNotEmpty()) output else null
        } catch (_: Throwable) {
            null
        } finally {
            if (scaled != null && scaled !== decoded) {
                scaled?.recycle()
            }
            decoded.recycle()
        }
    }
}
