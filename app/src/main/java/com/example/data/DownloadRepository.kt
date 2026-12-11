package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.DetectedMedia
import com.example.model.DownloadStatus
import com.example.model.DownloadTask
import com.example.model.SavedMediaItem
import com.example.network.MediaLinkExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class DownloadRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val _savedMedia = MutableStateFlow<List<SavedMediaItem>>(emptyList())
    val savedMedia: StateFlow<List<SavedMediaItem>> = _savedMedia.asStateFlow()

    private val metadataFile: File
        get() = File(context.filesDir, "litefetch_tasks.json")

    private val cacheDownloadDir: File
        get() = File(context.cacheDir, "litefetch_tmp").apply { mkdirs() }

    init {
        loadPersistedTasks()
        scope.launch { refreshSavedMedia() }
    }

    fun startDownload(media: DetectedMedia): String {
        val id = UUID.randomUUID().toString()
        val safeBase = MediaLinkExtractor.sanitizeTitle(media.title)
        val ext = media.extension.ifBlank { if (media.isAudioOnly) "m4a" else "mp4" }
        val uniqueSuffix = (System.currentTimeMillis() % 10000).toString()
        val fileName = "${safeBase}_${uniqueSuffix}.$ext"

        val task = DownloadTask(
            id = id,
            title = media.title,
            sourceUrl = media.sourcePageUrl,
            mediaUrl = media.url,
            fileName = fileName,
            extension = ext,
            mimeType = media.mimeType,
            qualityLabel = media.qualityLabel,
            downloadedBytes = 0L,
            totalBytes = media.sizeBytes,
            status = DownloadStatus.QUEUED,
            headers = media.headers
        )

        _tasks.update { listOf(task) + it }
        persistTasks()
        launchDownloadJob(task, isHls = media.isHlsPlaylist)
        return id
    }

    fun pauseDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
            } else it
        }
    }

    fun resumeDownload(taskId: String) {
        val task = _tasks.value.find { it.id == taskId } ?: return
        if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
            val isHls = task.mediaUrl.contains(".m3u8", ignoreCase = true)
            launchDownloadJob(task, isHls = isHls)
        }
    }

    fun cancelDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val tempFile = File(cacheDownloadDir, "$taskId.part")
        if (tempFile.exists()) tempFile.delete()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistTasks()
    }

    fun removeTaskRecord(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val tempFile = File(cacheDownloadDir, "$taskId.part")
        if (tempFile.exists()) tempFile.delete()
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistTasks()
    }

    private fun launchDownloadJob(initialTask: DownloadTask, isHls: Boolean) {
        activeJobs.remove(initialTask.id)?.cancel()
        val job = scope.launch {
            updateTask(initialTask.id) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING,
                    errorMessage = "",
                    speedBytesPerSec = 0L
                )
            }
            try {
                if (isHls) {
                    downloadHlsStream(initialTask)
                } else {
                    downloadDirectStream(initialTask)
                }
            } catch (_: CancellationException) {
                // Paused or cancelled cleanly
            } catch (e: Exception) {
                updateTask(initialTask.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = e.localizedMessage ?: "Download interrupted"
                    )
                }
            }
        }
        activeJobs[initialTask.id] = job
    }

    private suspend fun downloadDirectStream(task: DownloadTask) {
        val tempFile = File(cacheDownloadDir, "${task.id}.part")
        var existingBytes = if (tempFile.exists()) tempFile.length() else 0L

        val reqBuilder = Request.Builder().url(task.mediaUrl)
        task.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        if (!task.headers.containsKey("User-Agent")) {
            reqBuilder.header("User-Agent", MediaLinkExtractor.MOBILE_USER_AGENT)
        }
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        MediaLinkExtractor.httpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                if (response.code == 416 && existingBytes > 0L) {
                    // Range invalid; restart from 0
                    tempFile.delete()
                    existingBytes = 0L
                    throw IllegalStateException("Server rejected resume offset. Tap Retry.")
                }
                throw IllegalStateException("Server error HTTP ${response.code}")
            }

            val isPartial = response.code == 206
            if (!isPartial && existingBytes > 0L) {
                // Server ignored Range and sent full file
                existingBytes = 0L
            }

            val body = response.body ?: throw IllegalStateException("Empty download stream")
            val bodyLen = body.contentLength()
            val totalBytes = if (bodyLen > 0L) existingBytes + bodyLen else task.totalBytes

            updateTask(task.id) {
                it.copy(downloadedBytes = existingBytes, totalBytes = totalBytes)
            }

            FileOutputStream(tempFile, isPartial).use { output ->
                val buffer = ByteArray(32 * 1024)
                val input: InputStream = body.byteStream()
                var downloaded = existingBytes
                var windowBytes = 0L
                var windowStart = System.currentTimeMillis()

                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    windowBytes += read

                    val now = System.currentTimeMillis()
                    val elapsed = now - windowStart
                    if (elapsed >= 250L) {
                        val speed = (windowBytes * 1000L) / elapsed.coerceAtLeast(1L)
                        windowBytes = 0L
                        windowStart = now
                        updateTask(task.id) {
                            it.copy(
                                downloadedBytes = downloaded,
                                totalBytes = if (totalBytes > 0L) totalBytes else -1L,
                                speedBytesPerSec = speed
                            )
                        }
                    }
                }
                output.flush()
                val finalSize = tempFile.length()
                val savedLocation = exportFileToDeviceStorage(
                    sourceFile = tempFile,
                    fileName = task.fileName,
                    mimeType = task.mimeType,
                    isAudio = task.extension in setOf("mp3", "m4a", "aac", "ogg", "wav")
                )
                tempFile.delete()
                updateTask(task.id) {
                    it.copy(
                        downloadedBytes = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.COMPLETED,
                        localUriString = savedLocation.first,
                        filePath = savedLocation.second
                    )
                }
                refreshSavedMedia()
            }
        }
    }

    private suspend fun downloadHlsStream(task: DownloadTask) {
        val playlistText = fetchText(task.mediaUrl, task.headers)
        val lines = playlistText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        var mediaPlaylistUrl = task.mediaUrl
        var mediaLines = lines

        // If master playlist, pick highest bandwidth stream
        if (lines.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            var bestUrl: String? = null
            var bestBw = -1L
            for (i in lines.indices) {
                val line = lines[i]
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val bw = Regex("""BANDWIDTH=(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    val nextLine = lines.getOrNull(i + 1)
                    if (nextLine != null && !nextLine.startsWith("#") && bw >= bestBw) {
                        bestBw = bw
                        bestUrl = resolveRelativeUrl(task.mediaUrl, nextLine)
                    }
                }
            }
            if (bestUrl != null) {
                mediaPlaylistUrl = bestUrl
                mediaLines = fetchText(mediaPlaylistUrl, task.headers).lines().map { it.trim() }.filter { it.isNotEmpty() }
            }
        }

        if (mediaLines.any { it.startsWith("#EXT-X-KEY") && !it.contains("METHOD=NONE") }) {
            throw IllegalStateException("This HLS stream is DRM/AES encrypted and cannot be saved.")
        }

        val segmentUrls = mediaLines
            .filter { !it.startsWith("#") }
            .map { resolveRelativeUrl(mediaPlaylistUrl, it) }

        if (segmentUrls.isEmpty()) {
            throw IllegalStateException("No playable segments found in HLS playlist.")
        }

        val tempFile = File(cacheDownloadDir, "${task.id}.part")
        var downloadedTotal = 0L
        var windowBytes = 0L
        var windowStart = System.currentTimeMillis()

        FileOutputStream(tempFile, false).use { output ->
            segmentUrls.forEachIndexed { index, segUrl ->
                val reqBuilder = Request.Builder().url(segUrl)
                task.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                MediaLinkExtractor.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("Segment ${index + 1} failed (${resp.code})")
                    val segBytes = resp.body?.bytes() ?: ByteArray(0)
                    output.write(segBytes)
                    downloadedTotal += segBytes.size
                    windowBytes += segBytes.size
                }

                val now = System.currentTimeMillis()
                val elapsed = (now - windowStart).coerceAtLeast(1L)
                val speed = (windowBytes * 1000L) / elapsed
                if (elapsed >= 300L) {
                    windowBytes = 0L
                    windowStart = now
                }
                val estimatedTotal = if (index > 0) {
                    (downloadedTotal / (index + 1)) * segmentUrls.size
                } else -1L

                updateTask(task.id) {
                    it.copy(
                        downloadedBytes = downloadedTotal,
                        totalBytes = estimatedTotal,
                        speedBytesPerSec = speed
                    )
                }
            }
            output.flush()
        }

        val finalSize = tempFile.length()
        val savedLocation = exportFileToDeviceStorage(
            sourceFile = tempFile,
            fileName = task.fileName.substringBeforeLast('.') + ".ts",
            mimeType = "video/mp2t",
            isAudio = false
        )
        tempFile.delete()
        updateTask(task.id) {
            it.copy(
                fileName = task.fileName.substringBeforeLast('.') + ".ts",
                mimeType = "video/mp2t",
                downloadedBytes = finalSize,
                totalBytes = finalSize,
                speedBytesPerSec = 0L,
                status = DownloadStatus.COMPLETED,
                localUriString = savedLocation.first,
                filePath = savedLocation.second
            )
        }
        refreshSavedMedia()
    }

    private fun fetchText(url: String, headers: Map<String, String>): String {
        val reqBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        if (!headers.containsKey("User-Agent")) {
            reqBuilder.header("User-Agent", MediaLinkExtractor.MOBILE_USER_AGENT)
        }
        MediaLinkExtractor.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} loading playlist")
            return resp.body?.string() ?: ""
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, relative: String): String {
        if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
        return try {
            java.net.URI(baseUrl).resolve(relative).toString()
        } catch (_: Exception) {
            relative
        }
    }

    private fun exportFileToDeviceStorage(
        sourceFile: File,
        fileName: String,
        mimeType: String,
        isAudio: Boolean
    ): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relDir = if (isAudio) {
                "${Environment.DIRECTORY_MUSIC}/LiteFetch"
            } else {
                "${Environment.DIRECTORY_MOVIES}/LiteFetch"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(collection, values)
            if (itemUri != null) {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                return itemUri.toString() to "$relDir/$fileName"
            }
        }

        // Fallback for API 24-28 (app-specific external Movies directory, zero permissions needed)
        val dir = context.getExternalFilesDir(
            if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        ) ?: context.filesDir
        dir.mkdirs()
        val destFile = File(dir, fileName)
        FileInputStream(sourceFile).use { input ->
            FileOutputStream(destFile).use { output -> input.copyTo(output) }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
        return uri.toString() to destFile.absolutePath
    }

    suspend fun refreshSavedMedia() = withContext(Dispatchers.IO) {
        val items = mutableListOf<SavedMediaItem>()
        val completedTasks = _tasks.value.filter { it.status == DownloadStatus.COMPLETED }

        for (task in completedTasks) {
            val exists = if (task.localUriString.startsWith("content://")) {
                try {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(task.localUriString), "r")?.use {
                        true
                    } ?: false
                } catch (_: Exception) {
                    false
                }
            } else if (task.filePath.isNotBlank()) {
                File(task.filePath).exists()
            } else false

            if (exists) {
                items.add(
                    SavedMediaItem(
                        id = task.id,
                        title = task.title,
                        fileName = task.fileName,
                        uriString = task.localUriString,
                        filePath = task.filePath,
                        sizeBytes = task.totalBytes.coerceAtLeast(task.downloadedBytes),
                        mimeType = task.mimeType,
                        dateAddedMillis = task.createdAtMillis
                    )
                )
            }
        }
        _savedMedia.value = items
    }

    suspend fun deleteSavedMedia(item: SavedMediaItem) = withContext(Dispatchers.IO) {
        try {
            if (item.uriString.startsWith("content://")) {
                context.contentResolver.delete(Uri.parse(item.uriString), null, null)
            }
            if (item.filePath.startsWith("/")) {
                File(item.filePath).delete()
            }
        } catch (_: Exception) {
        }
        _tasks.update { list -> list.filterNot { it.id == item.id } }
        persistTasks()
        refreshSavedMedia()
    }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list ->
            list.map { if (it.id == id) transform(it) else it }
        }
        persistTasks()
    }

    private fun persistTasks() {
        try {
            val array = JSONArray()
            _tasks.value.forEach { task ->
                val obj = JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("sourceUrl", task.sourceUrl)
                    put("mediaUrl", task.mediaUrl)
                    put("fileName", task.fileName)
                    put("extension", task.extension)
                    put("mimeType", task.mimeType)
                    put("qualityLabel", task.qualityLabel)
                    put("downloadedBytes", task.downloadedBytes)
                    put("totalBytes", task.totalBytes)
                    val safeStatus = if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                        DownloadStatus.PAUSED
                    } else task.status
                    put("status", safeStatus.name)
                    put("localUriString", task.localUriString)
                    put("filePath", task.filePath)
                    put("errorMessage", task.errorMessage)
                    put("createdAtMillis", task.createdAtMillis)
                }
                array.put(obj)
            }
            metadataFile.writeText(array.toString())
        } catch (_: Exception) {
        }
    }

    private fun loadPersistedTasks() {
        try {
            if (!metadataFile.exists()) return
            val array = JSONArray(metadataFile.readText())
            val loaded = mutableListOf<DownloadTask>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val status = runCatching {
                    DownloadStatus.valueOf(obj.optString("status", DownloadStatus.PAUSED.name))
                }.getOrDefault(DownloadStatus.PAUSED)

                loaded.add(
                    DownloadTask(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        sourceUrl = obj.optString("sourceUrl", ""),
                        mediaUrl = obj.getString("mediaUrl"),
                        fileName = obj.getString("fileName"),
                        extension = obj.optString("extension", "mp4"),
                        mimeType = obj.optString("mimeType", "video/mp4"),
                        qualityLabel = obj.optString("qualityLabel", "MP4"),
                        downloadedBytes = obj.optLong("downloadedBytes", 0L),
                        totalBytes = obj.optLong("totalBytes", -1L),
                        status = status,
                        localUriString = obj.optString("localUriString", ""),
                        filePath = obj.optString("filePath", ""),
                        errorMessage = obj.optString("errorMessage", ""),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                )
            }
            _tasks.value = loaded
        } catch (_: Exception) {
        }
    }
}
