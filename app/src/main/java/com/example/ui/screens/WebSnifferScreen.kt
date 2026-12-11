package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.DetectedMedia
import com.example.network.MediaLinkExtractor
import com.example.ui.components.AppIcons
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebSnifferScreen(
    currentUrl: String,
    sniffedStreams: List<DetectedMedia>,
    onUrlSubmitted: (String) -> Unit,
    onMediaDetected: (DetectedMedia) -> Unit,
    onClearDetected: () -> Unit,
    onDownloadMedia: (DetectedMedia) -> Unit,
    onNavigateBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var addressText by remember(currentUrl) { mutableStateOf(currentUrl) }
    var pageTitle by remember { mutableStateOf("Web Sniffer") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var showDetectedSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onNavigateBackHome()
        }
    }

    val navigateToInput: (String) -> Unit = { raw ->
        val trimmed = raw.trim()
        val target = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=" + URLEncoder.encode(trimmed, "UTF-8")
        }
        onClearDetected()
        onUrlSubmitted(target)
        webViewRef?.loadUrl(target)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Address bar & controls
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val wv = webViewRef
                                if (wv != null && wv.canGoBack()) wv.goBack() else onNavigateBackHome()
                            },
                            modifier = Modifier.testTag("browser_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back"
                            )
                        }

                        OutlinedTextField(
                            value = addressText,
                            onValueChange = { addressText = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.browser_url_hint),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    focusManager.clearFocus()
                                    navigateToInput(addressText)
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("browser_address_bar")
                        )

                        IconButton(
                            onClick = { webViewRef?.reload() },
                            modifier = Modifier.testTag("browser_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reload"
                            )
                        }
                    }

                    if (loadProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { loadProgress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                    }
                }
            }

            // Helpful sniffer hint strip
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.sniffer_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Embedded system WebView (0 extra APK MB)
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            mediaPlaybackRequiresUserGesture = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            userAgentString = MediaLinkExtractor.MOBILE_USER_AGENT
                            useWideViewPort = true
                            loadWithOverviewMode = true
                        }
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onDomMediaFound(url: String, title: String) {
                                    if (url.startsWith("http")) {
                                        val media = MediaLinkExtractor.buildMediaFromHeaders(
                                            url = url,
                                            title = title.ifBlank { pageTitle },
                                            mimeType = "",
                                            sizeBytes = -1L,
                                            sourcePageUrl = addressText
                                        )
                                        post { onMediaDetected(media) }
                                    }
                                }
                            },
                            "LiteFetchSniffer"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                if (!title.isNullOrBlank()) pageTitle = title
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    addressText = url
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    addressText = url
                                    onUrlSubmitted(url)
                                }
                                // Scan DOM <video> / <source> elements on page
                                view?.evaluateJavascript(
                                    """
                                    (function() {
                                      var t = document.title || '';
                                      document.querySelectorAll('video, source').forEach(function(el) {
                                        var s = el.currentSrc || el.src;
                                        if (s && s.indexOf('http') === 0) {
                                          LiteFetchSniffer.onDomMediaFound(s, t);
                                        }
                                      });
                                    })();
                                    """.trimIndent(),
                                    null
                                )
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString() ?: return null
                                if (MediaLinkExtractor.isMediaResourceUrl(reqUrl)) {
                                    val cookies = runCatching {
                                        CookieManager.getInstance().getCookie(reqUrl)
                                    }.getOrNull()
                                    val headers = buildMap {
                                        put("User-Agent", MediaLinkExtractor.MOBILE_USER_AGENT)
                                        put("Referer", addressText)
                                        if (!cookies.isNullOrBlank()) put("Cookie", cookies)
                                    }
                                    val media = MediaLinkExtractor.buildMediaFromHeaders(
                                        url = reqUrl,
                                        title = pageTitle,
                                        mimeType = "",
                                        sizeBytes = -1L,
                                        sourcePageUrl = addressText,
                                        headers = headers
                                    )
                                    post { onMediaDetected(media) }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }
                        }

                        loadUrl(currentUrl)
                        webViewRef = this
                    }
                },
                update = { wv ->
                    if (wv.url != null && currentUrl != wv.url && currentUrl.startsWith("http") &&
                        addressText == currentUrl && loadProgress == 0
                    ) {
                        wv.loadUrl(currentUrl)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Floating pill when videos are sniffed
        AnimatedVisibility(
            visible = sniffedStreams.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = { showDetectedSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("sniffed_streams_fab")
            ) {
                BadgedBox(
                    badge = {
                        Badge { Text(sniffedStreams.size.toString()) }
                    }
                ) {
                    Icon(
                        imageVector = AppIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text("${sniffedStreams.size} Detected • Download")
            }
        }
    }

    if (showDetectedSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showDetectedSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_detected_streams),
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = {
                        onClearDetected()
                        showDetectedSheet = false
                    }) {
                        Text("Clear")
                    }
                }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sniffedStreams, key = { it.url }) { stream ->
                        DetectedMediaRow(
                            media = stream,
                            onDownload = {
                                onDownloadMedia(stream)
                                showDetectedSheet = false
                            }
                        )
                    }
                }
            }
        }
    }
}
