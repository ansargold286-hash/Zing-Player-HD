package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object VideoCacheRepository {

    private const val CACHE_FILE_NAME = "zing_video_library_cache_v1.json"

    suspend fun loadCachedVideos(context: Context): List<VideoItem> = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, CACHE_FILE_NAME)
        if (!file.exists() || file.length() <= 0L) return@withContext emptyList()

        runCatching {
            val raw = file.readText()
            if (raw.isBlank()) return@runCatching emptyList()
            val array = JSONArray(raw)
            val result = ArrayList<VideoItem>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val title = obj.optString("title")
                val mediaUrl = obj.optString("mediaUrl")
                if (id.isBlank() || mediaUrl.isBlank()) continue
                val parsedUri = Uri.parse(mediaUrl)
                val durSec = obj.optLong("durationSec", 0L).coerceAtLeast(0L)
                val hasKnown = obj.optBoolean(
                    "hasKnownDuration",
                    obj.optString("durationText").let { it.isNotBlank() && it != "HD" }
                )
                result.add(
                    VideoItem(
                        id = id,
                        title = title.ifBlank { "Video.mp4" },
                        folderName = obj.optString("folderName").ifBlank { "Device Videos" },
                        isRecent = obj.optBoolean("isRecent", i < 6),
                        durationSec = durSec,
                        durationText = obj.optString("durationText").ifBlank { "HD" },
                        aspectHintPortrait = obj.optBoolean("aspectHintPortrait", false),
                        mediaUrl = mediaUrl,
                        thumbnail = ThumbnailSource.LocalVideoUri(parsedUri),
                        fallbackCaption = obj.optString("fallbackCaption").ifBlank { title },
                        isDeviceVideo = obj.optBoolean("isDeviceVideo", true),
                        hasKnownDuration = hasKnown
                    )
                )
            }
            result
        }.getOrElse { emptyList() }
    }

    suspend fun saveCachedVideos(context: Context, videos: List<VideoItem>) = withContext(Dispatchers.IO) {
        runCatching {
            val targetFile = File(context.filesDir, CACHE_FILE_NAME)
            val tempFile = File(context.filesDir, "$CACHE_FILE_NAME.tmp")
            val array = JSONArray()
            for (item in videos) {
                val obj = JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("folderName", item.folderName)
                    put("isRecent", item.isRecent)
                    put("durationSec", item.durationSec)
                    put("durationText", item.durationText)
                    put("aspectHintPortrait", item.aspectHintPortrait)
                    put("mediaUrl", item.mediaUrl)
                    put("fallbackCaption", item.fallbackCaption)
                    put("isDeviceVideo", item.isDeviceVideo)
                    put("hasKnownDuration", item.hasKnownDuration)
                }
                array.put(obj)
            }
            tempFile.writeText(array.toString())
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        }
    }

    suspend fun clearCache(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            File(context.filesDir, CACHE_FILE_NAME).delete()
        }
    }
}
