package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DownloadRepository
import com.example.model.DetectedMedia
import com.example.model.DownloadTask
import com.example.model.ExtractResult
import com.example.model.SavedMediaItem
import com.example.network.MediaLinkExtractor
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab {
    FETCH,
    BROWSER,
    SAVED
}

class LiteFetchViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadRepository(application.applicationContext)

    val tasks: StateFlow<List<DownloadTask>> = repository.tasks
    val savedMedia: StateFlow<List<SavedMediaItem>> = repository.savedMedia

    private val _selectedTab = MutableStateFlow(AppTab.FETCH)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _extractResult = MutableStateFlow<ExtractResult>(ExtractResult.Idle)
    val extractResult: StateFlow<ExtractResult> = _extractResult.asStateFlow()

    private val _browserUrl = MutableStateFlow("https://duckduckgo.com")
    val browserUrl: StateFlow<String> = _browserUrl.asStateFlow()

    private val _sniffedStreams = MutableStateFlow<List<DetectedMedia>>(emptyList())
    val sniffedStreams: StateFlow<List<DetectedMedia>> = _sniffedStreams.asStateFlow()

    private val _activePlayerItem = MutableStateFlow<SavedMediaItem?>(null)
    val activePlayerItem: StateFlow<SavedMediaItem?> = _activePlayerItem.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private var extractJob: Job? = null

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        if (tab == AppTab.SAVED) {
            viewModelScope.launch { repository.refreshSavedMedia() }
        }
    }

    fun updateUrlInput(value: String) {
        _urlInput.value = value
        if (value.isBlank()) {
            _extractResult.value = ExtractResult.Idle
        }
    }

    fun handleSharedText(sharedText: String) {
        val url = MediaLinkExtractor.extractFirstUrl(sharedText) ?: sharedText.trim()
        if (url.isNotBlank()) {
            _urlInput.value = url
            _selectedTab.value = AppTab.FETCH
            analyzeUrl(url)
        }
    }

    fun analyzeUrl(rawUrl: String = _urlInput.value) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            _extractResult.value = ExtractResult.Error("Paste or type a video link first.")
            return
        }
        extractJob?.cancel()
        extractJob = viewModelScope.launch {
            _extractResult.value = ExtractResult.Extracting(trimmed)
            val result = MediaLinkExtractor.extractFromUrl(trimmed)
            _extractResult.value = result
        }
    }

    fun openInWebSniffer(url: String) {
        val normalized = MediaLinkExtractor.extractFirstUrl(url) ?: "https://duckduckgo.com"
        _sniffedStreams.value = emptyList()
        _browserUrl.value = normalized
        _selectedTab.value = AppTab.BROWSER
    }

    fun updateBrowserUrl(url: String) {
        _browserUrl.value = url
    }

    fun clearSniffedStreams() {
        _sniffedStreams.value = emptyList()
    }

    fun onMediaSniffed(media: DetectedMedia) {
        _sniffedStreams.update { current ->
            if (current.any { it.url == media.url }) current
            else listOf(media) + current.take(19)
        }
    }

    fun startDownload(media: DetectedMedia) {
        repository.startDownload(media)
        _statusBanner.value = "Downloading ${media.title} (${media.qualityLabel})"
    }

    fun pauseDownload(taskId: String) {
        repository.pauseDownload(taskId)
    }

    fun resumeDownload(taskId: String) {
        repository.resumeDownload(taskId)
    }

    fun cancelDownload(taskId: String) {
        repository.cancelDownload(taskId)
    }

    fun removeTaskRecord(taskId: String) {
        repository.removeTaskRecord(taskId)
    }

    fun deleteSavedMedia(item: SavedMediaItem) {
        viewModelScope.launch {
            repository.deleteSavedMedia(item)
            _statusBanner.value = "Deleted ${item.fileName}"
        }
    }

    fun openPlayer(item: SavedMediaItem) {
        _activePlayerItem.value = item
    }

    fun closePlayer() {
        _activePlayerItem.value = null
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
