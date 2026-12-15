package com.antiscroller.kitty.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.guardian.GuardianAlertManager
import java.text.DateFormat
import java.util.Date

/**
 * Moving the date forward by hand resets the daily count, applies scheduled limit increases early
 * and skips downtime. On a guardian-linked phone that is reported; network time syncs are not.
 */
class ClockChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_TIME_CHANGED && intent?.action != Intent.ACTION_TIMEZONE_CHANGED) return
        val dm = ScrollDataManager.getInstance(context)
        if (!dm.isChildModeEnabled && dm.guardianAlertEndpoint.isEmpty()) return
        val automatic = Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME, 1) == 1 &&
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 1) == 1
        if (automatic) return
        val now = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())
        GuardianAlertManager.sendAlert(context, GuardianAlertManager.EVENT_CLOCK_CHANGED, "now shows $now")
    }
}
