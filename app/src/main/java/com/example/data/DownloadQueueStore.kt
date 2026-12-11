package com.example.data

import android.content.Context
import com.example.ui.ActiveDownloadItem
import com.example.ui.CompletedDownloadItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal class DownloadQueueStore(context: Context) {

    private val appContext = context.applicationContext
    private val fileLock = Any()

    private fun storeFile(): File = File(appContext.filesDir, STORE_FILE_NAME)

    fun load(): PersistedDownloadQueueState = synchronized(fileLock) {
        val file = storeFile()
        if (!file.exists() || file.length() <= 0L) {
            return@synchronized PersistedDownloadQueueState()
        }
        return@synchronized runCatching {
            val raw = file.readText(Charsets.UTF_8)
            if (raw.isBlank()) return@runCatching PersistedDownloadQueueState()
            val root = JSONObject(raw)

            val activeArr = root.optJSONArray("activeEntries")
            val activeEntries = ArrayList<PersistedActiveDownloadEntry>(activeArr?.length() ?: 0)
            if (activeArr != null) {
                for (i in 0 until activeArr.length()) {
                    val obj = activeArr.optJSONObject(i) ?: continue
                    deserializeActiveEntry(obj)?.let { activeEntries.add(it) }
                }
            }

            val compArr = root.optJSONArray("completedDownloads")
            val completedList = ArrayList<CompletedDownloadItem>(compArr?.length() ?: 0)
            if (compArr != null) {
                for (i in 0 until compArr.length()) {
                    val obj = compArr.optJSONObject(i) ?: continue
                    deserializeCompletedItem(obj)?.let { completedList.add(it) }
                }
            }

            PersistedDownloadQueueState(
                activeEntries = activeEntries,
                completedDownloads = completedList
            )
        }.getOrDefault(PersistedDownloadQueueState())
    }

    fun save(state: PersistedDownloadQueueState) = synchronized(fileLock) {
        runCatching {
            val dir = appContext.filesDir
            if (!dir.exists()) dir.mkdirs()

            val root = JSONObject()
            val activeArr = JSONArray()
            for (entry in state.activeEntries) {
                activeArr.put(serializeActiveEntry(entry))
            }
            root.put("version", 1)
            root.put("activeEntries", activeArr)

            val compArr = JSONArray()
            for (item in state.completedDownloads.take(MAX_COMPLETED_HISTORY)) {
                compArr.put(serializeCompletedItem(item))
            }
            root.put("completedDownloads", compArr)

            val target = storeFile()
            val tmp = File(dir, "$STORE_FILE_NAME.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (target.exists() && !tmp.renameTo(target)) {
                target.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            } else if (!target.exists()) {
                tmp.renameTo(target)
            }
        }
    }

    fun clear() = synchronized(fileLock) {
        runCatching { storeFile().delete() }
        runCatching { File(appContext.filesDir, "$STORE_FILE_NAME.tmp").delete() }
    }

    private fun serializeActiveEntry(entry: PersistedActiveDownloadEntry): JSONObject {
        val task = entry.task
        val item = entry.uiItem
        return JSONObject().apply {
            put("id", task.id)
            put("title", task.title)
            put("url", task.url)
            put("qualityLabel", task.qualityLabel)
            put("targetFolderLabel", task.targetFolderLabel)
            if (!task.customTreeUriSnapshot.isNullOrBlank()) {
                put("customTreeUriSnapshot", task.customTreeUriSnapshot)
            }
            put("createdAtMs", task.createdAtMs)
            put("status", entry.status.name)

            put("percent", item.percent)
            put("downloadedBytes", item.downloadedBytes)
            put("totalBytes", item.totalBytes)
            put("statusText", item.statusText)
            put("isQueued", item.isQueued)
            put("isWaitingNetwork", item.isWaitingNetwork)
            put("isPaused", item.isPaused)
            put("isFailed", item.isFailed)

            when (task) {
                is QueuedDownloadTask.Regular -> {
                    put("kind", "REGULAR")
                    if (!task.titleHint.isNullOrBlank()) put("titleHint", task.titleHint)
                    if (!task.capturedStreamUrl.isNullOrBlank()) put("capturedStreamUrl", task.capturedStreamUrl)
                    if (task.capturedHeaders.isNotEmpty()) {
                        put("capturedHeaders", serializeStringMap(task.capturedHeaders))
                    }
                }
                is QueuedDownloadTask.YouTube -> {
                    put("kind", "YOUTUBE")
                    if (!task.titleHint.isNullOrBlank()) put("titleHint", task.titleHint)
                    // Keep persisted JSON compact for cold restore (under 300 KB); larger responses re-extract cleanly from videoId
                    if (!task.capturedPlayerJson.isNullOrBlank() && task.capturedPlayerJson.length <= 300_000) {
                        put("capturedPlayerJson", task.capturedPlayerJson)
                    }
                    if (task.capturedStreams.isNotEmpty()) {
                        val sArr = JSONArray()
                        for (s in task.capturedStreams) {
                            sArr.put(
                                JSONObject().apply {
                                    put("url", s.url)
                                    put("itag", s.itag)
                                    put("height", s.height)
                                    put("mimeType", s.mimeType)
                                    put("isAudio", s.isAudio)
                                    put("contentLengthBytes", s.contentLengthBytes)
                                    if (s.headers.isNotEmpty()) {
                                        put("headers", serializeStringMap(s.headers))
                                    }
                                }
                            )
                        }
                        put("capturedStreams", sArr)
                    }
                }
            }
        }
    }

    private fun deserializeActiveEntry(obj: JSONObject): PersistedActiveDownloadEntry? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val url = obj.optString("url").takeIf { it.isNotBlank() } ?: return null
        val qualityLabel = obj.optString("qualityLabel").takeIf { it.isNotBlank() } ?: "720p"
        val title = obj.optString("title").takeIf { it.isNotBlank() } ?: "Download"
        val targetFolderLabel = obj.optString("targetFolderLabel")
            .takeIf { it.isNotBlank() }
            ?: VideoDownloadManager.PUBLIC_FOLDER_NAME
        val customTreeUriSnapshot = obj.optString("customTreeUriSnapshot").takeIf { it.isNotBlank() }
        val createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
        val kind = obj.optString("kind", "REGULAR")
        val titleHint = obj.optString("titleHint").takeIf { it.isNotBlank() }

        val task: QueuedDownloadTask = if (kind == "YOUTUBE") {
            val capturedJson = obj.optString("capturedPlayerJson").takeIf { it.isNotBlank() }
            val streamsArr = obj.optJSONArray("capturedStreams")
            val streams = ArrayList<CapturedYouTubeStream>(streamsArr?.length() ?: 0)
            if (streamsArr != null) {
                for (i in 0 until streamsArr.length()) {
                    val sObj = streamsArr.optJSONObject(i) ?: continue
                    val sUrl = sObj.optString("url").takeIf { it.isNotBlank() } ?: continue
                    streams.add(
                        CapturedYouTubeStream(
                            url = sUrl,
                            itag = sObj.optInt("itag", 0),
                            height = sObj.optInt("height", 0),
                            mimeType = sObj.optString("mimeType"),
                            isAudio = sObj.optBoolean("isAudio", false),
                            contentLengthBytes = sObj.optLong("contentLengthBytes", -1L),
                            headers = deserializeStringMap(sObj.optJSONObject("headers"))
                        )
                    )
                }
            }
            QueuedDownloadTask.YouTube(
                id = id,
                title = title,
                url = url,
                qualityLabel = qualityLabel,
                titleHint = titleHint,
                capturedPlayerJson = capturedJson,
                capturedStreams = streams,
                targetFolderLabel = targetFolderLabel,
                customTreeUriSnapshot = customTreeUriSnapshot,
                createdAtMs = createdAtMs
            )
        } else {
            QueuedDownloadTask.Regular(
                id = id,
                title = title,
                url = url,
                qualityLabel = qualityLabel,
                targetFolderLabel = targetFolderLabel,
                customTreeUriSnapshot = customTreeUriSnapshot,
                createdAtMs = createdAtMs,
                titleHint = titleHint,
                capturedStreamUrl = obj.optString("capturedStreamUrl").takeIf { it.isNotBlank() },
                capturedHeaders = deserializeStringMap(obj.optJSONObject("capturedHeaders"))
            )
        }

        val status = runCatching {
            PersistedDownloadStatus.valueOf(obj.optString("status", PersistedDownloadStatus.QUEUED.name))
        }.getOrDefault(PersistedDownloadStatus.QUEUED)

        val percent = obj.optInt("percent", 0).coerceIn(0, 100)
        val downloadedBytes = obj.optLong("downloadedBytes", 0L).coerceAtLeast(0L)
        val totalBytes = obj.optLong("totalBytes", -1L)
        val statusText = obj.optString("statusText").takeIf { it.isNotBlank() } ?: "Queued..."
        val isPaused = status == PersistedDownloadStatus.PAUSED
        val isFailed = status == PersistedDownloadStatus.FAILED
        val isWaitingNet = status == PersistedDownloadStatus.WAITING_NETWORK
        val isQueued = !isPaused && !isFailed

        val uiItem = ActiveDownloadItem(
            id = id,
            title = title,
            url = url,
            qualityLabel = qualityLabel,
            targetFolderName = targetFolderLabel,
            percent = percent,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedBytesPerSec = 0L,
            statusText = when (status) {
                PersistedDownloadStatus.RUNNING -> "Resuming download..."
                PersistedDownloadStatus.QUEUED -> if (statusText.isBlank()) "Queued..." else statusText
                PersistedDownloadStatus.WAITING_NETWORK -> statusText
                PersistedDownloadStatus.PAUSED -> "Paused"
                PersistedDownloadStatus.FAILED -> statusText
            },
            isQueued = isQueued,
            isWaitingNetwork = isWaitingNet,
            isPaused = isPaused,
            isFailed = isFailed
        )

        return PersistedActiveDownloadEntry(
            task = task,
            uiItem = uiItem,
            status = status
        )
    }

    private fun serializeCompletedItem(item: CompletedDownloadItem): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("title", item.title)
        put("fileName", item.fileName)
        put("qualityLabel", item.qualityLabel)
        put("folderName", item.folderName)
        if (!item.mediaUri.isNullOrBlank()) put("mediaUri", item.mediaUri)
        if (!item.filePath.isNullOrBlank()) put("filePath", item.filePath)
        put("totalBytes", item.totalBytes)
        put("completedAtMs", item.completedAtMs)
        put("isAudio", item.isAudio)
    }

    private fun deserializeCompletedItem(obj: JSONObject): CompletedDownloadItem? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val fileName = obj.optString("fileName").takeIf { it.isNotBlank() } ?: return null
        val title = obj.optString("title").takeIf { it.isNotBlank() } ?: fileName
        val qualityLabel = obj.optString("qualityLabel").takeIf { it.isNotBlank() } ?: "720p"
        val folderName = obj.optString("folderName").takeIf { it.isNotBlank() } ?: VideoDownloadManager.PUBLIC_FOLDER_NAME
        return CompletedDownloadItem(
            id = id,
            title = title,
            fileName = fileName,
            qualityLabel = qualityLabel,
            folderName = folderName,
            mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() },
            filePath = obj.optString("filePath").takeIf { it.isNotBlank() },
            totalBytes = obj.optLong("totalBytes", 0L).coerceAtLeast(0L),
            completedAtMs = obj.optLong("completedAtMs", System.currentTimeMillis()),
            isAudio = obj.optBoolean("isAudio", false)
        )
    }

    private fun serializeStringMap(map: Map<String, String>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v) }
    }

    private fun deserializeStringMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k)
            if (k.isNotBlank() && v.isNotBlank()) {
                out[k] = v
            }
        }
        return out
    }

    companion object {
        private const val STORE_FILE_NAME = "zing_download_queue_v1.json"
        private const val MAX_COMPLETED_HISTORY = 50
    }
}
