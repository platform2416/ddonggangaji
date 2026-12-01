package com.ddonggangaji.voicecall.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * 손가락을 떼는 순간 녹음을 마치고 결과를 돌려주는 한국어 음성 인식기.
 *
 * 사용법
 *   start()  : 버튼을 누를 때
 *   stop()   : 버튼에서 손을 뗄 때  -> 결과가 오면 onSpeechFinal
 */
class SpeechRecognizerManager(
    private val context: Context,
    private val listener: Listener
) {

    interface Listener {
        /** 인식이 시작되었을 때 */
        fun onSpeechStarted()

        /** 말하는 중간 결과 (화면에 보여 주기용) */
        fun onSpeechPartial(text: String)

        /** 최종 결과 */
        fun onSpeechFinal(text: String)

        /** 오류 (SpeechRecognizer.ERROR_* 코드) */
        fun onSpeechError(errorCode: Int)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var finished = false
    private var lastPartial: String = ""
    private var generation = 0

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(): Boolean {
        if (!isAvailable) return false
        if (listening) return true
        val engine = ensureRecognizer() ?: return false

        generation++
        finished = false
        lastPartial = ""
        mainHandler.removeCallbacks(timeoutRunnable)

        return try {
            engine.startListening(buildIntent())
            listening = true
            listener.onSpeechStarted()
            true
        } catch (e: Exception) {
            listening = false
            false
        }
    }

    fun stop() {
        if (!listening) return
        val engine = recognizer ?: return
        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, STOP_TIMEOUT_MS)
        try {
            // 손을 떼면 더 듣지 않고 지금까지 들은 말로 결과를 받습니다.
            engine.stopListening()
        } catch (e: Exception) {
            finishWith(lastPartial)
        }
    }

    fun cancel() {
        listening = false
        finished = true
        mainHandler.removeCallbacks(timeoutRunnable)
        try {
            recognizer?.cancel()
        } catch (e: Exception) {
            // 무시
        }
    }

    fun destroy() {
        mainHandler.removeCallbacksAndMessages(null)
        listening = false
        finished = true
        try {
            recognizer?.destroy()
        } catch (e: Exception) {
            // 무시
        }
        recognizer = null
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return null
        return try {
            val created = SpeechRecognizer.createSpeechRecognizer(context)
            created.setRecognitionListener(recognitionListener)
            recognizer = created
            created
        } catch (e: Exception) {
            null
        }
    }

    private fun buildIntent(): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR")
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,
                1500L
            )
        }

    private val timeoutRunnable = Runnable {
        // 결과가 끝내 오지 않으면 지금까지 들은 말이라도 사용합니다.
        if (!finished) {
            val text = lastPartial
            if (text.isNotBlank()) {
                finishWith(text)
            } else {
                listenEnded()
                listener.onSpeechError(SpeechRecognizer.ERROR_NO_MATCH)
            }
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) = Unit

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = firstResult(partialResults)
            if (!text.isNullOrBlank()) {
                lastPartial = text
                listener.onSpeechPartial(text)
            }
        }

        override fun onResults(results: Bundle?) {
            val text = firstResult(results).orEmpty().trim()
            if (finished) return
            if (text.isEmpty()) {
                listenEnded()
                listener.onSpeechError(SpeechRecognizer.ERROR_NO_MATCH)
            } else {
                finishWith(text)
            }
        }

        override fun onError(error: Int) {
            if (finished) return
            listenEnded()
            listener.onSpeechError(error)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun firstResult(bundle: Bundle?): String? {
        val list = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        return list?.firstOrNull { it.isNotBlank() }
    }

    private fun finishWith(text: String) {
        if (finished) return
        finished = true
        listening = false
        mainHandler.removeCallbacks(timeoutRunnable)
        listener.onSpeechFinal(text.trim())
    }

    private fun listenEnded() {
        finished = true
        listening = false
        mainHandler.removeCallbacks(timeoutRunnable)
    }

    companion object {
        private const val STOP_TIMEOUT_MS = 3200L
    }
}
