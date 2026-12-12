package ir.ghostshare

import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resolves short share links whose tracking ID lives in the path instead of the query string
 * (for example https://www.instagram.com/share/<id>), so they can be cleaned like normal links.
 *
 * This needs one network request per link, so it only runs when the user enables it.
 * No cookies are sent, redirects are followed manually and only within the same site,
 * and the response body is never downloaded (HEAD request).
 */
object ShortLinkResolver {

    private const val MAX_LINKS = 5
    private const val MAX_HOPS = 4
    private const val TIMEOUT_MS = 4_000

    private val SHORT_LINK_REGEX = Regex(
        """https?://(?:www\.|m\.)?instagram\.com/share/[A-Za-z0-9_\-/]+""",
        RegexOption.IGNORE_CASE
    )

    fun findShortLinks(text: String): List<String> =
        SHORT_LINK_REGEX.findAll(text).map { it.value }.distinct().take(MAX_LINKS).toList()

    fun replaceLinks(text: String, resolved: Map<String, String>): String =
        SHORT_LINK_REGEX.replace(text) { resolved[it.value] ?: it.value }

    /** Returns the cleaned destination, or null if the link could not be resolved. Blocking. */
    fun resolve(url: String): String? = resolveRaw(url)?.let { finish(it) }

    /** Returns the destination exactly as the server sent it (not cleaned), or null. Blocking. */
    fun resolveRaw(url: String): String? {
        if (UrlCleaner.isExcepted(url)) return null
        var current = url
        repeat(MAX_HOPS) {
            val location = fetchLocation(current) ?: return null
            val next = try {
                URL(URL(current), location).toString()
            } catch (_: Throwable) {
                return null
            }
            val uri = Uri.parse(next)
            if (!isInstagramHost(uri.host)) return null
            val path = uri.path.orEmpty()
            when {
                path.startsWith("/share/", ignoreCase = true) -> current = next
                path.startsWith("/accounts/login", ignoreCase = true) -> {
                    val target = uri.getQueryParameter("next") ?: return null
                    if (!target.startsWith("/") || target.startsWith("//")) return null
                    return "https://www.instagram.com$target"
                }
                else -> return next
            }
        }
        return null
    }

    private fun finish(url: String): String = UrlCleaner.cleanUrlString(url) ?: url

    private fun isInstagramHost(host: String?): Boolean {
        val h = host?.lowercase() ?: return false
        return h == "instagram.com" || h.endsWith(".instagram.com")
    }

    private fun fetchLocation(url: String): String? {
        val connection = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (_: Throwable) {
            return null
        }
        return try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            when (connection.responseCode) {
                301, 302, 303, 307, 308 -> connection.getHeaderField("Location")
                else -> null
            }
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
