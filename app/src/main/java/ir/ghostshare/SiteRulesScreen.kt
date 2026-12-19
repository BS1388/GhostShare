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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private data class RuleEditor(val domain: String?)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SiteRulesScreen(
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
    var editor by remember { mutableStateOf<RuleEditor?>(null) }
    var showRestore by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    var selectedDomains by remember { mutableStateOf(emptySet<String>()) }
    var pinnedDomains by remember {
        mutableStateOf(PinnedItemsStore.load(context, PinnedItemsStore.KEY_SITE_RULES))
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
            PinnedItemsStore.save(context, PinnedItemsStore.KEY_SITE_RULES, next)
        }
    }

    val rules = remember(config.siteRules, pinnedDomains) {
        config.siteRules.entries.sortedWith(
            compareByDescending<Map.Entry<String, SiteRule>> { it.key in pinnedDomains }.thenBy { it.key }
        )
    }
    val needle = query.trim().lowercase()
    val visible = remember(rules, needle) {
        if (needle.isEmpty()) rules else rules.filter { it.key.contains(needle) }
    }
    val visibleKeys = remember(visible) { visible.map { it.key } }
    val allVisibleSelected = visibleKeys.isNotEmpty() && visibleKeys.all { it in selectedDomains }
    val allSelectedPinned = selectedDomains.isNotEmpty() && selectedDomains.all { it in pinnedDomains }
    val allParameters = stringResource(R.string.label_all_parameters)

    editor?.let { current ->
        SiteRuleBottomSheet(
            initialDomain = current.domain,
            initialRule = current.domain?.let { config.siteRules[it] },
            existingDomains = config.siteRules.keys,
            onSave = { domain, rule ->
                val oldDomain = current.domain
                update { cfg ->
                    val base = if (oldDomain != null && oldDomain != domain) cfg.siteRules - oldDomain else cfg.siteRules
                    cfg.copy(siteRules = base + (domain to rule))
                }
                if (oldDomain != null && oldDomain != domain && oldDomain in pinnedDomains) {
                    updatePins { (it - oldDomain) + domain }
                }
                editor = null
            },
            onDismiss = { editor = null }
        )
    }

    if (showHelp) {
        GuideDialog(
            title = R.string.title_site_rules_help,
            sections = listOf(
                GuideSection(R.string.help_rules_what_title, R.string.help_rules_what_body),
                GuideSection(R.string.help_rules_fields_title, R.string.help_rules_fields_body),
                GuideSection(R.string.help_rules_star_title, R.string.help_rules_star_body),
                GuideSection(R.string.help_rules_priority_title, R.string.help_rules_priority_body),
                GuideSection(R.string.help_rules_example_title, R.string.help_rules_example_body),
                GuideSection(R.string.help_rules_test_title, R.string.help_rules_test_body)
            ),
            onDismiss = { showHelp = false }
        )
    }

    if (showRestore) {
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_restore,
            title = stringResource(R.string.title_restore_defaults),
            message = stringResource(R.string.msg_restore_site_rules),
            confirmText = stringResource(R.string.btn_restore),
            dismissText = stringResource(R.string.btn_cancel),
            destructive = true,
            onConfirm = {
                var restoredKeys: Set<String> = emptySet()
                update {
                    val next = it.restoreDefaultSiteRules()
                    restoredKeys = next.siteRules.keys
                    next
                }
                updatePins { it.intersect(restoredKeys) }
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
                update { it.copy(siteRules = it.siteRules - toDelete) }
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

    ScreenScaffold(
        title = stringResource(R.string.title_site_rules),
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
                    text = stringResource(R.string.btn_add_site_rule),
                    onClick = { editor = RuleEditor(null) }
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
                        text = stringResource(R.string.desc_site_rules_screen),
                        icon = R.drawable.ic_shield_check,
                        modifier = Modifier
                            .padding(bottom = 10.dp)
                            .expressiveEntrance(0, delayStepMs = 30L, slideDistanceDp = 16f)
                    )
                }
                if (rules.size > 4) {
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
                            icon = R.drawable.ic_shield_check,
                            message = stringResource(
                                if (rules.isEmpty()) R.string.label_empty_list else R.string.label_no_results
                            )
                        )
                    }
                }
                itemsIndexed(visible, key = { _, entry -> "site:${entry.key}" }, contentType = { _, _ -> "site_rule" }) { index, (domain, rule) ->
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
                                                editor = RuleEditor(domain)
                                            }
                                        },
                                        onLongClick = {
                                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                            selectedDomains = if (isSelected) selectedDomains - domain else selectedDomains + domain
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveIconTile(
                                    icon = R.drawable.ic_shield_check,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = domain,
                                            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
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
                                    if (rule.keep.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.fmt_rule_keep,
                                                    rule.keep.toRuleText(allParameters)
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (rule.strip.isNotEmpty()) {
                                        Spacer(Modifier.height(5.dp))
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    R.string.fmt_rule_strip,
                                                    rule.strip.toRuleText(allParameters)
                                                ),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
                                                    editor = RuleEditor(domain)
                                                }
                                            )
                                            FilledTonalIconButton(
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                                    update { it.copy(siteRules = it.siteRules - domain) }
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
                    selectedDomains = if (allVisibleSelected) emptySet() else selectedDomains + visibleKeys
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SiteRuleBottomSheet(
    initialDomain: String?,
    initialRule: SiteRule?,
    existingDomains: Set<String>,
    onSave: (String, SiteRule) -> Unit,
    onDismiss: () -> Unit
) {
    var domainText by remember { mutableStateOf(initialDomain.orEmpty()) }
    var keepText by remember { mutableStateOf(initialRule?.keep?.sorted()?.joinToString(", ").orEmpty()) }
    var stripText by remember { mutableStateOf(initialRule?.strip?.sorted()?.joinToString(", ").orEmpty()) }
    var domainError by remember { mutableStateOf<String?>(null) }
    var paramError by remember { mutableStateOf<String?>(null) }

    val invalidDomain = stringResource(R.string.msg_invalid_domain)
    val invalidParameter = stringResource(R.string.msg_invalid_parameter)
    val existsMessage = stringResource(R.string.msg_already_exists)
    val emptyMessage = stringResource(R.string.msg_rule_empty)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = stringResource(if (initialDomain == null) R.string.title_add_site_rule else R.string.title_edit_site_rule),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.expressiveEntrance(0, delayStepMs = 25L, slideDistanceDp = 14f)
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = domainText,
                onValueChange = {
                    domainText = it
                    domainError = null
                },
                label = { Text(stringResource(R.string.hint_domain)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                singleLine = true,
                isError = domainError != null,
                supportingText = { if (domainError != null) Text(domainError.orEmpty()) },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(1, delayStepMs = 25L, slideDistanceDp = 14f)
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = keepText,
                onValueChange = {
                    keepText = it
                    paramError = null
                },
                label = { Text(stringResource(R.string.label_rule_keep)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                isError = paramError != null,
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(2, delayStepMs = 25L, slideDistanceDp = 14f)
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = stripText,
                onValueChange = {
                    stripText = it
                    paramError = null
                },
                label = { Text(stringResource(R.string.label_rule_strip)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                isError = paramError != null,
                supportingText = { Text(paramError ?: stringResource(R.string.note_rule_params)) },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(3, delayStepMs = 25L, slideDistanceDp = 14f)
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
                        val domain = GhostConfig.normalizeDomain(domainText)
                        val keep = parseNames(keepText)
                        val strip = parseNames(stripText)
                        when {
                            domain == null -> domainError = invalidDomain
                            domain != initialDomain && domain in existingDomains -> domainError = existsMessage
                            keep == null || strip == null -> paramError = invalidParameter
                            keep.isEmpty() && strip.isEmpty() -> paramError = emptyMessage
                            else -> onSave(domain, SiteRule(keep, strip))
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(stringResource(R.string.btn_save))
                }
            }
        }
    }
}

private fun Set<String>.toRuleText(allLabel: String): String =
    sorted().joinToString(", ") { if (it == "*") allLabel else it }

private fun parseNames(text: String): Set<String>? {
    val result = LinkedHashSet<String>()
    for (part in text.split(',', ';', '\n', ' ')) {
        val token = part.trim()
        if (token.isEmpty()) continue
        result.add(GhostConfig.normalizeParameter(token) ?: return null)
    }
    return result
}
