package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.TrackEntity
import com.example.ui.theme.CassetteFinishes
import kotlin.math.abs

data class ImportProgress(
    val processed: Int,
    val total: Int
)

data class ImportResult(
    val imported: List<TrackEntity>,
    val skippedCount: Int
)

sealed interface MetadataExtractionOutcome {
    data class Success(val track: TrackEntity) : MetadataExtractionOutcome
    data class Skipped(val reason: String) : MetadataExtractionOutcome
}

class AudioMetadataExtractor(private val context: Context) {

    fun extract(uri: Uri): MetadataExtractionOutcome {
        val retriever = MediaMetadataRetriever()
        var title = queryDisplayName(uri)
        var artist = "Unknown Artist"
        var album = "Local Cassette"
        var durationMs = 0L
        var colorHex = pickFinishForSeed(title).colorHex

        return try {
            retriever.setDataSource(context, uri)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            if (hasAudio == "no" || (mimeType != null && !mimeType.startsWith("audio/") && !mimeType.startsWith("application/ogg"))) {
                return MetadataExtractionOutcome.Skipped("Unsupported format")
            }

            val metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val metaDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val artBytes = retriever.embeddedPicture

            if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()
            if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()
            if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()
            durationMs = metaDuration?.toLongOrNull() ?: 0L

            colorHex = if (artBytes != null) {
                extractVibrantColorFromDownscaledArt(artBytes) ?: pickFinishForSeed("$title-$artist").colorHex
            } else {
                pickFinishForSeed("$title-$artist").colorHex
            }

            MetadataExtractionOutcome.Success(
                TrackEntity(
                    uriString = uri.toString(),
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    cassetteColorHex = colorHex,
                    tapeTypeLabel = if (durationMs > 240_000L) "C-90 // CHROME" else "C-60 // FERRIC",
                    isBundled = false
                )
            )
        } catch (_: SecurityException) {
            MetadataExtractionOutcome.Skipped("File access denied")
        } catch (_: Exception) {
            MetadataExtractionOutcome.Skipped("Unreadable or unsupported audio file")
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) {
                                return name.substringBeforeLast('.')
                            }
                        }
                    }
                }
            uri.lastPathSegment?.substringBeforeLast('.') ?: "Untitled Tape"
        } catch (_: Exception) {
            "Untitled Tape"
        }
    }

    /**
     * Dynamically downscales embedded cover art to <= 200x200px before sampling,
     * preventing OOM spikes during large library imports.
     */
    private fun extractVibrantColorFromDownscaledArt(bytes: ByteArray): Long? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_THUMBNAIL_PX, MAX_THUMBNAIL_PX)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        return try {
            var rSum = 0L
            var gSum = 0L
            var bSum = 0L
            var count = 0
            val stepX = (bmp.width / 8).coerceAtLeast(1)
            val stepY = (bmp.height / 8).coerceAtLeast(1)
            for (x in 0 until bmp.width step stepX) {
                for (y in 0 until bmp.height step stepY) {
                    val px = bmp.getPixel(x, y)
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    if (r + g + b > 70) {
                        rSum += r
                        gSum += g
                        bSum += b
                        count++
                    }
                }
            }
            if (count == 0) return null
            val r = (rSum / count).toInt().coerceIn(45, 230)
            val g = (gSum / count).toInt().coerceIn(45, 230)
            val b = (bSum / count).toInt().coerceIn(45, 230)
            (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
        } finally {
            bmp.recycle()
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        while (height / inSampleSize > reqHeight || width / inSampleSize > reqWidth) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun pickFinishForSeed(seed: String) =
        CassetteFinishes.all[abs(seed.hashCode()) % CassetteFinishes.all.size]

    companion object {
        private const val MAX_THUMBNAIL_PX = 200
    }
}
