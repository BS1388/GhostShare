package ir.ghostshare

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class NotificationWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != Constants.ACTION_TOGGLE_NOTIFICATION) return

        val prefs = context.getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, true)

        if (!enabled && !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            try {
                val openIntent = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(openIntent)
            } catch (_: Throwable) {
            }
            return
        }

        val next = !enabled
        prefs.edit()
            .putBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, next)
            .apply()
        SettingsStore.broadcast(context, next)
        updateAll(context)
        try {
            TileService.requestListeningState(
                context,
                ComponentName(context, RestoreTileService::class.java)
            )
        } catch (_: Throwable) {
        }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, NotificationWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(context, manager, id)
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val enabled = context
                .getSharedPreferences(Constants.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(Constants.PREF_SHOW_RESTORE_NOTIFICATION, true)

            val localized = try {
                LocaleHelper.wrapContext(context)
            } catch (_: Throwable) {
                context
            }

            val bgRes = if (enabled) {
                R.drawable.widget_notification_bg_on
            } else {
                R.drawable.widget_notification_bg_off
            }
            val fgColor = ContextCompat.getColor(
                context,
                if (enabled) {
                    R.color.m3_sys_color_success
                } else {
                    R.color.m3_sys_color_error
                }
            )
            val stateText = localized.getString(
                if (enabled) R.string.tile_state_on else R.string.tile_state_off
            )

            val toggleIntent = Intent(context, NotificationWidgetProvider::class.java).apply {
                action = Constants.ACTION_TOGGLE_NOTIFICATION
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val views = RemoteViews(context.packageName, R.layout.widget_notification).apply {
                setInt(R.id.widget_circle, "setBackgroundResource", bgRes)
                setInt(R.id.widget_icon, "setColorFilter", fgColor)
                setTextViewText(R.id.widget_label, stateText)
                setTextColor(R.id.widget_label, fgColor)
                setContentDescription(
                    R.id.widget_root,
                    "${localized.getString(R.string.app_name)}: $stateText"
                )
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
