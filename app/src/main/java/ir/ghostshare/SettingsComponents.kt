package ir.ghostshare

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

fun Modifier.expressiveEntrance(
    index: Int,
    delayStepMs: Long = 38L,
    slideDistanceDp: Float = 26f
): Modifier = composed {
    val progress = remember { Animatable(0f) }
    val density = LocalDensity.current
    val slidePx = remember(density, slideDistanceDp) { with(density) { slideDistanceDp.dp.toPx() } }

    LaunchedEffect(Unit) {
        if (index > 0) delay((index.coerceAtMost(8)) * delayStepMs)
        progress.animateTo(1f, animationSpec = GhostMotion.SpatialDefaultFloat)
    }

    this.graphicsLayer {
        val p = progress.value
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - p) * slidePx
        val s = 0.94f + (0.06f * p)
        scaleX = s
        scaleY = s
    }
}

fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.962f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = GhostMotion.SpatialFastFloat,
        label = "expressive-press-scale"
    )
    this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

fun Modifier.expressiveSquashStretch(
    interactionSource: MutableInteractionSource,
    pressedScaleX: Float = 1.02f,
    pressedScaleY: Float = 0.94f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val sx = animateFloatAsState(
        targetValue = if (pressed) pressedScaleX else 1f,
        animationSpec = GhostMotion.SpatialPlayfulFloat,
        label = "squash-x"
    )
    val sy = animateFloatAsState(
        targetValue = if (pressed) pressedScaleY else 1f,
        animationSpec = GhostMotion.SpatialPlayfulFloat,
        label = "squash-y"
    )
    this.graphicsLayer {
        scaleX = sx.value
        scaleY = sy.value
    }
}

enum class ExpressiveGroupPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

fun expressiveGroupPosition(index: Int, count: Int): ExpressiveGroupPosition = when {
    count <= 1 -> ExpressiveGroupPosition.SINGLE
    index == 0 -> ExpressiveGroupPosition.TOP
    index == count - 1 -> ExpressiveGroupPosition.BOTTOM
    else -> ExpressiveGroupPosition.MIDDLE
}

private val ExpressiveSingleShape = RoundedCornerShape(28.dp)
private val ExpressiveTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
private val ExpressiveMiddleShape = RoundedCornerShape(8.dp)
private val ExpressiveBottomShape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 28.dp, bottomEnd = 28.dp)

fun expressiveGroupShape(position: ExpressiveGroupPosition): Shape = when (position) {
    ExpressiveGroupPosition.SINGLE -> ExpressiveSingleShape
    ExpressiveGroupPosition.TOP -> ExpressiveTopShape
    ExpressiveGroupPosition.MIDDLE -> ExpressiveMiddleShape
    ExpressiveGroupPosition.BOTTOM -> ExpressiveBottomShape
}

@Composable
fun rememberMorphingGroupShape(
    position: ExpressiveGroupPosition,
    pressed: Boolean
): Shape {
    val outer by animateDpAsState(
        targetValue = if (pressed) 18.dp else 28.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "morph-outer"
    )
    val inner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 8.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "morph-inner"
    )
    return when (position) {
        ExpressiveGroupPosition.SINGLE -> RoundedCornerShape(outer)
        ExpressiveGroupPosition.TOP -> RoundedCornerShape(
            topStart = outer, topEnd = outer, bottomStart = inner, bottomEnd = inner
        )
        ExpressiveGroupPosition.MIDDLE -> RoundedCornerShape(inner)
        ExpressiveGroupPosition.BOTTOM -> RoundedCornerShape(
            topStart = inner, topEnd = inner, bottomStart = outer, bottomEnd = outer
        )
    }
}

@Composable
fun DirectionalChevron(
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Icon(
        painter = painterResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = tint,
        modifier = modifier
            .size(20.dp)
            .graphicsLayer { scaleX = if (isRtl) -1f else 1f }
    )
}

@Composable
fun DirectionalBackIcon(tint: Color = MaterialTheme.colorScheme.onSurface) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Icon(
        painter = painterResource(R.drawable.ic_arrow_back),
        contentDescription = stringResource(R.string.cd_back),
        tint = tint,
        modifier = Modifier
            .size(20.dp)
            .graphicsLayer { scaleX = if (isRtl) -1f else 1f }
    )
}

@Composable
fun <T> ExpressiveSlidingPillSelector(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    indicatorColor: Color = MaterialTheme.colorScheme.primary,
    contentPadding: Dp = 4.dp,
    itemContent: @Composable (item: T, isSelected: Boolean) -> Unit
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val offsets = remember(options.size) { FloatArray(options.size) }
    val widths = remember(options.size) { FloatArray(options.size) }
    var layoutVersion by remember(options.size) { mutableIntStateOf(0) }
    var hasSnapped by remember(options.size) { mutableStateOf(false) }
    var lastSelectedIndex by remember(options.size) { mutableIntStateOf(selectedIndex) }

    val pillX = remember(options.size) { Animatable(0f) }
    val pillW = remember(options.size) { Animatable(0f) }

    LaunchedEffect(selectedIndex, layoutVersion) {
        if (selectedIndex !in offsets.indices) return@LaunchedEffect
        val targetX = offsets[selectedIndex]
        val targetW = widths[selectedIndex]
        if (targetW <= 1f) return@LaunchedEffect

        val selectionChanged = selectedIndex != lastSelectedIndex
        lastSelectedIndex = selectedIndex

        if (!hasSnapped || !selectionChanged) {
            pillX.snapTo(targetX)
            pillW.snapTo(targetW)
            hasSnapped = true
        } else {
            launch { pillX.animateTo(targetX, animationSpec = GhostMotion.SpatialDefaultFloat) }
            launch { pillW.animateTo(targetW, animationSpec = GhostMotion.SpatialDefaultFloat) }
        }
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .padding(contentPadding)
                .drawBehind {
                    val w = pillW.value
                    if (w > 1f) {
                        val radius = size.height / 2f
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset(pillX.value, 0f),
                            size = Size(w, size.height),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEachIndexed { index, item ->
                val isSelected = item == selected
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            val newX = coords.positionInParent().x
                            val newW = coords.size.width.toFloat()
                            if (offsets[index] != newX || widths[index] != newW) {
                                offsets[index] = newX
                                widths[index] = newW
                                layoutVersion++
                            }
                        }
                        .clip(CircleShape)
                        .expressivePressScale(interactionSource, pressedScale = 0.94f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { onSelect(item) },
                    contentAlignment = Alignment.Center
                ) {
                    itemContent(item, isSelected)
                }
            }
        }
    }
}

@Composable
fun ExpressiveSectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun ExpressiveIconTile(
    @DrawableRes icon: Int,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        modifier = modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}

@Composable
fun ExpressiveValuePill(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val pop = remember { Animatable(1f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        pop.snapTo(0.92f)
        pop.animateTo(1f, animationSpec = GhostMotion.SpatialPlayfulFloat)
    }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier.graphicsLayer {
            val s = pop.value
            scaleX = s
            scaleY = s
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

@Composable
fun ExpressiveSwitchCard(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    position: ExpressiveGroupPosition = ExpressiveGroupPosition.SINGLE,
    iconContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    footer: (@Composable ColumnScope.() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morphShape = rememberMorphingGroupShape(position, pressed)

    val containerColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = GhostMotion.ColorSpring,
        label = "switch-card-bg"
    )
    val animatedIconBg by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primaryContainer else iconContainerColor,
        animationSpec = GhostMotion.ColorSpring,
        label = "switch-icon-bg"
    )
    val animatedIconTint by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.onPrimaryContainer else iconTint,
        animationSpec = GhostMotion.ColorSpring,
        label = "switch-icon-tint"
    )
    val iconCorner by animateDpAsState(
        targetValue = if (checked) 23.dp else 14.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "switch-icon-corner"
    )
    val iconPop = remember { Animatable(1f) }
    var iconInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (!iconInitialized) {
            iconInitialized = true
            return@LaunchedEffect
        }
        iconPop.snapTo(0.84f)
        iconPop.animateTo(1f, animationSpec = GhostMotion.SpatialPlayfulFloat)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.98f)
            .animateContentSize(animationSpec = GhostMotion.SpatialSize),
        shape = morphShape,
        color = containerColor
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null
                    ) { onCheckedChange(!checked) }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveIconTile(
                    icon = icon,
                    containerColor = animatedIconBg,
                    iconTint = animatedIconTint,
                    cornerRadius = iconCorner,
                    modifier = Modifier.graphicsLayer {
                        val s = iconPop.value
                        scaleX = s
                        scaleY = s
                    }
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
            }
            if (footer != null) {
                footer()
            }
        }
    }
}

@Composable
fun ExpressiveValueFooterRow(
    title: String,
    value: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.97f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            ExpressiveValuePill(
                text = value,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.width(8.dp))
            DirectionalChevron(tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun ExpressiveActionCard(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    value: String? = null,
    position: ExpressiveGroupPosition = ExpressiveGroupPosition.SINGLE,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    iconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    active: Boolean = false,
    activeIconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    activeIconTint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val morphShape = rememberMorphingGroupShape(position, pressed)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val chevronNudge = animateFloatAsState(
        targetValue = if (pressed) (if (isRtl) -6f else 6f) else 0f,
        animationSpec = GhostMotion.SpatialPlayfulFloat,
        label = "chevron-nudge"
    )
    val animatedIconBg by animateColorAsState(
        targetValue = if (active) activeIconContainerColor else iconContainerColor,
        animationSpec = GhostMotion.ColorSpring,
        label = "action-icon-bg"
    )
    val animatedIconTint by animateColorAsState(
        targetValue = if (active) activeIconTint else iconTint,
        animationSpec = GhostMotion.ColorSpring,
        label = "action-icon-tint"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.975f),
        shape = morphShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        interactionSource = interactionSource
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveIconTile(
                icon = icon,
                containerColor = animatedIconBg,
                iconTint = animatedIconTint
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (value != null) {
                Spacer(Modifier.width(10.dp))
                ExpressiveValuePill(text = value)
            }
            Spacer(Modifier.width(8.dp))
            DirectionalChevron(
                modifier = Modifier.graphicsLayer { translationX = chevronNudge.value }
            )
        }
    }
}

@Composable
fun ExpressiveInfoBanner(
    text: String,
    @DrawableRes icon: Int = R.drawable.ic_info,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
fun ExpressiveSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = scaleIn(GhostMotion.SpatialPlayfulFloat) + fadeIn(),
                exit = scaleOut(GhostMotion.SpatialFastFloat) + fadeOut()
            ) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.cd_clear),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun ExpressiveFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = GhostMotion.ColorSpring,
        label = "filter-pill-bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = GhostMotion.ColorSpring,
        label = "filter-pill-fg"
    )

    Surface(
        shape = CircleShape,
        color = bgColor,
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier.expressiveSquashStretch(interactionSource)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = textColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
        )
    }
}

@Composable
fun ExpressiveEmptyState(
    @DrawableRes icon: Int,
    message: String,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "empty-float")
    val bobY = infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "empty-bob"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer { translationY = bobY.value }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ExpressiveFab(
    @DrawableRes icon: Int,
    text: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fabCorner by animateDpAsState(
        targetValue = if (pressed) 14.dp else 22.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "fab-corner"
    )
    val iconRot = animateFloatAsState(
        targetValue = if (pressed) 45f else 0f,
        animationSpec = GhostMotion.SpatialPlayfulFloat,
        label = "fab-rot"
    )

    ExtendedFloatingActionButton(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(fabCorner),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        elevation = FloatingActionButtonDefaults.elevation(
            defaultElevation = 4.dp,
            pressedElevation = 10.dp
        ),
        modifier = Modifier.expressiveSquashStretch(interactionSource),
        icon = {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = iconRot.value }
            )
        },
        text = {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge
            )
        }
    )
}

@Composable
fun ExpressiveTopBarAction(
    @DrawableRes icon: Int,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier
            .padding(horizontal = 3.dp)
            .size(40.dp)
            .expressivePressScale(interactionSource, pressedScale = 0.88f)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val backInteraction = remember { MutableInteractionSource() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeTopAppBar(
                title = {
                    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.graphicsLayer {
                            val fraction = scrollBehavior.state.collapsedFraction
                            val s = 1f - (0.04f * fraction)
                            transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                            scaleX = s
                            scaleY = s
                        }
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        interactionSource = backInteraction,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .padding(start = 12.dp, end = 6.dp)
                            .size(42.dp)
                            .expressivePressScale(backInteraction, pressedScale = 0.88f)
                    ) {
                        DirectionalBackIcon()
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions
                    )
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                scrollBehavior = scrollBehavior
            )
        },
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        content = content
    )
}

@Composable
fun ExpressiveConfirmDialog(
    @DrawableRes icon: Int,
    title: String,
    message: String,
    secondaryHint: String? = null,
    confirmText: String,
    dismissText: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onDismissRequest: () -> Unit = onDismiss
) {
    val iconScale = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        iconScale.animateTo(1f, animationSpec = GhostMotion.SpatialPlayfulFloat)
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(32.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (destructive) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        val s = iconScale.value
                        scaleX = s
                        scaleY = s
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = if (destructive) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!secondaryHint.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = secondaryHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            FilledTonalButton(
                onClick = onDismiss,
                shape = CircleShape
            ) {
                Text(dismissText)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntryDialog(
    title: String,
    label: String,
    note: String?,
    invalidMessage: String,
    existsMessage: String,
    normalize: (String) -> String?,
    exists: (String) -> Boolean,
    onAdd: (String) -> Unit,
    onDismiss: () -> Unit,
    initialValue: String = "",
    confirmText: String = stringResource(R.string.btn_add)
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    var error by remember { mutableStateOf<String?>(null) }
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
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.expressiveEntrance(0, delayStepMs = 25L, slideDistanceDp = 16f)
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = { Text(label) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textDirection = TextDirection.Ltr,
                    textAlign = TextAlign.Left
                ),
                singleLine = true,
                isError = error != null,
                supportingText = {
                    val msg = error ?: note
                    if (!msg.isNullOrEmpty()) Text(msg)
                },
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(1, delayStepMs = 25L, slideDistanceDp = 16f)
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(2, delayStepMs = 25L, slideDistanceDp = 16f),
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
                        val normalized = normalize(text)
                        if (normalized == null) {
                            error = invalidMessage
                        } else if (exists(normalized)) {
                            error = existsMessage
                        } else {
                            onAdd(normalized)
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text(confirmText)
                }
            }
        }
    }
}

class GuideSection(@StringRes val title: Int, @StringRes val body: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideDialog(@StringRes title: Int, sections: List<GuideSection>, onDismiss: () -> Unit) {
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .expressiveEntrance(0, delayStepMs = 25L, slideDistanceDp = 14f)
            ) {
                ExpressiveIconTile(
                    icon = R.drawable.ic_help,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sections.forEachIndexed { index, section ->
                    Surface(
                        shape = expressiveGroupShape(expressiveGroupPosition(index, sections.size)),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressiveEntrance(index + 1, delayStepMs = 30L, slideDistanceDp = 18f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                text = stringResource(section.title),
                                style = MaterialTheme.typography.titleSmall,
                                textAlign = TextAlign.Start,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(section.body),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Start,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = stringResource(R.string.btn_got_it),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
@Composable
fun ExpressiveSelectionActionBar(
    visible: Boolean,
    selectedCount: Int,
    allVisibleSelected: Boolean,
    allSelectedPinned: Boolean,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onTogglePinSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(animationSpec = GhostMotion.SpatialOffset) { -it } + fadeIn(GhostMotion.EffectsFloat),
        exit = slideOutVertically(animationSpec = GhostMotion.SpatialOffset) { -it } + fadeOut(GhostMotion.EffectsFloat),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(
                    onClick = onClearSelection,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.cd_deselect_all),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.fmt_selected_count, selectedCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(
                        onClick = onToggleSelectAll,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.8f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_select_all),
                            contentDescription = stringResource(
                                if (allVisibleSelected) R.string.cd_deselect_all else R.string.cd_select_all
                            ),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onTogglePinSelected,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            painter = painterResource(
                                if (allSelectedPinned) R.drawable.ic_pin_outline else R.drawable.ic_pin
                            ),
                            contentDescription = stringResource(
                                if (allSelectedPinned) R.string.cd_unpin else R.string.cd_pin
                            ),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onDeleteSelected,
                        shape = CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = stringResource(R.string.cd_remove),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpressiveSelectionCheckmark(selected: Boolean) {
    val checkBg = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    Surface(
        shape = CircleShape,
        color = checkBg,
        modifier = Modifier.size(30.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ExpressivePinButton(
    pinned: Boolean,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (pinned) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = if (pinned) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        ),
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            painter = painterResource(if (pinned) R.drawable.ic_pin else R.drawable.ic_pin_outline),
            contentDescription = stringResource(if (pinned) R.string.cd_unpin else R.string.cd_pin),
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
fun ExpressiveEditButton(
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_edit),
            contentDescription = stringResource(R.string.cd_edit),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun ExpressiveRefreshIcon(
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    contentDescription: String? = null
) {
    val angle = remember { Animatable(0f) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            while (true) {
                val start = ((angle.value % 360f) + 360f) % 360f
                angle.snapTo(start)
                angle.animateTo(
                    targetValue = start + 360f,
                    animationSpec = tween(
                        durationMillis = 850,
                        easing = LinearEasing
                    )
                )
            }
        } else {
            val current = angle.value
            val remainder = ((current % 360f) + 360f) % 360f
            if (remainder > 0.5f && remainder < 359.5f) {
                val remaining = 360f - remainder
                val durationMs = ((remaining / 360f) * 650f).toInt().coerceIn(180, 650)
                angle.animateTo(
                    targetValue = current + remaining,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = FastOutSlowInEasing
                    )
                )
            }
            angle.snapTo(0f)
        }
    }

    Icon(
        painter = painterResource(R.drawable.ic_sync),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer { rotationZ = angle.value }
    )
}
