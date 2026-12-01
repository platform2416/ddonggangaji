package com.ddonggangaji.voicecall.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 한국어 음성 안내(TTS)를 담당합니다.
 *
 * - 다 쓰고 나면 onDone 콜백을 불러 줍니다. (전화 걸기 직전 안내에 사용)
 * - TTS 가 준비되지 않았거나 소리가 안 나는 기기에서는 콜백을 바로 불러
 *   앱이 멈추지 않도록 합니다.
 */
class TtsSpeaker(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val callbacks = ConcurrentHashMap<String, () -> Unit>()
    private var counter = 0

    private var tts: TextToSpeech? = null

    /** TTS 엔진이 준비되었는지 */
    var isReady: Boolean = false
        private set

    /** 한국어 음성이 있는지 */
    var isKoreanAvailable: Boolean = false
        private set

    init {
        val engine = TextToSpeech(appContext) { status ->
            isReady = status == TextToSpeech.SUCCESS
            if (isReady) {
                val result = tts?.setLanguage(Locale.KOREAN)
                isKoreanAvailable = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(0.9f)
                tts?.setPitch(1.0f)
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                fire(utteranceId)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                fire(utteranceId)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                fire(utteranceId)
            }
        })
        tts = engine
    }

    /** 말하고, 다 읽으면 onDone 을 부릅니다. */
    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        val engine = tts
        if (engine == null || !isReady) {
            onDone?.invoke()
            return
        }
        val id = "utterance-${++counter}"
        if (onDone != null) {
            callbacks[id] = onDone
            // TTS 가 응답하지 않아도 앱이 멈추지 않게 안전장치를 둡니다.
            mainHandler.postDelayed({ fire(id) }, safetyDelay(text))
        }
        try {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        } catch (e: Exception) {
            fire(id)
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            // 무시
        }
        callbacks.clear()
    }

    fun shutdown() {
        callbacks.clear()
        mainHandler.removeCallbacksAndMessages(null)
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (e: Exception) {
            // 무시
        }
        tts = null
        isReady = false
    }

    private fun fire(id: String?) {
        if (id == null) return
        val callback = callbacks.remove(id) ?: return
        mainHandler.post { callback() }
    }

    private fun safetyDelay(text: String): Long {
        // 대략 글자당 120ms + 여유 1.5초
        return (text.length * 120L + 1500L).coerceIn(2500L, 8000L)
    }
}
