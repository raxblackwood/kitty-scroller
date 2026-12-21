package com.antiscroller.kitty

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying uninstall protection targeting contracts:
 * 1. Home-screen uninstall attempts for Clawse are intercepted and reported.
 * 2. Home-screen or Settings interactions for other apps (Brave, YouTube, Snapchat, etc.) are strictly ignored.
 * 3. Generic system uninstall prompts are only intercepted when Clawse was specifically targeted on the launcher.
 */
class UninstallProtectionTest {

    private val UNINSTALL_PROMPTS = listOf(
        "do you want to uninstall this app?",
        "do you want to uninstall",
        "uninstall this app?",
        "uninstall clawse?",
        "uninstall app?",
        "¿quieres desinstalar esta aplicación?",
        "¿deseas desinstalar",
        "voulez-vous désinstaller",
        "möchten sie diese app deinstallieren",
        "vuoi disinstallare questa app",
        "wil je deze app verwijderen",
        "czy chcesz odinstalować tę aplikację",
        "vill du avinstallera den här appen",
        "क्या आप इस ऐप को अनइंस्टॉल करना चाहते हैं",
        "manage device administrators"
    )

    private fun isTamperingUninstallTarget(
        screenTexts: List<String>,
        appLabel: String,
        myPkg: String,
        lastTargetedApp: String,
        lastTargetedTs: Long,
        now: Long
    ): Boolean {
        val hasUninstallPrompt = screenTexts.any { text ->
            UNINSTALL_PROMPTS.any { prompt -> text.contains(prompt) } ||
            text.contains("uninstall") || text.contains("desinstalar")
        }
        if (!hasUninstallPrompt) return false

        val hasExplicitClawse = screenTexts.any { text ->
            text.contains("clawse") || text.contains("clawback") ||
            text.contains(myPkg) || (appLabel.isNotEmpty() && text.contains(appLabel))
        }

        val namesOtherApp = screenTexts.any { text ->
            (text.contains("uninstall ") || text.contains("desinstalar ")) &&
            !text.contains("clawse") && !text.contains("clawback") &&
            (appLabel.isEmpty() || !text.contains(appLabel)) &&
            !text.contains("this app") && !text.contains("esta app") &&
            !text.contains("app?")
        }
        if (namesOtherApp) return false

        val isLauncherTargeted = lastTargetedApp == "clawse" && (now - lastTargetedTs) < 15000L
        return hasExplicitClawse || isLauncherTargeted
    }

    private fun isClawseSettingsTarget(
        headerTitle: String,
        screenTexts: List<String>,
        appLabel: String,
        myPkg: String
    ): Boolean {
        val hasAdminDeactivate = screenTexts.any {
            it.contains("deactivate this device admin") ||
            it.contains("deactivate and uninstall") ||
            it.contains("administrador de dispositivos")
        }
        if (hasAdminDeactivate) {
            return screenTexts.any {
                it.contains("clawse") || it.contains("clawback") ||
                it.contains(myPkg) || (appLabel.isNotEmpty() && it.contains(appLabel))
            }
        }

        if (headerTitle.isNotEmpty()) {
            return headerTitle.contains("clawse") ||
                   headerTitle.contains("clawback") ||
                   (appLabel.isNotEmpty() && headerTitle == appLabel)
        }

        val actionIdx = screenTexts.indexOfFirst {
            it == "uninstall" || it == "desinstalar" || it == "force stop" || it == "archive"
        }
        if (actionIdx > 0) {
            val candidateTitle = screenTexts[actionIdx - 1]
            val isClawseTitle = candidateTitle.contains("clawse") ||
                               candidateTitle.contains("clawback") ||
                               (appLabel.isNotEmpty() && candidateTitle == appLabel)
            if (isClawseTitle) return true
            if (candidateTitle.isNotEmpty() && candidateTitle != "app info") {
                return false
            }
        }

        val hasExplicitPkg = screenTexts.any { it.contains(myPkg) }
        val hasExplicitLabel = screenTexts.any {
            it == "clawse" || it == "clawback" || (appLabel.isNotEmpty() && it == appLabel)
        }
        return hasExplicitPkg || hasExplicitLabel
    }

    @Test
    fun testClawseUninstallFromHomeScreenIntercepted() {
        val now = 100000L
        val texts = listOf("do you want to uninstall this app?", "cancel", "ok")
        val intercepted = isTamperingUninstallTarget(
            screenTexts = texts,
            appLabel = "clawse",
            myPkg = "com.clawse.app",
            lastTargetedApp = "clawse",
            lastTargetedTs = now - 2000L,
            now = now
        )
        assertTrue("Generic uninstall dialog must be intercepted when Clawse was selected on launcher", intercepted)
    }

    @Test
    fun testOtherAppUninstallFromHomeScreenIgnored() {
        val now = 100000L
        val texts = listOf("do you want to uninstall this app?", "cancel", "ok")
        val intercepted = isTamperingUninstallTarget(
            screenTexts = texts,
            appLabel = "clawse",
            myPkg = "com.clawse.app",
            lastTargetedApp = "brave",
            lastTargetedTs = now - 2000L,
            now = now
        )
        assertFalse("Generic uninstall dialog must NOT be intercepted when another app was selected on launcher", intercepted)
    }

    @Test
    fun testExplicitOtherAppNamedInDialogIgnored() {
        val now = 100000L
        val texts = listOf("do you want to uninstall brave?", "cancel", "ok")
        val intercepted = isTamperingUninstallTarget(
            screenTexts = texts,
            appLabel = "clawse",
            myPkg = "com.clawse.app",
            lastTargetedApp = "clawse", // Even if state was stale
            lastTargetedTs = now - 2000L,
            now = now
        )
        assertFalse("Dialog explicitly naming another app must never be intercepted", intercepted)
    }

    @Test
    fun testExplicitClawseNamedInDialogIntercepted() {
        val now = 100000L
        val texts = listOf("do you want to uninstall clawse?", "cancel", "ok")
        val intercepted = isTamperingUninstallTarget(
            screenTexts = texts,
            appLabel = "clawse",
            myPkg = "com.clawse.app",
            lastTargetedApp = "",
            lastTargetedTs = 0L,
            now = now
        )
        assertTrue("Dialog explicitly naming Clawse must be intercepted even without prior launcher state", intercepted)
    }

    @Test
    fun testBraveSettingsScreenIgnored() {
        val screenTexts = listOf("brave", "archive", "uninstall", "force stop", "storage & cache")
        val isTarget = isClawseSettingsTarget(
            headerTitle = "brave",
            screenTexts = screenTexts,
            appLabel = "clawse",
            myPkg = "com.clawse.app"
        )
        assertFalse("Settings for Brave must NOT be targeted as Clawse", isTarget)
    }

    @Test
    fun testClawseSettingsScreenTargeted() {
        val screenTexts = listOf("clawse", "uninstall", "force stop", "storage & cache")
        val isTarget = isClawseSettingsTarget(
            headerTitle = "clawse",
            screenTexts = screenTexts,
            appLabel = "clawse",
            myPkg = "com.clawse.app"
        )
        assertTrue("Settings for Clawse must be accurately targeted", isTarget)
    }

    @Test
    fun testDeviceAdminDeactivationForClawseTargeted() {
        val screenTexts = listOf("deactivate this device admin?", "clawse protection", "deactivate", "cancel")
        val isTarget = isClawseSettingsTarget(
            headerTitle = "",
            screenTexts = screenTexts,
            appLabel = "clawse",
            myPkg = "com.clawse.app"
        )
        assertTrue("Device Admin deactivation for Clawse must be targeted", isTarget)
    }

    @Test
    fun testDeviceAdminDeactivationForOtherAdminIgnored() {
        val screenTexts = listOf("deactivate this device admin?", "find my device", "deactivate", "cancel")
        val isTarget = isClawseSettingsTarget(
            headerTitle = "",
            screenTexts = screenTexts,
            appLabel = "clawse",
            myPkg = "com.clawse.app"
        )
        assertFalse("Device Admin deactivation for another app must NOT be targeted", isTarget)
    }

    @Test
    fun strictModeWindowIsFiveFiftyToSixAm() {
        fun open(minute: Int) = com.antiscroller.kitty.data.ScrollDataManager.isUninstallWindowOpen(minute)
        assertFalse(open(5 * 60 + 49))  // 5:49 AM still locked
        assertTrue(open(5 * 60 + 50))   // 5:50 AM opens it
        assertTrue(open(5 * 60 + 59))   // 5:59 AM
        assertFalse(open(6 * 60))       // 6:00 AM closes it
        assertFalse(open(0))            // midnight no longer opens it
        assertFalse(open(17 * 60 + 50)) // 5:50 PM is not 5:50 AM
    }
}
