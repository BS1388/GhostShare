package ir.ghostshare

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class SettingsScreen {
    HOME,
    PICK_PER_APP,
    PICK_BYPASS,
    PARAMETERS,
    EXCEPTIONS,
    PARAMETER_SOURCES,
    EXCEPTION_SOURCES,
    SITE_RULES,
    SITE_RULE_SOURCES,
    REDIRECT_RULES,
    REDIRECT_SOURCES,
    LINK_TEST
}

private val SettingsScreen.depth: Int
    get() = when (this) {
        SettingsScreen.HOME -> 0
        SettingsScreen.PARAMETER_SOURCES,
        SettingsScreen.EXCEPTION_SOURCES,
        SettingsScreen.SITE_RULE_SOURCES,
        SettingsScreen.REDIRECT_SOURCES -> 2
        else -> 1
    }

private val SettingsScreen.parent: SettingsScreen
    get() = when (this) {
        SettingsScreen.PARAMETER_SOURCES -> SettingsScreen.PARAMETERS
        SettingsScreen.EXCEPTION_SOURCES -> SettingsScreen.EXCEPTIONS
        SettingsScreen.SITE_RULE_SOURCES -> SettingsScreen.SITE_RULES
        SettingsScreen.REDIRECT_SOURCES -> SettingsScreen.REDIRECT_RULES
        else -> SettingsScreen.HOME
    }

class SettingsActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startScreen = try {
            SettingsScreen.valueOf(intent.getStringExtra(EXTRA_START_SCREEN).orEmpty())
        } catch (_: IllegalArgumentException) {
            SettingsScreen.HOME
        }
        UiUtils.setupSystemBars(this)
        val isConnected = intent.getBooleanExtra(EXTRA_IS_CONNECTED, false)
        setContent {
            GhostTheme(isConnected = isConnected) {
                SettingsApp(startScreen = startScreen, onExit = { finish() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        UiUtils.enableHighRefreshRate(this)
    }

    companion object {
        const val EXTRA_START_SCREEN = "start_screen"
        const val EXTRA_IS_CONNECTED = "is_connected"
    }
}

private fun AnimatedContentTransitionScope<SettingsScreen>.expressiveTransition(): ContentTransform {
    val forward = targetState.depth >= initialState.depth
    val direction = if (forward) {
        AnimatedContentTransitionScope.SlideDirection.Start
    } else {
        AnimatedContentTransitionScope.SlideDirection.End
    }

    val enter = slideIntoContainer(
        towards = direction,
        animationSpec = GhostMotion.SpatialOffset,
        initialOffset = { it / 7 }
    ) + scaleIn(
        initialScale = if (forward) 0.96f else 1.025f,
        animationSpec = GhostMotion.SpatialDefaultFloat
    ) + fadeIn(GhostMotion.EffectsFloat)

    val exit = slideOutOfContainer(
        towards = direction,
        animationSpec = GhostMotion.SpatialOffset,
        targetOffset = { it / 9 }
    ) + scaleOut(
        targetScale = if (forward) 0.97f else 0.96f,
        animationSpec = GhostMotion.SpatialDefaultFloat
    ) + fadeOut(GhostMotion.EffectsFloat)

    return ContentTransform(enter, exit, 0f, null)
}

@Composable
fun SettingsApp(startScreen: SettingsScreen = SettingsScreen.HOME, onExit: () -> Unit) {
    val context = LocalContext.current
    val configState = remember { mutableStateOf(SettingsStore.currentOrLoad(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                configState.value = SettingsStore.currentOrLoad(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val config = configState.value
    var screen by rememberSaveable { mutableStateOf(startScreen) }

    val update = remember(context) {
        { transform: (GhostConfig) -> GhostConfig ->
            val next = transform(configState.value)
            configState.value = next
            SettingsStore.saveAsync(context, next)
        }
    }

    val navigateBackFromRoot = remember(startScreen, onExit) {
        { current: SettingsScreen ->
            if (startScreen == current) onExit() else screen = SettingsScreen.HOME
        }
    }

    BackHandler(enabled = screen != SettingsScreen.HOME) {
        if (screen == startScreen) onExit() else screen = screen.parent
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { expressiveTransition() },
        label = "expressive-settings-navigation"
    ) { target ->
        when (target) {
            SettingsScreen.HOME -> SettingsHomeScreen(
                config = config,
                update = update,
                onExit = onExit,
                onNavigate = { screen = it }
            )
            SettingsScreen.PICK_PER_APP -> AppPickerScreen(
                bypass = false,
                selected = config.perAppPackages,
                onToggle = { pkg ->
                    update { current ->
                        val next = if (pkg in current.perAppPackages) {
                            current.perAppPackages - pkg
                        } else {
                            current.perAppPackages + pkg
                        }
                        current.copy(perAppPackages = next)
                    }
                },
                onBack = { navigateBackFromRoot(SettingsScreen.PICK_PER_APP) }
            )
            SettingsScreen.PICK_BYPASS -> AppPickerScreen(
                bypass = true,
                selected = config.bypassPackages,
                onToggle = { pkg ->
                    update { current ->
                        val next = if (pkg in current.bypassPackages) {
                            current.bypassPackages - pkg
                        } else {
                            current.bypassPackages + pkg
                        }
                        current.copy(bypassPackages = next)
                    }
                },
                onBack = { navigateBackFromRoot(SettingsScreen.PICK_BYPASS) }
            )
            SettingsScreen.PARAMETERS -> ParametersScreen(
                config = config,
                update = update,
                onOpenSources = { screen = SettingsScreen.PARAMETER_SOURCES },
                onBack = { navigateBackFromRoot(SettingsScreen.PARAMETERS) }
            )
            SettingsScreen.EXCEPTIONS -> ExceptionsScreen(
                config = config,
                update = update,
                onOpenSources = { screen = SettingsScreen.EXCEPTION_SOURCES },
                onBack = { navigateBackFromRoot(SettingsScreen.EXCEPTIONS) }
            )
            SettingsScreen.SITE_RULES -> SiteRulesScreen(
                config = config,
                update = update,
                onOpenSources = { screen = SettingsScreen.SITE_RULE_SOURCES },
                onBack = { navigateBackFromRoot(SettingsScreen.SITE_RULES) }
            )
            SettingsScreen.REDIRECT_RULES -> RedirectRulesScreen(
                config = config,
                update = update,
                onOpenSources = { screen = SettingsScreen.REDIRECT_SOURCES },
                onBack = { navigateBackFromRoot(SettingsScreen.REDIRECT_RULES) }
            )
            SettingsScreen.LINK_TEST -> LinkTestScreen(
                config = config,
                onBack = { if (startScreen == SettingsScreen.LINK_TEST) onExit() else screen = SettingsScreen.HOME }
            )
            SettingsScreen.PARAMETER_SOURCES -> SourcesScreen(
                kind = SourceKind.PARAMETERS,
                update = update,
                onBack = { screen = SettingsScreen.PARAMETERS }
            )
            SettingsScreen.EXCEPTION_SOURCES -> SourcesScreen(
                kind = SourceKind.EXCEPTIONS,
                update = update,
                onBack = { screen = SettingsScreen.EXCEPTIONS }
            )
            SettingsScreen.SITE_RULE_SOURCES -> SourcesScreen(
                kind = SourceKind.SITE_RULES,
                update = update,
                onBack = { screen = SettingsScreen.SITE_RULES }
            )
            SettingsScreen.REDIRECT_SOURCES -> SourcesScreen(
                kind = SourceKind.REDIRECTS,
                update = update,
                onBack = { screen = SettingsScreen.REDIRECT_RULES }
            )
        }
    }
}
