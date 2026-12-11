package com.example.model

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DetectedMedia(
    val id: String,
    val url: String,
    val title: String,
    val qualityLabel: String,
    val mimeType: String,
    val extension: String,
    val sizeBytes: Long = -1L,
    val isAudioOnly: Boolean = false,
    val isHlsPlaylist: Boolean = false,
    val sourcePageUrl: String = "",
    val headers: Map<String, String> = emptyMap()
)

sealed interface ExtractResult {
    data object Idle : ExtractResult
    data class Extracting(val url: String) : ExtractResult
    data class Success(
        val pageTitle: String,
        val sourceUrl: String,
        val streams: List<DetectedMedia>
    ) : ExtractResult
    data class NeedsSniffer(
        val url: String,
        val reason: String
    ) : ExtractResult
    data class Error(val message: String) : ExtractResult
}

data class DownloadTask(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val mediaUrl: String,
    val fileName: String,
    val extension: String,
    val mimeType: String,
    val qualityLabel: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val localUriString: String = "",
    val filePath: String = "",
    val errorMessage: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val headers: Map<String, String> = emptyMap()
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class SavedMediaItem(
    val id: String,
    val title: String,
    val fileName: String,
    val uriString: String,
    val filePath: String,
    val sizeBytes: Long,
    val mimeType: String,
    val dateAddedMillis: Long
)

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "Unknown size"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "--"
    val kb = bytesPerSec / 1024.0
    return if (kb < 1024.0) {
        String.format("%.0f KB/s", kb)
    } else {
        String.format("%.2f MB/s", kb / 1024.0)
    }
}
