package ir.ghostshare

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.Display
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.runtime.Immutable
import androidx.core.view.WindowCompat
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object UiUtils {

    fun getInstalledVersionName(context: Context): String {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty().trim().ifBlank { "—" }
        } catch (_: Throwable) {
            "—"
        }
    }

    fun enableHighRefreshRate(activity: Activity) {
        try {
            val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
            if (display == null) return

            val currentMode = display.mode ?: return
            val bestMode = display.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
                ?: return

            val lp = activity.window.attributes
            if (lp.preferredDisplayModeId != bestMode.modeId ||
                lp.preferredRefreshRate != bestMode.refreshRate
            ) {
                lp.preferredDisplayModeId = bestMode.modeId
                lp.preferredRefreshRate = bestMode.refreshRate
                activity.window.attributes = lp
            }
        } catch (_: Throwable) {

        }
    }

    fun setupSystemBars(activity: Activity) {
        enableHighRefreshRate(activity)

        val window = activity.window
        val isNight = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val controller = try {
                window.insetsController
            } catch (_: Throwable) {
                null
            }
            if (controller != null) {
                val appearance = if (isNight) {
                    0
                } else {
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                }
                controller.setSystemBarsAppearance(
                    appearance,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                )
            }
        } else {
            @Suppress("DEPRECATION")
            run {
                var flags = window.decorView.systemUiVisibility
                flags = if (!isNight) {
                    flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                } else {
                    flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    flags = if (!isNight) {
                        flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                    } else {
                        flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                    }
                }
                window.decorView.systemUiVisibility = flags
            }
        }
    }
}

object PinnedItemsStore {
    const val KEY_PARAMETERS = "pinned_parameters"
    const val KEY_EXCEPTIONS = "pinned_exceptions"
    const val KEY_SITE_RULES = "pinned_site_rules"
    const val KEY_REDIRECT_RULES = "pinned_redirect_rules"

    fun load(context: Context, key: String): Set<String> {
        val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getStringSet(key, null) ?: return emptySet()
        return LinkedHashSet(raw)
    }

    fun save(context: Context, key: String, pinned: Set<String>) {
        val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(key, HashSet(pinned)).apply()
    }
}

object PinnedParametersStore {
    fun load(context: Context): Set<String> =
        PinnedItemsStore.load(context, PinnedItemsStore.KEY_PARAMETERS).mapTo(LinkedHashSet()) { it.lowercase() }

    fun save(context: Context, pinned: Set<String>) {
        PinnedItemsStore.save(context, PinnedItemsStore.KEY_PARAMETERS, pinned)
    }
}

@Immutable
data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val htmlUrl: String,
    val releaseName: String,
    val publishedAt: String,
    val body: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data class UpToDate(val latestVersion: String) : UpdateState
    data class Available(val release: UpdateRelease) : UpdateState
    data object Error : UpdateState
}

object UpdateChecker {
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/BS1388/GhostShare/releases/latest"
    const val RELEASES_FALLBACK_URL = "https://github.com/BS1388/GhostShare/releases/latest"
    private const val MAX_RESPONSE_BYTES = 256 * 1024

    fun normalizeVersion(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("v", ignoreCase = true) && trimmed.length > 1) {
            trimmed.substring(1).trim()
        } else {
            trimmed
        }
    }

    fun parseVersionSegments(raw: String): List<Int> {
        val clean = normalizeVersion(raw)
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (clean.isEmpty()) return emptyList()
        val parts = clean.split('.')
        val result = ArrayList<Int>(parts.size)
        for (part in parts) {
            val digits = part.takeWhile { it.isDigit() }
            if (digits.isEmpty()) return emptyList()
            result.add(digits.toIntOrNull() ?: return emptyList())
        }
        return result
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val remoteSegs = parseVersionSegments(remote)
        val localSegs = parseVersionSegments(local)
        if (remoteSegs.isEmpty() || localSegs.isEmpty()) return false
        val maxLen = maxOf(remoteSegs.size, localSegs.size)
        for (i in 0 until maxLen) {
            val r = if (i < remoteSegs.size) remoteSegs[i] else 0
            val l = if (i < localSegs.size) localSegs[i] else 0
            if (r != l) return r > l
        }
        return false
    }

    suspend fun checkLatestRelease(installedVersion: String): UpdateState = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GhostShare/${normalizeVersion(installedVersion)}")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateState.Error
            }
            val bodyBytes = conn.inputStream.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > MAX_RESPONSE_BYTES) return@withContext UpdateState.Error
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            val json = JSONObject(bodyBytes.toString(Charsets.UTF_8))
            val tagName = json.optString("tag_name", "").trim()
            if (tagName.isEmpty()) return@withContext UpdateState.Error

            val normalizedRemote = normalizeVersion(tagName)
            val rawUrl = json.optString("html_url", "").trim()
            val htmlUrl = if (rawUrl.startsWith("https://")) rawUrl else RELEASES_FALLBACK_URL
            val releaseName = json.optString("name", "").trim().ifBlank { tagName }
            val publishedAt = json.optString("published_at", "").trim()
            val notes = json.optString("body", "").trim()

            if (isNewerVersion(normalizedRemote, installedVersion)) {
                UpdateState.Available(
                    UpdateRelease(
                        tagName = tagName,
                        versionName = normalizedRemote,
                        htmlUrl = htmlUrl,
                        releaseName = releaseName,
                        publishedAt = publishedAt,
                        body = notes
                    )
                )
            } else {
                UpdateState.UpToDate(latestVersion = normalizedRemote)
            }
        } catch (_: Throwable) {
            UpdateState.Error
        } finally {
            conn?.disconnect()
        }
    }
}
