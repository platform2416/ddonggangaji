package com.ddonggangaji.voicecall.places

import android.content.Context
import com.ddonggangaji.voicecall.BuildConfig

/**
 * 카카오 REST API 키를 보관합니다.
 *
 * 1순위: 빌드할 때 넣은 키 (GitHub Secrets / local.properties)
 * 2순위: 설정 화면에서 이 핸드폰에 저장한 키
 *
 * 키는 카카오 서버로 보내는 헤더에만 쓰이고, 다른 곳에는 저장/전송하지 않습니다.
 */
class KakaoKeyStore(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun builtInKey(): String = BuildConfig.KAKAO_REST_API_KEY.trim()

    fun savedKey(): String = prefs.getString(KEY_SAVED, "").orEmpty().trim()

    fun saveKey(key: String) {
        prefs.edit().putString(KEY_SAVED, key.trim()).apply()
    }

    fun effectiveKey(): String {
        val builtIn = builtInKey()
        if (builtIn.isNotBlank()) return builtIn
        return savedKey()
    }

    fun describe(): Source = when {
        builtInKey().isNotBlank() -> Source.BUILT_IN
        savedKey().isNotBlank() -> Source.SAVED
        else -> Source.NONE
    }

    enum class Source { BUILT_IN, SAVED, NONE }

    companion object {
        private const val PREFS_NAME = "ddonggangaji_settings"
        private const val KEY_SAVED = "kakao_rest_api_key"
    }
}
