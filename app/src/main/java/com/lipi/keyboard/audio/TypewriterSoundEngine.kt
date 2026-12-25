package com.lipi.keyboard.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import com.lipi.keyboard.R
import kotlin.random.Random

enum class TypewriterSoundKind {
    LETTER,
    SPACE,
    BACKSPACE,
    SHIFT,
    ENTER
}

/**
 * Low-latency offline mechanical typewriter audio engine.
 *
 * Uses 7 real sampled mechanical typewriter WAV files bundled in res/raw
 * (from The-habib/Typewriter, MIT License), loaded into SoundPool and
 * dispatched on a high-priority audio HandlerThread on finger DOWN.
 *
 * Respects device ringer mode: stays silent when the phone is on silent or vibrate.
 */
class TypewriterSoundEngine(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(8)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val workerThread = HandlerThread(
        "LipiTypewriterAudio",
        Process.THREAD_PRIORITY_URGENT_AUDIO
    ).apply { start() }
    private val workerHandler = Handler(workerThread.looper)

    private val strikeIds = IntArray(4)
    private var backspaceId = 0
    private var spaceReturnId = 0
    private var modeId = 0

    @Volatile
    private var initialized = false

    @Volatile
    private var released = false

    /**
     * Loads the bundled mechanical WAV samples into SoundPool.
     * Safe to call multiple times or from Dispatchers.IO.
     */
    @Synchronized
    fun prepare() {
        if (initialized || released) return
        strikeIds[0] = soundPool.load(appContext, R.raw.key_strike_1, 1)
        strikeIds[1] = soundPool.load(appContext, R.raw.key_strike_2, 1)
        strikeIds[2] = soundPool.load(appContext, R.raw.key_strike_3, 1)
        strikeIds[3] = soundPool.load(appContext, R.raw.key_strike_4, 1)
        backspaceId = soundPool.load(appContext, R.raw.key_backspace, 1)
        spaceReturnId = soundPool.load(appContext, R.raw.key_space_return, 1)
        modeId = soundPool.load(appContext, R.raw.key_mode, 1)
        initialized = true
    }

    fun play(kind: TypewriterSoundKind, volume: Float) {
        if (released || !initialized || volume <= 0.001f) return
        // Stay silent when phone is on silent or vibrate
        val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        if (ringer != AudioManager.RINGER_MODE_NORMAL) return

        val vol = volume.coerceIn(0f, 1f)
        workerHandler.post {
            if (released || !initialized) return@post
            when (kind) {
                TypewriterSoundKind.SPACE,
                TypewriterSoundKind.ENTER -> {
                    val rate = if (kind == TypewriterSoundKind.SPACE) {
                        0.96f + Random.nextFloat() * 0.05f
                    } else {
                        1.0f
                    }
                    if (spaceReturnId != 0) {
                        soundPool.play(spaceReturnId, vol, vol, 2, 0, rate)
                    }
                }
                TypewriterSoundKind.BACKSPACE -> {
                    val rate = 0.97f + Random.nextFloat() * 0.06f
                    if (backspaceId != 0) {
                        soundPool.play(backspaceId, vol, vol, 1, 0, rate)
                    }
                }
                TypewriterSoundKind.SHIFT -> {
                    if (modeId != 0) {
                        soundPool.play(modeId, vol, vol, 1, 0, 1.0f)
                    }
                }
                TypewriterSoundKind.LETTER -> {
                    val id = strikeIds[Random.nextInt(strikeIds.size)]
                    val rate = 0.96f + Random.nextFloat() * 0.08f
                    if (id != 0) {
                        soundPool.play(id, vol, vol, 1, 0, rate)
                    }
                }
            }
        }
    }

    fun release() {
        released = true
        workerHandler.removeCallbacksAndMessages(null)
        runCatching { workerThread.quitSafely() }
        runCatching { soundPool.release() }
    }
}
