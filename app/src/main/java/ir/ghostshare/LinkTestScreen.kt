package ir.ghostshare

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val INPUT_DEBOUNCE_MS = 150L

@Immutable
private data class SparkleParticle(
    val angleRad: Float,
    val speedFactor: Float,
    val sizeDp: Float,
    val colorIndex: Int
)

private val SparkleParticles = List(18) { i ->
    val angle = ((i.toFloat() / 18f) * 2f * PI.toFloat()) + ((i % 3) * 0.12f)
    SparkleParticle(
        angleRad = angle,
        speedFactor = 0.55f + ((i * 37) % 10) * 0.055f,
        sizeDp = 3.5f + (i % 3) * 1.8f,
        colorIndex = i % 4
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkTestScreen(
    config: GhostConfig,
    onBack: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val resultState = produceState<LinkTester.Result>(LinkTester.Result.Empty, input, config) {
        if (input.isBlank()) {
            value = LinkTester.Result.Empty
            return@produceState
        }
        delay(INPUT_DEBOUNCE_MS)
        val syncResult = withContext(Dispatchers.Default) { LinkTester.run(config, input) }
        value = syncResult
        if (config.resolveShortLinks && ShortLinkResolver.containsShortShareLink(input)) {
            val resolved = withContext(Dispatchers.IO) { LinkTester.resolveShortLinks(config, input) }
            if (resolved != null) {
                value = resolved
            }
        }
    }
    val result = resultState.value

    ScreenScaffold(
        title = stringResource(R.string.title_link_test),
        onBack = onBack,
        actions = {
            ExpressiveTopBarAction(
                icon = R.drawable.ic_paste,
                contentDescription = stringResource(R.string.cd_paste),
                onClick = { clipboard.getText()?.text?.let { input = it } }
            )
            ExpressiveTopBarAction(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.cd_clear),
                enabled = input.isNotEmpty(),
                onClick = { input = "" }
            )
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .animateContentSize(GhostMotion.SpatialSize)
        ) {
            val pasteInteraction = remember { MutableInteractionSource() }
            val clearInteraction = remember { MutableInteractionSource() }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(0, delayStepMs = 35L, slideDistanceDp = 20f)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = input,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr, textAlign = TextAlign.Left),
                        onValueChange = { input = it },
                        label = { Text(stringResource(R.string.hint_link_test)) },
                        minLines = 3,
                        maxLines = 8,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { clipboard.getText()?.text?.let { input = it } },
                            interactionSource = pasteInteraction,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .expressiveSquashStretch(pasteInteraction)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_paste),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cd_paste))
                        }
                        FilledTonalButton(
                            onClick = { input = "" },
                            enabled = input.isNotEmpty(),
                            interactionSource = clearInteraction,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .expressiveSquashStretch(clearInteraction)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.cd_clear))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.msg_test_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            AnimatedContent(
                targetState = result,
                transitionSpec = {
                    (fadeIn(GhostMotion.EffectsFloat) + scaleIn(
                        initialScale = 0.94f,
                        animationSpec = GhostMotion.SpatialPlayfulFloat
                    )).togetherWith(fadeOut(GhostMotion.EffectsFloat))
                },
                label = "link-test-result"
            ) { current ->
                when (current) {
                    LinkTester.Result.Empty -> Unit
                    LinkTester.Result.NoLink -> ExpressiveInfoBanner(
                        icon = R.drawable.ic_info,
                        text = stringResource(R.string.msg_test_no_link)
                    )
                    LinkTester.Result.Excluded -> ExpressiveInfoBanner(
                        icon = R.drawable.ic_public,
                        text = stringResource(R.string.msg_test_excluded)
                    )
                    LinkTester.Result.Unchanged -> ExpressiveInfoBanner(
                        icon = R.drawable.ic_shield_check,
                        text = stringResource(R.string.msg_test_nothing)
                    )
                    is LinkTester.Result.Cleaned -> {
                        val statusColors = LocalGhostStatusColors.current
                        val burstProgress = remember(current.text) { Animatable(0f) }
                        LaunchedEffect(current.text) {
                            burstProgress.snapTo(0f)
                            burstProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
                            )
                        }

                        val c0 = MaterialTheme.colorScheme.primary
                        val c1 = MaterialTheme.colorScheme.secondary
                        val c2 = MaterialTheme.colorScheme.tertiary
                        val c3 = statusColors.activeAccent

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {

                                Surface(
                                    shape = expressiveGroupShape(ExpressiveGroupPosition.TOP),
                                    color = statusColors.activeContainer.copy(alpha = 0.65f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            ExpressiveIconTile(
                                                icon = R.drawable.ic_shield_check,
                                                containerColor = statusColors.activeAccent,
                                                iconTint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(36.dp)
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = stringResource(R.string.label_result),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = statusColors.onActiveContainer
                                            )
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        Surface(
                                            shape = RoundedCornerShape(18.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            SelectionContainer {
                                                Text(
                                                    text = current.text,
                                                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = expressiveGroupShape(ExpressiveGroupPosition.BOTTOM),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Text(
                                            text = stringResource(R.string.label_removed),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        val fragmentLabel = stringResource(R.string.label_url_fragment)
                                        val redirectLabel = stringResource(R.string.label_redirect_replaced)
                                        val shortLinkLabel = stringResource(R.string.label_short_link_resolved)
                                        val pills = remember(current.items, fragmentLabel, redirectLabel, shortLinkLabel) {
                                            val list = ArrayList<String>()
                                            current.items.forEach { item ->
                                                if (item.shortLinkResolved) list.add(shortLinkLabel)
                                                if (item.redirected) list.add(redirectLabel)
                                                list.addAll(item.removed)
                                                if (item.fragmentRemoved) list.add(fragmentLabel)
                                            }
                                            list
                                        }
                                        if (pills.isEmpty()) {
                                            Text("-", style = MaterialTheme.typography.bodyMedium)
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                pills.forEachIndexed { idx, token ->
                                                    StaggeredTrackerPill(
                                                        index = idx,
                                                        token = token,
                                                        isMono = token != redirectLabel && token != fragmentLabel && token != shortLinkLabel
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .align(Alignment.TopCenter)
                            ) {
                                val p = burstProgress.value
                                if (p in 0.01f..0.99f) {
                                    val origin = Offset(size.width * 0.5f, size.height * 0.42f)
                                    val maxDist = size.width * 0.36f
                                    val alpha = (1f - p).coerceIn(0f, 1f)
                                    val gravity = 28.dp.toPx() * p * p
                                    SparkleParticles.forEach { particle ->
                                        val dist = maxDist * particle.speedFactor * p
                                        val x = origin.x + cos(particle.angleRad) * dist
                                        val y = origin.y + sin(particle.angleRad) * dist + gravity
                                        val col: Color = when (particle.colorIndex) {
                                            0 -> c0
                                            1 -> c1
                                            2 -> c2
                                            else -> c3
                                        }
                                        val radius = particle.sizeDp.dp.toPx() * (1f - 0.35f * p)
                                        drawCircle(
                                            color = col.copy(alpha = alpha * 0.85f),
                                            radius = radius,
                                            center = Offset(x, y)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun StaggeredTrackerPill(
    index: Int,
    token: String,
    isMono: Boolean
) {
    val pop = remember(token, index) { Animatable(0f) }
    LaunchedEffect(token, index) {
        delay((index.coerceAtMost(10)) * 35L)
        pop.animateTo(1f, animationSpec = GhostMotion.SpatialPlayfulFloat)
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.graphicsLayer {
            val p = pop.value
            alpha = p.coerceIn(0f, 1f)
            val s = 0.65f + (0.35f * p)
            scaleX = s
            scaleY = s
        }
    ) {
        Text(
            text = token,
            style = MaterialTheme.typography.labelMedium.copy(textDirection = if (isMono) TextDirection.Ltr else TextDirection.Unspecified),
            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
