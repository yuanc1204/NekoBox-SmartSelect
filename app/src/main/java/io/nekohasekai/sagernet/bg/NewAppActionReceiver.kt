package io.nekohasekai.sagernet.bg

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.ktx.runOnMainDispatcher
import io.nekohasekai.sagernet.utils.AppRegionClassifier

class NewAppActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val packageName = intent.getStringExtra(NewAppProxyManager.EXTRA_PACKAGE_NAME).orEmpty()
        val notificationId = intent.getIntExtra(NewAppProxyManager.EXTRA_NOTIFICATION_ID, 0)
        val appCtx = context.applicationContext

        val toastMessage = when (action) {
            NewAppProxyManager.ACTION_APPROVE -> {
                if (packageName.isNotEmpty()) {
                    DataStore.individual =
                        AppRegionClassifier.addPackageToIndividual(DataStore.individual, packageName)
                    NewAppProxyManager.reloadVpnIfRunning()
                }
                val label = resolveLabel(appCtx, packageName)
                appCtx.getString(R.string.new_app_toast_added, label)
            }

            NewAppProxyManager.ACTION_APPROVE_AND_AUTO -> {
                if (packageName.isNotEmpty()) {
                    DataStore.individual =
                        AppRegionClassifier.addPackageToIndividual(DataStore.individual, packageName)
                }
                DataStore.newAppDetectMode = NewAppProxyManager.MODE_AUTO
                NewAppProxyManager.reloadVpnIfRunning()
                val label = resolveLabel(appCtx, packageName)
                appCtx.getString(R.string.new_app_toast_added_and_auto, label)
            }

            NewAppProxyManager.ACTION_DISABLE_ASK -> {
                DataStore.newAppDetectMode = NewAppProxyManager.MODE_OFF
                appCtx.getString(R.string.new_app_toast_disabled)
            }

            NewAppProxyManager.ACTION_REVERT -> {
                if (packageName.isNotEmpty()) {
                    DataStore.individual = AppRegionClassifier.removePackageFromIndividual(
                        DataStore.individual,
                        packageName,
                    )
                    NewAppProxyManager.reloadVpnIfRunning()
                }
                val label = resolveLabel(appCtx, packageName)
                appCtx.getString(R.string.new_app_toast_reverted, label)
            }

            else -> return
        }

        if (notificationId != 0) {
            NotificationManagerCompat.from(appCtx).cancel(notificationId)
        }
        runOnMainDispatcher {
            Toast.makeText(appCtx, toastMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun resolveLabel(context: Context, packageName: String): String {
        if (packageName.isEmpty()) return ""
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}
