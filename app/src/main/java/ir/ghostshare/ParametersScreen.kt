package ir.ghostshare

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextDirection

private enum class ParameterFilter { ALL, DEFAULT, CUSTOM }

private val AllParameterFilters = listOf(
    ParameterFilter.ALL,
    ParameterFilter.DEFAULT,
    ParameterFilter.CUSTOM
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ParametersScreen(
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
    var filter by remember { mutableStateOf(ParameterFilter.ALL) }
    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<String?>(null) }
    var showRestore by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    var selectedParams by remember { mutableStateOf(emptySet<String>()) }
    var pinnedParams by remember { mutableStateOf(PinnedParametersStore.load(context)) }
    val listState = rememberLazyListState()

    val inSelectionMode = selectedParams.isNotEmpty()

    BackHandler(enabled = inSelectionMode) {
        selectedParams = emptySet()
    }

    val updatePins = remember(context) {
        { transform: (Set<String>) -> Set<String> ->
            val next = transform(pinnedParams)
            pinnedParams = next
            PinnedParametersStore.save(context, next)
        }
    }

    val entries = remember(config.addedParameters, config.removedParameters, pinnedParams) {
        config.effectiveParameters().sortedWith(
            compareByDescending<String> { it in pinnedParams }.thenBy { it }
        )
    }
    val defaultCount = remember(entries) { entries.count { it in DefaultParameters.SET } }
    val customCount = remember(entries) { entries.count { it !in DefaultParameters.SET } }

    val needle = query.trim().lowercase()
    val visible = remember(entries, needle, filter) {
        entries.filter { name ->
            val matchesFilter = when (filter) {
                ParameterFilter.ALL -> true
                ParameterFilter.DEFAULT -> name in DefaultParameters.SET
                ParameterFilter.CUSTOM -> name !in DefaultParameters.SET
            }
            val matchesQuery = needle.isEmpty() || name.contains(needle)
            matchesFilter && matchesQuery
        }
    }

    val allVisibleSelected = visible.isNotEmpty() && visible.all { it in selectedParams }
    val allSelectedPinned = selectedParams.isNotEmpty() && selectedParams.all { it in pinnedParams }

    if (showAdd) {
        AddEntryDialog(
            title = stringResource(R.string.title_add_parameter),
            label = stringResource(R.string.hint_parameter_name),
            note = stringResource(R.string.note_parameter_wildcard),
            invalidMessage = stringResource(R.string.msg_invalid_parameter),
            existsMessage = stringResource(R.string.msg_already_exists),
            normalize = { if (it.trim() == "*") null else GhostConfig.normalizeParameter(it) },
            exists = { it in config.effectiveParameters() },
            onAdd = { name ->
                update { it.addParameter(name) }
                showAdd = false
            },
            onDismiss = { showAdd = false }
        )
    }

    editTarget?.let { oldName ->
        AddEntryDialog(
            title = stringResource(R.string.title_edit_parameter),
            label = stringResource(R.string.hint_parameter_name),
            note = stringResource(R.string.note_parameter_wildcard),
            invalidMessage = stringResource(R.string.msg_invalid_parameter),
            existsMessage = stringResource(R.string.msg_already_exists),
            initialValue = oldName,
            confirmText = stringResource(R.string.btn_save),
            normalize = { if (it.trim() == "*") null else GhostConfig.normalizeParameter(it) },
            exists = { it != oldName && it in config.effectiveParameters() },
            onAdd = { newName ->
                if (newName != oldName) {
                    update { it.removeParameter(oldName).addParameter(newName) }
                    if (oldName in pinnedParams) {
                        updatePins { (it - oldName) + newName }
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
            message = stringResource(R.string.msg_restore_defaults),
            confirmText = stringResource(R.string.btn_restore),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                update { it.restoreDefaultParameters() }
                updatePins { it.intersect(DefaultParameters.SET) }
                selectedParams = emptySet()
                showRestore = false
            },
            onDismiss = { showRestore = false }
        )
    }

    if (showDeleteSelected && selectedParams.isNotEmpty()) {
        val count = selectedParams.size
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_delete,
            title = stringResource(R.string.title_delete_selected),
            message = stringResource(R.string.msg_delete_selected, count),
            confirmText = stringResource(R.string.btn_delete),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                val toDelete = selectedParams
                update { current ->
                    var next = current
                    for (name in toDelete) {
                        next = next.removeParameter(name)
                    }
                    next
                }
                updatePins { it - toDelete }
                selectedParams = emptySet()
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
            title = R.string.title_params_help,
            sections = listOf(
                GuideSection(R.string.help_params_what_title, R.string.help_params_what_body),
                GuideSection(R.string.help_params_add_title, R.string.help_params_add_body),
                GuideSection(R.string.help_params_delete_title, R.string.help_params_delete_body),
                GuideSection(R.string.help_params_update_title, R.string.help_params_update_body),
                GuideSection(R.string.help_params_priority_title, R.string.help_params_priority_body),
                GuideSection(R.string.help_rules_test_title, R.string.help_rules_test_body)
            ),
            onDismiss = { showHelp = false }
        )
    }

    ScreenScaffold(
        title = stringResource(R.string.title_my_parameters),
        onBack = {
            if (inSelectionMode) selectedParams = emptySet() else onBack()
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
                    text = stringResource(R.string.btn_add_parameter),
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
                item(key = "search", contentType = "search") {
                    ExpressiveSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.hint_search_parameters),
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                    )
                }
                item(key = "filters", contentType = "filters") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .expressiveEntrance(1, delayStepMs = 35L, slideDistanceDp = 16f)
                    ) {
                        ExpressiveSlidingPillSelector(
                            options = AllParameterFilters,
                            selected = filter,
                            onSelect = { filter = it }
                        ) { item, isSelected ->
                            val label = when (item) {
                                ParameterFilter.ALL -> "${entries.size}"
                                ParameterFilter.DEFAULT -> "${stringResource(R.string.label_default)} ($defaultCount)"
                                ParameterFilter.CUSTOM -> "${stringResource(R.string.label_custom)} ($customCount)"
                            }
                            val textColor by animateColorAsState(
                                targetValue = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = GhostMotion.ColorSpring,
                                label = "param-filter-fg"
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                color = textColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
                if (visible.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        ExpressiveEmptyState(
                            icon = R.drawable.ic_tune,
                            message = stringResource(R.string.label_no_results)
                        )
                    }
                }
                itemsIndexed(visible, key = { _, name -> "param:$name" }, contentType = { _, _ -> "parameter" }) { index, name ->
                    val isDefault = name in DefaultParameters.SET
                    val isPinned = name in pinnedParams
                    val isSelected = name in selectedParams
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
                                                selectedParams = if (isSelected) {
                                                    selectedParams - name
                                                } else {
                                                    selectedParams + name
                                                }
                                            } else {
                                                editTarget = name
                                            }
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            selectedParams = if (isSelected) {
                                                selectedParams - name
                                            } else {
                                                selectedParams + name
                                            }
                                        }
                                    )
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(5.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ExpressiveValuePill(
                                            text = stringResource(if (isDefault) R.string.label_default else R.string.label_custom),
                                            containerColor = if (isDefault) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            },
                                            contentColor = if (isDefault) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onTertiaryContainer
                                            }
                                        )
                                        AnimatedVisibility(
                                            visible = isPinned,
                                            enter = scaleIn(GhostMotion.SpatialPlayfulFloat) + fadeIn(GhostMotion.EffectsFloat),
                                            exit = scaleOut(GhostMotion.SpatialFastFloat) + fadeOut(GhostMotion.EffectsFloat)
                                        ) {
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
                                                    updatePins { current ->
                                                        if (isPinned) current - name else current + name
                                                    }
                                                }
                                            )
                                            ExpressiveEditButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    editTarget = name
                                                }
                                            )
                                            FilledTonalIconButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    update { it.removeParameter(name) }
                                                    if (isPinned) updatePins { it - name }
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
                selectedCount = selectedParams.size,
                allVisibleSelected = allVisibleSelected,
                allSelectedPinned = allSelectedPinned,
                onClearSelection = { selectedParams = emptySet() },
                onToggleSelectAll = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectedParams = if (allVisibleSelected) emptySet() else selectedParams + visible
                },
                onTogglePinSelected = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    val targets = selectedParams
                    val unpinning = allSelectedPinned
                    updatePins { current -> if (unpinning) current - targets else current + targets }
                    selectedParams = emptySet()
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
