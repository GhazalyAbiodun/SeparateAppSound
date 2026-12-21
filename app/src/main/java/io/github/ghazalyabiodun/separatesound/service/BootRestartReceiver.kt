package io.github.ghazalyabiodun.separatesound.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.ghazalyabiodun.separatesound.data.AppPrefs

/**
 * Best-effort restart after device reboot or app update.
 * Android may still defer/limit background starts on some OEMs; the user can also
 * disable battery optimizations from the app for stronger keep-alive.
 */
class BootRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val prefs = AppPrefs(context)
        if (prefs.isEnabled || !prefs.selectedMicKey.isNullOrBlank()) {
            runCatching { SeparateSoundService.sync(context.applicationContext) }
        }
    }
}
