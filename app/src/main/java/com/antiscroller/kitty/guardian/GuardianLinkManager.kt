package com.antiscroller.kitty.guardian

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.antiscroller.kitty.BuildConfig
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.worker.GuardianHeartbeatWorker
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Firebase-backed pairing between a guardian phone and a child phone.
 *
 * Both phones sign in anonymously (no accounts). The guardian creates a
 * `links/{code}` document holding its FCM token; the child claims it by entering
 * the code. Child alerts are posted to the Cloudflare Worker relay (see /worker),
 * which pushes them to the guardian. Real-time scroll counts and limits are synced
 * to the link document so the guardian has complete surveillance.
 */
object GuardianLinkManager {

    private const val TAG = "GuardianLinkManager"

    const val CHANNEL_ID = "guardian_alerts"
    private const val COLLECTION_LINKS = "links"
    private const val CODE_LENGTH = 8
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // no 0/O/1/I
    private const val PAIRING_WINDOW_MINUTES = 15L
    private const val NETWORK_TIMEOUT_SECONDS = 10L

    data class LinkStatus(
        val code: String,
        val isPaired: Boolean,
        val childDeviceName: String,
        val lastHeartbeat: Date?,
        val isOffline: Boolean,
        val todayScrollCount: Int = 0,
        val dailyLimit: Int = 0,
        val lastScrollTime: Date? = null,
        val lastAlertTitle: String? = null,
        val lastAlertBody: String? = null,
        val lastAlertTime: Date? = null,
        val appLimits: String? = null,
        val downtimes: String? = null,
        val isReelsAllowed: Boolean = false
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val random = SecureRandom()

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

    fun formatCode(code: String): String =
        if (code.length == CODE_LENGTH) "${code.take(4)}-${code.drop(4)}" else code

    fun normalizeCode(input: String): String =
        input.uppercase().filter { it in CODE_ALPHABET }

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Guardian Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scroll limit reached and tamper alerts from linked child phones"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    // ==========================================
    // GUARDIAN PHONE
    // ==========================================

    /** Creates a new pairing code on the guardian phone. Callback receives the code, or null and an error. */
    fun createLink(context: Context, guardianName: String, callback: (String?, String) -> Unit) {
        val appContext = context.applicationContext
        executor.execute {
            val result = try {
                val uid = ensureSignedIn()
                val token = await(FirebaseMessaging.getInstance().token)
                val code = generateCode()
                val expires = Timestamp(Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(PAIRING_WINDOW_MINUTES)))
                val data = hashMapOf(
                    "guardianUid" to uid,
                    "guardianToken" to token,
                    "guardianName" to guardianName,
                    "childUid" to null,
                    "childDeviceName" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "pairingExpiresAt" to expires,
                    "offlineAlertSent" to false
                )
                await(db.collection(COLLECTION_LINKS).document(code).set(data))
                val dataManager = ScrollDataManager.getInstance(appContext)
                dataManager.guardianModeLinkCodes = dataManager.guardianModeLinkCodes + code
                code to "Pairing code created"
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create guardian link: ${e.message}", e)
                null to friendlyError(e)
            }
            mainHandler.post { callback(result.first, result.second) }
        }
    }

    /** Watches a link until a child phone claims it. Returns a registration to remove. */
    fun watchForPairing(code: String, onPaired: (String) -> Unit): ListenerRegistration =
        db.collection(COLLECTION_LINKS).document(code).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists() && snap.getString("childUid") != null) {
                onPaired(snap.getString("childDeviceName").orEmpty())
            }
        }

    /** Loads the status of every child phone linked to this guardian phone. */
    fun loadGuardianLinks(context: Context, callback: (List<LinkStatus>) -> Unit) {
        val dataManager = ScrollDataManager.getInstance(context.applicationContext)
        val codes = dataManager.guardianModeLinkCodes
        if (codes.isEmpty()) {
            callback(emptyList())
            return
        }
        executor.execute {
            val statuses = mutableListOf<LinkStatus>()
            val stale = mutableSetOf<String>()
            var hadError = false
            try {
                ensureSignedIn()
                for (code in codes) {
                    val snap = await(db.collection(COLLECTION_LINKS).document(code).get())
                    val childUid = if (snap.exists()) snap.getString("childUid") else null
                    val expires = snap.getTimestamp("pairingExpiresAt")?.toDate()
                    // Drop codes that were deleted or expired before a child claimed them.
                    if (!snap.exists() || (childUid == null && expires != null && expires.before(Date()))) {
                        stale += code
                        continue
                    }
                    val count = (snap.getLong("todayScrollCount") ?: 0L).toInt()
                    val limit = (snap.getLong("childDailyLimit") ?: snap.getLong("dailyLimit") ?: 0L).toInt()
                    val lastScroll = snap.getTimestamp("lastScrollTime")?.toDate()

                    val lastHb = snap.getTimestamp("lastHeartbeat")?.toDate()
                    val isStaleHb = lastHb?.let { (System.currentTimeMillis() - it.time) > 35 * 60 * 1000L } ?: false
                    val alertMap = snap.get("lastAlert") as? Map<*, *>
                    val alertTitle = alertMap?.get("title") as? String
                    val alertBody = alertMap?.get("body") as? String
                    val alertTime = (alertMap?.get("timestamp") as? com.google.firebase.Timestamp)?.toDate()
                        ?: (alertMap?.get("timestamp") as? Date)

                    val appLimitsRaw = snap.getString("appLimits")
                    statuses += LinkStatus(
                        code = code,
                        isPaired = childUid != null,
                        childDeviceName = snap.getString("childDeviceName").orEmpty(),
                        lastHeartbeat = lastHb,
                        isOffline = (snap.getBoolean("offlineAlertSent") == true) || isStaleHb,
                        todayScrollCount = count,
                        dailyLimit = limit,
                        lastScrollTime = lastScroll,
                        lastAlertTitle = alertTitle,
                        lastAlertBody = alertBody,
                        lastAlertTime = alertTime,
                        appLimits = appLimitsRaw,
                        downtimes = snap.getString("downtimes"),
                        isReelsAllowed = ScrollDataManager.parseGuardianHolidayPass(appLimitsRaw)
                    )
                }
                if (stale.isNotEmpty()) {
                    dataManager.guardianModeLinkCodes = dataManager.guardianModeLinkCodes - stale
                }
            } catch (e: Exception) {
                hadError = true
                Log.e(TAG, "Failed to load guardian links: ${e.message}", e)
            }
            if (!hadError || statuses.isNotEmpty()) {
                mainHandler.post { callback(statuses) }
            }
        }
    }

    /** Real-time snapshot listener on all child links for the guardian dashboard. */
    fun listenToGuardianLinks(context: Context, onUpdate: (List<LinkStatus>) -> Unit): List<ListenerRegistration> {
        val dataManager = ScrollDataManager.getInstance(context.applicationContext)
        val codes = dataManager.guardianModeLinkCodes
        if (codes.isEmpty()) {
            onUpdate(emptyList())
            return emptyList()
        }
        val cancelled = AtomicBoolean(false)
        val activeRegs = CopyOnWriteArrayList<ListenerRegistration>()
        val latestStatuses = ConcurrentHashMap<String, LinkStatus>()

        executor.execute {
            try {
                // Firestore rules require Firebase Auth before snapshot listeners can attach.
                ensureSignedIn()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to authenticate before starting guardian listener: ${e.message}", e)
                return@execute
            }
            if (cancelled.get()) return@execute

            for (code in codes) {
                if (cancelled.get()) break
                val reg = db.collection(COLLECTION_LINKS).document(code).addSnapshotListener { snap, err ->
                    if (cancelled.get()) return@addSnapshotListener
                    if (err != null) {
                        Log.w(TAG, "Guardian link listener error for $code: ${err.message}")
                        return@addSnapshotListener
                    }
                    if (snap == null || !snap.exists()) {
                        latestStatuses.remove(code)
                        mainHandler.post {
                            if (!cancelled.get()) onUpdate(latestStatuses.values.toList())
                        }
                        return@addSnapshotListener
                    }
                    val childUid = snap.getString("childUid")
                    val count = (snap.getLong("todayScrollCount") ?: 0L).toInt()
                    val limit = (snap.getLong("childDailyLimit") ?: snap.getLong("dailyLimit") ?: 0L).toInt()
                    val lastScroll = snap.getTimestamp("lastScrollTime")?.toDate()

                    val lastHb = snap.getTimestamp("lastHeartbeat")?.toDate()
                    val isStaleHb = lastHb?.let { (System.currentTimeMillis() - it.time) > 35 * 60 * 1000L } ?: false
                    val alertMap = snap.get("lastAlert") as? Map<*, *>
                    val alertTitle = alertMap?.get("title") as? String
                    val alertBody = alertMap?.get("body") as? String
                    val alertTime = (alertMap?.get("timestamp") as? com.google.firebase.Timestamp)?.toDate()
                        ?: (alertMap?.get("timestamp") as? Date)

                    val appLimitsRaw = snap.getString("appLimits")
                    latestStatuses[code] = LinkStatus(
                        code = code,
                        isPaired = childUid != null,
                        childDeviceName = snap.getString("childDeviceName").orEmpty(),
                        lastHeartbeat = lastHb,
                        isOffline = (snap.getBoolean("offlineAlertSent") == true) || isStaleHb,
                        todayScrollCount = count,
                        dailyLimit = limit,
                        lastScrollTime = lastScroll,
                        lastAlertTitle = alertTitle,
                        lastAlertBody = alertBody,
                        lastAlertTime = alertTime,
                        appLimits = appLimitsRaw,
                        downtimes = snap.getString("downtimes"),
                        isReelsAllowed = ScrollDataManager.parseGuardianHolidayPass(appLimitsRaw)
                    )
                    mainHandler.post {
                        if (!cancelled.get()) onUpdate(latestStatuses.values.toList())
                    }
                }
                activeRegs.add(reg)
                if (cancelled.get()) {
                    reg.remove()
                }
            }
        }
        return listOf(
            ListenerRegistration {
                if (cancelled.compareAndSet(false, true)) {
                    activeRegs.forEach { it.remove() }
                    activeRegs.clear()
                }
            }
        )
    }

    /** Removes a link from either side. */
    fun unlink(context: Context, code: String, callback: (Boolean) -> Unit) {
        val dataManager = ScrollDataManager.getInstance(context.applicationContext)
        executor.execute {
            val ok = try {
                ensureSignedIn()
                val link = db.collection(COLLECTION_LINKS).document(code)
                // Already gone when the guardian unlinked or deleted their account: only this phone is left to clean up.
                if (await(link.get(Source.SERVER)).exists()) {
                    // The child side tells the guardian first; if that can't be delivered, the link stays.
                    if (dataManager.guardianLinkCode == code) {
                        check(GuardianAlertManager.dispatchBlocking(context, GuardianAlertManager.EVENT_CHILD_UNLINKED, "")) { "Guardian not reached" }
                    }
                    await(link.delete())
                }
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unlink $code: ${e.message}", e)
                false
            }
            if (ok) {
                dataManager.guardianModeLinkCodes = dataManager.guardianModeLinkCodes - code
                if (dataManager.guardianModeLinkCodes.isEmpty() || dataManager.loadCachedPairedChild()?.code == code) {
                    dataManager.clearCachedPairedChild()
                }
                if (dataManager.guardianLinkCode == code) {
                    dataManager.guardianLinkCode = ""
                    dataManager.isChildModeEnabled = false
                }
            }
            mainHandler.post { callback(ok) }
        }
    }

    /** Deletes every link this phone guards, for account deletion. False if any could not be reached. */
    fun deleteGuardianLinks(context: Context, callback: (Boolean) -> Unit) {
        val dataManager = ScrollDataManager.getInstance(context.applicationContext)
        executor.execute {
            val ok = try {
                for (code in dataManager.guardianModeLinkCodes) {
                    try {
                        await(db.collection(COLLECTION_LINKS).document(code).delete())
                    } catch (e: java.util.concurrent.ExecutionException) {
                        // The rules also answer "denied" for a link that is already gone.
                        val cause = e.cause as? FirebaseFirestoreException
                        if (cause?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
                    }
                    dataManager.guardianModeLinkCodes = dataManager.guardianModeLinkCodes - code
                }
                dataManager.clearCachedPairedChild()
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete guardian links: ${e.message}", e)
                false
            }
            mainHandler.post { callback(ok) }
        }
    }

    /** Pushes a refreshed FCM token to every link this guardian phone owns. */
    fun updateGuardianToken(context: Context, token: String) {
        val codes = ScrollDataManager.getInstance(context.applicationContext).guardianModeLinkCodes
        if (codes.isEmpty()) return
        executor.execute {
            try {
                ensureSignedIn()
                for (code in codes) {
                    await(db.collection(COLLECTION_LINKS).document(code).update("guardianToken", token))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update guardian token: ${e.message}", e)
            }
        }
    }

    // ==========================================
    // CHILD PHONE
    // ==========================================

    /** Claims a guardian's pairing code from the child phone. */
    fun claimLink(context: Context, rawCode: String, deviceName: String, callback: (Boolean, String) -> Unit) {
        val appContext = context.applicationContext
        val code = normalizeCode(rawCode)
        if (code.length != CODE_LENGTH) {
            callback(false, "Pairing codes are $CODE_LENGTH letters/numbers")
            return
        }
        executor.execute {
            val result = try {
                val uid = ensureSignedIn()
                val ref = db.collection(COLLECTION_LINKS).document(code)
                val snap = await(ref.get())
                val expires = snap.getTimestamp("pairingExpiresAt")?.toDate()
                when {
                    !snap.exists() -> false to "Code not found. Check it on the guardian phone."
                    snap.getString("childUid") == uid -> {
                        val dm = ScrollDataManager.getInstance(appContext)
                        dm.guardianLinkCode = code
                        dm.isChildModeEnabled = true
                        GuardianHeartbeatWorker.scheduleHeartbeat(appContext)
                        syncChildScrollTelemetry(appContext, dm.dailyScrollCount, dm.maxDailyScrolls)
                        true to "Already linked"
                    }
                    snap.getString("childUid") != null -> false to "This code is already used by another phone."
                    expires != null && expires.before(Date()) -> false to "Code expired. Create a new one on the guardian phone."
                    else -> {
                        val dm = ScrollDataManager.getInstance(appContext)
                        dm.guardianLinkCode = code
                        dm.isChildModeEnabled = true
                        GuardianHeartbeatWorker.scheduleHeartbeat(appContext)

                        await(ref.update(mapOf(
                            "childUid" to uid,
                            "childDeviceName" to deviceName,
                            "pairedAt" to FieldValue.serverTimestamp(),
                            "lastHeartbeat" to FieldValue.serverTimestamp(),
                            "todayScrollCount" to dm.dailyScrollCount,
                            "dailyLimit" to dm.maxDailyScrolls,
                            "lastScrollTime" to FieldValue.serverTimestamp()
                        )))

                        try {
                            sendAlertBlocking(
                                code, "PAIRED", "🛡️ Phone linked",
                                "$deviceName is now protected. You will receive alerts here if Clawse is tampered with or reaches daily limit.",
                                deviceName
                            )
                        } catch (e: Exception) {
                            Log.w(TAG, "Linked, but the confirmation push failed: ${e.message}")
                        }
                        true to "Linked to the guardian's phone"
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to claim link $code: ${e.message}", e)
                false to friendlyError(e)
            }
            mainHandler.post { callback(result.first, result.second) }
        }
    }

    /** Reports live child scrolling stats to the Firestore link document. */
    fun syncChildScrollTelemetry(context: Context, todayScrollCount: Int, dailyLimit: Int) {
        val appContext = context.applicationContext
        val dataManager = ScrollDataManager.getInstance(appContext)
        val code = dataManager.guardianLinkCode
        if (code.isEmpty()) return

        executor.execute {
            try {
                ensureSignedIn()
                // childDailyLimit, never dailyLimit: dailyLimit is the guardian's setting, and the child's
                // telemetry used to overwrite it (and race the guardian's own changes).
                await(db.collection(COLLECTION_LINKS).document(code).update(mapOf(
                    "todayScrollCount" to todayScrollCount,
                    "childDailyLimit" to dailyLimit,
                    "lastScrollTime" to FieldValue.serverTimestamp(),
                    "lastHeartbeat" to FieldValue.serverTimestamp(),
                    "childDeviceName" to dataManager.childDeviceName
                )))
            } catch (e: Exception) {
                Log.w(TAG, "Failed to sync scroll telemetry: ${e.message}")
            }
        }
    }

    /** Toggles Holiday Pass (reels allowed / shield active) inside `appLimits` JSON on the link doc. */
    fun setChildReelsAllowed(
        context: Context,
        code: String,
        existingAppLimits: String?,
        allowed: Boolean,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val dm = ScrollDataManager.getInstance(context.applicationContext)
        val updatedJson = ScrollDataManager.mergeGuardianMeta(
            baseRulesJson = existingAppLimits ?: "{}",
            existingRemoteJson = existingAppLimits,
            holidayPass = allowed,
            pinHash = dm.guardianPinHash.ifEmpty { null },
            pinSalt = dm.guardianPinSalt.ifEmpty { null }
        )
        pushChildAppLimits(code, appLimitsJson = updatedJson, onSuccess = onSuccess, onError = onError)
    }

    /** Pushes the guardian's salted PIN hash inside `appLimits` JSON so the linked child shares the lock. */
    fun syncGuardianPinToChild(
        context: Context,
        code: String,
        existingAppLimits: String?,
        pinHash: String,
        pinSalt: String,
        onDone: ((Boolean) -> Unit)? = null
    ) {
        if (pinHash.isBlank() || pinSalt.isBlank()) {
            onDone?.invoke(false)
            return
        }
        val dm = ScrollDataManager.getInstance(context.applicationContext)
        val mergedJson = ScrollDataManager.mergeGuardianMeta(
            baseRulesJson = existingAppLimits ?: "{}",
            existingRemoteJson = existingAppLimits,
            pinHash = pinHash,
            pinSalt = pinSalt
        )
        pushChildAppLimits(
            code = code,
            appLimitsJson = mergedJson,
            onSuccess = { onDone?.invoke(true) },
            onError = { onDone?.invoke(false) }
        )
    }

    /** Guardian pushes updated app limits & schedules to the child phone's Firestore doc. */
    fun pushChildAppLimits(
        code: String,
        appLimitsJson: String? = null,
        dailyLimit: Int? = null,
        downtimesJson: String? = null,
        resetToday: Boolean = false,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        executor.execute {
            try {
                ensureSignedIn()
                val updates = mutableMapOf<String, Any>(
                    "lastLimitsUpdate" to FieldValue.serverTimestamp()
                )
                // Only the fields the guardian actually changed, so a downtime push never wipes appLimits.
                if (appLimitsJson != null) updates["appLimits"] = appLimitsJson
                if (downtimesJson != null) updates["downtimes"] = downtimesJson
                // The guardian can't write the child's count, so it asks; the child zeroes itself (listenToChildLink).
                if (resetToday) updates["resetRequestedAt"] = FieldValue.serverTimestamp()
                if (dailyLimit != null && dailyLimit > 0) {
                    updates["dailyLimit"] = dailyLimit
                }
                await(db.collection(COLLECTION_LINKS).document(code).update(updates))
                mainHandler.post { onSuccess() }
            } catch (e: Exception) {
                Log.e(TAG, "Failed pushing child app limits: ${e.message}")
                mainHandler.post { onError(friendlyError(e)) }
            }
        }
    }

    /** Child listens to updates pushed by Guardian. Returns registration to remove when unlinking. */
    fun listenToChildLink(context: Context): ListenerRegistration? {
        val appContext = context.applicationContext
        val dataManager = ScrollDataManager.getInstance(appContext)
        val code = dataManager.guardianLinkCode
        if (code.isEmpty()) return null

        val cancelled = AtomicBoolean(false)
        val activeReg = AtomicReference<ListenerRegistration?>(null)

        executor.execute {
            try {
                // Authenticate before attaching Firestore snapshot listener per rules.
                ensureSignedIn()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to authenticate before starting child listener: ${e.message}", e)
                return@execute
            }
            if (cancelled.get()) return@execute

            val reg = db.collection(COLLECTION_LINKS).document(code).addSnapshotListener { snap, err ->
                if (cancelled.get() || err != null || snap == null || !snap.exists()) return@addSnapshotListener
                val remoteAppLimits = snap.getString("appLimits")
                if (!remoteAppLimits.isNullOrEmpty()) {
                    val syncedPin = ScrollDataManager.parseGuardianPinSync(remoteAppLimits)
                    if (syncedPin != null &&
                        (syncedPin.first != dataManager.guardianPinHash || syncedPin.second != dataManager.guardianPinSalt)
                    ) {
                        dataManager.importGuardianPinHash(syncedPin.first, syncedPin.second)
                        mainHandler.post {
                            Toast.makeText(appContext, "Guardian PIN synced from guardian phone", Toast.LENGTH_SHORT).show()
                        }
                    }

                    val remoteHoliday = ScrollDataManager.parseGuardianHolidayPass(remoteAppLimits)
                    if (remoteHoliday != dataManager.isGuardianHolidayPassActive) {
                        dataManager.isGuardianHolidayPassActive = remoteHoliday
                        mainHandler.post {
                            Toast.makeText(
                                appContext,
                                if (remoteHoliday) "Guardian allowed reels (Holiday pass)" else "Guardian turned reel shield back on",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    if (ScrollDataManager.hasAppRules(remoteAppLimits)) {
                        val currentLocal = dataManager.exportAppRulesJson()
                        // Compared after normalising: limits pushed by an older guardian app list fewer apps, and a raw
                        // string compare re-imported (and toasted) on every telemetry write.
                        if (dataManager.serializeAppRules(dataManager.parseAppRules(remoteAppLimits)) != currentLocal) {
                            dataManager.importAppRulesJson(remoteAppLimits)
                            mainHandler.post {
                                Toast.makeText(appContext, "Guardian updated your monitored apps", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                val remoteDailyLimit = snap.getLong("dailyLimit")?.toInt()
                if (remoteDailyLimit != null && remoteDailyLimit > 0 && remoteDailyLimit != dataManager.maxDailyScrolls) {
                    dataManager.maxDailyScrolls = remoteDailyLimit
                    // Report straight back so the guardian's card shows the new cap without waiting for the next reel.
                    syncChildScrollTelemetry(appContext, dataManager.dailyScrollCount, dataManager.effectiveDailyLimit)
                    mainHandler.post {
                        Toast.makeText(appContext, "Guardian set your daily limit to $remoteDailyLimit reels", Toast.LENGTH_SHORT).show()
                    }
                }
                val resetAt = snap.getTimestamp("resetRequestedAt")?.toDate()?.time
                if (resetAt != null && resetAt > dataManager.lastGuardianResetAt) {
                    dataManager.lastGuardianResetAt = resetAt
                    // A request from yesterday (phone offline overnight) must not wipe today's count.
                    if (android.text.format.DateUtils.isToday(resetAt)) {
                        dataManager.resetToday()
                        syncChildScrollTelemetry(appContext, 0, dataManager.effectiveDailyLimit)
                        mainHandler.post {
                            Toast.makeText(appContext, "Guardian reset today's reels", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                val remoteDowntimes = snap.getString("downtimes")
                if (remoteDowntimes != null) {
                    val normalisedRemote = dataManager.serializeDowntimes(dataManager.parseDowntimes(remoteDowntimes))
                    if (normalisedRemote != dataManager.exportDowntimesJson()) {
                        dataManager.importDowntimesJson(remoteDowntimes)
                        mainHandler.post {
                            Toast.makeText(appContext, "Guardian updated your downtime", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            activeReg.set(reg)
            if (cancelled.get()) {
                reg.remove()
            }
        }
        return ListenerRegistration {
            if (cancelled.compareAndSet(false, true)) {
                activeReg.getAndSet(null)?.remove()
            }
        }
    }

    /** Blocking: asks the relay to push an alert to the guardian. Call from a background thread. */
    fun sendAlertBlocking(code: String, eventType: String, title: String, body: String, deviceName: String): Boolean {
        ensureSignedIn()
        val idToken = await(auth.currentUser!!.getIdToken(false)).token
            ?: throw IllegalStateException("No Firebase ID token")
        val payload = JSONObject().apply {
            put("code", code)
            put("type", eventType)
            put("title", title.take(120))
            put("body", body.take(500))
            put("deviceName", deviceName.take(60))
        }
        val conn = (URL("${BuildConfig.GUARDIAN_RELAY_URL}/alert").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $idToken")
            setRequestProperty("User-Agent", "Clawse-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            OutputStreamWriter(conn.outputStream, "UTF-8").use { it.write(payload.toString()) }
            val status = conn.responseCode
            if (status !in 200..299) Log.w(TAG, "Guardian relay returned HTTP $status for $eventType")
            return status in 200..299
        } finally {
            conn.disconnect()
        }
    }

    /** Blocking: records a check-in so the server knows this phone is alive. */
    fun sendHeartbeatBlocking(code: String, deviceName: String): Boolean {
        ensureSignedIn()
        await(db.collection(COLLECTION_LINKS).document(code).update(mapOf(
            "lastHeartbeat" to FieldValue.serverTimestamp(),
            "childDeviceName" to deviceName.take(60)
        )))
        return true
    }

    // ==========================================
    // INTERNALS
    // ==========================================

    private fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        val result = await(auth.signInAnonymously())
        return result.user?.uid ?: throw IllegalStateException("Anonymous sign-in returned no user")
    }

    private fun friendlyError(e: Exception): String {
        val cause = (e as? java.util.concurrent.ExecutionException)?.cause ?: e
        return when {
            cause is FirebaseFirestoreException && cause.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "This code is already used or has expired."
            cause is java.util.concurrent.TimeoutException -> "No internet connection. Try again."
            else -> cause.message ?: "Could not reach Firebase"
        }
    }

    private fun generateCode(): String =
        (1..CODE_LENGTH).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")

    private fun <T> await(task: Task<T>): T = Tasks.await(task, NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
}
