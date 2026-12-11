package com.example.network

import com.example.model.DetectedMedia
import com.example.model.ExtractResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.TimeUnit

object MediaLinkExtractor {

    const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/129.0.0.0 Mobile Safari/537.36"

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val urlExtractRegex = Regex("""https?://[^\s<>"'\]\)]+""", RegexOption.IGNORE_CASE)

    private val directMediaExtRegex = Regex(
        """\.(mp4|webm|mkv|mov|m4v|3gp|mp3|m4a|aac|ogg|wav)(\?.*)?$""",
        RegexOption.IGNORE_CASE
    )

    private val hlsExtRegex = Regex("""\.m3u8(\?.*)?$""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(rawInput: String): String? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        urlExtractRegex.find(trimmed)?.let { return it.value.trimEnd('.', ',', ';', ')', ']') }
        return if (!trimmed.contains(" ") && trimmed.contains(".")) {
            "https://$trimmed"
        } else {
            null
        }
    }

    suspend fun extractFromUrl(rawInput: String): ExtractResult = withContext(Dispatchers.IO) {
        val targetUrl = extractFirstUrl(rawInput)
            ?: return@withContext ExtractResult.Error("Please enter a valid http:// or https:// video link.")

        try {
            // 1. Check if URL itself is a direct media file or HLS playlist via HEAD/Range probe
            val directProbe = probeMediaUrl(targetUrl, referer = targetUrl)
            if (directProbe != null) {
                return@withContext ExtractResult.Success(
                    pageTitle = directProbe.title,
                    sourceUrl = targetUrl,
                    streams = listOf(directProbe)
                )
            }

            // 2. Fetch webpage HTML (capped at 1.5 MB to keep memory ultra-light)
            val pageRequest = Request.Builder()
                .url(targetUrl)
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val htmlContent: String
            val finalUrl: String
            httpClient.newCall(pageRequest).execute().use { response ->
                finalUrl = response.request.url.toString()
                if (!response.isSuccessful) {
                    return@withContext ExtractResult.NeedsSniffer(
                        url = targetUrl,
                        reason = "Site returned HTTP ${response.code}. Try opening it in the Web Sniffer."
                    )
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.startsWith("video/") || contentType.startsWith("audio/")) {
                    val media = buildMediaFromHeaders(
                        url = finalUrl,
                        title = guessFileNameFromUrl(finalUrl),
                        mimeType = contentType.substringBefore(';'),
                        sizeBytes = response.header("Content-Length")?.toLongOrNull() ?: -1L,
                        sourcePageUrl = targetUrl
                    )
                    return@withContext ExtractResult.Success(
                        pageTitle = media.title,
                        sourceUrl = finalUrl,
                        streams = listOf(media)
                    )
                }
                val body = response.body ?: return@withContext ExtractResult.NeedsSniffer(
                    url = finalUrl,
                    reason = "Empty page response. Open in Web Sniffer to capture dynamic streams."
                )
                val bytes = body.source().let { source ->
                    source.request(1_500_000L)
                    val buffer = source.buffer
                    val readCount = minOf(buffer.size, 1_500_000L)
                    buffer.readByteString(readCount).utf8()
                }
                htmlContent = bytes
            }

            val pageTitle = extractPageTitle(htmlContent) ?: guessFileNameFromUrl(finalUrl)
            val candidateUrls = collectCandidateUrls(htmlContent, finalUrl)

            if (candidateUrls.isEmpty()) {
                return@withContext ExtractResult.NeedsSniffer(
                    url = finalUrl,
                    reason = "No direct video URL found in static HTML. Tap below to play & sniff in the built-in browser."
                )
            }

            val resolvedStreams = coroutineScope {
                candidateUrls.take(12).map { candidate ->
                    async {
                        resolveCandidateStream(candidate, pageTitle, finalUrl)
                    }
                }.awaitAll().filterNotNull()
            }.distinctBy { it.url }

            val sortedStreams = resolvedStreams.sortedWith(
                compareBy<DetectedMedia> { it.isAudioOnly }
                    .thenBy { it.isHlsPlaylist }
                    .thenByDescending { qualityScore(it.qualityLabel) }
                    .thenByDescending { it.sizeBytes }
            )

            if (sortedStreams.isEmpty()) {
                return@withContext ExtractResult.NeedsSniffer(
                    url = finalUrl,
                    reason = "Streams require browser playback cookies or JS execution. Open in Web Sniffer."
                )
            }

            ExtractResult.Success(
                pageTitle = pageTitle,
                sourceUrl = finalUrl,
                streams = sortedStreams
            )
        } catch (e: Exception) {
            ExtractResult.Error(e.localizedMessage ?: "Failed to analyze link. Check your connection.")
        }
    }

    fun isMediaResourceUrl(url: String): Boolean {
        return directMediaExtRegex.containsMatchIn(url) || hlsExtRegex.containsMatchIn(url)
    }

    suspend fun probeMediaUrl(url: String, referer: String): DetectedMedia? = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) return@withContext null

        val isKnownHls = hlsExtRegex.containsMatchIn(cleanUrl)
        val isKnownDirect = directMediaExtRegex.containsMatchIn(cleanUrl)

        val headReq = Request.Builder()
            .url(cleanUrl)
            .head()
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Referer", referer)
            .build()

        try {
            httpClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val mime = resp.header("Content-Type").orEmpty().substringBefore(';').lowercase()
                    val size = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (mime.startsWith("video/") || mime.startsWith("audio/") || isKnownDirect ||
                        isKnownHls || mime.contains("mpegurl")
                    ) {
                        return@withContext buildMediaFromHeaders(
                            url = resp.request.url.toString(),
                            title = guessFileNameFromUrl(cleanUrl),
                            mimeType = if (mime.isNotBlank()) mime else guessMimeFromUrl(cleanUrl),
                            sizeBytes = size,
                            sourcePageUrl = referer
                        )
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to GET Range check if HEAD is blocked
        }

        if (isKnownDirect || isKnownHls) {
            return@withContext buildMediaFromHeaders(
                url = cleanUrl,
                title = guessFileNameFromUrl(cleanUrl),
                mimeType = guessMimeFromUrl(cleanUrl),
                sizeBytes = -1L,
                sourcePageUrl = referer
            )
        }
        null
    }

    private fun resolveCandidateStream(
        candidateUrl: String,
        pageTitle: String,
        pageUrl: String
    ): DetectedMedia? {
        val isHls = hlsExtRegex.containsMatchIn(candidateUrl)
        val headReq = Request.Builder()
            .url(candidateUrl)
            .head()
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Referer", pageUrl)
            .build()

        try {
            httpClient.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val mime = resp.header("Content-Type").orEmpty().substringBefore(';').lowercase()
                    val size = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val effectiveMime = when {
                        mime.startsWith("video/") || mime.startsWith("audio/") -> mime
                        isHls || mime.contains("mpegurl") -> "application/x-mpegURL"
                        directMediaExtRegex.containsMatchIn(candidateUrl) -> guessMimeFromUrl(candidateUrl)
                        else -> ""
                    }
                    if (effectiveMime.isNotEmpty()) {
                        return buildMediaFromHeaders(
                            url = resp.request.url.toString(),
                            title = pageTitle,
                            mimeType = effectiveMime,
                            sizeBytes = size,
                            sourcePageUrl = pageUrl
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        return if (directMediaExtRegex.containsMatchIn(candidateUrl) || isHls) {
            buildMediaFromHeaders(
                url = candidateUrl,
                title = pageTitle,
                mimeType = guessMimeFromUrl(candidateUrl),
                sizeBytes = -1L,
                sourcePageUrl = pageUrl
            )
        } else {
            null
        }
    }

    fun buildMediaFromHeaders(
        url: String,
        title: String,
        mimeType: String,
        sizeBytes: Long,
        sourcePageUrl: String,
        headers: Map<String, String> = emptyMap()
    ): DetectedMedia {
        val lowerMime = mimeType.lowercase()
        val isHls = lowerMime.contains("mpegurl") || hlsExtRegex.containsMatchIn(url)
        val isAudio = lowerMime.startsWith("audio/") ||
            url.contains(".mp3", ignoreCase = true) ||
            url.contains(".m4a", ignoreCase = true) ||
            url.contains(".aac", ignoreCase = true)

        val ext = when {
            isHls -> "mp4"
            lowerMime.contains("webm") || url.contains(".webm", ignoreCase = true) -> "webm"
            lowerMime.contains("matroska") || url.contains(".mkv", ignoreCase = true) -> "mkv"
            lowerMime.contains("mpeg") && isAudio -> "mp3"
            lowerMime.contains("mp4") && isAudio -> "m4a"
            url.contains(".mp3", ignoreCase = true) -> "mp3"
            url.contains(".m4a", ignoreCase = true) -> "m4a"
            url.contains(".aac", ignoreCase = true) -> "aac"
            url.contains(".mov", ignoreCase = true) -> "mov"
            else -> if (isAudio) "m4a" else "mp4"
        }

        val quality = detectQualityLabel(url, ext, isAudio, isHls)
        val safeHeaders = headers.ifEmpty {
            mapOf(
                "User-Agent" to MOBILE_USER_AGENT,
                "Referer" to sourcePageUrl
            )
        }

        return DetectedMedia(
            id = UUID.randomUUID().toString(),
            url = url,
            title = sanitizeTitle(title),
            qualityLabel = quality,
            mimeType = if (isHls) "video/mp4" else lowerMime.ifBlank { guessMimeFromUrl(url) },
            extension = ext,
            sizeBytes = sizeBytes,
            isAudioOnly = isAudio,
            isHlsPlaylist = isHls,
            sourcePageUrl = sourcePageUrl,
            headers = safeHeaders
        )
    }

    private fun extractPageTitle(html: String): String? {
        val ogTitle = Regex(
            """<meta[^>]+(?:property|name)=["'](?:og:title|twitter:title)["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
        if (!ogTitle.isNullOrBlank()) return decodeHtmlEntities(ogTitle).trim()

        val titleTag = Regex(
            """<title[^>]*>([^<]+)</title>""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
        return titleTag?.let { decodeHtmlEntities(it).trim() }?.takeIf { it.isNotBlank() }
    }

    private fun collectCandidateUrls(html: String, baseUrl: String): List<String> {
        val results = LinkedHashSet<String>()

        // 1. OpenGraph & Twitter video meta tags
        val metaRegex = Regex(
            """<meta[^>]+(?:property|name)=["'](?:og:video(?::secure_url|:url)?|twitter:player:stream)["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        metaRegex.findAll(html).forEach { match ->
            normalizeFoundUrl(match.groupValues[1], baseUrl)?.let(results::add)
        }

        // 2. HTML5 <video> and <source> src attributes
        val srcRegex = Regex(
            """<(?:video|source)[^>]+src=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        srcRegex.findAll(html).forEach { match ->
            normalizeFoundUrl(match.groupValues[1], baseUrl)?.let(results::add)
        }

        // 3. Embedded JSON/JS media URLs (escaped and unescaped)
        val unescapedHtml = html
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u002F", "/")
            .replace("&amp;", "&")

        val mediaUrlRegex = Regex(
            """https?://[^\s"'<>\\]+\.(?:mp4|webm|m4v|mov|mp3|m4a|m3u8)(?:\?[^\s"'<>\\]*)?""",
            RegexOption.IGNORE_CASE
        )
        mediaUrlRegex.findAll(unescapedHtml).forEach { match ->
            normalizeFoundUrl(match.value, baseUrl)?.let(results::add)
        }

        // 4. Common JSON property keys pointing to media streams
        val jsonKeyRegex = Regex(
            """"(?:contentUrl|playbackUrl|playable_url(?:_quality_hd)?|hd_src|sd_src|video_url|mp4_url)"\s*:\s*"(https?://[^"]+)"""",
            RegexOption.IGNORE_CASE
        )
        jsonKeyRegex.findAll(unescapedHtml).forEach { match ->
            normalizeFoundUrl(match.groupValues[1], baseUrl)?.let(results::add)
        }

        return results.toList()
    }

    private fun normalizeFoundUrl(raw: String, baseUrl: String): String? {
        val decoded = decodeHtmlEntities(raw).trim()
        if (decoded.isBlank() || decoded.startsWith("blob:") || decoded.startsWith("data:")) return null
        return when {
            decoded.startsWith("http://") || decoded.startsWith("https://") -> decoded
            decoded.startsWith("//") -> "https:$decoded"
            decoded.startsWith("/") -> {
                val schemeEnd = baseUrl.indexOf("://")
                if (schemeEnd > 0) {
                    val hostEnd = baseUrl.indexOf('/', schemeEnd + 3)
                    val origin = if (hostEnd > 0) baseUrl.substring(0, hostEnd) else baseUrl
                    origin + decoded
                } else null
            }
            else -> null
        }
    }

    private fun detectQualityLabel(
        url: String,
        ext: String,
        isAudio: Boolean,
        isHls: Boolean
    ): String {
        if (isAudio) return "Audio ${ext.uppercase()}"
        val lower = url.lowercase()
        return when {
            lower.contains("2160") || lower.contains("4k") -> "2160p 4K"
            lower.contains("1440") || lower.contains("2k") -> "1440p QHD"
            lower.contains("1080") || lower.contains("fhd") -> "1080p FHD"
            lower.contains("720") || lower.contains("_hd") || lower.contains("hd_src") -> "720p HD"
            lower.contains("480") -> "480p SD"
            lower.contains("360") || lower.contains("_sd") || lower.contains("sd_src") -> "360p"
            lower.contains("240") -> "240p"
            isHls -> "HLS Stream"
            else -> ext.uppercase()
        }
    }

    private fun qualityScore(label: String): Int = when {
        label.contains("2160") -> 2160
        label.contains("1440") -> 1440
        label.contains("1080") -> 1080
        label.contains("720") -> 720
        label.contains("480") -> 480
        label.contains("360") -> 360
        label.contains("240") -> 240
        else -> 500
    }

    private fun guessMimeFromUrl(url: String): String {
        val lower = url.lowercase()
        return when {
            lower.contains(".m3u8") -> "application/x-mpegURL"
            lower.contains(".webm") -> "video/webm"
            lower.contains(".mkv") -> "video/x-matroska"
            lower.contains(".mov") -> "video/quicktime"
            lower.contains(".mp3") -> "audio/mpeg"
            lower.contains(".m4a") -> "audio/mp4"
            lower.contains(".aac") -> "audio/aac"
            else -> "video/mp4"
        }
    }

    fun guessFileNameFromUrl(url: String): String {
        return try {
            val clean = url.substringBefore('?').substringBefore('#')
            val lastSeg = clean.substringAfterLast('/')
            val decoded = URLDecoder.decode(lastSeg, "UTF-8")
            val base = decoded.substringBeforeLast('.')
            sanitizeTitle(base).ifBlank { "Video_${System.currentTimeMillis() % 10000}" }
        } catch (_: Exception) {
            "Video_${System.currentTimeMillis() % 10000}"
        }
    }

    fun sanitizeTitle(raw: String): String {
        return raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(64)
            .ifBlank { "LiteFetch_Media" }
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
    }
}
