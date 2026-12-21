package io.github.ghazalyabiodun.separatesound.service

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import io.github.ghazalyabiodun.separatesound.data.NotificationCapabilities

/** Detects generic Android notification capabilities and opens the relevant settings screen. */
object NotificationCapabilitiesHelper {
    fun detect(context: Context): NotificationCapabilities {
        val supportsLive = Build.VERSION.SDK_INT >= 36
        val liveGranted = if (supportsLive) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.canPostPromotedNotifications() == true
            }.getOrDefault(false)
        } else {
            false
        }

        return NotificationCapabilities(
            supportsLiveUpdate = supportsLive,
            liveUpdateGranted = liveGranted
        )
    }

    fun openPromotionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= 36) {
            val promoIntent = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(promoIntent) }.isSuccess) return
        }
        openAppNotificationSettings(context)
    }

    fun openAppNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }
}
