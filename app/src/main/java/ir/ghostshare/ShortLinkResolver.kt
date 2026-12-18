package ir.ghostshare

import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

object ShortLinkResolver {

    data class ResolveReport(
        val resolvedText: String,
        val resolvedPairs: List<Pair<String, String>>
    )

    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 4_000
    private const val MAX_HOPS = 4
    private const val MAX_LINKS_PER_TEXT = 5
    private const val MAX_URL_LENGTH = 4_096

    private val INSTAGRAM_SHARE_REGEX = Regex(
        """(?i)(?:https?://)?(?:(?:www|m|l)\.)?instagram\.com/share/[^\s<>"'{}|\\^`\[\]]+"""
    )

    private val TRAILING_PUNCTUATION = charArrayOf(
        '.', ',', ';', ':', '!', '?', '،', '؛', '؟', '»', '”', '’', '"', '\'', '>', '~'
    )

    fun containsShortShareLink(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (!text.contains("instagram.com/share/", ignoreCase = true)) return false
        return INSTAGRAM_SHARE_REGEX.containsMatchIn(text)
    }

    fun resolveText(text: String, exceptionDomains: Set<String> = UrlCleaner.exceptionDomains): ResolveReport? {
        if (!containsShortShareLink(text)) return null
        if (isInstagramExcluded(exceptionDomains)) return null

        val pairs = ArrayList<Pair<String, String>>()
        var processedCount = 0

        val replaced = INSTAGRAM_SHARE_REGEX.replace(text) { match ->
            val rawMatch = match.value
            if (processedCount >= MAX_LINKS_PER_TEXT || rawMatch.length > MAX_URL_LENGTH) {
                return@replace rawMatch
            }
            processedCount++

            val (rawUrl, trailing) = splitTrailing(rawMatch)
            val hasScheme = rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true)
            val normalizedInput = if (hasScheme) {
                if (rawUrl.startsWith("http://", ignoreCase = true)) {
                    "https://" + rawUrl.substring(7)
                } else {
                    rawUrl
                }
            } else {
                "https://$rawUrl"
            }

            val resolved = resolveUrl(normalizedInput)
            if (resolved == null || resolved == normalizedInput) {
                rawMatch
            } else {
                val cleaned = UrlCleaner.cleanUrlString(resolved) ?: resolved
                val finalUrl = if (hasScheme) cleaned else cleaned.removePrefix("https://")
                if (finalUrl == rawUrl) {
                    rawMatch
                } else {
                    pairs.add(rawUrl to finalUrl)
                    finalUrl + trailing
                }
            }
        }

        return if (pairs.isNotEmpty()) ResolveReport(replaced, pairs) else null
    }

    fun resolveUrl(url: String): String? {
        if (url.length > MAX_URL_LENGTH) return null
        var current = toHttpsInstagramUrl(url) ?: return null

        for (hop in 0 until MAX_HOPS) {
            val location = fetchRedirectLocation(current) ?: break
            val nextUrl = resolveNextUrl(current, location) ?: break

            val loginTarget = extractLoginNextTarget(nextUrl)
            if (loginTarget != null) {
                return loginTarget
            }

            if (!isInstagramHost(nextUrl)) {
                break
            }

            current = toHttpsInstagramUrl(nextUrl) ?: break

            if (!isSharePath(current)) {
                return current
            }
        }

        return if (current != url && !isSharePath(current)) current else null
    }

    private fun fetchRedirectLocation(urlString: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            val conn = URL(urlString).openConnection() as? HttpURLConnection ?: return null
            connection = conn
            conn.instanceFollowRedirects = false
            conn.requestMethod = "HEAD"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.useCaches = false
            conn.setRequestProperty("Accept", "*/*")
            conn.setRequestProperty("Connection", "close")

            val code = conn.responseCode
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                conn.getHeaderField("Location")?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_URL_LENGTH }
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun resolveNextUrl(baseUrl: String, location: String): String? = try {
        val resolved = URL(URL(baseUrl), location).toString()
        if (resolved.length <= MAX_URL_LENGTH) resolved else null
    } catch (_: Throwable) {
        null
    }

    private fun extractLoginNextTarget(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host?.lowercase() ?: return null
            if (host != "instagram.com" && !host.endsWith(".instagram.com")) return null
            val path = uri.path?.lowercase().orEmpty()
            if (!path.startsWith("/accounts/login")) return null
            val nextRaw = uri.getQueryParameter("next")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val candidate = when {
                nextRaw.startsWith("https://", ignoreCase = true) -> nextRaw
                nextRaw.startsWith("http://", ignoreCase = true) -> "https://" + nextRaw.substring(7)
                nextRaw.startsWith("/") -> "https://www.instagram.com$nextRaw"
                else -> return null
            }
            if (candidate.length <= MAX_URL_LENGTH && isInstagramHost(candidate)) candidate else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun toHttpsInstagramUrl(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host?.lowercase() ?: return null
            if (host != "instagram.com" && !host.endsWith(".instagram.com")) return null
            if (scheme == "http") "https://" + url.substring(7) else url
        } catch (_: Throwable) {
            null
        }
    }

    private fun isInstagramHost(url: String): Boolean = try {
        val host = Uri.parse(url).host?.lowercase()
        host == "instagram.com" || (host != null && host.endsWith(".instagram.com"))
    } catch (_: Throwable) {
        false
    }

    private fun isSharePath(url: String): Boolean = try {
        val path = Uri.parse(url).path?.lowercase().orEmpty()
        path.startsWith("/share/")
    } catch (_: Throwable) {
        false
    }

    private fun isInstagramExcluded(exceptionDomains: Set<String>): Boolean {
        if (exceptionDomains.isEmpty()) return false
        return exceptionDomains.any { it == "instagram.com" || "www.instagram.com".endsWith(".$it") }
    }

    private fun splitTrailing(raw: String): Pair<String, String> {
        var url = raw
        var trailing = ""
        while (url.isNotEmpty() && isTrailingChar(url)) {
            trailing = url.last() + trailing
            url = url.dropLast(1)
        }
        return Pair(url, trailing)
    }

    private fun isTrailingChar(url: String): Boolean = when (val last = url.last()) {
        ')' -> url.count { it == ')' } > url.count { it == '(' }
        ']' -> url.count { it == ']' } > url.count { it == '[' }
        '}' -> url.count { it == '}' } > url.count { it == '{' }
        else -> last in TRAILING_PUNCTUATION
    }
}
