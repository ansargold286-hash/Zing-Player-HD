package com.example.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DeviceVideoScanner {

    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "ts")

    suspend fun scanGrantedTreeFolder(
        context: Context,
        treeUri: Uri,
        maxVideos: Int = 80
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<VideoItem>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return@withContext emptyList()
        val rootFolderName = extractReadableFolderName(rootDocId)

        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to rootFolderName)
        var visitedDirs = 0

        while (queue.isNotEmpty() && results.size < maxVideos && visitedDirs < 20) {
            val (docId, folderLabel) = queue.removeFirst()
            visitedDirs++

            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )

            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                    while (cursor.moveToNext() && results.size < maxVideos) {
                        val childId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null

                        if (childId.isNullOrBlank()) continue

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            val subName = name?.takeIf { it.isNotBlank() } ?: folderLabel
                            queue.add(childId to subName)
                        } else if (isVideoFile(name, mime)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val displayName = name?.takeIf { it.isNotBlank() } ?: "Video.mp4"
                            val meta = ThumbnailExtractor.extractMetadata(context, docUri, displayName)
                            val dur = meta.durationSec.coerceAtLeast(1L)
                            results.add(
                                VideoItem(
                                    id = "device_${docUri.toString().hashCode()}",
                                    title = meta.displayName,
                                    folderName = folderLabel,
                                    isRecent = true,
                                    durationSec = dur,
                                    durationText = if (meta.durationSec > 0) formatDurationClock(meta.durationSec) else "HD",
                                    aspectHintPortrait = meta.isPortrait,
                                    mediaUrl = docUri.toString(),
                                    thumbnail = ThumbnailSource.LocalVideoUri(docUri),
                                    fallbackCaption = "Device Video: ${meta.displayName}",
                                    isUserAdded = true,
                                    isDeviceVideo = true
                                )
                            )
                        }
                    }
                }
            }
        }
        results
    }

    suspend fun buildItemFromLocalUri(
        context: Context,
        uri: Uri,
        folderName: String = "Gallery"
    ): VideoItem? = withContext(Dispatchers.IO) {
        val readable = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
        if (!readable) return@withContext null

        val meta = ThumbnailExtractor.extractMetadata(context, uri)
        val dur = meta.durationSec.coerceAtLeast(1L)
        VideoItem(
            id = "local_${uri.toString().hashCode()}",
            title = meta.displayName,
            folderName = folderName,
            isRecent = true,
            durationSec = dur,
            durationText = if (meta.durationSec > 0) formatDurationClock(meta.durationSec) else "GALLERY",
            aspectHintPortrait = meta.isPortrait,
            mediaUrl = uri.toString(),
            thumbnail = ThumbnailSource.LocalVideoUri(uri),
            fallbackCaption = "Gallery: ${meta.displayName}",
            isUserAdded = true,
            isDeviceVideo = true
        )
    }

    suspend fun queryAccessibleMediaStoreVideos(
        context: Context,
        maxVideos: Int = 40
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<VideoItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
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

                while (cursor.moveToNext() && list.size < maxVideos) {
                    if (idIdx < 0) continue
                    val id = cursor.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    val durMs = if (durIdx >= 0) cursor.getLong(durIdx) else 0L
                    val bucket = if (bucketIdx >= 0) cursor.getString(bucketIdx) else null
                    val w = if (wIdx >= 0) cursor.getInt(wIdx) else 0
                    val h = if (hIdx >= 0) cursor.getInt(hIdx) else 0
                    val durSec = (durMs / 1000L).coerceAtLeast(1L)
                    val title = name?.takeIf { it.isNotBlank() } ?: "Video_$id.mp4"
                    list.add(
                        VideoItem(
                            id = "ms_$id",
                            title = title,
                            folderName = bucket?.takeIf { it.isNotBlank() } ?: "Device Gallery",
                            isRecent = true,
                            durationSec = durSec,
                            durationText = if (durMs > 0L) formatDurationClock(durSec) else "HD",
                            aspectHintPortrait = h > w && w > 0,
                            mediaUrl = uri.toString(),
                            thumbnail = ThumbnailSource.LocalVideoUri(uri),
                            fallbackCaption = "Device Gallery: $title",
                            isUserAdded = true,
                            isDeviceVideo = true
                        )
                    )
                }
            }
        }
        list
    }

    private fun isVideoFile(name: String?, mimeType: String?): Boolean {
        if (mimeType != null && mimeType.startsWith("video/", ignoreCase = true)) {
            return true
        }
        val ext = name?.substringAfterLast('.', "")?.lowercase() ?: return false
        return ext in VIDEO_EXTENSIONS
    }

    private fun extractReadableFolderName(docId: String): String {
        val cleaned = docId.substringAfter(':', docId).substringAfterLast('/').trim()
        return cleaned.takeIf { it.isNotBlank() } ?: "Device Folder"
    }
}
