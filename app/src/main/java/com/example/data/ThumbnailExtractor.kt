package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalVideoMetadata(
    val displayName: String,
    val durationSec: Long,
    val isPortrait: Boolean
)

object ThumbnailExtractor {

    private val frameCache = object : LruCache<String, Bitmap>(64) {}

    suspend fun extractFrame(context: Context, uri: Uri): Bitmap? {
        val key = uri.toString()
        frameCache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val systemThumb = runCatching {
                    context.contentResolver.loadThumbnail(uri, Size(360, 240), null)
                }.getOrNull()
                if (systemThumb != null) {
                    frameCache.put(key, systemThumb)
                    return@withContext systemThumb
                }
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                val scaled = raw?.let { bmp ->
                    val maxDim = 360
                    val ratio = maxOf(bmp.width, bmp.height).toFloat() / maxDim
                    if (ratio > 1.1f) {
                        Bitmap.createScaledBitmap(
                            bmp,
                            (bmp.width / ratio).toInt().coerceAtLeast(1),
                            (bmp.height / ratio).toInt().coerceAtLeast(1),
                            true
                        )
                    } else {
                        bmp
                    }
                }
                if (scaled != null) {
                    frameCache.put(key, scaled)
                }
                scaled
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    suspend fun extractMetadata(
        context: Context,
        uri: Uri,
        fallbackName: String? = null
    ): LocalVideoMetadata = withContext(Dispatchers.IO) {
        var displayName = fallbackName?.takeIf { it.isNotBlank() } ?: "Video.mp4"
        if (fallbackName.isNullOrBlank()) {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let {
                                displayName = it
                            }
                        }
                    }
                }
            }
        }

        val retriever = MediaMetadataRetriever()
        var durationSec = 0L
        var isPortrait = false
        try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            durationSec = (durMs / 1000L).coerceAtLeast(0L)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val effectiveWidth = if (rotation == 90 || rotation == 270) height else width
            val effectiveHeight = if (rotation == 90 || rotation == 270) width else height
            isPortrait = effectiveHeight > effectiveWidth && effectiveWidth > 0
        } catch (_: Throwable) {
            // Keep safe defaults
        } finally {
            runCatching { retriever.release() }
        }

        LocalVideoMetadata(
            displayName = displayName,
            durationSec = durationSec,
            isPortrait = isPortrait
        )
    }
}
