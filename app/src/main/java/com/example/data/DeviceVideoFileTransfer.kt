package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.SelectionClipboardMode
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class VideoTransferResult(
    val transferredVideos: List<VideoItem>,
    val removedSourceIds: Set<String>,
    val pendingSystemDeleteIds: Set<String> = emptySet(),
    val pendingDeleteIntentSender: IntentSender? = null,
    val failedCount: Int = 0
)

object DeviceVideoFileTransfer {

    suspend fun transferVideosToFolder(
        context: Context,
        mode: SelectionClipboardMode,
        sources: List<VideoItem>,
        destinationFolderName: String,
        destinationFolderVideos: List<VideoItem>
    ): VideoTransferResult = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) {
            return@withContext VideoTransferResult(emptyList(), emptySet())
        }

        val targetDir = resolveFileDirectoryForFolder(destinationFolderVideos)
        val targetRelativePath = if (targetDir == null) {
            resolveMediaStoreRelativePath(destinationFolderName, destinationFolderVideos)
        } else {
            null
        }

        val createdItems = ArrayList<VideoItem>(sources.size)
        val successfullyCopiedSources = ArrayList<VideoItem>(sources.size)
        var failedCount = 0

        for (src in sources) {
            val created = if (targetDir != null) {
                transferSingleToDirectory(
                    context = context,
                    mode = mode,
                    source = src,
                    destinationFolderName = destinationFolderName,
                    destinationDir = targetDir
                )
            } else {
                copySingleToMediaStore(
                    context = context,
                    source = src,
                    destinationFolderName = destinationFolderName,
                    relativePath = targetRelativePath ?: "${Environment.DIRECTORY_MOVIES}/$destinationFolderName/"
                )
            }

            if (created != null) {
                createdItems.add(created.first)
                if (!created.second) {
                    // second == true indicates source was already atomically moved on-disk
                    successfullyCopiedSources.add(src)
                }
            } else {
                failedCount++
            }
        }

        val removedSourceIds = LinkedHashSet<String>()
        var pendingSystemIds = emptySet<String>()
        var pendingSender: IntentSender? = null

        if (mode == SelectionClipboardMode.CUT) {
            // Add any sources whose backing file was moved atomically cleanly
            sources.forEach { src ->
                if (createdItems.any { it.title == src.title || it.id == "moved_${src.id}" } &&
                    src !in successfullyCopiedSources
                ) {
                    removedSourceIds.add(src.id)
                }
            }
            if (successfullyCopiedSources.isNotEmpty()) {
                when (val deleteRes = DeviceVideoFileDeleter.deleteVideosFromDevice(context, successfullyCopiedSources)) {
                    is DeviceDeleteResult.Completed -> {
                        removedSourceIds.addAll(deleteRes.deletedIds)
                    }
                    is DeviceDeleteResult.RequiresSystemConfirmation -> {
                        removedSourceIds.addAll(deleteRes.directlyDeletedIds)
                        pendingSystemIds = deleteRes.pendingApprovalIds
                        pendingSender = deleteRes.intentSender
                    }
                }
            }
        }

        VideoTransferResult(
            transferredVideos = createdItems,
            removedSourceIds = removedSourceIds,
            pendingSystemDeleteIds = pendingSystemIds,
            pendingDeleteIntentSender = pendingSender,
            failedCount = failedCount
        )
    }

    private fun resolveFileDirectoryForFolder(destinationFolderVideos: List<VideoItem>): File? {
        for (item in destinationFolderVideos) {
            val uri = runCatching { Uri.parse(item.mediaUrl) }.getOrNull() ?: continue
            if (uri.scheme.equals("file", ignoreCase = true)) {
                val parent = uri.path?.let { File(it).parentFile }
                if (parent != null && (parent.exists() || parent.mkdirs())) {
                    return parent
                }
            }
        }
        return null
    }

    private fun resolveMediaStoreRelativePath(
        destinationFolderName: String,
        destinationFolderVideos: List<VideoItem>
    ): String {
        for (item in destinationFolderVideos) {
            val rel = item.relativePath?.trim()
            if (!rel.isNullOrBlank()) {
                if (!rel.startsWith("/")) {
                    return if (rel.endsWith('/')) rel else "$rel/"
                }
                val idx = rel.indexOf("/Movies/", ignoreCase = true)
                if (idx >= 0) {
                    val sub = rel.substring(idx + 1).trimEnd('/')
                    return "$sub/"
                }
                val dcimIdx = rel.indexOf("/DCIM/", ignoreCase = true)
                if (dcimIdx >= 0) {
                    val sub = rel.substring(dcimIdx + 1).trimEnd('/')
                    return "$sub/"
                }
            }
        }
        val cleanName = destinationFolderName.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "Zing Player HD" }
        return "${Environment.DIRECTORY_MOVIES}/$cleanName/"
    }

    /**
     * Returns Pair(createdVideoItem, sourceAlreadyDeletedByAtomicMove).
     */
    private fun transferSingleToDirectory(
        context: Context,
        mode: SelectionClipboardMode,
        source: VideoItem,
        destinationFolderName: String,
        destinationDir: File
    ): Pair<VideoItem, Boolean>? {
        if (!destinationDir.exists() && !destinationDir.mkdirs()) return null
        val srcUri = runCatching { Uri.parse(source.mediaUrl) }.getOrNull() ?: return null
        val desiredName = extractSourceDisplayName(context, srcUri, source.title)
        val destFile = allocateUniqueFile(destinationDir, desiredName)

        if (mode == SelectionClipboardMode.CUT && srcUri.scheme.equals("file", ignoreCase = true)) {
            val srcPath = srcUri.path
            val srcFile = if (!srcPath.isNullOrBlank()) File(srcPath) else null
            if (srcFile != null && srcFile.exists()) {
                if (runCatching { srcFile.canonicalPath == destinationDir.canonicalPath }.getOrDefault(false) ||
                    runCatching { srcFile.parentFile?.canonicalPath == destinationDir.canonicalPath }.getOrDefault(false)
                ) {
                    return source to true
                }
                if (srcFile.renameTo(destFile) && destFile.exists()) {
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(srcFile.absolutePath, destFile.absolutePath),
                        arrayOf(mimeTypeForFileName(destFile.name)),
                        null
                    )
                    return buildTransferredVideoItem(
                        id = "moved_${source.id}",
                        file = destFile,
                        source = source,
                        folderName = destinationFolderName,
                        relativePath = destinationDir.absolutePath
                    ) to true
                }
            }
        }

        val copiedBytes = copyUriStreamToFile(context, srcUri, destFile)
        if (copiedBytes <= 0L || !destFile.exists() || destFile.length() <= 0L) {
            runCatching { destFile.delete() }
            return null
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(destFile.absolutePath),
            arrayOf(mimeTypeForFileName(destFile.name)),
            null
        )

        var sourceDeletedSynchronously = false
        if (mode == SelectionClipboardMode.CUT && srcUri.scheme.equals("file", ignoreCase = true)) {
            val srcFile = srcUri.path?.let { File(it) }
            if (srcFile != null && srcFile.exists() && srcFile.delete()) {
                sourceDeletedSynchronously = true
                MediaScannerConnection.scanFile(context, arrayOf(srcFile.absolutePath), null, null)
            }
        }

        return buildTransferredVideoItem(
            id = if (mode == SelectionClipboardMode.CUT) "moved_${source.id}" else "copy_${System.nanoTime()}",
            file = destFile,
            source = source,
            folderName = destinationFolderName,
            relativePath = destinationDir.absolutePath
        ) to sourceDeletedSynchronously
    }

    private fun copySingleToMediaStore(
        context: Context,
        source: VideoItem,
        destinationFolderName: String,
        relativePath: String
    ): Pair<VideoItem, Boolean>? {
        val srcUri = runCatching { Uri.parse(source.mediaUrl) }.getOrNull() ?: return null
        val displayName = extractSourceDisplayName(context, srcUri, source.title)
        val mime = mimeTypeForFileName(displayName)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val normalizedRel = if (relativePath.endsWith('/')) relativePath else "$relativePath/"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mime)
                put(MediaStore.Video.Media.RELATIVE_PATH, normalizedRel)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val bytes = try {
                val input = openSourceInputStream(context, srcUri)
                    ?: run {
                        resolver.delete(destUri, null, null)
                        return null
                    }
                var written = 0L
                input.use { ins ->
                    val out = resolver.openOutputStream(destUri)
                        ?: run {
                            resolver.delete(destUri, null, null)
                            return null
                        }
                    out.use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = ins.read(buf)
                            if (r <= 0) break
                            os.write(buf, 0, r)
                            written += r
                        }
                        os.flush()
                    }
                }
                if (written <= 0L) {
                    resolver.delete(destUri, null, null)
                    return null
                }
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                runCatching { resolver.notifyChange(destUri, null) }
                written
            } catch (_: Throwable) {
                runCatching { resolver.delete(destUri, null, null) }
                0L
            }
            if (bytes <= 0L) return null

            val msId = destUri.lastPathSegment?.toLongOrNull()
            val item = source.copy(
                id = if (msId != null) "ms_$msId" else "copy_${System.nanoTime()}",
                title = displayName,
                folderName = destinationFolderName,
                mediaUrl = destUri.toString(),
                thumbnail = ThumbnailSource.LocalVideoUri(destUri),
                fallbackCaption = displayName,
                relativePath = normalizedRel
            )
            return item to false
        }

        @Suppress("DEPRECATION")
        val rootDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            destinationFolderName
        )
        val fallbackDir = if (rootDir.exists() || rootDir.mkdirs()) {
            rootDir
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir, destinationFolderName).apply { mkdirs() }
        }
        val destFile = allocateUniqueFile(fallbackDir, displayName)
        val copied = copyUriStreamToFile(context, srcUri, destFile)
        if (copied <= 0L) {
            runCatching { destFile.delete() }
            return null
        }
        MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mime), null)
        return buildTransferredVideoItem(
            id = "copy_${System.nanoTime()}",
            file = destFile,
            source = source,
            folderName = destinationFolderName,
            relativePath = fallbackDir.absolutePath
        ) to false
    }

    private fun copyUriStreamToFile(context: Context, srcUri: Uri, destFile: File): Long {
        return runCatching {
            val ins = openSourceInputStream(context, srcUri) ?: return@runCatching 0L
            var total = 0L
            ins.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        total += read
                    }
                    output.flush()
                }
            }
            total
        }.getOrDefault(0L)
    }

    private fun openSourceInputStream(context: Context, srcUri: Uri) = when {
        srcUri.scheme.equals("file", ignoreCase = true) -> {
            val f = srcUri.path?.let { File(it) }
            if (f != null && f.exists()) FileInputStream(f) else null
        }
        srcUri.scheme.equals("content", ignoreCase = true) -> {
            context.contentResolver.openInputStream(srcUri)
        }
        else -> null
    }

    private fun extractSourceDisplayName(context: Context, srcUri: Uri, titleFallback: String): String {
        if (srcUri.scheme.equals("file", ignoreCase = true)) {
            val name = srcUri.path?.let { File(it).name }
            if (!name.isNullOrBlank()) return name
        } else if (srcUri.scheme.equals("content", ignoreCase = true)) {
            runCatching {
                context.contentResolver.query(
                    srcUri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val n = cursor.getString(0)
                        if (!n.isNullOrBlank()) return n
                    }
                }
            }
        }
        val clean = titleFallback.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().ifBlank { "video" }
        return if (clean.contains('.')) clean else "$clean.mp4"
    }

    private fun allocateUniqueFile(dir: File, desiredName: String): File {
        val candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val base = desiredName.substringBeforeLast('.', desiredName)
        val ext = desiredName.substringAfterLast('.', "mp4")
        var idx = 1
        while (idx < 1000) {
            val next = File(dir, "$base ($idx).$ext")
            if (!next.exists()) return next
            idx++
        }
        return File(dir, "${base}_${System.currentTimeMillis()}.$ext")
    }

    private fun buildTransferredVideoItem(
        id: String,
        file: File,
        source: VideoItem,
        folderName: String,
        relativePath: String
    ): VideoItem {
        val uri = Uri.fromFile(file)
        return source.copy(
            id = id,
            title = file.name,
            folderName = folderName,
            mediaUrl = uri.toString(),
            thumbnail = ThumbnailSource.LocalVideoUri(uri),
            fallbackCaption = file.name,
            isDeviceVideo = true,
            relativePath = relativePath
        )
    }

    private fun mimeTypeForFileName(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "mkv" -> "video/x-matroska"
            "m4v" -> "video/x-m4v"
            else -> "video/mp4"
        }
    }
}
