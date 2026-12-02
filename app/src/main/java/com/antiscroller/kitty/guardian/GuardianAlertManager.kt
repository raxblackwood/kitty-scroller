package com.antiscroller.kitty.guardian

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.antiscroller.kitty.data.ScrollDataManager
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Handles real-time guardian security alert dispatches when tamper,
 * deactivation, limit breach, or uninstallation attempts occur on a monitored child device.
 * Alerts are sent silently in the background to the linked guardian phone (Firebase)
 * and/or an optional webhook / ntfy endpoint, with zero intrusive local notifications
 * displayed on the monitored device.
 */
object GuardianAlertManager {

    private const val TAG = "GuardianAlertManager"

    const val EVENT_SETUP_TEST = "SETUP_TEST"
    const val EVENT_UNINSTALL_ATTEMPT = "UNINSTALL_ATTEMPT"
    const val EVENT_FORCE_STOP_ATTEMPT = "FORCE_STOP_ATTEMPT"
    const val EVENT_ADMIN_DISABLE_ATTEMPT = "ADMIN_DISABLE_ATTEMPT"
    const val EVENT_ADMIN_DISABLED = "ADMIN_DISABLED"
    const val EVENT_HEARTBEAT = "HEARTBEAT_PING"
    const val EVENT_LIMIT_REACHED = "LIMIT_REACHED"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun sendAlert(
        context: Context,
        eventType: String,
        details: String = "",
        callback: ((Boolean, String) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val dataManager = ScrollDataManager.getInstance(appContext)

        val endpoint = dataManager.guardianAlertEndpoint.trim()
        val linkCode = dataManager.guardianLinkCode
        if (endpoint.isEmpty() && linkCode.isEmpty()) {
            Log.w(TAG, "No guardian phone or endpoint configured. Alert $eventType skipped.")
            callback?.let { mainHandler.post { it(false, "No guardian phone linked") } }
            return
        }

        val isTest = eventType == EVENT_SETUP_TEST
        if (!isTest && linkCode.isEmpty() && endpoint.isEmpty()) {
            Log.d(TAG, "No guardian destination configured; skipping guardian alert ($eventType)")
            callback?.let { mainHandler.post { it(false, "No guardian destination configured") } }
            return
        }

        executor.execute {
            val firebaseOk = linkCode.isNotEmpty() && try {
                dispatchFirebaseAlert(dataManager, linkCode, eventType, details)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to dispatch alert $eventType via Firebase: ${e.message}", e)
                false
            }
            val endpointOk = endpoint.isNotEmpty() && try {
                dispatchNetworkAlert(appContext, dataManager, endpoint, eventType, details)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to dispatch alert $eventType to $endpoint: ${e.message}", e)
                false
            }
            val success = firebaseOk || endpointOk
            if (success) dataManager.lastHeartbeatTimestamp = System.currentTimeMillis()

            mainHandler.post {
                callback?.invoke(success, if (success) "Alert sent successfully" else "Couldn't reach the guardian. Check the internet connection.")
            }
        }
    }

    private fun dispatchFirebaseAlert(
        dataManager: ScrollDataManager,
        linkCode: String,
        eventType: String,
        details: String
    ): Boolean {
        val deviceName = dataManager.childDeviceName.ifEmpty { Build.MODEL }
        // Heartbeats only refresh the check-in time; the server raises missed check-in alerts.
        if (eventType == EVENT_HEARTBEAT) {
            return GuardianLinkManager.sendHeartbeatBlocking(linkCode, deviceName)
        }
        val (title, summary) = describeEvent(eventType, deviceName, details)
        return GuardianLinkManager.sendAlertBlocking(linkCode, eventType, title, summary, deviceName)
    }

    private fun describeEvent(eventType: String, deviceName: String, details: String): Pair<String, String> {
        val title = when (eventType) {
            EVENT_UNINSTALL_ATTEMPT -> "🚨 CRITICAL: Clawse Uninstall Attempted!"
            EVENT_FORCE_STOP_ATTEMPT -> "🚨 CRITICAL: Clawse Force Stop Attempted!"
            EVENT_ADMIN_DISABLE_ATTEMPT -> "⚠️ WARNING: Device Admin Deactivation Attempted!"
            EVENT_ADMIN_DISABLED -> "🚨 DANGER: Device Admin Deactivated!"
            EVENT_HEARTBEAT -> "💚 Child Device Heartbeat: Active"
            EVENT_SETUP_TEST -> "🔔 Clawse Guardian Alert Setup Test"
            EVENT_LIMIT_REACHED -> "🎯 Daily Limit Reached"
            else -> "🛡️ Clawse Security Alert"
        }

        val summary = when (eventType) {
            EVENT_UNINSTALL_ATTEMPT -> "Someone attempted to uninstall Clawse on $deviceName. The system intercepted and cancelled the dialog."
            EVENT_FORCE_STOP_ATTEMPT -> "Someone attempted to force stop or clear data for Clawse on $deviceName. The system intercepted and protected the app."
            EVENT_ADMIN_DISABLE_ATTEMPT -> "An attempt to revoke Device Administrator privileges for Clawse was made on $deviceName."
            EVENT_ADMIN_DISABLED -> "Device Administrator protection was turned off on $deviceName!"
            EVENT_HEARTBEAT -> "$deviceName is online and Clawse screen-time shield is running."
            EVENT_SETUP_TEST -> "Testing connection from child device $deviceName. Guardian alerts are functioning properly."
            EVENT_LIMIT_REACHED -> if (details.isNotEmpty()) "$deviceName has reached their daily limit ($details reels) today." else "$deviceName has reached their daily scrolling limit today."
            else -> details
        }
        return title to summary
    }

    private fun dispatchNetworkAlert(
        context: Context,
        dataManager: ScrollDataManager,
        endpoint: String,
        eventType: String,
        details: String
    ): Boolean {
        val deviceName = dataManager.childDeviceName.ifEmpty { Build.MODEL }
        val (title, summary) = describeEvent(eventType, deviceName, details)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val resolvedUrl = if (!endpoint.startsWith("http://") && !endpoint.startsWith("https://")) {
            "https://ntfy.sh/$endpoint"
        } else {
            endpoint
        }

        val url = URL(resolvedUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (resolvedUrl.contains("ntfy.sh")) {
                setRequestProperty("Title", title)
                setRequestProperty("Priority", if (eventType == EVENT_UNINSTALL_ATTEMPT || eventType == EVENT_FORCE_STOP_ATTEMPT || eventType == EVENT_ADMIN_DISABLED || eventType == EVENT_LIMIT_REACHED) "high" else "default")
                setRequestProperty("Tags", "shield,warning")
            }
        }

        return try {
            val payload = JSONObject().apply {
                put("event", eventType)
                put("title", title)
                put("message", summary)
                put("device", deviceName)
                put("timestamp", timestamp)
                put("package", context.packageName)
            }
            OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            code in 200..299
        } finally {
            conn.disconnect()
        }
    }
}
