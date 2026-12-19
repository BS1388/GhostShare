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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RedirectRulesScreen(
    config: GhostConfig,
    update: ((GhostConfig) -> GhostConfig) -> Unit,
    onOpenSources: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<String?>(null) }
    var showRestore by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    var selectedRules by remember { mutableStateOf(emptySet<String>()) }
    var pinnedRules by remember {
        mutableStateOf(PinnedItemsStore.load(context, PinnedItemsStore.KEY_REDIRECT_RULES))
    }
    val listState = rememberLazyListState()

    val inSelectionMode = selectedRules.isNotEmpty()

    BackHandler(enabled = inSelectionMode) {
        selectedRules = emptySet()
    }

    val updatePins = remember(context) {
        { transform: (Set<String>) -> Set<String> ->
            val next = transform(pinnedRules)
            pinnedRules = next
            PinnedItemsStore.save(context, PinnedItemsStore.KEY_REDIRECT_RULES, next)
        }
    }

    val rules = remember(config.redirectRules, pinnedRules) {
        config.redirectRules.sortedWith(
            compareByDescending<String> { it in pinnedRules }.thenBy { sortKey(it) }
        )
    }

    val allVisibleSelected = rules.isNotEmpty() && rules.all { it in selectedRules }
    val allSelectedPinned = selectedRules.isNotEmpty() && selectedRules.all { it in pinnedRules }

    if (showAdd) {
        AddEntryDialog(
            title = stringResource(R.string.title_add_redirect_rule),
            label = stringResource(R.string.hint_redirect_rule),
            note = stringResource(R.string.note_redirect_rule),
            invalidMessage = stringResource(R.string.msg_invalid_redirect_rule),
            existsMessage = stringResource(R.string.msg_already_exists),
            normalize = { RedirectRules.normalize(it) },
            exists = { it in config.redirectRules },
            onAdd = { rule ->
                update { it.copy(redirectRules = it.redirectRules + rule) }
                showAdd = false
            },
            onDismiss = { showAdd = false }
        )
    }

    editTarget?.let { oldRule ->
        AddEntryDialog(
            title = stringResource(R.string.title_edit_redirect_rule),
            label = stringResource(R.string.hint_redirect_rule),
            note = stringResource(R.string.note_redirect_rule),
            invalidMessage = stringResource(R.string.msg_invalid_redirect_rule),
            existsMessage = stringResource(R.string.msg_already_exists),
            initialValue = oldRule,
            confirmText = stringResource(R.string.btn_save),
            normalize = { RedirectRules.normalize(it) },
            exists = { it != oldRule && it in config.redirectRules },
            onAdd = { newRule ->
                if (newRule != oldRule) {
                    update { it.copy(redirectRules = (it.redirectRules - oldRule) + newRule) }
                    if (oldRule in pinnedRules) {
                        updatePins { (it - oldRule) + newRule }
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
            message = stringResource(R.string.msg_restore_redirect_rules),
            confirmText = stringResource(R.string.btn_restore),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                update { it.restoreDefaultRedirectRules() }
                updatePins { it.intersect(DefaultRedirectRules.SET) }
                selectedRules = emptySet()
                showRestore = false
            },
            onDismiss = { showRestore = false }
        )
    }

    if (showDeleteSelected && selectedRules.isNotEmpty()) {
        val count = selectedRules.size
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_delete,
            title = stringResource(R.string.title_delete_selected_items),
            message = stringResource(R.string.msg_delete_selected_items, count),
            confirmText = stringResource(R.string.btn_delete),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                val toDelete = selectedRules
                update { it.copy(redirectRules = it.redirectRules - toDelete) }
                updatePins { it - toDelete }
                selectedRules = emptySet()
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
            title = R.string.title_redirect_help,
            sections = listOf(
                GuideSection(R.string.help_redir_what_title, R.string.help_redir_what_body),
                GuideSection(R.string.help_redir_switch_title, R.string.help_redir_switch_body),
                GuideSection(R.string.help_redir_short_title, R.string.help_redir_short_body),
                GuideSection(R.string.help_redir_rule_title, R.string.help_redir_rule_body),
                GuideSection(R.string.help_redir_safety_title, R.string.help_redir_safety_body),
                GuideSection(R.string.help_redir_update_title, R.string.help_redir_update_body),
                GuideSection(R.string.help_rules_test_title, R.string.help_rules_test_body)
            ),
            onDismiss = { showHelp = false }
        )
    }

    ScreenScaffold(
        title = stringResource(R.string.title_redirect),
        onBack = {
            if (inSelectionMode) selectedRules = emptySet() else onBack()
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
                    text = stringResource(R.string.title_add_redirect_rule),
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
                item(key = "switch", contentType = "switch") {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                    ) {
                        ExpressiveSwitchCard(
                            icon = R.drawable.ic_link,
                            title = stringResource(R.string.title_redirect),
                            description = stringResource(R.string.desc_redirect),
                            checked = config.redirectUnwrap,
                            onCheckedChange = { on -> update { it.copy(redirectUnwrap = on) } }
                        )
                    }
                }
                item(key = "note", contentType = "note") {
                    ExpressiveInfoBanner(
                        text = stringResource(R.string.desc_redirect_rules_screen),
                        icon = R.drawable.ic_link,
                        modifier = Modifier
                            .padding(bottom = 12.dp)
                            .expressiveEntrance(1, delayStepMs = 30L, slideDistanceDp = 16f)
                    )
                }
                if (rules.isEmpty()) {
                    item(key = "empty", contentType = "empty") {
                        ExpressiveEmptyState(
                            icon = R.drawable.ic_link,
                            message = stringResource(R.string.label_empty_list)
                        )
                    }
                }
                itemsIndexed(rules, key = { _, rule -> "redir:$rule" }, contentType = { _, _ -> "redirect" }) { index, rule ->
                    val isPinned = rule in pinnedRules
                    val isSelected = rule in selectedRules
                    val position = expressiveGroupPosition(index, rules.size)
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
                                                selectedRules = if (isSelected) selectedRules - rule else selectedRules + rule
                                            } else {
                                                editTarget = rule
                                            }
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            selectedRules = if (isSelected) selectedRules - rule else selectedRules + rule
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveIconTile(
                                    icon = R.drawable.ic_link,
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    AnimatedVisibility(
                                        visible = isPinned,
                                        enter = scaleIn(GhostMotion.SpatialPlayfulFloat) + fadeIn(GhostMotion.EffectsFloat),
                                        exit = scaleOut(GhostMotion.SpatialFastFloat) + fadeOut(GhostMotion.EffectsFloat)
                                    ) {
                                        Column {
                                            Spacer(Modifier.height(5.dp))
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
                                                    updatePins { current -> if (isPinned) current - rule else current + rule }
                                                }
                                            )
                                            ExpressiveEditButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    editTarget = rule
                                                }
                                            )
                                            FilledTonalIconButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    update { it.copy(redirectRules = it.redirectRules - rule) }
                                                    if (isPinned) updatePins { it - rule }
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
                selectedCount = selectedRules.size,
                allVisibleSelected = allVisibleSelected,
                allSelectedPinned = allSelectedPinned,
                onClearSelection = { selectedRules = emptySet() },
                onToggleSelectAll = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    selectedRules = if (allVisibleSelected) emptySet() else selectedRules + rules
                },
                onTogglePinSelected = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    val targets = selectedRules
                    val unpinning = allSelectedPinned
                    updatePins { current -> if (unpinning) current - targets else current + targets }
                    selectedRules = emptySet()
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

private fun sortKey(rule: String): String =
    rule.removePrefix("^").removePrefix("https?://").removePrefix("(?:[a-z0-9-]+\\.)*?").removePrefix("(?:[a-z0-9.-]*\\.)?")
