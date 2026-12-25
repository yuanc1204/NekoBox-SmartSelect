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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.runOnIoDispatcher
import io.nekohasekai.sagernet.ui.AppManagerActivity
import io.nekohasekai.sagernet.ui.NewAppConfirmActivity
import io.nekohasekai.sagernet.utils.AppRegionClassifier
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val stateMutex = Mutex()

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
                val appCtx = ctx.applicationContext
                when (intent.action) {
                    Intent.ACTION_PACKAGE_ADDED -> runOnIoDispatcher {
                        onPackageInstalled(appCtx, pkg)
                    }

                    Intent.ACTION_PACKAGE_REMOVED -> runOnIoDispatcher {
                        onPackageRemoved(pkg)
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

    fun syncInstalledPackages(context: Context) {
        val now = System.currentTimeMillis()
        val prev = lastSyncMs.get()
        if (now - prev < SYNC_DEBOUNCE_MS) return
        if (!lastSyncMs.compareAndSet(prev, now)) return

        val appCtx = context.applicationContext
        runOnIoDispatcher {
            AppRegionClassifier.loadAssetOverseasPackages(appCtx)
            val installed = queryInternetPackages(appCtx)
            val newPackages = stateMutex.withLock {
                val rawKnown = DataStore.newAppKnownPackages
                if (rawKnown.isBlank()) {
                    DataStore.newAppKnownPackages = installed.joinToString("\n")
                    return@withLock emptyList()
                }
                val known = AppRegionClassifier.parsePackageSet(rawKnown)
                val added = installed.filter { it !in known }
                var changed = false
                if (installed.size >= 5) {
                    changed = known.retainAll(installed)
                }
                if (added.isNotEmpty()) {
                    known.addAll(added)
                    changed = true
                }
                if (changed) {
                    DataStore.newAppKnownPackages = known.joinToString("\n")
                }
                added
            }
            for (pkg in newPackages) {
                evaluateAndNotify(appCtx, pkg)
            }
        }
    }

    suspend fun onPackageInstalled(context: Context, packageName: String) {
        if (packageName.isBlank() || packageName == context.packageName) return
        val shouldEvaluate = stateMutex.withLock {
            val rawKnown = DataStore.newAppKnownPackages
            val known = AppRegionClassifier.parsePackageSet(rawKnown)
            if (packageName in known) {
                Logs.d("[NewAppDetect] Skip $packageName: already in known snapshot")
                false
            } else {
                known.add(packageName)
                DataStore.newAppKnownPackages = known.joinToString("\n")
                true
            }
        }
        if (shouldEvaluate) {
            evaluateAndNotify(context, packageName)
        }
    }

    suspend fun onPackageRemoved(packageName: String) {
        if (packageName.isBlank()) return
        stateMutex.withLock {
            val rawKnown = DataStore.newAppKnownPackages
            if (rawKnown.isNotBlank()) {
                val known = AppRegionClassifier.parsePackageSet(rawKnown)
                if (known.remove(packageName)) {
                    DataStore.newAppKnownPackages = known.joinToString("\n")
                }
            }
            if (AppRegionClassifier.containsPackageInIndividual(DataStore.individual, packageName)) {
                DataStore.individual =
                    AppRegionClassifier.removePackageFromIndividual(DataStore.individual, packageName)
                Logs.d("[NewAppDetect] Cleaned removed package $packageName from individual")
            }
        }
    }

    private fun queryInternetPackages(context: Context): Set<String> {
        val selfPkg = context.packageName
        return runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS)
                .filter { pkgInfo ->
                    pkgInfo.packageName != selfPkg &&
                        pkgInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
                }
                .map { it.packageName }
                .toCollection(LinkedHashSet())
        }.getOrDefault(emptySet())
    }

    private fun evaluateAndNotify(context: Context, packageName: String) {
        try {
            if (!DataStore.proxyApps) {
                Logs.d("[NewAppDetect] Skip $packageName: proxyApps is off")
                return
            }
            val mode = normalizedMode(DataStore.newAppDetectMode)
            if (mode == MODE_OFF) {
                Logs.d("[NewAppDetect] Skip $packageName: mode is off")
                return
            }
            if (AppRegionClassifier.containsPackageInIndividual(DataStore.individual, packageName)) {
                Logs.d("[NewAppDetect] Skip $packageName: already in individual")
                return
            }

            val result = AppRegionClassifier.classifyInstalledApp(context, packageName)
            if (result == null) {
                Logs.d("[NewAppDetect] Skip $packageName: filtered out (no INTERNET or system non-launcher)")
                return
            }
            val bypassMode = DataStore.bypass
            if (!AppRegionClassifier.shouldTriggerForMode(result.region, bypassMode)) {
                Logs.d(
                    "[NewAppDetect] Skip $packageName: region=${result.region} (${result.reason}), bypassMode=$bypassMode"
                )
                return
            }

            val appLabel = loadAppLabel(context, packageName)
            val notificationId = notificationIdForPackage(packageName)
            Logs.d(
                "[NewAppDetect] Trigger $packageName ($appLabel): region=${result.region} (${result.reason}), mode=$mode"
            )

            when (mode) {
                MODE_AUTO -> {
                    DataStore.individual =
                        AppRegionClassifier.addPackageToIndividual(DataStore.individual, packageName)
                    reloadVpnIfRunning()
                    postAutoInfoNotification(
                        context = context,
                        notificationId = notificationId,
                        packageName = packageName,
                        appLabel = appLabel,
                        bypassMode = bypassMode,
                    )
                }

                else -> {
                    postAskNotification(
                        context = context,
                        notificationId = notificationId,
                        packageName = packageName,
                        appLabel = appLabel,
                        bypassMode = bypassMode,
                    )
                }
            }
        } catch (e: Exception) {
            Logs.w(e)
        }
    }

    fun notificationIdForPackage(packageName: String): Int {
        return (packageName.hashCode() and 0x7fffffff) % 100000 + 10000
    }

    fun reloadVpnIfRunning() {
        if (DataStore.serviceState.canStop || DataStore.baseService != null) {
            SagerNet.reloadVpnService()
        }
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    private fun postAskNotification(
        context: Context,
        notificationId: Int,
        packageName: String,
        appLabel: String,
        bypassMode: Boolean,
    ) {
        if (!canPostNotifications(context)) {
            Logs.d("[NewAppDetect] Skip ask notification for $packageName: notifications disabled")
            return
        }
        ensureNotificationChannels(context)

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
    }

    @SuppressLint("MissingPermission")
    private fun postAutoInfoNotification(
        context: Context,
        notificationId: Int,
        packageName: String,
        appLabel: String,
        bypassMode: Boolean,
    ) {
        if (!canPostNotifications(context)) {
            Logs.d("[NewAppDetect] Skip ask notification for $packageName: notifications disabled")
            return
        }
        ensureNotificationChannels(context)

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
