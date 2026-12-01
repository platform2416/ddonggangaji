package com.ddonggangaji.voicecall

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.ddonggangaji.voicecall.places.KakaoKeyStore
import com.ddonggangaji.voicecall.places.KakaoLocalClient
import com.ddonggangaji.voicecall.places.PlaceSearchResult
import com.ddonggangaji.voicecall.speech.TtsSpeaker
import kotlinx.coroutines.launch

/**
 * 작은 설정 화면.
 * 평소에는 쓸 일이 없고, 주변 가게 찾기(카카오 키) 상태 확인과 소리 확인만 합니다.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var keyStore: KakaoKeyStore
    private lateinit var client: KakaoLocalClient
    private lateinit var tts: TtsSpeaker

    private lateinit var keyStatusText: TextView
    private lateinit var keyInput: EditText
    private lateinit var testResultText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        keyStore = KakaoKeyStore(this)
        client = KakaoLocalClient(this)
        tts = TtsSpeaker(this)

        keyStatusText = findViewById(R.id.keyStatusText)
        keyInput = findViewById(R.id.keyInput)
        testResultText = findViewById(R.id.testResultText)
        val permissionStatusText = findViewById<TextView>(R.id.permissionStatusText)
        val versionText = findViewById<TextView>(R.id.versionText)

        keyInput.setText(keyStore.savedKey())
        renderKeyStatus()
        permissionStatusText.text = permissionStatus()
        versionText.text = getString(R.string.settings_version, BuildConfig.VERSION_NAME)

        findViewById<Button>(R.id.saveButton).setOnClickListener {
            keyStore.saveKey(keyInput.text.toString())
            renderKeyStatus()
            testResultText.text = ""
            tts.speak(getString(R.string.settings_save))
        }

        findViewById<Button>(R.id.testButton).setOnClickListener { testConnection() }

        findViewById<Button>(R.id.voiceTestButton).setOnClickListener {
            tts.speak(getString(R.string.settings_voice_test_text))
        }

        findViewById<Button>(R.id.closeButton).setOnClickListener { finish() }
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }

    private fun renderKeyStatus() {
        keyStatusText.text = when (keyStore.describe()) {
            KakaoKeyStore.Source.BUILT_IN -> getString(R.string.settings_kakao_key_built_in)
            KakaoKeyStore.Source.SAVED -> getString(R.string.settings_kakao_key_saved)
            KakaoKeyStore.Source.NONE -> getString(R.string.settings_kakao_key_empty)
        }
    }

    private fun testConnection() {
        val typed = keyInput.text.toString().trim()
        if (typed.isNotBlank()) keyStore.saveKey(typed)
        val key = keyStore.effectiveKey()
        if (key.isBlank()) {
            testResultText.text =
                getString(R.string.settings_test_fail, getString(R.string.settings_kakao_key_empty))
            return
        }
        testResultText.text = getString(R.string.settings_test_running)
        lifecycleScope.launch {
            when (val result = client.searchByKeyword("김밥", key)) {
                is PlaceSearchResult.Success -> {
                    val first = result.places.firstOrNull()?.name
                    testResultText.text = if (first != null) {
                        getString(R.string.settings_test_ok, first)
                    } else {
                        getString(R.string.settings_test_fail, getString(R.string.error_no_place))
                    }
                }

                is PlaceSearchResult.Failure -> {
                    testResultText.text = getString(
                        R.string.settings_test_fail,
                        result.userMessage.replace("\n", " ")
                    )
                }
            }
        }
    }

    private fun permissionStatus(): String {
        val items = listOf(
            Manifest.permission.RECORD_AUDIO to "마이크",
            Manifest.permission.READ_CONTACTS to "연락처",
            Manifest.permission.CALL_PHONE to "전화",
            Manifest.permission.ACCESS_FINE_LOCATION to "위치"
        )
        val text = StringBuilder(getString(R.string.settings_permission_title)).append("\n")
        for ((permission, label) in items) {
            val granted = ContextCompat.checkSelfPermission(this, permission) ==
                PackageManager.PERMISSION_GRANTED
            text.append(if (granted) "○ " else "× ")
                .append(label)
                .append(if (granted) " — 허락됨" else " — 허락 안 됨")
                .append("\n")
        }
        text.append("\n")
            .append(getString(R.string.settings_kakao_title))
            .append("\n")
            .append(getString(R.string.settings_kakao_body))
        return text.toString()
    }
}
