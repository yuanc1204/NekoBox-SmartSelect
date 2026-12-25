package io.nekohasekai.sagernet.ui

import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.bg.NewAppProxyManager
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.utils.AppRegionClassifier

class NewAppConfirmActivity : ThemedActivity() {

    override val isDialog = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        window.setDimAmount(0f)

        val packageName = intent.getStringExtra(NewAppProxyManager.EXTRA_PACKAGE_NAME).orEmpty()
        if (packageName.isBlank()) {
            finish()
            return
        }
        val notificationId = intent.getIntExtra(NewAppProxyManager.EXTRA_NOTIFICATION_ID, 0)
        val bypassMode = intent.getBooleanExtra(NewAppProxyManager.EXTRA_BYPASS_MODE, DataStore.bypass)
        val reasonText = intent.getStringExtra(NewAppProxyManager.EXTRA_REASON_TEXT).orEmpty()
        val appLabel = resolveLabel(packageName)

        val title = if (bypassMode) {
            getString(R.string.new_app_detected_china_title, appLabel)
        } else {
            getString(R.string.new_app_detected_overseas_title, appLabel)
        }
        val message = if (bypassMode) {
            getString(R.string.new_app_dialog_message_bypass, packageName, reasonText, appLabel)
        } else {
            getString(R.string.new_app_dialog_message_proxy, packageName, reasonText, appLabel)
        }

        val density = resources.displayMetrics.density
        val padH = (24 * density).toInt()
        val padTop = (12 * density).toInt()
        val padBottom = (4 * density).toInt()
        val gap = (12 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padTop, padH, padBottom)
        }
        val msgView = TextView(this).apply {
            text = message
            textSize = 14f
        }
        val autoCheck = CheckBox(this).apply {
            text = getString(R.string.new_app_dialog_auto_checkbox)
            setPadding(0, gap, 0, 0)
        }
        container.addView(msgView)
        container.addView(autoCheck)

        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton(R.string.new_app_action_approve) { _, _ ->
                DataStore.individual =
                    AppRegionClassifier.addPackageToIndividual(DataStore.individual, packageName)
                val toastText = if (autoCheck.isChecked) {
                    DataStore.newAppDetectMode = NewAppProxyManager.MODE_AUTO
                    getString(R.string.new_app_toast_added_and_auto, appLabel)
                } else {
                    getString(R.string.new_app_toast_added, appLabel)
                }
                NewAppProxyManager.reloadVpnIfRunning()
                cancelNotification(notificationId)
                Toast.makeText(applicationContext, toastText, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.new_app_action_ignore) { _, _ ->
                cancelNotification(notificationId)
            }
            .setNeutralButton(R.string.new_app_action_disable) { _, _ ->
                DataStore.newAppDetectMode = NewAppProxyManager.MODE_OFF
                cancelNotification(notificationId)
                Toast.makeText(
                    applicationContext,
                    getString(R.string.new_app_toast_disabled),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .setOnDismissListener {
                if (!isFinishing) {
                    finish()
                }
            }
            .show()
    }

    private fun cancelNotification(notificationId: Int) {
        if (notificationId != 0) {
            NotificationManagerCompat.from(applicationContext).cancel(notificationId)
        }
    }

    private fun resolveLabel(packageName: String): String {
        return runCatching {
            val pm = packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }
}
