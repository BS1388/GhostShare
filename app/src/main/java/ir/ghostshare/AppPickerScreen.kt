package ir.ghostshare

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

@Immutable
private data class AppEntry(
    val packageName: String,
    val label: String,
    val hiddenSystem: Boolean
)

private object IconCache {
    private val cache = LruCache<String, ImageBitmap>(512)
    val dispatcher = Executors.newFixedThreadPool(2).asCoroutineDispatcher()

    fun get(packageName: String): ImageBitmap? = cache.get(packageName)

    fun load(context: Context, packageName: String): ImageBitmap? {
        val cached = cache.get(packageName)
        if (cached != null) return cached
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val size = 96
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
            val image = bitmap.asImageBitmap()
            cache.put(packageName, image)
            image
        } catch (_: Throwable) {
            null
        }
    }
}

private suspend fun loadApps(context: Context, chosen: Set<String>): List<AppEntry> =
    withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val entries = try {
            pm.getInstalledApplications(0)
                .filter { it.packageName != context.packageName }
                .map { info ->
                    val systemFlag = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val updatedSystem = (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    val launchable = try {
                        pm.getLaunchIntentForPackage(info.packageName) != null
                    } catch (_: Throwable) {
                        false
                    }
                    AppEntry(
                        packageName = info.packageName,
                        label = info.loadLabel(pm).toString(),
                        hiddenSystem = systemFlag && !updatedSystem && !launchable
                    )
                }
        } catch (_: Throwable) {
            emptyList()
        }
        entries.sortedWith(
            compareByDescending<AppEntry> { it.packageName in chosen }
                .thenBy { it.label.lowercase(Locale.ROOT) }
        )
    }

@Composable
private fun AppIcon(packageName: String, modifier: Modifier = Modifier) {
    val cached = IconCache.get(packageName)
    if (cached != null) {
        Image(
            bitmap = cached,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(14.dp))
        )
        return
    }
    val context = LocalContext.current
    val loaded by produceState<ImageBitmap?>(initialValue = null, key1 = packageName) {
        value = withContext(IconCache.dispatcher) { IconCache.load(context, packageName) }
    }
    val bitmap = loaded
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(14.dp))
        )
    } else {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = modifier
        ) {}
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppPickerScreen(
    bypass: Boolean,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val pinned = remember { selected }
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        apps = loadApps(context, pinned)
    }

    LaunchedEffect(apps) {
        val list = apps ?: return@LaunchedEffect
        withContext(IconCache.dispatcher) {
            for (app in list) {
                if (IconCache.get(app.packageName) == null) IconCache.load(context, app.packageName)
            }
        }
    }

    val loaded = apps
    val needle = query.trim().lowercase(Locale.ROOT)
    val visible = remember(loaded, needle, showSystem) {
        loaded?.filter { app ->
            val byType = showSystem || !app.hiddenSystem || app.packageName in pinned
            val byQuery = needle.isEmpty() ||
                app.label.lowercase(Locale.ROOT).contains(needle) ||
                app.packageName.lowercase(Locale.ROOT).contains(needle)
            byType && byQuery
        }
    }

    ScreenScaffold(
        title = stringResource(if (bypass) R.string.title_pick_bypass else R.string.title_pick_per_app),
        onBack = onBack,
        actions = {
            ExpressiveValuePill(
                text = if (selected.isEmpty()) {
                    stringResource(R.string.label_no_apps_selected)
                } else {
                    stringResource(R.string.fmt_apps_selected, selected.size)
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    ) { inner ->
        Box(
            modifier = Modifier
                .padding(inner)
                .fillMaxSize()
        ) {
            Crossfade(targetState = visible == null, label = "apps-loading") { loading ->
                if (loading || visible == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        item(key = "header", contentType = "header") {
                            ExpressiveInfoBanner(
                                text = stringResource(
                                    if (bypass) R.string.desc_pick_bypass else R.string.desc_pick_per_app
                                ),
                                icon = if (bypass) R.drawable.ic_block else R.drawable.ic_apps,
                                modifier = Modifier
                                    .padding(bottom = 10.dp)
                                    .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                            )
                        }
                        item(key = "search", contentType = "search") {
                            ExpressiveSearchBar(
                                query = query,
                                onQueryChange = { query = it },
                                placeholder = stringResource(R.string.hint_search_apps),
                                modifier = Modifier
                                    .padding(bottom = 10.dp)
                                    .expressiveEntrance(1, delayStepMs = 30L, slideDistanceDp = 16f)
                            )
                        }
                        item(key = "system", contentType = "system") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .expressiveEntrance(2, delayStepMs = 30L, slideDistanceDp = 14f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpressiveFilterPill(
                                    label = stringResource(R.string.label_show_system),
                                    selected = showSystem,
                                    onClick = { showSystem = !showSystem }
                                )
                            }
                        }
                        if (visible.isEmpty()) {
                            item(key = "empty", contentType = "empty") {
                                ExpressiveEmptyState(
                                    icon = R.drawable.ic_apps,
                                    message = stringResource(R.string.label_no_apps)
                                )
                            }
                        }
                        itemsIndexed(visible, key = { _, app -> "app:${app.packageName}" }, contentType = { _, _ -> "app" }) { index, app ->
                            val checked = app.packageName in selected
                            val position = expressiveGroupPosition(index, visible.size)
                            val rowShape = expressiveGroupShape(position)
                            val bgColor = if (checked) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }

                            Surface(
                                shape = rowShape,
                                color = bgColor,
                                onClick = { onToggle(app.packageName) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = GhostMotion.ListFadeIn,
                                        placementSpec = GhostMotion.ListPlacement,
                                        fadeOutSpec = GhostMotion.ListFadeOut
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIcon(app.packageName, Modifier.size(44.dp))
                                    Spacer(Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = app.packageName,
                                            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = null,
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MaterialTheme.colorScheme.primary,
                                            checkmarkColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
