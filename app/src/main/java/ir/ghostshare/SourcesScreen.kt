package ir.ghostshare

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SourcesScreen(
    kind: SourceKind,
    update: ((GhostConfig) -> GhostConfig) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var sources by remember { mutableStateOf(SourceStore.sources(context, kind)) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<ListSource?>(null) }
    var removeTarget by remember { mutableStateOf<ListSource?>(null) }
    val listState = rememberLazyListState()

    val titleRes = when (kind) {
        SourceKind.PARAMETERS -> R.string.title_update_params
        SourceKind.EXCEPTIONS -> R.string.title_update_exceptions
        SourceKind.SITE_RULES -> R.string.title_update_site_rules
        SourceKind.REDIRECTS -> R.string.title_update_redirects
    }
    val descRes = when (kind) {
        SourceKind.PARAMETERS -> R.string.desc_update_params
        SourceKind.EXCEPTIONS -> R.string.desc_update_exceptions
        SourceKind.SITE_RULES -> R.string.desc_update_site_rules
        SourceKind.REDIRECTS -> R.string.desc_update_redirects
    }
    val noteRes = when (kind) {
        SourceKind.PARAMETERS -> R.string.note_source_url_params
        SourceKind.EXCEPTIONS -> R.string.note_source_url_exceptions
        SourceKind.SITE_RULES -> R.string.note_source_url_site_rules
        SourceKind.REDIRECTS -> R.string.note_source_url_redirects
    }

    fun runUpdate(source: ListSource) {
        if (busyId != null) return
        busyId = source.id
        scope.launch {
            val message = try {
                val parsed = withContext(Dispatchers.IO) {
                    SourceUpdater.parse(source, kind, ListFetcher.fetch(source.url))
                }
                var result = UpdateResult(0, 0)
                update { current ->
                    val (next, applied) = SourceUpdater.apply(kind, current, parsed)
                    result = applied
                    next
                }
                SourceStore.markUpdated(context, kind, source.id)
                when {
                    result.found == 0 -> context.getString(R.string.msg_update_empty, source.name)
                    result.added > 0 -> context.getString(R.string.msg_update_added, source.name, result.added)
                    else -> context.getString(R.string.msg_update_none, source.name)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: FetchException) {
                when (e.reason) {
                    FetchException.Reason.HTTP -> context.getString(R.string.err_update_http, e.httpCode)
                    FetchException.Reason.TOO_LARGE -> context.getString(R.string.err_update_large)
                    FetchException.Reason.UNRECOGNIZED -> context.getString(R.string.err_update_format)
                    FetchException.Reason.NETWORK -> context.getString(R.string.err_update_network)
                }
            } catch (_: Exception) {
                context.getString(R.string.err_update_network)
            }
            busyId = null
            refresh++
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    if (showAdd) {
        SourceBottomSheet(
            note = stringResource(noteRes),
            existing = sources,
            initialSource = null,
            onSave = { name, url ->
                val added = SourceStore.addCustom(context, kind, name, url)
                showAdd = false
                if (added != null) {
                    sources = SourceStore.sources(context, kind)
                    runUpdate(added)
                }
            },
            onDismiss = { showAdd = false }
        )
    }

    editTarget?.let { target ->
        SourceBottomSheet(
            note = stringResource(noteRes),
            existing = sources,
            initialSource = target,
            onSave = { name, url ->
                val currentOrder = sources.map { it.id }
                SourceStore.removeCustom(context, kind, target.id)
                val saved = SourceStore.addCustom(context, kind, name, url)
                if (saved != null) {
                    SourceStore.saveOrder(
                        context,
                        kind,
                        currentOrder.map { if (it == target.id) saved.id else it }
                    )
                }
                sources = SourceStore.sources(context, kind)
                refresh++
                editTarget = null
            },
            onDismiss = { editTarget = null }
        )
    }

    removeTarget?.let { target ->
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_delete,
            title = stringResource(R.string.title_remove_source),
            message = stringResource(R.string.msg_remove_source, target.name),
            confirmText = stringResource(R.string.cd_remove),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                SourceStore.removeCustom(context, kind, target.id)
                sources = SourceStore.sources(context, kind)
                removeTarget = null
            },
            onDismiss = { removeTarget = null }
        )
    }

    ScreenScaffold(
        title = stringResource(titleRes),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExpressiveFab(
                icon = R.drawable.ic_add,
                text = stringResource(R.string.btn_add_source),
                onClick = { showAdd = true }
            )
        }
    ) { inner ->
        Box(
            modifier = Modifier
                .padding(inner)
                .fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                item(key = "note", contentType = "note") {
                    ExpressiveInfoBanner(
                        text = stringResource(descRes),
                        icon = R.drawable.ic_sync,
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                    )
                }
                itemsIndexed(sources, key = { _, source -> "src:${source.id}" }, contentType = { _, _ -> "source" }) { index, source ->
                    val busy = busyId == source.id
                    val position = expressiveGroupPosition(index, sources.size)
                    val rowShape = expressiveGroupShape(position)

                    val updated = remember(refresh, source.id) {
                        SourceStore.lastUpdated(context, kind, source.id)
                    }
                    val status = if (updated > 0L) {
                        stringResource(
                            R.string.label_last_updated,
                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(updated))
                        )
                    } else {
                        stringResource(R.string.label_never_updated)
                    }

                    Surface(
                        shape = rowShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        onClick = { if (busyId == null) runUpdate(source) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                fadeInSpec = GhostMotion.ListFadeIn,
                                placementSpec = GhostMotion.ListPlacement,
                                fadeOutSpec = GhostMotion.ListFadeOut
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (busy) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ExpressiveRefreshIcon(
                                            isRefreshing = busy,
                                            size = 22.dp,
                                            tint = if (busy) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                            contentDescription = stringResource(R.string.cd_update)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = source.url.removePrefix("https://"),
                                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ExpressiveValuePill(
                                    text = status,
                                    containerColor = if (updated > 0L) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (updated > 0L) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            SourceStore.move(context, kind, source.id, -1)
                                            sources = SourceStore.sources(context, kind)
                                        },
                                        enabled = index > 0,
                                        shape = CircleShape,
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_arrow_upward),
                                            contentDescription = stringResource(R.string.cd_move_up),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    FilledTonalIconButton(
                                        onClick = {
                                            SourceStore.move(context, kind, source.id, 1)
                                            sources = SourceStore.sources(context, kind)
                                        },
                                        enabled = index < sources.lastIndex,
                                        shape = CircleShape,
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_arrow_downward),
                                            contentDescription = stringResource(R.string.cd_move_down),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (!source.builtIn) {
                                        ExpressiveEditButton(
                                            onClick = { editTarget = source }
                                        )
                                        FilledTonalIconButton(
                                            onClick = { removeTarget = source },
                                            shape = CircleShape,
                                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer
                                            ),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_delete),
                                                contentDescription = stringResource(R.string.cd_remove),
                                                modifier = Modifier.size(16.dp)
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceBottomSheet(
    note: String,
    existing: List<ListSource>,
    initialSource: ListSource?,
    onSave: (name: String, url: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialSource?.id) { mutableStateOf(initialSource?.name.orEmpty()) }
    var url by remember(initialSource?.id) { mutableStateOf(initialSource?.url.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    val invalidMessage = stringResource(R.string.msg_invalid_source_url)
    val existsMessage = stringResource(R.string.msg_already_exists)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(if (initialSource == null) R.string.title_add_source else R.string.title_edit_source),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.hint_source_name)) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    error = null
                },
                label = { Text(stringResource(R.string.hint_source_url)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                singleLine = true,
                isError = error != null,
                supportingText = { Text(error ?: note) },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.btn_cancel))
                }
                Button(
                    onClick = {
                        val normalized = SourceCatalog.normalizeUrl(url)
                        if (normalized == null) {
                            error = invalidMessage
                        } else if (existing.any { it.id != initialSource?.id && it.url.equals(normalized, ignoreCase = true) }) {
                            error = existsMessage
                        } else {
                            onSave(name, url)
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(if (initialSource == null) R.string.btn_add else R.string.btn_save))
                }
            }
        }
    }
}
