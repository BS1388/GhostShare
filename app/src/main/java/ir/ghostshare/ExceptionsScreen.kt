package ir.ghostshare

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextDirection

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExceptionsScreen(
    config: GhostConfig,
    update: ((GhostConfig) -> GhostConfig) -> Unit,
    onOpenSources: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<String?>(null) }
    var showRestore by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    var selectedDomains by remember { mutableStateOf(emptySet<String>()) }
    var pinnedDomains by remember {
        mutableStateOf(PinnedItemsStore.load(context, PinnedItemsStore.KEY_EXCEPTIONS))
    }
    val listState = rememberLazyListState()

    val inSelectionMode = selectedDomains.isNotEmpty()

    BackHandler(enabled = inSelectionMode) {
        selectedDomains = emptySet()
    }

    val updatePins = remember(context) {
        { transform: (Set<String>) -> Set<String> ->
            val next = transform(pinnedDomains)
            pinnedDomains = next
            PinnedItemsStore.save(context, PinnedItemsStore.KEY_EXCEPTIONS, next)
        }
    }

    val domains = remember(config.exceptionDomains, pinnedDomains) {
        config.exceptionDomains.sortedWith(
            compareByDescending<String> { it in pinnedDomains }.thenBy { it }
        )
    }
    val needle = query.trim().lowercase()
    val visible = remember(domains, needle) {
        if (needle.isEmpty()) domains else domains.filter { it.contains(needle) }
    }

    val allVisibleSelected = visible.isNotEmpty() && visible.all { it in selectedDomains }
    val allSelectedPinned = selectedDomains.isNotEmpty() && selectedDomains.all { it in pinnedDomains }

    if (showAdd) {
        AddEntryDialog(
            title = stringResource(R.string.title_add_domain),
            label = stringResource(R.string.hint_domain),
            note = null,
            invalidMessage = stringResource(R.string.msg_invalid_domain),
            existsMessage = stringResource(R.string.msg_already_exists),
            normalize = { GhostConfig.normalizeDomain(it) },
            exists = { it in config.exceptionDomains },
            onAdd = { domain ->
                update { it.copy(exceptionDomains = it.exceptionDomains + domain) }
                showAdd = false
            },
            onDismiss = { showAdd = false }
        )
    }

    editTarget?.let { oldDomain ->
        AddEntryDialog(
            title = stringResource(R.string.title_edit_domain),
            label = stringResource(R.string.hint_domain),
            note = null,
            invalidMessage = stringResource(R.string.msg_invalid_domain),
            existsMessage = stringResource(R.string.msg_already_exists),
            initialValue = oldDomain,
            confirmText = stringResource(R.string.btn_save),
            normalize = { GhostConfig.normalizeDomain(it) },
            exists = { it != oldDomain && it in config.exceptionDomains },
            onAdd = { newDomain ->
                if (newDomain != oldDomain) {
                    update { it.copy(exceptionDomains = (it.exceptionDomains - oldDomain) + newDomain) }
                    if (oldDomain in pinnedDomains) {
                        updatePins { (it - oldDomain) + newDomain }
                    }
                }
                editTarget = null
            },
            onDismiss = { editTarget = null }
        )
    }

    if (showRestore) {
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_restore,
            title = stringResource(R.string.title_restore_defaults),
            message = stringResource(R.string.msg_restore_exceptions),
            confirmText = stringResource(R.string.btn_restore),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                update { it.restoreDefaultExceptions() }
                updatePins { emptySet() }
                selectedDomains = emptySet()
                showRestore = false
            },
            onDismiss = { showRestore = false }
        )
    }

    if (showDeleteSelected && selectedDomains.isNotEmpty()) {
        val count = selectedDomains.size
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_delete,
            title = stringResource(R.string.title_delete_selected_items),
            message = stringResource(R.string.msg_delete_selected_items, count),
            confirmText = stringResource(R.string.btn_delete),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                val toDelete = selectedDomains
                update { it.copy(exceptionDomains = it.exceptionDomains - toDelete) }
                updatePins { it - toDelete }
                selectedDomains = emptySet()
                showDeleteSelected = false
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(context.getString(R.string.msg_deleted_count, count))
                }
            },
            onDismiss = { showDeleteSelected = false }
        )
    }

    if (showHelp) {
        GuideDialog(
            title = R.string.title_exceptions_help,
            sections = listOf(
                GuideSection(R.string.help_exc_what_title, R.string.help_exc_what_body),
                GuideSection(R.string.help_exc_add_title, R.string.help_exc_add_body),
                GuideSection(R.string.help_exc_when_title, R.string.help_exc_when_body),
                GuideSection(R.string.help_exc_priority_title, R.string.help_exc_priority_body),
                GuideSection(R.string.help_exc_update_title, R.string.help_exc_update_body),
                GuideSection(R.string.help_rules_test_title, R.string.help_rules_test_body)
            ),
            onDismiss = { showHelp = false }
        )
    }

    ScreenScaffold(
        title = stringResource(R.string.title_exceptions),
        onBack = {
            if (inSelectionMode) selectedDomains = emptySet() else onBack()
        },
        snackbarHost = { SnackbarHost(snackbar) },
        actions = {
            if (!inSelectionMode) {
                ExpressiveTopBarAction(
                    icon = R.drawable.ic_help,
                    contentDescription = stringResource(R.string.cd_help),
                    onClick = { showHelp = true }
                )
                ExpressiveTopBarAction(
                    icon = R.drawable.ic_sync,
                    contentDescription = stringResource(R.string.cd_update),
                    onClick = onOpenSources
                )
                ExpressiveTopBarAction(
                    icon = R.drawable.ic_restore,
                    contentDescription = stringResource(R.string.title_restore_defaults),
                    onClick = { showRestore = true }
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = !inSelectionMode,
                enter = scaleIn(GhostMotion.SpatialPlayfulFloat) + fadeIn(GhostMotion.EffectsFloat),
                exit = scaleOut(GhostMotion.SpatialFastFloat) + fadeOut(GhostMotion.EffectsFloat)
            ) {
                ExpressiveFab(
                    icon = R.drawable.ic_add,
                    text = stringResource(R.string.title_add_domain),
                    onClick = { showAdd = true }
                )
            }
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
                        text = stringResource(R.string.desc_exceptions_websites),
                        icon = R.drawable.ic_public,
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                    )
                }
                if (domains.size > 4) {
                    item(key = "search", contentType = "search") {
                        ExpressiveSearchBar(
                            query = query,
                            onQueryChange = { query = it },
                            placeholder = stringResource(R.string.hint_domain),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        ExpressiveEmptyState(
                            icon = R.drawable.ic_public,
                            message = stringResource(
                                if (domains.isEmpty()) R.string.label_empty_list else R.string.label_no_results
                            )
                        )
                    }
                }
                itemsIndexed(visible, key = { _, domain -> "exc:$domain" }, contentType = { _, _ -> "domain" }) { index, domain ->
                    val isPinned = domain in pinnedDomains
                    val isSelected = domain in selectedDomains
                    val position = expressiveGroupPosition(index, visible.size)
                    val rowShape = expressiveGroupShape(position)

                    val rowColor = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
                        isPinned -> MaterialTheme.colorScheme.surfaceContainerHigh
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    }

                    Surface(
                        shape = rowShape,
                        color = rowColor,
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
                                    .combinedClickable(
                                        onClick = {
                                            if (inSelectionMode) {
                                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                selectedDomains = if (isSelected) selectedDomains - domain else selectedDomains + domain
                                            } else {
                                                editTarget = domain
                                            }
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            selectedDomains = if (isSelected) selectedDomains - domain else selectedDomains + domain
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveIconTile(
                                    icon = R.drawable.ic_public,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = domain,
                                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    AnimatedVisibility(
                                        visible = isPinned,
                                        enter = scaleIn(GhostMotion.SpatialPlayfulFloat) + fadeIn(GhostMotion.EffectsFloat),
                                        exit = scaleOut(GhostMotion.SpatialFastFloat) + fadeOut(GhostMotion.EffectsFloat)
                                    ) {
                                        Column {
                                            Spacer(Modifier.height(4.dp))
                                            ExpressiveValuePill(
                                                text = stringResource(R.string.label_pinned),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .width(110.dp)
                                        .height(34.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    if (inSelectionMode) {
                                        ExpressiveSelectionCheckmark(selected = isSelected)
                                    } else {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            ExpressivePinButton(
                                                pinned = isPinned,
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    updatePins { current -> if (isPinned) current - domain else current + domain }
                                                }
                                            )
                                            ExpressiveEditButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    editTarget = domain
                                                }
                                            )
                                            FilledTonalIconButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    update { it.copy(exceptionDomains = it.exceptionDomains - domain) }
                                                    if (isPinned) updatePins { it - domain }
                                                },
                                                shape = CircleShape,
                                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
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
            ExpressiveSelectionActionBar(
                visible = inSelectionMode,
                selectedCount = selectedDomains.size,
                allVisibleSelected = allVisibleSelected,
                allSelectedPinned = allSelectedPinned,
                onClearSelection = { selectedDomains = emptySet() },
                onToggleSelectAll = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectedDomains = if (allVisibleSelected) emptySet() else selectedDomains + visible
                },
                onTogglePinSelected = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    val targets = selectedDomains
                    val unpinning = allSelectedPinned
                    updatePins { current -> if (unpinning) current - targets else current + targets }
                    selectedDomains = emptySet()
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        snackbar.showSnackbar(
                            context.getString(
                                if (unpinning) R.string.msg_unpinned_count else R.string.msg_pinned_count,
                                targets.size
                            )
                        )
                    }
                },
                onDeleteSelected = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    showDeleteSelected = true
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}
