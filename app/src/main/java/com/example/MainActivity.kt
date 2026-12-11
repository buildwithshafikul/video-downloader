package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.DownloadStatus
import com.example.ui.AppTab
import com.example.ui.LiteFetchViewModel
import com.example.ui.components.AppIcons
import com.example.ui.components.InAppPlayerDialog
import com.example.ui.screens.FetchScreen
import com.example.ui.screens.SavedMediaScreen
import com.example.ui.screens.WebSnifferScreen
import com.example.ui.theme.LiteFetchTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LiteFetchViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            LiteFetchTheme {
                LiteFetchApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrBlank()) {
                viewModel.handleSharedText(sharedText)
            }
        }
    }
}

@Composable
fun LiteFetchApp(viewModel: LiteFetchViewModel) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val urlInput by viewModel.urlInput.collectAsStateWithLifecycle()
    val extractResult by viewModel.extractResult.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val savedMedia by viewModel.savedMedia.collectAsStateWithLifecycle()
    val browserUrl by viewModel.browserUrl.collectAsStateWithLifecycle()
    val sniffedStreams by viewModel.sniffedStreams.collectAsStateWithLifecycle()
    val activePlayerItem by viewModel.activePlayerItem.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val activeDownloadsCount = remember(tasks) {
        tasks.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
    }

    LaunchedEffect(statusBanner) {
        val message = statusBanner
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearBanner()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == AppTab.FETCH,
                            onClick = { viewModel.selectTab(AppTab.FETCH) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (activeDownloadsCount > 0) {
                                            Badge { Text(activeDownloadsCount.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(AppIcons.Download, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.nav_home)) },
                            modifier = Modifier.testTag("nav_fetch_tab")
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.BROWSER,
                            onClick = { viewModel.selectTab(AppTab.BROWSER) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (sniffedStreams.isNotEmpty()) {
                                            Badge { Text(sniffedStreams.size.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(AppIcons.Globe, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.nav_browser)) },
                            modifier = Modifier.testTag("nav_browser_tab")
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.SAVED,
                            onClick = { viewModel.selectTab(AppTab.SAVED) },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (savedMedia.isNotEmpty()) {
                                            Badge { Text(savedMedia.size.toString()) }
                                        }
                                    }
                                ) {
                                    Icon(AppIcons.FolderVideo, contentDescription = null)
                                }
                            },
                            label = { Text(stringResource(R.string.nav_downloads)) },
                            modifier = Modifier.testTag("nav_saved_tab")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NavigationRailItem(
                            selected = selectedTab == AppTab.FETCH,
                            onClick = { viewModel.selectTab(AppTab.FETCH) },
                            icon = { Icon(AppIcons.Download, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_home)) }
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.BROWSER,
                            onClick = { viewModel.selectTab(AppTab.BROWSER) },
                            icon = { Icon(AppIcons.Globe, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_browser)) }
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.SAVED,
                            onClick = { viewModel.selectTab(AppTab.SAVED) },
                            icon = { Icon(AppIcons.FolderVideo, contentDescription = null) },
                            label = { Text(stringResource(R.string.nav_downloads)) }
                        )
                    }
                }

                val screenModifier = Modifier
                    .weight(1f)
                    .fillMaxSize()

                when (selectedTab) {
                    AppTab.FETCH -> FetchScreen(
                        urlInput = urlInput,
                        extractResult = extractResult,
                        tasks = tasks,
                        onUrlChange = viewModel::updateUrlInput,
                        onAnalyzeClick = { viewModel.analyzeUrl() },
                        onOpenSnifferClick = viewModel::openInWebSniffer,
                        onDownloadStreamClick = viewModel::startDownload,
                        onPauseTask = viewModel::pauseDownload,
                        onResumeTask = viewModel::resumeDownload,
                        onCancelTask = viewModel::cancelDownload,
                        onOpenSavedTab = { viewModel.selectTab(AppTab.SAVED) },
                        modifier = screenModifier
                    )

                    AppTab.BROWSER -> WebSnifferScreen(
                        currentUrl = browserUrl,
                        sniffedStreams = sniffedStreams,
                        onUrlSubmitted = viewModel::updateBrowserUrl,
                        onMediaDetected = viewModel::onMediaSniffed,
                        onClearDetected = viewModel::clearSniffedStreams,
                        onDownloadMedia = viewModel::startDownload,
                        onNavigateBackHome = { viewModel.selectTab(AppTab.FETCH) },
                        modifier = screenModifier
                    )

                    AppTab.SAVED -> SavedMediaScreen(
                        items = savedMedia,
                        onPlayItem = viewModel::openPlayer,
                        onDeleteItem = viewModel::deleteSavedMedia,
                        onBackToFetch = { viewModel.selectTab(AppTab.FETCH) },
                        modifier = screenModifier
                    )
                }
            }
        }
    }

    activePlayerItem?.let { item ->
        InAppPlayerDialog(
            item = item,
            onDismiss = viewModel::closePlayer
        )
    }
}
