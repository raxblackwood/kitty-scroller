package com.antiscroller.kitty.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager
import com.google.android.material.progressindicator.CircularProgressIndicator

/**
 * 60-Second Cooling-Off Period (Cognitive Friction Engine).
 * When a user without a Guardian PIN attempts to modify Clawse settings, force stop,
 * or clear data during an impulsive dopamine craving, this activity provides a calm
 * 60-second breathing pause to let the impulse subside.
 *
 * Strict Requirement: If the user leaves, minimizes, or closes the popup before the
 * full 60 seconds elapsed and being confirmed, the timer resets completely back to 60s.
 */
class BreathingFrictionActivity : AppCompatActivity() {

    companion object {
        /** Strict Mode lock: no countdown and no way through, just "locked until 5:50 AM". */
        const val EXTRA_STRICT_LOCK = "strict_lock"
    }

    private lateinit var dataManager: ScrollDataManager
    private var countdownTimer: CountDownTimer? = null
    private var isProceedUnlocked = false

    private lateinit var rootScrollView: View
    private lateinit var containerLayout: View
    private lateinit var cardFriction: View
    private lateinit var btnKeepFocus: TextView
    private lateinit var btnProceedDeactivate: TextView
    private lateinit var progressCountdown: CircularProgressIndicator
    private lateinit var tvCountdownSeconds: TextView
    private var isLightMode = false
    private val isStrictLock get() = intent.getBooleanExtra(EXTRA_STRICT_LOCK, false)

    /** Pin Clawse's day or night colours before AppCompat builds this activity's resources, so every view and dialog agrees. */
    override fun attachBaseContext(newBase: Context) {
        applyThemeNightMode(newBase)
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dataManager = ScrollDataManager.getInstance(this)
        isLightMode = dataManager.getUiTheme() != ScrollDataManager.UI_THEME_DARK

        val layoutRes = themedLayout(this, R.layout.activity_breathing_friction_light, R.layout.activity_breathing_friction)
        setContentView(layoutRes)

        val bgColor = ContextCompat.getColor(this, if (isLightMode) calmSkin(this, R.color.sticker_bg) else R.color.pixel_dark_bg)
        window.statusBarColor = bgColor
        window.navigationBarColor = bgColor
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = isLightMode && ScrollDataManager.getInstance(this).getUiTheme() != ScrollDataManager.UI_THEME_CALM_DARK
        insetsController.isAppearanceLightNavigationBars = isLightMode && ScrollDataManager.getInstance(this).getUiTheme() != ScrollDataManager.UI_THEME_CALM_DARK

        rootScrollView = findViewById(R.id.rootScrollView)
        containerLayout = findViewById(R.id.containerLayout)
        cardFriction = findViewById(R.id.cardFriction)
        btnKeepFocus = findViewById(R.id.btnKeepFocus)
        btnProceedDeactivate = findViewById(R.id.btnProceedDeactivate)
        progressCountdown = findViewById(R.id.progressCountdown)
        tvCountdownSeconds = findViewById(R.id.tvCountdownSeconds)

        ViewCompat.setOnApplyWindowInsetsListener(rootScrollView) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(
                left = insets.left,
                top = insets.top,
                right = insets.right,
                bottom = insets.bottom
            )
            windowInsets
        }

        setupListeners()
        applyMode()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                returnToHome()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        if (!isStrictLock && !isProceedUnlocked && countdownTimer == null) {
            startCoolingOffTimer()
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!isProceedUnlocked) applyMode()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isProceedUnlocked) {
            countdownTimer?.cancel()
            countdownTimer = null
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        if (!isProceedUnlocked) {
            countdownTimer?.cancel()
            countdownTimer = null
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isProceedUnlocked) {
            countdownTimer?.cancel()
            countdownTimer = null
            finish()
        }
    }

    private fun setupListeners() {
        rootScrollView.setOnClickListener {
            returnToHome()
        }
        containerLayout.setOnClickListener {
            returnToHome()
        }
        cardFriction.setOnClickListener {
            // Consume tap inside card so it does not dismiss
        }

        btnKeepFocus.setOnClickListener {
            returnToHome()
        }

        btnProceedDeactivate.setOnClickListener {
            if (!isProceedUnlocked) return@setOnClickListener
            isProceedUnlocked = true
            dataManager.unlockMaintenance(minutes = 5)
            Toast.makeText(this, "Settings unlocked for 5 minutes.", Toast.LENGTH_SHORT).show()
            if (!dataManager.isInitialSetupDone) {
                val setupIntent = Intent(this, com.antiscroller.kitty.MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(setupIntent)
            }
            finish()
        }
    }

    private fun applyMode() {
        if (!isStrictLock) {
            startCoolingOffTimer()
            return
        }
        countdownTimer?.cancel()
        countdownTimer = null
        fun t(light: String) = if (isLightMode) light else light.uppercase()
        findViewById<TextView>(R.id.tvFrictionEmoji).text = "🔒"
        findViewById<TextView>(R.id.tvFrictionTitle).text = t("Locked until 5:50 AM")
        findViewById<TextView>(R.id.tvFrictionSubtitle).text = t("Strict Mode is on")
        findViewById<TextView>(R.id.tvFrictionBody).text =
            "You turned on Strict Mode, so Clawse can only be removed between 5:50 and 6:00 AM. Come back then if you still want to."
        findViewById<View>(R.id.layoutCountdown).visibility = View.GONE
        btnProceedDeactivate.visibility = View.GONE
        // The hidden countdown was what spaced the button from the tip card.
        (btnKeepFocus.layoutParams as android.view.ViewGroup.MarginLayoutParams).topMargin =
            (16 * resources.displayMetrics.density).toInt()
        btnKeepFocus.text = t("Got it (Return Home)")
    }

    private fun startCoolingOffTimer() {
        val totalMillis = 60_000L
        val intervalMillis = 1_000L

        countdownTimer?.cancel()
        countdownTimer = null

        // Unconditionally reset UI to full 60s state
        tvCountdownSeconds.text = "60"
        progressCountdown.progress = 60
        btnProceedDeactivate.isEnabled = false
        btnProceedDeactivate.alpha = 0.5f
        btnProceedDeactivate.text = if (isLightMode) "Wait 60s to Modify Settings" else "WAIT 60S TO MODIFY"

        if (isLightMode) {
            btnProceedDeactivate.setBackgroundResource(calmSkin(this, R.drawable.bg_sticker_card_paper))
            btnProceedDeactivate.setTextColor(getColor(calmSkin(this, R.color.sticker_ink_muted)))
        } else {
            btnProceedDeactivate.setBackgroundResource(R.drawable.bg_pixel_dark_btn_secondary)
            btnProceedDeactivate.setTextColor(getColor(R.color.pixel_dark_ink_muted))
        }

        countdownTimer = object : CountDownTimer(totalMillis, intervalMillis) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsRemaining = (millisUntilFinished / 1000L).toInt()
                tvCountdownSeconds.text = secondsRemaining.toString()
                progressCountdown.progress = secondsRemaining
                btnProceedDeactivate.text = if (isLightMode) "Wait ${secondsRemaining}s to Modify Settings" else "WAIT ${secondsRemaining}S TO MODIFY"
            }

            override fun onFinish() {
                tvCountdownSeconds.text = "0"
                progressCountdown.progress = 0
                isProceedUnlocked = true
                btnProceedDeactivate.isEnabled = true
                btnProceedDeactivate.alpha = 1.0f
                btnProceedDeactivate.text = if (isLightMode) "Proceed to Settings (5m Access)" else "PROCEED TO SETTINGS (5M)"

                if (isLightMode) {
                    btnProceedDeactivate.setBackgroundResource(calmSkin(this@BreathingFrictionActivity, R.drawable.bg_sticker_card_mint))
                    btnProceedDeactivate.setTextColor(getColor(calmSkin(this@BreathingFrictionActivity, R.color.sticker_ink)))
                } else {
                    btnProceedDeactivate.setBackgroundResource(R.drawable.bg_pixel_dark_btn_action)
                    btnProceedDeactivate.setTextColor(getColor(R.color.pixel_dark_bg))
                }
            }
        }.start()
    }

    private fun returnToHome() {
        isProceedUnlocked = false
        countdownTimer?.cancel()
        countdownTimer = null
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        countdownTimer?.cancel()
        countdownTimer = null
    }
}
