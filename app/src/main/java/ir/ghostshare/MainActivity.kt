package ir.ghostshare

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

open class MainActivity : AppCompatActivity() {

    private lateinit var notificationPermissionLauncher: ActivityResultLauncher<String>

    private var waitingForNotificationSettings = false
    private var lastCheckTimestamp = 0L
    private var isCheckingInProgress by mutableStateOf(false)
    private var statusState by mutableStateOf(StatusState.INACTIVE)
    private var notificationEnabled by mutableStateOf(true)
    private var showNotifPermissionDialog by mutableStateOf(false)
    private var currentLanguage by mutableStateOf(LocaleHelper.LANG_EN)

    private var paramCount by mutableIntStateOf(0)
    private var siteRuleCount by mutableIntStateOf(0)
    private var redirectCount by mutableIntStateOf(0)
    private var statusTapTrigger by mutableIntStateOf(0)
    private var installedVersion by mutableStateOf("—")
    private var updateState by mutableStateOf<UpdateState>(UpdateState.Idle)
    private var isCheckingUpdate by mutableStateOf(false)
    private var showUpdateSheet by mutableStateOf(false)

    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val updateCheckInFlight = AtomicBoolean(false)

    private val restorePrefListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == Constants.PREF_SHOW_RESTORE_NOTIFICATION) {
            notificationEnabled = prefs.getBoolean(key, true)
        }
    }

    enum class StatusState {
        ACTIVE,
        NEEDS_REBOOT,
        INACTIVE
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.hide()
        actionBar?.hide()

        currentLanguage = LocaleHelper.getLanguage(this)
        installedVersion = UiUtils.getInstalledVersionName(this)

        notificationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { isGranted ->
            if (isGranted) {
                onNotificationPermissionGranted()
            } else {
                onNotificationPermissionDenied()
            }
        }

        if (savedInstanceState != null) {
            savedInstanceState.getString("saved_status_state")?.let { name ->
                try {
                    statusState = StatusState.valueOf(name)
                } catch (_: Throwable) {}
            }
        }

        createNotificationChannelIfNeeded()
        initSwitchState()
        refreshStats()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isNotificationPermissionGranted()) {
            val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            val hasPrompted = prefs.getBoolean("has_initial_prompted_notif", false)
            if (!hasPrompted) {
                prefs.edit().putBoolean("has_initial_prompted_notif", true).apply()
                requestNotificationAccess()
            }
        }

        UiUtils.setupSystemBars(this)

        setContent {
            GhostTheme(isConnected = statusState == StatusState.ACTIVE) {
                HomeDashboardScreen(
                    status = statusState,
                    checkingStatus = isCheckingInProgress,
                    statusTapTrigger = statusTapTrigger,
                    notificationEnabled = notificationEnabled,
                    currentLanguage = currentLanguage,
                    installedVersion = installedVersion,
                    updateState = updateState,
                    isCheckingUpdate = isCheckingUpdate,
                    showUpdateSheet = showUpdateSheet,
                    paramCount = paramCount,
                    siteRuleCount = siteRuleCount,
                    redirectCount = redirectCount,
                    showPermissionDialog = showNotifPermissionDialog,
                    onVersionBadgeClick = {
                        showUpdateSheet = true
                        if (updateState is UpdateState.Idle || updateState is UpdateState.Error) {
                            checkForUpdates()
                        }
                    },
                    onDismissUpdateSheet = { showUpdateSheet = false },
                    onManualCheckUpdates = { checkForUpdates() },
                    onOpenUpdateUrl = { url -> openExternalUrl(url) },
                    onStatusClick = { onStatusBadgeClicked() },
                    onLanguageSelect = { onLanguageButtonClicked(it) },
                    onNotificationToggle = { isChecked ->
                        if (isChecked) {
                            setNotificationEnabled(enabled = true, showToast = true)
                            if (!isNotificationPermissionGranted()) {
                                showNotifPermissionDialog = true
                            }
                        } else {
                            setNotificationEnabled(enabled = false, showToast = true)
                        }
                    },
                    onDismissPermissionDialog = {
                        showNotifPermissionDialog = false
                        notificationEnabled = false
                        saveNotificationPreference(false)
                    },
                    onConfirmPermissionDialog = {
                        showNotifPermissionDialog = false
                        requestNotificationAccess()
                    },
                    onOpenLinkTest = { openSettingsScreen(SettingsScreen.LINK_TEST) },
                    onOpenParameters = { openSettingsScreen(SettingsScreen.PARAMETERS) },
                    onOpenSiteRules = { openSettingsScreen(SettingsScreen.SITE_RULES) },
                    onOpenRedirectRules = { openSettingsScreen(SettingsScreen.REDIRECT_RULES) },
                    onOpenAdvancedSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_IS_CONNECTED, statusState == StatusState.ACTIVE))
                    },
                    onOpenGitHub = { openGitHubRepository() }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("saved_status_state", statusState.name)
    }

    override fun onStart() {
        super.onStart()
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(restorePrefListener)
    }

    override fun onStop() {
        getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(restorePrefListener)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        UiUtils.setupSystemBars(this)

        if (waitingForNotificationSettings) {
            waitingForNotificationSettings = false
            if (isNotificationPermissionGranted()) {
                setNotificationEnabled(enabled = true, showToast = true)
            }
        }
        installedVersion = UiUtils.getInstalledVersionName(this)
        syncNotificationSwitchState()
        refreshStats()
        checkModuleStatus()
        checkForUpdates()
    }

    override fun onDestroy() {
        activityScope.cancel()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        UiUtils.setupSystemBars(this)
    }

    private fun refreshStats() {
        val appContext = applicationContext
        Thread {
            val cfg = SettingsStore.load(appContext)
            val pCount = cfg.effectiveParameters().size
            val sCount = cfg.siteRules.size
            val rCount = if (cfg.redirectUnwrap) cfg.redirectRules.size else 0
            runOnUiThread {
                paramCount = pCount
                siteRuleCount = sCount
                redirectCount = rCount
            }
        }.start()
    }

    private fun onLanguageButtonClicked(targetLang: String) {
        val current = LocaleHelper.getLanguage(this)
        if (current == targetLang) return

        LocaleHelper.setLanguage(this, targetLang)
        currentLanguage = targetLang
        NotificationWidgetProvider.updateAll(this)

        val targetCtx = LocaleHelper.getLocalizedContext(this, targetLang)
        Toast.makeText(this, targetCtx.getString(R.string.msg_lang_changed), Toast.LENGTH_SHORT).show()

        recreate()
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
    }

    private fun isNotificationPermissionGranted(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionCheck = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (permissionCheck != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }

        val nmCompat = NotificationManagerCompat.from(this)
        if (!nmCompat.areNotificationsEnabled()) {
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = nm?.getNotificationChannel(NotificationReceiver.CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }

        return true
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                NotificationReceiver.CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun initSwitchState() {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, true)
        notificationEnabled = isEnabled
        notifySystemServer(isEnabled)
    }

    private fun syncNotificationSwitchState() {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, true)
        notificationEnabled = isEnabled
        notifySystemServer(isEnabled)
    }

    private fun requestNotificationAccess() {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val hasRequestedBefore = prefs.getBoolean("has_requested_notif_permission", false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            if (!hasRequestedBefore || ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)) {
                prefs.edit().putBoolean("has_requested_notif_permission", true).apply()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        openAppNotificationSettings()
    }

    private fun openAppNotificationSettings() {
        waitingForNotificationSettings = true
        try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            }
            startActivity(intent)
        } catch (_: Throwable) {
            try {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
                startActivity(intent)
            } catch (_: Throwable) {
                Toast.makeText(this, R.string.msg_notif_permission_settings_guide, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun onNotificationPermissionGranted() {
        if (isNotificationPermissionGranted()) {
            setNotificationEnabled(enabled = true, showToast = true)
        } else {
            openAppNotificationSettings()
        }
    }

    private fun onNotificationPermissionDenied() {
        notificationEnabled = false
        saveNotificationPreference(false)
        notifySystemServer(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.POST_NOTIFICATIONS)
        ) {
            Toast.makeText(this, R.string.msg_notif_permission_settings_guide, Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, R.string.msg_notif_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun setNotificationEnabled(enabled: Boolean, showToast: Boolean) {
        notificationEnabled = enabled
        saveNotificationPreference(enabled)
        notifySystemServer(enabled)
        NotificationWidgetProvider.updateAll(this)
        try {
            TileService.requestListeningState(
                this,
                ComponentName(this, RestoreTileService::class.java)
            )
        } catch (_: Throwable) {
        }

        if (showToast) {
            val msgRes = if (enabled) R.string.msg_notif_enabled else R.string.msg_notif_disabled
            Toast.makeText(this, msgRes, Toast.LENGTH_SHORT).show()
        }
    }

    private fun saveNotificationPreference(enabled: Boolean) {
        val prefs = getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, enabled).apply()
    }

    private fun onStatusBadgeClicked() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastCheckTimestamp < 1200L || isCheckingInProgress) {
            return
        }
        lastCheckTimestamp = now
        isCheckingInProgress = true
        statusTapTrigger++
        checkModuleStatus()
    }

    private fun checkForUpdates() {
        if (!updateCheckInFlight.compareAndSet(false, true)) return
        val localVersion = UiUtils.getInstalledVersionName(this)
        installedVersion = localVersion
        isCheckingUpdate = true
        activityScope.launch {
            try {
                val result = UpdateChecker.checkLatestRelease(localVersion)
                if (!isFinishing && !isDestroyed) {
                    updateState = result
                }
            } finally {
                isCheckingUpdate = false
                updateCheckInFlight.set(false)
            }
        }
    }

    private fun openExternalUrl(url: String) {
        val safeUrl = if (url.startsWith("https://")) url else UpdateChecker.RELEASES_FALLBACK_URL
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.msg_browser_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSettingsScreen(target: SettingsScreen) {
        startActivity(
            Intent(this, SettingsActivity::class.java)
                .putExtra(SettingsActivity.EXTRA_START_SCREEN, target.name)
                .putExtra(SettingsActivity.EXTRA_IS_CONNECTED, statusState == StatusState.ACTIVE)
        )
    }

    private fun openGitHubRepository() {
        openExternalUrl(Constants.GITHUB_REPO_URL)
    }

    private fun checkModuleStatus() {
        val intent = Intent(Constants.ACTION_CHECK_STATUS).setPackage("android")

        try {
            sendOrderedBroadcast(
                intent,
                null,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (isFinishing || isDestroyed) return
                        val systemServerActive = resultCode == RESULT_OK
                        statusState = if (systemServerActive) StatusState.ACTIVE else StatusState.INACTIVE
                        isCheckingInProgress = false
                    }
                },
                null,
                RESULT_CANCELED,
                null,
                null
            )
        } catch (_: Throwable) {
            if (!isFinishing && !isDestroyed) {
                statusState = StatusState.INACTIVE
            }
            isCheckingInProgress = false
        }
    }

    private fun notifySystemServer(showNotification: Boolean) {
        SettingsStore.broadcast(this, showNotification)
    }

}

private val LanguageOptions = listOf(LocaleHelper.LANG_FA, LocaleHelper.LANG_EN)

@Composable
private fun HomeDashboardScreen(
    status: MainActivity.StatusState,
    checkingStatus: Boolean,
    statusTapTrigger: Int,
    notificationEnabled: Boolean,
    currentLanguage: String,
    installedVersion: String,
    updateState: UpdateState,
    isCheckingUpdate: Boolean,
    showUpdateSheet: Boolean,
    paramCount: Int,
    siteRuleCount: Int,
    redirectCount: Int,
    showPermissionDialog: Boolean,
    onVersionBadgeClick: () -> Unit,
    onDismissUpdateSheet: () -> Unit,
    onManualCheckUpdates: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    onStatusClick: () -> Unit,
    onLanguageSelect: (String) -> Unit,
    onNotificationToggle: (Boolean) -> Unit,
    onDismissPermissionDialog: () -> Unit,
    onConfirmPermissionDialog: () -> Unit,
    onOpenLinkTest: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenSiteRules: () -> Unit,
    onOpenRedirectRules: () -> Unit,
    onOpenAdvancedSettings: () -> Unit,
    onOpenGitHub: () -> Unit
) {
    val view = LocalView.current

    if (showPermissionDialog) {
        ExpressiveConfirmDialog(
            icon = R.drawable.ic_notification_ghost,
            title = stringResource(R.string.dialog_notif_permission_title),
            message = stringResource(R.string.dialog_notif_permission_message),
            confirmText = stringResource(R.string.dialog_notif_permission_positive),
            dismissText = stringResource(R.string.dialog_notif_permission_negative),
            onConfirm = onConfirmPermissionDialog,
            onDismiss = onDismissPermissionDialog
        )
    }

    if (showUpdateSheet) {
        UpdateBottomSheet(
            installedVersion = installedVersion,
            updateState = updateState,
            isChecking = isCheckingUpdate,
            onCheckAgain = onManualCheckUpdates,
            onOpenDownload = onOpenUpdateUrl,
            onDismiss = onDismissUpdateSheet
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(0, delayStepMs = 35L, slideDistanceDp = 16f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ExpressiveVersionPill(
                    installedVersion = installedVersion,
                    hasUpdate = updateState is UpdateState.Available,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onVersionBadgeClick()
                    }
                )

                ExpressiveSlidingPillSelector(
                    options = LanguageOptions,
                    selected = currentLanguage,
                    onSelect = { lang ->
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onLanguageSelect(lang)
                    }
                ) { lang, isSelected ->
                    val flagRes = if (lang == LocaleHelper.LANG_FA) R.drawable.flag_fa else R.drawable.flag_en
                    val labelRes = if (lang == LocaleHelper.LANG_FA) R.string.lang_persian else R.string.lang_english
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = GhostMotion.ColorSpring,
                        label = "lang-text-color"
                    )
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(flagRes),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 18.dp, height = 13.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            ExpressiveHeroCard(
                status = status,
                checking = checkingStatus,
                tapTrigger = statusTapTrigger,
                paramCount = paramCount,
                siteRuleCount = siteRuleCount,
                redirectCount = redirectCount,
                onStatusClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onStatusClick()
                },
                onOpenParameters = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onOpenParameters()
                },
                onOpenSiteRules = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onOpenSiteRules()
                },
                onOpenRedirectRules = {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onOpenRedirectRules()
                },
                modifier = Modifier.expressiveEntrance(1, delayStepMs = 45L, slideDistanceDp = 28f)
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveBentoActionCard(
                    modifier = Modifier
                        .weight(1f)
                        .expressiveEntrance(2, delayStepMs = 50L, slideDistanceDp = 30f),
                    icon = R.drawable.ic_search,
                    title = stringResource(R.string.title_link_test),
                    subtitle = stringResource(R.string.desc_link_test),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onOpenLinkTest()
                    }
                )
                ExpressiveBentoActionCard(
                    modifier = Modifier
                        .weight(1f)
                        .expressiveEntrance(3, delayStepMs = 50L, slideDistanceDp = 30f),
                    icon = R.drawable.ic_tune,
                    title = stringResource(R.string.title_advanced_settings),
                    subtitle = stringResource(R.string.desc_advanced_settings),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    iconBg = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onOpenAdvancedSettings()
                    }
                )
            }

            Box(modifier = Modifier.expressiveEntrance(4, delayStepMs = 48L, slideDistanceDp = 24f)) {
                Column {
                    ExpressiveSectionHeader(stringResource(R.string.title_section_settings))
                    ExpressiveSwitchCard(
                        icon = R.drawable.ic_notifications,
                        title = stringResource(R.string.title_show_notification),
                        description = stringResource(R.string.desc_show_notification),
                        checked = notificationEnabled,
                        onCheckedChange = { checked ->
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            onNotificationToggle(checked)
                        },
                        position = ExpressiveGroupPosition.SINGLE,
                        iconContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Box(modifier = Modifier.expressiveEntrance(5, delayStepMs = 48L, slideDistanceDp = 24f)) {
                Column {
                    ExpressiveSectionHeader(stringResource(R.string.title_section_community))
                    ExpressiveGitHubCard(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            onOpenGitHub()
                        }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HeroAmbientBackdrop(
    containerColor: Color,
    primaryColor: Color,
    tertiaryColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "hero-blobs")

    val blobPhase = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blob-phase"
    )
    val blob1Colors = remember(containerColor) { listOf(containerColor.copy(alpha = 0.72f), Color.Transparent) }
    val blob2Colors = remember(primaryColor) { listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent) }
    val blob3Colors = remember(tertiaryColor) { listOf(tertiaryColor.copy(alpha = 0.16f), Color.Transparent) }

    Box(
        modifier = modifier.drawBehind {
            val t = blobPhase.value
            val w = size.width
            val h = size.height

            val b1Center = Offset(w * (0.24f + 0.13f * cos(t)), h * (0.22f + 0.10f * sin(2f * t)))
            val b1Radius = w * (0.50f + 0.04f * sin(t))
            drawCircle(
                brush = Brush.radialGradient(colors = blob1Colors, center = b1Center, radius = b1Radius),
                radius = b1Radius,
                center = b1Center
            )

            val b2Center = Offset(w * (0.78f + 0.12f * sin(t + 1.1f)), h * (0.30f + 0.12f * cos(t + 0.6f)))
            val b2Radius = w * (0.43f + 0.035f * cos(2f * t))
            drawCircle(
                brush = Brush.radialGradient(colors = blob2Colors, center = b2Center, radius = b2Radius),
                radius = b2Radius,
                center = b2Center
            )

            val b3Center = Offset(w * (0.50f + 0.16f * cos(t + 2.3f)), h * (0.76f + 0.09f * sin(2f * t + 0.8f)))
            val b3Radius = w * (0.45f + 0.035f * sin(t + 1.7f))
            drawCircle(
                brush = Brush.radialGradient(colors = blob3Colors, center = b3Center, radius = b3Radius),
                radius = b3Radius,
                center = b3Center
            )
        }
    )
}

@Composable
private fun ExpressiveStatusPill(
    status: MainActivity.StatusState,
    checking: Boolean,
    containerColor: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    val badgeInteraction = remember { MutableInteractionSource() }
    val isActive = status == MainActivity.StatusState.ACTIVE
    val statusTextRes = when (status) {
        MainActivity.StatusState.ACTIVE -> R.string.status_active
        MainActivity.StatusState.NEEDS_REBOOT -> R.string.status_needs_reboot
        MainActivity.StatusState.INACTIVE -> R.string.status_inactive
    }

    val infiniteTransition = rememberInfiniteTransition(label = "status-pill-ambient")
    val pulseProgress = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse-progress"
    )

    val glowAlpha by animateFloatAsState(
        targetValue = if (checking && !isActive) 0.78f else 0.62f,
        animationSpec = GhostMotion.EffectsFloat,
        label = "status-glow-alpha"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier
            .expressivePressScale(badgeInteraction, pressedScale = 0.96f)
            .clip(CircleShape)
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .clickable(
                    interactionSource = badgeInteraction,
                    indication = null,
                    onClick = onClick
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val breathe = 0.78f + 0.22f * sin(pulseProgress.value * 2.0 * PI).toFloat()
                    val outerR = size.minDimension * 0.48f * breathe
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = glowAlpha),
                                accentColor.copy(alpha = glowAlpha * 0.42f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = outerR
                        ),
                        radius = outerR,
                        center = center
                    )
                }
                Spacer(Modifier.width(8.dp))

                Text(
                    text = stringResource(statusTextRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpressiveHeroCard(
    status: MainActivity.StatusState,
    checking: Boolean,
    tapTrigger: Int,
    paramCount: Int,
    siteRuleCount: Int,
    redirectCount: Int,
    onStatusClick: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenSiteRules: () -> Unit,
    onOpenRedirectRules: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalGhostStatusColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val targetContainer = when (status) {
        MainActivity.StatusState.ACTIVE -> statusColors.activeContainer
        MainActivity.StatusState.NEEDS_REBOOT -> statusColors.warningContainer
        MainActivity.StatusState.INACTIVE -> statusColors.inactiveContainer
    }
    val targetAccent = when (status) {
        MainActivity.StatusState.ACTIVE -> statusColors.activeAccent
        MainActivity.StatusState.NEEDS_REBOOT -> statusColors.warningAccent
        MainActivity.StatusState.INACTIVE -> statusColors.inactiveAccent
    }

    val containerColor by animateColorAsState(targetContainer, GhostMotion.ColorSpring, label = "hero-bg")
    val accentColor by animateColorAsState(targetAccent, GhostMotion.ColorSpring, label = "hero-accent")

    val logoInfinite = rememberInfiniteTransition(label = "logo-ambient")
    val logoBreath = logoInfinite.animateFloat(
        initialValue = 1f,
        targetValue = if (status == MainActivity.StatusState.ACTIVE) 1.04f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo-breath"
    )

    val logoTapScale = remember { Animatable(1f) }
    val logoTapTilt = remember { Animatable(0f) }
    LaunchedEffect(tapTrigger) {
        if (tapTrigger > 0) {
            logoTapScale.snapTo(0.88f)
            logoTapTilt.snapTo(-8f)
            coroutineScope {
                launch { logoTapScale.animateTo(1f, animationSpec = GhostMotion.SpatialPlayfulFloat) }
                launch { logoTapTilt.animateTo(0f, animationSpec = GhostMotion.SpatialPlayfulFloat) }
            }
        }
    }

    val countSpec = remember {
        tween<Int>(durationMillis = 600, easing = FastOutSlowInEasing)
    }
    val rawParams by animateIntAsState(paramCount, countSpec, label = "stat-params")
    val rawSiteRules by animateIntAsState(siteRuleCount, countSpec, label = "stat-site")
    val rawRedirects by animateIntAsState(redirectCount, countSpec, label = "stat-redir")
    val animParams = rawParams.coerceIn(0, paramCount)
    val animSiteRules = rawSiteRules.coerceIn(0, siteRuleCount)
    val animRedirects = rawRedirects.coerceIn(0, redirectCount)

    val surfaceLow = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = surfaceLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {

            HeroAmbientBackdrop(
                containerColor = containerColor,
                primaryColor = primaryColor,
                tertiaryColor = tertiaryColor,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    modifier = Modifier
                        .size(76.dp)
                        .graphicsLayer {
                            val s = logoBreath.value * logoTapScale.value
                            scaleX = s
                            scaleY = s
                            rotationZ = logoTapTilt.value
                        }
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(Modifier.height(16.dp))

                val appName = stringResource(R.string.app_name)
                val isDarkTitle = isSystemInDarkTheme()
                val ghostColor = if (isDarkTitle) Color.White else MaterialTheme.colorScheme.onSurface
                val targetShareColor = if (status == MainActivity.StatusState.ACTIVE) {
                    if (isDarkTitle) Color(0xFF1FB87F) else Color(0xFF188F63)
                } else {
                    if (isDarkTitle) Color(0xFFD44852) else Color(0xFFB53640)
                }
                val shareColor by animateColorAsState(
                    targetValue = targetShareColor,
                    animationSpec = GhostMotion.ColorSpring,
                    label = "title-share-color"
                )
                val shareGlowBase = if (status == MainActivity.StatusState.ACTIVE) {
                    Color(0xFF1FB87F)
                } else {
                    Color(0xFFD44852)
                }
                val shareGlowColor by animateColorAsState(
                    targetValue = shareGlowBase.copy(alpha = if (isDarkTitle) 0.32f else 0.22f),
                    animationSpec = GhostMotion.ColorSpring,
                    label = "title-share-glow"
                )
                val styledTitle = if (appName.endsWith("Share", ignoreCase = true)) {
                    val splitIndex = appName.length - 5
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = ghostColor)) {
                            append(appName.substring(0, splitIndex))
                        }
                        withStyle(
                            SpanStyle(
                                color = shareColor,
                                shadow = Shadow(
                                    color = shareGlowColor,
                                    offset = Offset.Zero,
                                    blurRadius = 10f
                                )
                            )
                        ) {
                            append(appName.substring(splitIndex))
                        }
                    }
                } else {
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = ghostColor)) {
                            append(appName)
                        }
                    }
                }
                Text(
                    text = styledTitle,
                    style = MaterialTheme.typography.headlineLarge
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.app_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(16.dp))

                ExpressiveStatusPill(
                    status = status,
                    checking = checking,
                    containerColor = containerColor,
                    accentColor = accentColor,
                    onClick = onStatusClick
                )

                if (paramCount > 0 || siteRuleCount > 0 || redirectCount > 0) {
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroStatPill(
                            modifier = Modifier.weight(1f),
                            value = animParams.toString(),
                            label = stringResource(R.string.title_my_parameters),
                            onClick = onOpenParameters
                        )
                        HeroStatPill(
                            modifier = Modifier.weight(1f),
                            value = animSiteRules.toString(),
                            label = stringResource(R.string.title_site_rules),
                            onClick = onOpenSiteRules
                        )
                        HeroStatPill(
                            modifier = Modifier.weight(1f),
                            value = animRedirects.toString(),
                            label = stringResource(R.string.title_section_links),
                            onClick = onOpenRedirectRules
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatPill(
    value: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val isDark = isSystemInDarkTheme()
    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else 20.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "stat-pill-corner"
    )
    val softWhiteWashAlpha = animateFloatAsState(
        targetValue = if (pressed) (if (isDark) 0.10f else 0.35f) else 0f,
        animationSpec = GhostMotion.EffectsFloat,
        label = "stat-pill-wash"
    )
    val morphShape = RoundedCornerShape(corner)
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val valueColor = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = morphShape,
        color = baseColor,
        contentColor = valueColor,
        modifier = modifier
            .expressivePressScale(interactionSource, pressedScale = 0.95f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val a = softWhiteWashAlpha.value
                    if (a > 0.001f) {
                        drawRect(Color.White.copy(alpha = a))
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    color = valueColor
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpressiveBentoActionCard(
    icon: Int,
    title: String,
    subtitle: String,
    containerColor: Color,
    contentColor: Color,
    iconBg: Color,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconShape: Shape = RoundedCornerShape(16.dp)
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 18.dp else 28.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "bento-corner"
    )
    val iconTilt = animateFloatAsState(
        targetValue = if (pressed) -8f else 0f,
        animationSpec = GhostMotion.SpatialPlayfulFloat,
        label = "bento-icon-tilt"
    )

    Surface(
        shape = RoundedCornerShape(corner),
        color = containerColor,
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier.expressivePressScale(interactionSource, pressedScale = 0.95f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = iconShape,
                    color = iconBg,
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer { rotationZ = iconTilt.value }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                DirectionalChevron(tint = contentColor.copy(alpha = 0.7f))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.8f),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpressiveGitHubCard(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 18.dp else 28.dp,
        animationSpec = GhostMotion.SpatialDp,
        label = "github-corner"
    )

    Surface(
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .expressivePressScale(interactionSource, pressedScale = 0.975f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveIconTile(
                icon = R.drawable.ic_github,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                iconTint = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.title_github),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stringResource(R.string.desc_github),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                ExpressiveValuePill(
                    text = stringResource(R.string.github_repo_tag),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(R.drawable.ic_open_in_new),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
private val UpdateAlertRed = Color(0xFFCF3A42)
private val UpdateOkGreen = Color(0xFF1FB87F)

@Composable
private fun ExpressiveVersionPill(
    installedVersion: String,
    hasUpdate: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val normalized = remember(installedVersion) { UpdateChecker.normalizeVersion(installedVersion) }
    val displayText = if (normalized.isNotEmpty() && normalized != "—") "v$normalized" else installedVersion
    val normalDotColor = UpdateOkGreen

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .expressivePressScale(interactionSource, pressedScale = 0.94f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasUpdate) {
                UpdateAlertDot()
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(normalDotColor)
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UpdateAlertDot() {
    val infinite = rememberInfiniteTransition(label = "update-dot-pulse")
    val pulse = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "update-dot-ring"
    )
    Canvas(modifier = Modifier.size(12.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseR = 3.8.dp.toPx()
        val p = pulse.value
        drawCircle(
            color = UpdateAlertRed.copy(alpha = (1f - p) * 0.52f),
            radius = baseR + (baseR * 0.9f * p),
            center = center
        )
        drawCircle(
            color = UpdateAlertRed,
            radius = baseR,
            center = center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateBottomSheet(
    installedVersion: String,
    updateState: UpdateState,
    isChecking: Boolean,
    onCheckAgain: () -> Unit,
    onOpenDownload: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusColors = LocalGhostStatusColors.current
    val normalizedInstalled = remember(installedVersion) { UpdateChecker.normalizeVersion(installedVersion) }
    val installedDisplay = if (normalizedInstalled.isNotEmpty() && normalizedInstalled != "—") {
        "v$normalizedInstalled"
    } else {
        installedVersion
    }

    val latestDisplay = when (updateState) {
        is UpdateState.Available -> "v${updateState.release.versionName}"
        is UpdateState.UpToDate -> "v${updateState.latestVersion}"
        UpdateState.Idle, UpdateState.Error -> "—"
    }

    val bannerBg = when {
        isChecking -> MaterialTheme.colorScheme.secondaryContainer
        updateState is UpdateState.Available -> MaterialTheme.colorScheme.errorContainer
        updateState is UpdateState.UpToDate -> statusColors.activeContainer
        updateState is UpdateState.Error -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val bannerFg = when {
        isChecking -> MaterialTheme.colorScheme.onSecondaryContainer
        updateState is UpdateState.Available -> MaterialTheme.colorScheme.onErrorContainer
        updateState is UpdateState.UpToDate -> statusColors.onActiveContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bannerText = when {
        isChecking -> stringResource(R.string.status_update_checking)
        updateState is UpdateState.Available -> stringResource(R.string.status_update_available)
        updateState is UpdateState.UpToDate -> stringResource(R.string.status_update_up_to_date)
        updateState is UpdateState.Error -> stringResource(R.string.status_update_error)
        else -> stringResource(R.string.status_update_checking)
    }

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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.expressiveEntrance(0, delayStepMs = 25L, slideDistanceDp = 14f)
            ) {
                if (updateState is UpdateState.Available) {
                    ExpressiveIconTile(
                        icon = R.drawable.ic_file_download,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        iconTint = MaterialTheme.colorScheme.onErrorContainer
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ExpressiveRefreshIcon(
                                isRefreshing = isChecking,
                                size = 22.dp,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.title_app_updates),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(Modifier.height(16.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = bannerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(1, delayStepMs = 25L, slideDistanceDp = 14f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isChecking) {
                        ExpressiveRefreshIcon(
                            isRefreshing = true,
                            size = 18.dp,
                            tint = bannerFg
                        )
                    } else {
                        Icon(
                            painter = painterResource(
                                when (updateState) {
                                    is UpdateState.Available -> R.drawable.ic_file_download
                                    is UpdateState.UpToDate -> R.drawable.ic_shield_check
                                    else -> R.drawable.ic_info
                                }
                            ),
                            contentDescription = null,
                            tint = bannerFg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = bannerFg
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .expressiveEntrance(2, delayStepMs = 25L, slideDistanceDp = 14f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.label_installed_version),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = installedDisplay,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (updateState is UpdateState.Available) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.label_latest_version),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (updateState is UpdateState.Available) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = latestDisplay,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (updateState is UpdateState.Available) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1
                        )
                    }
                }
            }

            if (updateState is UpdateState.Available && updateState.release.body.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.label_release_notes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            GitHubMarkdownContent(
                                markdown = updateState.release.body,
                                onOpenUrl = onOpenDownload
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            if (updateState is UpdateState.Available) {
                Button(
                    onClick = { onOpenDownload(updateState.release.htmlUrl) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_open_in_new),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_view_download_update))
                }
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onCheckAgain,
                    enabled = !isChecking,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    ExpressiveRefreshIcon(
                        isRefreshing = isChecking,
                        size = 16.dp,
                        tint = LocalContentColor.current
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_check_updates))
                }
            } else {
                Button(
                    onClick = onCheckAgain,
                    enabled = !isChecking,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    ExpressiveRefreshIcon(
                        isRefreshing = isChecking,
                        size = 18.dp,
                        tint = LocalContentColor.current
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.btn_check_updates))
                }
            }
        }
    }
}
