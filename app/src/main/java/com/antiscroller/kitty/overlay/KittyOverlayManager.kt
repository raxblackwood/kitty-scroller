package com.antiscroller.kitty.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.antiscroller.kitty.R
import com.antiscroller.kitty.audio.CatPurrSoundManager
import com.antiscroller.kitty.data.ScrollDataManager
import com.antiscroller.kitty.ui.KittyCurtainView
import com.antiscroller.kitty.ui.pearl.GPayEdgeTrayView
import com.antiscroller.kitty.widget.ClawseWidgetProvider

/**
 * Manages the floating WindowManager overlay that shows the kitty sliding down.
 * Ensures the overlay stays persistently on screen in Instagram / YouTube Shorts,
 * with touch passthrough until 100% doomscroll lock is reached.
 */
class KittyOverlayManager(private val context: Context) {

    companion object {
        private const val TAG = "KittyOverlayManager"

        @Volatile
        private var instance: KittyOverlayManager? = null

        fun getInstance(context: Context): KittyOverlayManager {
            return instance ?: synchronized(this) {
                instance ?: KittyOverlayManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val purrSoundManager = CatPurrSoundManager.getInstance(context)
    // The overlay lives on its own looper thread: the service's main thread is saturated by accessibility
    // events during a fling (each Instagram check blocks on cross-process node queries), which froze the
    // curtain's animation for 600-800ms at a time. All view work below runs on this thread.
    private val overlayHandler = Handler(HandlerThread("ClawseOverlay").apply { start() }.looper)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlayView: View? = null
    private var kittyCurtainView: KittyCurtainView? = null
    private var gpayTrayView: GPayEdgeTrayView? = null
    @Volatile
    private var isGPayTrayAttached = false
    @Volatile
    private var isOverlayAttached = false
    private var currentDropPercentage: Float = 0f
    private var lastAppliedTheme: String = ""

    fun canDrawOverlay(): Boolean {
        if (Settings.canDrawOverlays(context)) return true
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
            val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                appOps?.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps?.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            mode == android.app.AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Shows or updates the Kitty Curtain overlay with the user's selected kitty breed.
     */
    @Synchronized
    fun showOrUpdateOverlay(dropPercentage: Float) {
        if (!canDrawOverlay()) {
            Log.w(TAG, "Cannot draw overlay: permission not granted.")
            return
        }

        val clampedDrop = dropPercentage.coerceIn(0f, 1f)
        if (clampedDrop <= 0.0001f) {
            hideOverlay()
            return
        }

        val theme = ScrollDataManager.getInstance(context).kittyTheme
        currentDropPercentage = clampedDrop

        overlayHandler.post {
            val wasAttached = isOverlayAttached && overlayView != null
            if (!wasAttached) {
                attachOverlay()
            }
            if (theme != lastAppliedTheme) {
                lastAppliedTheme = theme
                kittyCurtainView?.applyTheme(theme)
            }
            // Freshly attached: position statically, never animate down from 0. Already attached: always spring,
            // because Instagram fires same-package window changes mid-fling and snapping there made the curtain jump.
            kittyCurtainView?.setDropPercentage(currentDropPercentage, animate = wasAttached)
            updateTouchFlags(isFullScreenCovered = currentDropPercentage >= 0.98f)
            purrSoundManager.onDropPercentageChanged(currentDropPercentage)
        }
    }

    /**
     * Hides and detaches the overlay when leaving target apps.
     */
    @Synchronized
    fun hideOverlay() {
        overlayHandler.post {
            if (isOverlayAttached && overlayView != null) {
                try {
                    windowManager.removeView(overlayView)
                } catch (e: Exception) {
                    Log.e(TAG, "Error removing overlay view: ${e.message}")
                }
                isOverlayAttached = false
                overlayView = null
                kittyCurtainView = null
                lastAppliedTheme = ""
                lastFullScreenCovered = null
                purrSoundManager.stopCurrentSound()
            }
        }
    }

    private fun attachOverlay() {
        try {
            val curtain = KittyCurtainView(context)
            val theme = ScrollDataManager.getInstance(context).kittyTheme
            curtain.applyTheme(theme)
            curtain.setDropPercentage(currentDropPercentage, animate = false)

            kittyCurtainView = curtain
            overlayView = curtain

            val layoutParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                // Touch passthrough so user can still interact until kitty covers the screen
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }

            windowManager.addView(curtain, layoutParams)
            isOverlayAttached = true
            Log.i(TAG, "Kitty Curtain overlay attached successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach overlay: ${e.message}")
        }
    }

    private var lastFullScreenCovered: Boolean? = null

    private fun updateTouchFlags(isFullScreenCovered: Boolean) {
        if (lastFullScreenCovered == isFullScreenCovered) return
        lastFullScreenCovered = isFullScreenCovered

        val view = overlayView ?: return
        try {
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return
            if (isFullScreenCovered) {
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL.inv()
            } else {
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            }
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.e(TAG, "Error updating overlay flags: ${e.message}")
        }
    }

    fun isAttached(): Boolean = isOverlayAttached

    private var reelsMaskView: ImageView? = null
    private var reelsMaskTheme: String? = null

    /** Shows the equipped cat's sleeping pixel loaf on the mask, kept crisp (no bitmap smoothing). */
    private fun ImageView.showEquippedCat(boxHeight: Int) {
        val pad = boxHeight / 6
        setPadding(pad, pad, pad, pad)
        val theme = ScrollDataManager.getInstance(context).kittyTheme
        if (theme == reelsMaskTheme) return
        reelsMaskTheme = theme
        val loaf = context.getDrawable(ClawseWidgetProvider.loafRes(theme))?.mutate()
        (loaf as? BitmapDrawable)?.isFilterBitmap = false
        setImageDrawable(loaf)
    }
    @Volatile
    private var isReelsMaskAttached = false
    private var lastReelsBounds: Rect? = null

    /**
     * Shows a touch-consuming mask overlay directly over the Instagram Reels tab button.
     * Prevents visual display and touch events on the Reels tab.
     */
    @Synchronized
    fun showReelsMask(bounds: Rect, targetColor: Int = 0xFF0C1014.toInt()) {
        if (!canDrawOverlay() || bounds.isEmpty) return
        overlayHandler.post {
            if (isReelsMaskAttached && reelsMaskView != null) {
                reelsMaskView?.setBackgroundColor(targetColor)
                reelsMaskView?.showEquippedCat(bounds.height())
                if (lastReelsBounds != bounds) {
                    lastReelsBounds = Rect(bounds)
                    try {
                        val params = reelsMaskView?.layoutParams as? WindowManager.LayoutParams
                        if (params != null) {
                            params.x = bounds.left
                            params.y = bounds.top
                            params.width = bounds.width()
                            params.height = bounds.height()
                            windowManager.updateViewLayout(reelsMaskView, params)
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error updating reels mask bounds: ${e.message}")
                    }
                }
                return@post
            }

            try {
                lastReelsBounds = Rect(bounds)
                reelsMaskTheme = null
                val mask = ImageView(context).apply {
                    isClickable = true
                    isFocusable = false
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    contentDescription = "Reels hidden by Clawse"
                    setBackgroundColor(targetColor)
                    showEquippedCat(bounds.height())
                }
                val layoutParams = WindowManager.LayoutParams(
                    bounds.width(),
                    bounds.height(),
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = bounds.left
                    y = bounds.top
                }
                windowManager.addView(mask, layoutParams)
                reelsMaskView = mask
                isReelsMaskAttached = true
                Log.i(TAG, "Reels mask overlay attached at $bounds with color $targetColor")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to attach reels mask overlay: ${e.message}")
            }
        }
    }

    /**
     * Hides and removes the reels mask overlay.
     */
    @Synchronized
    fun hideReelsMask() {
        overlayHandler.post {
            if (isReelsMaskAttached && reelsMaskView != null) {
                try {
                    windowManager.removeView(reelsMaskView)
                } catch (e: Exception) {
                    Log.e(TAG, "Error removing reels mask overlay: ${e.message}")
                }
                reelsMaskView = null
                isReelsMaskAttached = false
                lastReelsBounds = null
            }
        }
    }

    /**
     * Shows the right-edge concave black notch over Google Pay so the user can turn off
     * Clawse's Accessibility Service in one tap when UPI payments are blocked.
     */
    @Synchronized
    fun showGPayEdgeTray(onTurnOff: () -> Unit, onKeepOn: () -> Unit) {
        if (!canDrawOverlay()) return
        overlayHandler.post {
            if (isGPayTrayAttached && gpayTrayView != null) return@post
            try {
                val tray = GPayEdgeTrayView(context).apply {
                    this.onTurnOffClick = { mainHandler.post { onTurnOff() } }
                    this.onKeepOnClick = { mainHandler.post { onKeepOn() } }
                    translationX = 150f * resources.displayMetrics.density
                }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    x = 0
                    y = (-20f * context.resources.displayMetrics.density).toInt()
                }
                windowManager.addView(tray, params)
                gpayTrayView = tray
                isGPayTrayAttached = true
                tray.animate().translationX(0f).setDuration(240L).start()
                Log.i(TAG, "GPay edge tray attached.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to attach GPay edge tray: ${e.message}")
            }
        }
    }

    @Synchronized
    fun hideGPayEdgeTray() {
        overlayHandler.post {
            if (isGPayTrayAttached && gpayTrayView != null) {
                try {
                    windowManager.removeView(gpayTrayView)
                } catch (e: Exception) {
                    Log.e(TAG, "Error removing GPay edge tray: ${e.message}")
                }
                gpayTrayView = null
                isGPayTrayAttached = false
            }
        }
    }
}
