package com.antiscroller.kitty.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager

/**
 * Manages real acoustic cat vocalizations triggered in stages
 * as the doomscroll curtain descends:
 * - Stage 1 (>= 50% / halfway down): 50% cat sound (R.raw.cat_purr_50)
 * - Stage 2 (>= 75% down): 75% cat sound (R.raw.cat_purr_75)
 * - Stage 3 (>= 98% / 100% full lock): Curtain end sound (R.raw.cat_purr_end)
 *
 * User can enable/disable this feature in settings via ScrollDataManager.isPurrSoundEnabled.
 */
class CatPurrSoundManager private constructor(context: Context) {

    companion object {
        private const val TAG = "CatPurrSoundManager"

        @Volatile
        private var instance: CatPurrSoundManager? = null

        fun getInstance(context: Context): CatPurrSoundManager {
            return instance ?: synchronized(this) {
                instance ?: CatPurrSoundManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val dataManager = ScrollDataManager.getInstance(appContext)

    private var soundPool: SoundPool? = null
    private var sound50Id: Int = 0
    private var sound75Id: Int = 0
    private var soundEndId: Int = 0
    private var sound50Loaded = false
    private var sound75Loaded = false
    private var soundEndLoaded = false

    private var activeStreamId: Int = 0
    private var lastPlayedStage: Int = 0 // 0 = none, 1 = 50%, 2 = 75%, 3 = end

    init {
        initSoundPool()
    }

    private fun initSoundPool() {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val pool = SoundPool.Builder()
                .setMaxStreams(3)
                .setAudioAttributes(audioAttributes)
                .build()

            pool.setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    if (sampleId == sound50Id) sound50Loaded = true
                    if (sampleId == sound75Id) sound75Loaded = true
                    if (sampleId == soundEndId) soundEndLoaded = true
                }
            }

            sound50Id = pool.load(appContext, R.raw.cat_purr_50, 1)
            sound75Id = pool.load(appContext, R.raw.cat_purr_75, 1)
            soundEndId = pool.load(appContext, R.raw.cat_purr_end, 1)
            soundPool = pool
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing SoundPool: ${e.message}")
        }
    }

    /**
     * Evaluates curtain drop percentage and plays stage sounds if enabled.
     */
    fun onDropPercentageChanged(dropPercentage: Float) {
        if (!dataManager.isPurrSoundEnabled) {
            return
        }

        // Reset stage if user scrolls backwards or curtain retracts below 40%
        if (dropPercentage < 0.40f) {
            lastPlayedStage = 0
            return
        }

        // Stage 3: Curtain fully dropped / closed (100% or full screen covered >= 98%)
        if (dropPercentage >= 0.98f) {
            if (lastPlayedStage < 3) {
                lastPlayedStage = 3
                playEndSound()
            }
        }
        // Stage 2: 75% down
        else if (dropPercentage >= 0.75f) {
            if (lastPlayedStage < 2) {
                lastPlayedStage = 2
                play75Sound()
            }
        }
        // Stage 1: Halfway down (50% to 74%)
        else if (dropPercentage >= 0.50f) {
            if (lastPlayedStage < 1) {
                lastPlayedStage = 1
                play50Sound()
            }
        }
    }

    fun play50Sound(volume: Float = 0.65f) {
        stopCurrentSound()
        try {
            val pool = soundPool ?: return
            if (sound50Loaded && sound50Id != 0) {
                activeStreamId = pool.play(sound50Id, volume, volume, 1, 0, 1.0f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed playing 50% sound: ${e.message}")
        }
    }

    fun play75Sound(volume: Float = 0.70f) {
        stopCurrentSound()
        try {
            val pool = soundPool ?: return
            if (sound75Loaded && sound75Id != 0) {
                activeStreamId = pool.play(sound75Id, volume, volume, 1, 0, 1.0f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed playing 75% sound: ${e.message}")
        }
    }

    fun playEndSound(volume: Float = 0.75f) {
        stopCurrentSound()
        try {
            val pool = soundPool ?: return
            if (soundEndLoaded && soundEndId != 0) {
                activeStreamId = pool.play(soundEndId, volume, volume, 1, 0, 1.0f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed playing end sound: ${e.message}")
        }
    }

    // Backward-compatibility aliases for callers/tests
    fun playNormalPurr(volume: Float = 0.65f) = play50Sound(volume)
    fun playAngryPurr(volume: Float = 0.70f) = play75Sound(volume)

    fun stopCurrentSound() {
        try {
            if (activeStreamId != 0) {
                soundPool?.stop(activeStreamId)
                activeStreamId = 0
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping sound: ${e.message}")
        }
    }

    fun resetStages() {
        lastPlayedStage = 0
        stopCurrentSound()
    }
}
