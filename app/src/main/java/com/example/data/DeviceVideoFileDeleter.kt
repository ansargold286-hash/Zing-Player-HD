package com.example.data

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import android.provider.MediaStore
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DeviceDeleteResult {
    data class Completed(
        val deletedIds: Set<String>,
        val failedIds: Set<String>
    ) : DeviceDeleteResult

    data class RequiresSystemConfirmation(
        val intentSender: IntentSender,
        val directlyDeletedIds: Set<String>,
        val pendingApprovalIds: Set<String>
    ) : DeviceDeleteResult
}

object DeviceVideoFileDeleter {

    suspend fun deleteVideosFromDevice(
        context: Context,
        videos: List<VideoItem>
    ): DeviceDeleteResult = withContext(Dispatchers.IO) {
        if (videos.isEmpty()) {
            return@withContext DeviceDeleteResult.Completed(emptySet(), emptySet())
        }

        val resolver = context.contentResolver
        val directlyDeletedIds = LinkedHashSet<String>()
        val failedIds = LinkedHashSet<String>()
        val approvalNeeded = ArrayList<Pair<String, Uri>>()
        var api29IntentSender: IntentSender? = null

        for (video in videos) {
            val uri = runCatching { Uri.parse(video.mediaUrl) }.getOrNull()
            if (uri == null) {
                failedIds.add(video.id)
                continue
            }

            if (uri.scheme.equals("file", ignoreCase = true)) {
                val path = uri.path
                val file = if (!path.isNullOrBlank()) File(path) else null
                val deleted = if (file != null && file.exists()) file.delete() else true
                if (deleted) {
                    if (!path.isNullOrBlank()) {
                        runCatching {
                            MediaScannerConnection.scanFile(context, arrayOf(path), null, null)
                        }
                    }
                    directlyDeletedIds.add(video.id)
                } else {
                    failedIds.add(video.id)
                }
                continue
            }

            if (uri.scheme.equals("content", ignoreCase = true)) {
                val dataPath = queryFilePath(context, uri)
                val existedInMediaStore = mediaStoreRowExists(context, uri)
                try {
                    val deletedRows = resolver.delete(uri, null, null)
                    val diskCleared = deleteBackingFileIfPresent(context, dataPath)
                    if (deletedRows > 0) {
                        runCatching { resolver.notifyChange(uri, null) }
                        directlyDeletedIds.add(video.id)
                    } else if (!existedInMediaStore && diskCleared) {
                        // Item already absent from MediaStore and filesystem
                        directlyDeletedIds.add(video.id)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        approvalNeeded.add(video.id to uri)
                    } else {
                        failedIds.add(video.id)
                    }
                } catch (sec: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        approvalNeeded.add(video.id to uri)
                    } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q &&
                        sec is RecoverableSecurityException
                    ) {
                        if (api29IntentSender == null) {
                            api29IntentSender = sec.userAction.actionIntent.intentSender
                        }
                        approvalNeeded.add(video.id to uri)
                    } else {
                        failedIds.add(video.id)
                    }
                } catch (_: Throwable) {
                    failedIds.add(video.id)
                }
                continue
            }

            failedIds.add(video.id)
        }

        if (approvalNeeded.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sender = runCatching {
                    MediaStore.createDeleteRequest(
                        resolver,
                        approvalNeeded.map { it.second }
                    ).intentSender
                }.getOrNull()

                if (sender != null) {
                    return@withContext DeviceDeleteResult.RequiresSystemConfirmation(
                        intentSender = sender,
                        directlyDeletedIds = directlyDeletedIds,
                        pendingApprovalIds = approvalNeeded.map { it.first }.toSet()
                    )
                }
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && api29IntentSender != null) {
                return@withContext DeviceDeleteResult.RequiresSystemConfirmation(
                    intentSender = api29IntentSender,
                    directlyDeletedIds = directlyDeletedIds,
                    pendingApprovalIds = approvalNeeded.map { it.first }.toSet()
                )
            }
            failedIds.addAll(approvalNeeded.map { it.first })
        }

        DeviceDeleteResult.Completed(
            deletedIds = directlyDeletedIds,
            failedIds = failedIds
        )
    }

    private fun queryFilePath(context: Context, uri: Uri): String? {
        return runCatching {
            @Suppress("DEPRECATION")
            val col = MediaStore.Video.Media.DATA
            context.contentResolver.query(uri, arrayOf(col), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun mediaStoreRowExists(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(BaseColumns._ID), null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    private fun deleteBackingFileIfPresent(context: Context, path: String?): Boolean {
        if (path.isNullOrBlank()) return true
        val file = File(path)
        if (!file.exists()) return true
        val deleted = runCatching { file.delete() }.getOrDefault(false)
        if (deleted) {
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(path), null, null) }
        }
        return deleted
    }
}
