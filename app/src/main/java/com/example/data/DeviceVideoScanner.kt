package com.example.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

object DeviceVideoScanner {

    suspend fun queryAllDeviceVideos(
        context: Context,
        maxVideos: Int = 1500,
        initialBatchSize: Int = 18,
        onInitialBatch: (suspend (List<VideoItem>) -> Unit)? = null
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val list = ArrayList<VideoItem>(128)
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        var initialEmitted = false
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durIdx = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val bucketIdx = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val wIdx = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hIdx = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)

                var index = 0
                while (cursor.moveToNext() && list.size < maxVideos) {
                    coroutineContext.ensureActive()
                    if (idIdx < 0) continue
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val rawDurMs = if (durIdx >= 0) cursor.getLong(durIdx) else 0L
                    val bucket = if (bucketIdx >= 0) cursor.getString(bucketIdx) else null
                    val w = if (wIdx >= 0) cursor.getInt(wIdx) else 0
                    val h = if (hIdx >= 0) cursor.getInt(hIdx) else 0

                    val durMs = if (rawDurMs > 0L) rawDurMs else 0L
                    val hasKnownDuration = durMs > 0L
                    val durSec = if (hasKnownDuration) (durMs / 1000L).coerceAtLeast(1L) else 0L
                    val title = name?.takeIf { it.isNotBlank() } ?: "Video_$id.mp4"

                    list.add(
                        VideoItem(
                            id = "ms_$id",
                            title = title,
                            folderName = bucket?.takeIf { it.isNotBlank() } ?: "Device Videos",
                            isRecent = index < 6,
                            durationSec = durSec.coerceAtLeast(1L),
                            durationText = if (hasKnownDuration) formatDurationClock(durSec) else "HD",
                            aspectHintPortrait = h > w && w > 0,
                            mediaUrl = uri.toString(),
                            thumbnail = ThumbnailSource.LocalVideoUri(uri),
                            fallbackCaption = title,
                            isDeviceVideo = true,
                            hasKnownDuration = hasKnownDuration
                        )
                    )
                    index++

                    if (!initialEmitted && onInitialBatch != null && list.size >= initialBatchSize) {
                        initialEmitted = true
                        onInitialBatch(list.toList())
                    }
                }
            }
        }

        // Probe exact duration on IO thread for any newly added videos whose MediaStore DURATION is unindexed (<= 0).
        var probedCount = 0
        for (i in list.indices) {
            coroutineContext.ensureActive()
            val item = list[i]
            if (!item.hasKnownDuration && probedCount < 40) {
                probedCount++
                val detectedSec = probeDurationSeconds(context, Uri.parse(item.mediaUrl))
                if (detectedSec > 0L) {
                    list[i] = item.copy(
                        durationSec = detectedSec,
                        durationText = formatDurationClock(detectedSec),
                        hasKnownDuration = true
                    )
                }
            }
        }
        list
    }

    private fun probeDurationSeconds(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durMs > 0L) (durMs / 1000L).coerceAtLeast(1L) else 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
