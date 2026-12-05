package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

object ThumbnailExtractor {

    // 16 MB memory-bounded cache holds ~120 scaled 320x200 thumbnails without causing GC/OOM pressure.
    private const val CACHE_BYTES = 16 * 1024 * 1024
    private const val THUMB_W = 320
    private const val THUMB_H = 200

    private val frameCache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount.coerceAtLeast(1024)
        }
    }

    private val failedKeys = ConcurrentHashMap.newKeySet<String>()
    private val decodeSemaphore = Semaphore(permits = 3)

    fun getCachedFrame(uri: Uri): Bitmap? = frameCache.get(uri.toString())

    suspend fun extractFrame(context: Context, uri: Uri): Bitmap? {
        val key = uri.toString()
        frameCache.get(key)?.let { return it }
        if (failedKeys.contains(key)) return null

        return try {
            decodeSemaphore.withPermit {
                frameCache.get(key)?.let { return@withPermit it }
                if (failedKeys.contains(key)) return@withPermit null

                withContext(Dispatchers.IO) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val signal = CancellationSignal()
                        val systemThumb = suspendCancellableCoroutine<Bitmap?> { cont ->
                            cont.invokeOnCancellation { signal.cancel() }
                            val result = runCatching {
                                context.contentResolver.loadThumbnail(uri, Size(THUMB_W, THUMB_H), signal)
                            }.getOrNull()
                            if (cont.isActive) {
                                cont.resume(result)
                            }
                        }
                        if (systemThumb != null) {
                            frameCache.put(key, systemThumb)
                            return@withContext systemThumb
                        }
                    }

                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val scaled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                0L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                THUMB_W,
                                THUMB_H
                            )
                        } else {
                            val raw = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: retriever.frameAtTime
                            raw?.let { bmp ->
                                val ratio = maxOf(bmp.width, bmp.height).toFloat() / THUMB_W.toFloat()
                                if (ratio > 1.15f) {
                                    val resized = Bitmap.createScaledBitmap(
                                        bmp,
                                        (bmp.width / ratio).toInt().coerceAtLeast(1),
                                        (bmp.height / ratio).toInt().coerceAtLeast(1),
                                        true
                                    )
                                    if (resized !== bmp) bmp.recycle()
                                    resized
                                } else {
                                    bmp
                                }
                            }
                        }
                        if (scaled != null) {
                            frameCache.put(key, scaled)
                        } else {
                            failedKeys.add(key)
                        }
                        scaled
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        failedKeys.add(key)
                        null
                    } finally {
                        withContext(NonCancellable) {
                            runCatching { retriever.release() }
                        }
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }
}
