package io.nekohasekai.sagernet.bg

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.preference.PublicDatabase
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.runOnIoDispatcher
import io.nekohasekai.sagernet.ui.AppManagerActivity
import io.nekohasekai.sagernet.ui.NewAppConfirmActivity
import io.nekohasekai.sagernet.utils.AppRegion
import io.nekohasekai.sagernet.utils.AppRegionClassifier
import io.nekohasekai.sagernet.utils.ClassificationResult
import kotlinx.coroutines.delay
import java.util.concurrent.Callable
import java.util.concurrent.atomic.AtomicLong

object NewAppProxyManager {

    const val MODE_ASK = "ask"
    const val MODE_AUTO = "auto"
    const val MODE_OFF = "off"

    fun normalizedMode(raw: String?): String {
        return when (raw) {
            MODE_AUTO -> MODE_AUTO
            MODE_OFF -> MODE_OFF
            else -> MODE_ASK
        }
    }

    const val CHANNEL_ASK = "new-app-detect-v2"
    const val CHANNEL_INFO = "new-app-detect-info"
    private const val LEGACY_CHANNEL_ASK = "new-app-detect"

    const val ACTION_APPROVE = "moe.nb4a.NEW_APP_APPROVE"
    const val ACTION_APPROVE_AND_AUTO = "moe.nb4a.NEW_APP_APPROVE_AND_AUTO"
    const val ACTION_DISABLE_ASK = "moe.nb4a.NEW_APP_DISABLE_ASK"
    const val ACTION_REVERT = "moe.nb4a.NEW_APP_REVERT"

    const val EXTRA_PACKAGE_NAME = "package_name"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
    const val EXTRA_BYPASS_MODE = "bypass_mode"

    private const val SYNC_DEBOUNCE_MS = 3_000L
    private val lastSyncMs = AtomicLong(0L)

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ASK) }
            val askChannel = NotificationChannel(
                CHANNEL_ASK,
                context.getString(R.string.new_app_detect_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val infoChannel = NotificationChannel(
                CHANNEL_INFO,
                context.getString(R.string.new_app_detect_info_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            nm.createNotificationChannels(listOf(askChannel, infoChannel))
        }
    }

    fun registerPackageReceiver(context: Context): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                    return
                }
                val pkg = intent.data?.schemeSpecificPart ?: return
                if (pkg.isBlank() || pkg == ctx.packageName) return
                val receivedAt = SystemClock.elapsedRealtime()
                val appCtx = ctx.applicationContext
                when (intent.action) {
                    Intent.ACTION_PACKAGE_ADDED -> runOnIoDispatcher {
                        evaluateAndNotify(appCtx, pkg, receivedAt)
                    }

                    Intent.ACTION_PACKAGE_REMOVED -> runOnIoDispatcher {
                        runCatching { onPackageRemoved(appCtx, pkg) }.onFailure { Logs.w(it) }
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            priority = IntentFilter.SYSTEM_HIGH_PRIORITY - 1
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        val appCtx = context.applicationContext
        runOnIoDispatcher {
            AppRegionClassifier.loadAssetOverseasPackages(appCtx)
        }
        return receiver
    }

    fun syncInstalledPackages(context: Context, onConnect: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        val prev = lastSyncMs.get()
        // Reconnects can follow an automatic list change immediately. The receiver
        // was unregistered during the restart, so always check that gap.
        if (!onConnect && prev != 0L && now - prev < SYNC_DEBOUNCE_MS) return
        if (!lastSyncMs.compareAndSet(prev, now)) return

        val appCtx = context.applicationContext
        runOnIoDispatcher {
            try {
                val before = AppRegionClassifier.parsePackageSet(DataStore.newAppKnownPackages)
                val installed = queryInternetPackages(appCtx)
                if (installed.isEmpty()) return@runOnIoDispatcher
                val added = withSnapshot { known -> findNewPackages(before, installed, known) }
                for (pkg in added) evaluateAndNotify(appCtx, pkg)
            } catch (e: Exception) {
                Logs.w(e)
            }
        }
    }

    internal fun findNewPackages(
        before: Set<String>,
        installed: Set<String>,
        known: MutableSet<String>,
    ): List<String> {
        if (known.isEmpty()) {
            known.addAll(installed)
            return emptyList()
        }
        // Do not prune packages added by a broadcast during the system query.
        if (installed.size >= 5) known.removeAll(before - installed)
        // Candidates remain eligible until classification succeeds.
        return installed.filterNot { it in known }
    }

    // The UI and VPN run in separate processes. Only lock the database for the
    // read/modify/write, never for APK scans or notification IPC.
    private fun <T> withSnapshot(block: (MutableSet<String>) -> T): T =
        PublicDatabase.instance.runInTransaction(Callable {
            val raw = DataStore.newAppKnownPackages
            val known = AppRegionClassifier.parsePackageSet(raw)
            val result = block(known)
            val updated = known.joinToString("\n")
            if (updated != raw) DataStore.newAppKnownPackages = updated
            result
        })

    fun setSelected(packageName: String, selected: Boolean) {
        PublicDatabase.instance.runInTransaction {
            updateSelection(packageName, selected)
        }
    }

    private fun updateSelection(packageName: String, selected: Boolean) {
        val current = DataStore.individual
        val updated = if (selected) {
            AppRegionClassifier.addPackageToIndividual(current, packageName)
        } else {
            AppRegionClassifier.removePackageFromIndividual(current, packageName)
        }
        if (updated != current) DataStore.individual = updated
    }

    private fun onPackageRemoved(context: Context, packageName: String) {
        withSnapshot { known ->
            known.remove(packageName)
            updateSelection(packageName, false)
        }
        NotificationManagerCompat.from(context).cancel(notificationIdForPackage(packageName))
    }

    @Suppress("DEPRECATION")
    private fun queryInternetPackages(context: Context): Set<String> =
        context.packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .filter { pkgInfo ->
                pkgInfo.packageName != context.packageName &&
                    pkgInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
            }
            .mapTo(LinkedHashSet()) { it.packageName }

    private suspend fun evaluateAndNotify(
        context: Context,
        packageName: String,
        receivedAt: Long? = null,
    ) {
        try {
            val rawKnown = DataStore.newAppKnownPackages
            if (AppRegionClassifier.containsPackageInIndividual(rawKnown, packageName)) return
            // A first install broadcast must not seed a one-package baseline.
            if (rawKnown.isBlank()) {
                val baseline = queryInternetPackages(context) - packageName
                withSnapshot { if (it.isEmpty()) it.addAll(baseline) }
            }

            val enabled = DataStore.proxyApps && normalizedMode(DataStore.newAppDetectMode) != MODE_OFF
            val result = if (enabled) {
                classifyWithRetry(receivedAt != null) { deferUnknownSource ->
                    AppRegionClassifier.classifyForDetection(context, packageName, deferUnknownSource)
                }
            } else null
            val (mode, bypassMode) = withSnapshot { known ->
                if (!known.add(packageName)) return@withSnapshot null
                val bypass = DataStore.bypass
                if (result == null || !DataStore.proxyApps ||
                    !AppRegionClassifier.shouldTriggerForMode(result.region, bypass) ||
                    AppRegionClassifier.containsPackageInIndividual(DataStore.individual, packageName)
                ) return@withSnapshot null

                when (normalizedMode(DataStore.newAppDetectMode)) {
                    MODE_AUTO -> {
                        updateSelection(packageName, true)
                        MODE_AUTO to bypass
                    }
                    MODE_ASK -> MODE_ASK to bypass
                    else -> null
                }
            } ?: run {
                Logs.d("[NewAppDetect] Skip $packageName: $result, disabled, filtered or already handled")
                return
            }

            val notificationId = notificationIdForPackage(packageName)
            if (mode == MODE_AUTO) {
                reloadVpnIfRunning()
                postAutoInfoNotification(
                    context, notificationId, packageName, loadAppLabel(context, packageName), bypassMode
                )
            } else {
                var posted = false
                try {
                    posted = postAskNotification(
                        context, notificationId, packageName, loadAppLabel(context, packageName), bypassMode
                    )
                } finally {
                    // Revisit on the next sync after the user enables notifications.
                    if (!posted) withSnapshot { it.remove(packageName) }
                }
                if (!posted) return
            }
            val elapsed = receivedAt?.let { SystemClock.elapsedRealtime() - it }
            val source = if (elapsed == null) "sync" else "broadcast to notify=$elapsed ms"
            Logs.d("[NewAppDetect] $packageName: $result, mode=$mode, $source")
        } catch (e: Exception) {
            Logs.w("[NewAppDetect] Failed to process $packageName", e)
        }
    }

    internal suspend fun classifyWithRetry(
        live: Boolean,
        lookup: (deferUnknownSource: Boolean) -> ClassificationResult?,
    ): ClassificationResult? {
        if (!live) return lookup(false)
        for (waitMs in listOf(200L, 600L)) {
            try {
                val result = lookup(true)
                if (result?.region != AppRegion.UNKNOWN) return result
            } catch (_: PackageManager.NameNotFoundException) {
                // PackageManager can lag behind the installation broadcast.
            }
            delay(waitMs)
        }
        return lookup(false)
    }

    fun notificationIdForPackage(packageName: String): Int {
        return (packageName.hashCode() and 0x7fffffff) % 100000 + 10000
    }

    fun reloadVpnIfRunning() {
        // Only the running service registers for this app-scoped broadcast.
        SagerNet.reloadVpnService()
    }

    private fun canPostNotifications(context: Context, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return false
            val channel = manager.getNotificationChannel(channelId)
            if (channel == null) ensureNotificationChannels(context)
            else if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun postAskNotification(
        context: Context,
        notificationId: Int,
        packageName: String,
        appLabel: String,
        bypassMode: Boolean,
    ): Boolean {
        if (!canPostNotifications(context, CHANNEL_ASK)) {
            Logs.d("[NewAppDetect] Skip ask notification for $packageName: notifications disabled")
            return false
        }

        val title = if (bypassMode) {
            context.getString(R.string.new_app_detected_china_title, appLabel)
        } else {
            context.getString(R.string.new_app_detected_overseas_title, appLabel)
        }
        val body = if (bypassMode) {
            context.getString(R.string.new_app_detected_bypass_body, appLabel)
        } else {
            context.getString(R.string.new_app_detected_proxy_body, appLabel)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ASK)
            .setSmallIcon(R.drawable.ic_service_active)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(
                createConfirmDialogIntent(
                    context = context,
                    packageName = packageName,
                    notificationId = notificationId,
                    bypassMode = bypassMode,
                )
            )
            .addAction(
                0,
                context.getString(R.string.new_app_action_approve),
                createActionPendingIntent(context, ACTION_APPROVE, packageName, notificationId, 1),
            )
            .addAction(
                0,
                context.getString(R.string.new_app_action_approve_auto),
                createActionPendingIntent(
                    context,
                    ACTION_APPROVE_AND_AUTO,
                    packageName,
                    notificationId,
                    2,
                ),
            )
            .addAction(
                0,
                context.getString(R.string.new_app_action_disable),
                createActionPendingIntent(
                    context,
                    ACTION_DISABLE_ASK,
                    packageName,
                    notificationId,
                    3,
                ),
            )

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    private fun postAutoInfoNotification(
        context: Context,
        notificationId: Int,
        packageName: String,
        appLabel: String,
        bypassMode: Boolean,
    ) {
        if (!canPostNotifications(context, CHANNEL_INFO)) {
            Logs.d("[NewAppDetect] Skip info notification for $packageName: notifications disabled")
            return
        }

        val title = if (bypassMode) {
            context.getString(R.string.new_app_auto_added_bypass_title, appLabel)
        } else {
            context.getString(R.string.new_app_auto_added_proxy_title, appLabel)
        }
        val body = context.getString(R.string.new_app_auto_added_body)

        val builder = NotificationCompat.Builder(context, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_service_active)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(createOpenAppManagerIntent(context, notificationId))
            .addAction(
                0,
                context.getString(R.string.new_app_action_revert),
                createActionPendingIntent(context, ACTION_REVERT, packageName, notificationId, 4),
            )

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    private fun createConfirmDialogIntent(
        context: Context,
        packageName: String,
        notificationId: Int,
        bypassMode: Boolean,
    ): PendingIntent {
        val intent = Intent(context, NewAppConfirmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_BYPASS_MODE, bypassMode)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, notificationId * 10 + 9, intent, flags)
    }

    private fun createOpenAppManagerIntent(context: Context, notificationId: Int): PendingIntent {
        val intent = Intent(context, AppManagerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getActivity(context, notificationId, intent, flags)
    }

    private fun createActionPendingIntent(
        context: Context,
        action: String,
        packageName: String,
        notificationId: Int,
        actionIndex: Int,
    ): PendingIntent {
        val intent = Intent(context, NewAppActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_PACKAGE_NAME, packageName)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val requestCode = notificationId * 10 + actionIndex
        return PendingIntent.getBroadcast(context, requestCode, intent, flags)
    }

    private fun loadAppLabel(context: Context, packageName: String): String {
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}
