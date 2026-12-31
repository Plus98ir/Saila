package com.v2ray.ang.handler

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.TrafficStats
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.extension.delay
import com.v2ray.ang.extension.toSpeedString
import com.v2ray.ang.helper.NotificationHelper
import com.v2ray.ang.receiver.PauseReceiver
import com.v2ray.ang.ui.main.MainActivity
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

object NotificationManager {
    private const val NOTIFICATION_ID = 1
    private const val NOTIFICATION_PENDING_INTENT_CONTENT = 0
    private const val NOTIFICATION_PENDING_INTENT_STOP_V2RAY = 1
    private const val NOTIFICATION_PENDING_INTENT_RESTART_V2RAY = 2
    private const val NOTIFICATION_PENDING_INTENT_PAUSE = 3
    private const val NOTIFICATION_PENDING_INTENT_RESUME = 4
    private const val NOTIFICATION_PENDING_INTENT_CLOSE_PAUSED = 5

    // Saila: "paused" notification, posted after Pause stopped the service; its own id, so
    // stopForeground(REMOVE) of the service notification leaves it alone.
    private const val PAUSED_NOTIFICATION_ID = 2
    private const val NOTIFICATION_ICON_THRESHOLD = 512L
    private const val ICON_POLL_INTERVAL_MS = 1500L
    private const val MIN_QUERY_ELAPSED_MS = 500L

    private var lastQueryTime = 0L
    private var lastIconRes = 0
    private var lastUidRx = -1L
    private var lastUidTx = -1L
    private var mBuilder: NotificationCompat.Builder? = null
    private var speedNotificationJob: Job? = null
    private var mNotificationManager: NotificationManager? = null

    internal fun resolveStatusIcon(uplink: Long, downlink: Long): Int {
        val hasUp = uplink >= NOTIFICATION_ICON_THRESHOLD
        val hasDown = downlink >= NOTIFICATION_ICON_THRESHOLD
        return when {
            hasUp && hasDown -> R.drawable.ic_stat_active
            hasUp -> R.drawable.ic_stat_upload
            hasDown -> R.drawable.ic_stat_download
            else -> R.drawable.ic_stat_idle
        }
    }

    private fun readUidRxBytes(): Long {
        val u = TrafficStats.getUidRxBytes(Process.myUid())
        return if (u != TrafficStats.UNSUPPORTED.toLong()) u else TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
    }

    private fun readUidTxBytes(): Long {
        val u = TrafficStats.getUidTxBytes(Process.myUid())
        return if (u != TrafficStats.UNSUPPORTED.toLong()) u else TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
    }

    /**
     * Starts live status-bar traffic indicator polling (and speed notification text when
     * PREF_SPEED_ENABLED is on). Automatically paused on ACTION_SCREEN_OFF.
     */
    fun startSpeedNotification() {
        if (speedNotificationJob != null || CoreServiceManager.isRunning() == false) return

        var lastZeroSpeed = false
        lastQueryTime = System.currentTimeMillis()
        lastUidRx = readUidRxBytes()
        lastUidTx = readUidTxBytes()

        speedNotificationJob = CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                delay(ICON_POLL_INTERVAL_MS)
                lastZeroSpeed = updateSpeedNotificationOnce(lastZeroSpeed)
            }
        }
    }

    /**
     * Shows the notification.
     * @param currentConfig The current profile configuration.
     */
    fun showNotification(currentConfig: ProfileItem?) {
        val service = getService() ?: return

        // Reset last query time to avoid querying stats too soon after showing the notification
        lastQueryTime = System.currentTimeMillis()

        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

        val startMainIntent = Intent(service, MainActivity::class.java)
        val contentPendingIntent = PendingIntent.getActivity(service, NOTIFICATION_PENDING_INTENT_CONTENT, startMainIntent, flags)

        val stopV2RayIntent = Intent(AppConfig.BROADCAST_ACTION_SERVICE)
        stopV2RayIntent.`package` = AppConfig.ANG_PACKAGE
        stopV2RayIntent.putExtra("key", AppConfig.MSG_STATE_STOP)
        val stopV2RayPendingIntent = PendingIntent.getBroadcast(service, NOTIFICATION_PENDING_INTENT_STOP_V2RAY, stopV2RayIntent, flags)

        val restartV2RayIntent = Intent(AppConfig.BROADCAST_ACTION_SERVICE)
        restartV2RayIntent.`package` = AppConfig.ANG_PACKAGE
        restartV2RayIntent.putExtra("key", AppConfig.MSG_STATE_RESTART)
        val restartV2RayPendingIntent = PendingIntent.getBroadcast(service, NOTIFICATION_PENDING_INTENT_RESTART_V2RAY, restartV2RayIntent, flags)

        val pausePendingIntent = PendingIntent.getBroadcast(
            service, NOTIFICATION_PENDING_INTENT_PAUSE, pauseReceiverIntent(service, PauseReceiver.ACTION_PAUSE), flags
        )

        // Connected again (Resume, app, tile or widget): the paused notification is stale.
        cancelPausedNotification(service)

        val channelId =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                createNotificationChannel()
            } else {
                // If earlier version channel ID is not used
                // https://developer.android.com/reference/android/support/v4/app/NotificationCompat.Builder.html#NotificationCompat.Builder(android.content.Context)
                ""
            }

        val initialIcon = R.drawable.ic_stat_idle
        lastIconRes = initialIcon

        mBuilder = NotificationCompat.Builder(service, channelId)
            .setSmallIcon(initialIcon)
            .setContentTitle(currentConfig?.remarks ?: service.getString(R.string.app_name))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.drawable.ic_pause_24dp,
                service.getString(R.string.saila_notification_pause),
                pausePendingIntent
            )
            .addAction(
                R.drawable.ic_delete_24dp,
                service.getString(R.string.notification_action_stop_v2ray),
                stopV2RayPendingIntent
            )
            .addAction(
                R.drawable.ic_restore_24dp,
                service.getString(R.string.title_service_restart),
                restartV2RayPendingIntent
            )

        //mBuilder?.setDefaults(NotificationCompat.FLAG_ONLY_ALERT_ONCE)

        service.startForeground(NOTIFICATION_ID, mBuilder?.build())
    }

    /**
     * Fulfills or refreshes the foreground-service contract before a start command can
     * return early. A duplicate startForegroundService call still requires the service
     * to enter foreground state promptly, even when the core is already running.
     */
    fun ensureForeground() {
        val service = getService() ?: return
        val notification = mBuilder?.build()
        if (notification == null) showNotification(null) else service.startForeground(NOTIFICATION_ID, notification)
    }

    /**
     * Saila: shown after the Pause action stopped the service. Resume starts the service again,
     * Close only removes this notification. Runs in the receiver's process, not the service.
     */
    fun showPausedNotification(context: Context) {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationHelper.ensureNotificationChannel(
                context = context,
                channelId = AppConfig.RAY_NG_CHANNEL_ID,
                channelNameRes = R.string.notification_channel_service,
                importance = NotificationManager.IMPORTANCE_LOW,
            ) {
                lightColor = Color.DKGRAY
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            AppConfig.RAY_NG_CHANNEL_ID
        } else {
            ""
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context, NOTIFICATION_PENDING_INTENT_CONTENT, Intent(context, MainActivity::class.java), flags
        )
        val resumePendingIntent = PendingIntent.getBroadcast(
            context, NOTIFICATION_PENDING_INTENT_RESUME, pauseReceiverIntent(context, PauseReceiver.ACTION_RESUME), flags
        )
        val closePendingIntent = PendingIntent.getBroadcast(
            context, NOTIFICATION_PENDING_INTENT_CLOSE_PAUSED, pauseReceiverIntent(context, PauseReceiver.ACTION_CLOSE), flags
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_idle)
            .setContentTitle(context.getString(R.string.saila_notification_paused_title))
            .setContentText(context.getString(R.string.saila_notification_paused_text))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .addAction(R.drawable.ic_play_24dp, context.getString(R.string.saila_notification_resume), resumePendingIntent)
            .addAction(R.drawable.ic_delete_24dp, context.getString(R.string.saila_notification_close), closePendingIntent)
            .build()
        try {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.notify(PAUSED_NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS revoked (Android 13+): the service is stopped anyway, only the Resume button is lost.
            LogUtil.e(AppConfig.TAG, "Notification: failed to post paused notification", e)
        }
    }

    /** Saila: removes the paused notification (Resume, Close, or a new connection). */
    fun cancelPausedNotification(context: Context) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.cancel(PAUSED_NOTIFICATION_ID)
    }

    private fun pauseReceiverIntent(context: Context, action: String): Intent =
        Intent(context, PauseReceiver::class.java).setAction(action)

    /**
     * Cancels the notification.
     */
    fun cancelNotification() {
        val service = getService() ?: return
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)

        mBuilder = null
        lastIconRes = 0
        lastUidRx = -1L
        lastUidTx = -1L
        speedNotificationJob?.cancel()
        speedNotificationJob = null
        mNotificationManager = null
    }

    /**
     * Stops the speed notification.
     */
    fun stopSpeedNotification() {
        speedNotificationJob?.let {
            it.cancel()
            speedNotificationJob = null
            if (MmkvManager.decodeSettingsBool(AppConfig.PREF_SPEED_ENABLED) == true) {
                updateNotification("", 0, 0)
            } else {
                updateNotificationIcon(R.drawable.ic_stat_idle)
            }
        }
    }

    /**
     * Creates a notification channel for Android O and above.
     * @return The channel ID.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel(): String {
        val channelId = AppConfig.RAY_NG_CHANNEL_ID
        val service = getService() ?: return channelId
        NotificationHelper.ensureNotificationChannel(
            context = service,
            channelId = channelId,
            channelNameRes = R.string.notification_channel_service,
            // Foreground-service notifications must remain visible; LOW is silent but valid.
            importance = NotificationManager.IMPORTANCE_LOW,
        ) {
            lightColor = Color.DKGRAY
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        return channelId
    }

    /**
     * Updates the notification with the given content text and live uplink/downlink traffic,
     * switching the status-bar icon across Idle, Upload, Download, and Active states.
     */
    private fun updateNotification(contentText: String?, uplink: Long, downlink: Long) {
        if (mBuilder != null) {
            val iconRes = resolveStatusIcon(uplink, downlink)
            lastIconRes = iconRes
            mBuilder?.setSmallIcon(iconRes)
            mBuilder?.setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            mBuilder?.setContentText(contentText)
            getNotificationManager()?.notify(NOTIFICATION_ID, mBuilder?.build())
        }
    }

    private fun updateNotificationIcon(iconRes: Int) {
        if (mBuilder != null && iconRes != lastIconRes) {
            lastIconRes = iconRes
            mBuilder?.setSmallIcon(iconRes)
            getNotificationManager()?.notify(NOTIFICATION_ID, mBuilder?.build())
        }
    }

    /**
     * Gets the notification manager.
     * @return The notification manager.
     */
    private fun getNotificationManager(): NotificationManager? {
        if (mNotificationManager == null) {
            val service = getService() ?: return null
            mNotificationManager = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        }
        return mNotificationManager
    }

    /**
     * Appends the speed string to the given text.
     * @param text The text to append to.
     * @param name The name of the tag.
     * @param up The uplink speed.
     * @param down The downlink speed.
     */
    private fun appendSpeedString(text: StringBuilder, name: String?, up: Double, down: Double) {
        var n = name ?: "no tag"
        n = n.take(min(n.length, 6))
        text.append(n)
        for (i in n.length..6 step 2) {
            text.append("\t")
        }
        text.append("•  ${up.toLong().toSpeedString()}↑  ${down.toLong().toSpeedString()}↓\n")
    }

    /**
     * Updates the speed notification once.
     * Queries traffic stats, separates proxy and direct, and updates the notification.
     * @param lastZeroSpeed The previous zero speed state.
     * @return The current zero speed state.
     */
    private fun updateSpeedNotificationOnce(lastZeroSpeed: Boolean): Boolean {
        val queryTime = System.currentTimeMillis()
        val sinceLastQueryIn = (queryTime - lastQueryTime)

        // Guard against tiny intervals (e.g. duplicate wakeups)
        if (sinceLastQueryIn < MIN_QUERY_ELAPSED_MS) {
            return lastZeroSpeed
        }
        val sinceLastQueryInSeconds = sinceLastQueryIn / 1000.0

        val curRx = readUidRxBytes()
        val curTx = readUidTxBytes()
        val uidDownlink = if (lastUidRx >= 0L) (curRx - lastUidRx).coerceAtLeast(0L) else 0L
        val uidUplink = if (lastUidTx >= 0L) (curTx - lastUidTx).coerceAtLeast(0L) else 0L
        lastUidRx = curRx
        lastUidTx = curTx
        lastQueryTime = queryTime

        val speedTextEnabled = MmkvManager.decodeSettingsBool(AppConfig.PREF_SPEED_ENABLED) == true
        if (!speedTextEnabled) {
            updateNotificationIcon(resolveStatusIcon(uidUplink, uidDownlink))
            return uidUplink < NOTIFICATION_ICON_THRESHOLD && uidDownlink < NOTIFICATION_ICON_THRESHOLD
        }

        var proxyUplink = 0L
        var proxyDownlink = 0L
        var directUplink = 0L
        var directDownlink = 0L

        CoreServiceManager.queryAllOutboundTrafficStats().forEach { stat ->
            when {
                stat.tag == AppConfig.TAG_DIRECT -> {
                    when (stat.direction) {
                        AppConfig.UPLINK -> directUplink += stat.value
                        AppConfig.DOWNLINK -> directDownlink += stat.value
                    }
                }

                // Accumulate stats for all proxy outbounds (including custom subscription tags)
                stat.tag != AppConfig.TAG_BLOCKED -> {
                    when (stat.direction) {
                        AppConfig.UPLINK -> proxyUplink += stat.value
                        AppConfig.DOWNLINK -> proxyDownlink += stat.value
                    }
                }
            }
        }

        val xrayUplink = proxyUplink + directUplink
        val xrayDownlink = proxyDownlink + directDownlink
        val iconUplink = maxOf(xrayUplink, uidUplink)
        val iconDownlink = maxOf(xrayDownlink, uidDownlink)
        val zeroSpeed = iconUplink < NOTIFICATION_ICON_THRESHOLD && iconDownlink < NOTIFICATION_ICON_THRESHOLD
        val iconChanged = resolveStatusIcon(iconUplink, iconDownlink) != lastIconRes
        if (!zeroSpeed || !lastZeroSpeed || iconChanged) {
            val text = StringBuilder()
            appendSpeedString(
                text, AppConfig.TAG_PROXY,
                proxyUplink / sinceLastQueryInSeconds,
                proxyDownlink / sinceLastQueryInSeconds
            )

            appendSpeedString(
                text, AppConfig.TAG_DIRECT,
                directUplink / sinceLastQueryInSeconds,
                directDownlink / sinceLastQueryInSeconds
            )
            updateNotification(text.toString(), iconUplink, iconDownlink)
        }
        return zeroSpeed
    }

    /**
     * Gets the service instance.
     * @return The service instance.
     */
    private fun getService(): Service? {
        return CoreServiceManager.serviceControl?.get()?.getService()
    }
}
