package com.ddonggangaji.voicecall

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.ddonggangaji.voicecall.contacts.ContactResolver
import com.ddonggangaji.voicecall.places.KakaoKeyStore
import com.ddonggangaji.voicecall.places.Place
import com.ddonggangaji.voicecall.places.PlaceFinder
import com.ddonggangaji.voicecall.places.PlaceSearchResult
import com.ddonggangaji.voicecall.speech.SpeechRecognizerManager
import com.ddonggangaji.voicecall.speech.TtsSpeaker
import com.ddonggangaji.voicecall.util.UtteranceParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 똥강아지 - 큰 버튼 하나로 말해서 전화를 거는 화면.
 *
 * 흐름:
 *   1. 큰 버튼을 누르고 있으면 말을 듣습니다.
 *   2. 손을 떼면 듣기를 마치고, 누구/어디로 걸지 알아냅니다.
 *   3. 연락처에서 찾으면 바로 전화, 없으면 근처 가게를 찾아 전화합니다.
 *   4. 모든 과정을 한국어 음성(TTS)과 아주 큰 글씨로 알려 줍니다.
 */
class MainActivity : AppCompatActivity(), SpeechRecognizerManager.Listener {

    private lateinit var statusText: TextView
    private lateinit var heardText: TextView
    private lateinit var pressButton: AppCompatButton
    private lateinit var choiceContainer: LinearLayout
    private lateinit var settingsButton: ImageButton

    private lateinit var tts: TtsSpeaker
    private lateinit var recognizer: SpeechRecognizerManager
    private lateinit var contacts: ContactResolver
    private lateinit var places: PlaceFinder
    private lateinit var keyStore: KakaoKeyStore

    private val mainHandler = Handler(Looper.getMainLooper())

    private var listening = false
    private var working = false
    private var pressStartedAt = 0L
    private var pressEndedAt = 0L
    private var pendingDial: (() -> Unit)? = null
    private var leavingApp = false
    private var permissionAsked = false
    private var micAskedOnce = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            onPermissionsResult()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        statusText = findViewById(R.id.statusText)
        heardText = findViewById(R.id.heardText)
        pressButton = findViewById(R.id.pressButton)
        choiceContainer = findViewById(R.id.choiceContainer)
        settingsButton = findViewById(R.id.settingsButton)

        applyWindowInsets()

        tts = TtsSpeaker(this)
        contacts = ContactResolver(this)
        places = PlaceFinder(this)
        keyStore = KakaoKeyStore(this)
        recognizer = SpeechRecognizerManager(this, this)

        setupBigButton()
        settingsButton.setOnClickListener { confirmOpenSettings() }

        showIdle()

        if (!recognizer.isAvailable) {
            showError(getString(R.string.error_no_recognizer))
        } else if (savedInstanceState == null) {
            mainHandler.postDelayed({ ensurePermissions() }, 500)
        }
    }

    override fun onResume() {
        super.onResume()
        if (leavingApp) {
            leavingApp = false
            mainHandler.postDelayed({
                if (!listening && !working) showIdle()
            }, 600)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        pendingDial = null
        recognizer.destroy()
        tts.shutdown()
    }

    // ---------------------------------------------------------------
    // 화면 준비
    // ---------------------------------------------------------------

    private fun applyWindowInsets() {
        val root = findViewById<View>(R.id.root)
        val basePadding = intArrayOf(
            root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom
        )
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(
                basePadding[0] + bars.left,
                basePadding[1] + bars.top,
                basePadding[2] + bars.right,
                basePadding[3] + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun setupBigButton() {
        pressButton.isClickable = true
        pressButton.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressStartedAt = SystemClock.elapsedRealtime()
                    beginListening()
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    pressEndedAt = SystemClock.elapsedRealtime()
                    endListening()
                    // 화면 낭독기에서도 "눌렀다"는 것을 알 수 있게 해 줍니다.
                    pressButton.performClick()
                    true
                }

                else -> false
            }
        }
        // 손으로 누르기 어려운 분(화면 낭독기 사용)은 두 번 두드리면
        // 4초 동안 듣고 알아서 전화를 겁니다.
        pressButton.setOnClickListener {
            if (SystemClock.elapsedRealtime() - pressEndedAt < CLICK_GUARD_MS) {
                return@setOnClickListener
            }
            if (working) {
                speak(getString(R.string.tts_wait))
                return@setOnClickListener
            }
            beginListening()
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, AUTO_LISTEN_MS)
        }
    }

    private val autoStopRunnable = Runnable {
        if (listening) endListening()
    }

    private fun confirmOpenSettings() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.settings_open_confirm_title))
            .setMessage(getString(R.string.settings_open_confirm_message))
            .setPositiveButton(getString(R.string.settings_open)) { _, _ ->
                startActivity(Intent(this, SettingsActivity::class.java))
            }
            .setNegativeButton(getString(R.string.settings_cancel)) { _, _ -> }
            .create()
        dialog.setOnShowListener { enlargeDialogText(dialog) }
        dialog.show()
    }

    // ---------------------------------------------------------------
    // 큰 버튼 (누르고 말하기)
    // ---------------------------------------------------------------

    private fun beginListening() {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            requestMicPermission()
            return
        }
        if (working) {
            speak(getString(R.string.tts_wait))
            return
        }
        tts.stop()
        pendingDial = null
        mainHandler.removeCallbacks(autoStopRunnable)
        hideChoiceList()

        val started = recognizer.start()
        if (!started) {
            showError(getString(R.string.error_no_recognizer))
            return
        }
        listening = true
        heardText.visibility = View.GONE
        statusText.text = getString(R.string.status_listening)
        pressButton.setBackgroundResource(R.drawable.bg_ptt_listening)
        pressButton.setText(R.string.ptt_listening)
    }

    private fun endListening() {
        if (!listening) return
        listening = false
        mainHandler.removeCallbacks(autoStopRunnable)
        statusText.text = getString(R.string.status_wait)
        pressButton.setBackgroundResource(R.drawable.bg_ptt_busy)
        pressButton.setText(R.string.ptt_busy)
        // 손을 떼는 순간 듣기를 끝내고 결과를 기다립니다.
        recognizer.stop()
    }

    // ---------------------------------------------------------------
    // 음성 인식 결과
    // ---------------------------------------------------------------

    override fun onSpeechStarted() = Unit

    override fun onSpeechPartial(text: String) {
        if (text.isBlank()) return
        heardText.text = getString(R.string.status_heard, text)
        heardText.visibility = View.VISIBLE
    }

    override fun onSpeechFinal(text: String) {
        listening = false
        val cleaned = text.trim()
        if (cleaned.isBlank()) {
            reprompt()
            return
        }
        heardText.text = getString(R.string.status_heard, cleaned)
        heardText.visibility = View.VISIBLE
        processUtterance(cleaned)
    }

    override fun onSpeechError(errorCode: Int) {
        listening = false
        when (errorCode) {
            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> reprompt()

            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                showError(getString(R.string.error_network))

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                showError(getString(R.string.error_permission))

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                showError(getString(R.string.error_busy))

            SpeechRecognizer.ERROR_AUDIO -> showError(getString(R.string.error_audio))

            else -> reprompt()
        }
    }

    // ---------------------------------------------------------------
    // 말한 내용 처리
    // ---------------------------------------------------------------

    private fun processUtterance(text: String) {
        working = true
        statusText.text = getString(R.string.status_searching_generic)
        pressButton.setBackgroundResource(R.drawable.bg_ptt_busy)
        pressButton.setText(R.string.ptt_busy)

        lifecycleScope.launch {
            try {
                route(text)
            } catch (e: Exception) {
                working = false
                showError(getString(R.string.error_generic))
            }
        }
    }

    private suspend fun route(text: String) {
        val nearby = UtteranceParser.hasNearbyWord(text)
        val category = UtteranceParser.isPlaceCategoryRequest(text)

        // "근처", "주변" 이나 업종 이야기가 나오면 바로 주변 검색
        if (nearby || category) {
            val keyword = UtteranceParser.extractPlaceKeyword(text).ifBlank { "식당" }
            findPlaceAndCall(keyword)
            return
        }

        val name = UtteranceParser.extractTargetName(text)
        if (name.isBlank()) {
            working = false
            reprompt()
            return
        }

        val matches = withContext(Dispatchers.IO) { contacts.find(name) }

        if (matches.isEmpty()) {
            // 연락처에 없으면 가게 이름일 수 있으니 주변 검색으로 넘어갑니다.
            val keyword = UtteranceParser.extractPlaceKeyword(text).ifBlank { name }
            findPlaceAndCall(keyword)
            return
        }

        val grouped = matches.groupBy { it.name }
        if (grouped.size == 1) {
            val entry = grouped.entries.first()
            val picked = contacts.pickBestNumber(entry.value) ?: entry.value.first()
            callContact(entry.key, picked.number)
        } else {
            val choices = grouped.entries.take(MAX_CHOICES).mapNotNull { entry ->
                val picked = contacts.pickBestNumber(entry.value) ?: return@mapNotNull null
                ContactChoice(entry.key, picked.number)
            }
            showContactChoices(choices)
        }
    }

    // ---------------------------------------------------------------
    // 연락처로 전화
    // ---------------------------------------------------------------

    private fun callContact(name: String, number: String) {
        working = false
        statusText.text = getString(R.string.status_calling, name)
        pressButton.visibility = View.GONE
        choiceContainer.visibility = View.GONE
        speakThenCall(getString(R.string.tts_calling, name), number)
    }

    private fun showContactChoices(choices: List<ContactChoice>) {
        if (choices.isEmpty()) {
            working = false
            reprompt()
            return
        }
        val spoken = buildString {
            append(getString(R.string.tts_choose_many))
            choices.forEachIndexed { index, choice ->
                append(". ")
                append(ordinalText(index))
                append(", ")
                append(choice.name)
            }
        }
        val entries = choices.map { choice ->
            val label = choice.name + "\n" + choice.number
            label to {
                speakThenCall(getString(R.string.tts_calling, choice.name), choice.number)
            }
        }
        showActions(getString(R.string.status_choose), entries, spoken)
    }

    private fun ordinalText(index: Int): String = when (index) {
        0 -> "첫 번째"
        1 -> "두 번째"
        2 -> "세 번째"
        else -> "${index + 1} 번째"
    }

    // ---------------------------------------------------------------
    // 주변 가게로 전화
    // ---------------------------------------------------------------

    private suspend fun findPlaceAndCall(keyword: String) {
        val apiKey = keyStore.effectiveKey()
        if (apiKey.isBlank()) {
            showMapGuide(
                keyword,
                spoken = getString(R.string.tts_no_api_key),
                displayed = getString(R.string.error_no_api_key)
            )
            return
        }

        working = true
        statusText.text = getString(R.string.status_searching, keyword)

        val result = places.search(keyword, apiKey)
        when (result) {
            is PlaceSearchResult.Success -> {
                val callable = result.places.filter { it.hasPhone }
                if (callable.isEmpty()) {
                    showMapGuide(
                        keyword,
                        spoken = getString(R.string.tts_no_place, keyword),
                        displayed = getString(R.string.error_no_place)
                    )
                    return
                }
                val nearest = callable.first()
                val message = nearest.distanceLabel?.let {
                    getString(R.string.tts_place_found, nearest.name, it)
                } ?: getString(R.string.tts_place_found_no_distance, nearest.name)
                callPlace(nearest, message)
            }

            is PlaceSearchResult.Failure -> showMapGuide(
                keyword,
                spoken = result.userMessage,
                displayed = result.userMessage
            )
        }
    }

    private fun callPlace(place: Place, message: String) {
        working = false
        statusText.text = message
        pressButton.visibility = View.GONE
        choiceContainer.visibility = View.GONE
        speakThenCall(message, place.phone)
    }

    private fun showMapGuide(keyword: String, spoken: String, displayed: String) {
        showActions(
            title = displayed,
            entries = listOf(getString(R.string.btn_map) to { openMap(keyword) }),
            spoken = spoken
        )
    }

    private fun openMap(keyword: String) {
        leavingApp = true
        val query = Uri.encode("$keyword 근처")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query")))
        } catch (e: Exception) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://map.kakao.com/?q=$query"))
                )
            } catch (e2: Exception) {
                leavingApp = false
                showError(getString(R.string.error_generic))
            }
        }
    }

    // ---------------------------------------------------------------
    // 전화 걸기
    // ---------------------------------------------------------------

    private fun speakThenCall(message: String, number: String) {
        tts.stop()
        pendingDial = { dialNumber(number) }
        // 안내를 읽어 준 뒤에 전화를 겁니다. (읽기가 끝나면 바로)
        tts.speak(message) {
            val action = pendingDial
            pendingDial = null
            action?.invoke()
        }
        // 음성 안내가 늦어도 4초 뒤에는 전화를 겁니다.
        mainHandler.postDelayed({
            val action = pendingDial
            pendingDial = null
            action?.invoke()
        }, DIAL_FALLBACK_MS)
    }

    private fun dialNumber(number: String) {
        if (isFinishing || isDestroyed) return
        tts.stop()
        val cleaned = number.trim()
        if (cleaned.isBlank()) {
            showError(getString(R.string.error_generic))
            return
        }
        val canCall = hasPermission(Manifest.permission.CALL_PHONE)
        val action = if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:" + Uri.encode(cleaned)))
        try {
            leavingApp = true
            startActivity(intent)
        } catch (e: Exception) {
            leavingApp = false
            showError(getString(R.string.error_generic))
        }
    }

    // ---------------------------------------------------------------
    // 화면 상태
    // ---------------------------------------------------------------

    private fun showIdle(message: String? = null) {
        working = false
        listening = false
        pendingDial = null
        pressButton.visibility = View.VISIBLE
        pressButton.setBackgroundResource(R.drawable.bg_ptt_idle)
        pressButton.setText(R.string.ptt_idle)
        choiceContainer.visibility = View.GONE
        choiceContainer.removeAllViews()
        statusText.text = message ?: getString(R.string.status_idle)
    }

    private fun showError(message: String) {
        working = false
        listening = false
        statusText.text = message
        pressButton.visibility = View.VISIBLE
        pressButton.setBackgroundResource(R.drawable.bg_ptt_idle)
        pressButton.setText(R.string.ptt_idle)
        choiceContainer.visibility = View.GONE
        choiceContainer.removeAllViews()
        speak(message.replace("\n", " "))
    }

    private fun reprompt() {
        working = false
        val tooShort = SystemClock.elapsedRealtime() - pressStartedAt < MIN_HOLD_MS
        showIdle(getString(R.string.status_retry))
        speak(
            if (tooShort) getString(R.string.tts_short_press) else getString(R.string.tts_retry)
        )
    }

    private fun hideChoiceList() {
        choiceContainer.visibility = View.GONE
        choiceContainer.removeAllViews()
        pressButton.visibility = View.VISIBLE
    }

    private fun showActions(
        title: String,
        entries: List<Pair<String, () -> Unit>>,
        spoken: String?
    ) {
        working = false
        pressButton.visibility = View.GONE
        choiceContainer.removeAllViews()
        choiceContainer.visibility = View.VISIBLE
        statusText.text = title

        for ((label, action) in entries) {
            choiceContainer.addView(
                createChoiceButton(label) {
                    tts.stop()
                    hideChoiceList()
                    action()
                }
            )
        }
        choiceContainer.addView(
            createCancelButton {
                tts.stop()
                showIdle()
                speak(getString(R.string.tts_cancelled))
            }
        )

        if (!spoken.isNullOrBlank()) speak(spoken)
    }

    private fun createChoiceButton(label: String, onClick: () -> Unit): AppCompatButton {
        val button = AppCompatButton(this)
        button.text = label
        button.textSize = 26f
        button.setTextColor(ContextCompat.getColor(this, R.color.choice_text))
        button.setBackgroundResource(R.drawable.bg_choice)
        button.isAllCaps = false
        button.gravity = Gravity.CENTER
        button.setTypeface(button.typeface, Typeface.BOLD)
        button.isClickable = true
        button.setPadding(dp(12), dp(12), dp(12), dp(12))
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        params.bottomMargin = dp(10)
        button.layoutParams = params
        button.setOnClickListener { onClick() }
        return button
    }

    private fun createCancelButton(onClick: () -> Unit): AppCompatButton {
        val button = AppCompatButton(this)
        button.text = getString(R.string.btn_cancel)
        button.textSize = 22f
        button.setTextColor(ContextCompat.getColor(this, R.color.white))
        button.setBackgroundResource(R.drawable.bg_ptt_busy)
        button.isAllCaps = false
        button.gravity = Gravity.CENTER
        val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72))
        button.layoutParams = params
        button.setOnClickListener { onClick() }
        return button
    }

    private fun speak(text: String) {
        tts.speak(text)
    }

    // ---------------------------------------------------------------
    // 권한
    // ---------------------------------------------------------------

    private fun ensurePermissions() {
        val missing = requiredPermissions().filter { !hasPermission(it) }
        if (missing.isEmpty()) return
        if (!permissionAsked) {
            permissionAsked = true
            showPermissionDialog(missing)
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun requiredPermissions(): List<String> = listOf(
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun showPermissionDialog(missing: List<String>) {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.permission_title))
            .setMessage(getString(R.string.permission_message))
            .setPositiveButton(getString(R.string.btn_allow)) { _, _ ->
                permissionLauncher.launch(missing.toTypedArray())
            }
            .setNegativeButton(getString(R.string.btn_later)) { _, _ -> }
            .setCancelable(false)
            .create()
        dialog.setOnShowListener { enlargeDialogText(dialog) }
        dialog.show()
    }

    private fun onPermissionsResult() {
        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            showIdle()
        } else {
            showPermissionDeniedDialog()
        }
    }

    private fun requestMicPermission() {
        statusText.text = getString(R.string.error_permission)
        speak(getString(R.string.tts_permission_needed))
        if (!micAskedOnce || shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            micAskedOnce = true
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        } else {
            showPermissionDeniedDialog()
        }
    }

    private fun showPermissionDeniedDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.permission_denied_title))
            .setMessage(getString(R.string.permission_denied_message))
            .setPositiveButton(getString(R.string.btn_open_settings)) { _, _ -> openAppSettings() }
            .setNegativeButton(getString(R.string.btn_later)) { _, _ -> }
            .create()
        dialog.setOnShowListener { enlargeDialogText(dialog) }
        dialog.show()
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                )
            )
        } catch (e: Exception) {
            // 무시
        }
    }

    private fun enlargeDialogText(dialog: AlertDialog) {
        dialog.findViewById<TextView>(android.R.id.message)?.apply {
            textSize = 20f
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        try {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.textSize = 20f
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.textSize = 20f
        } catch (e: Exception) {
            // 무시
        }
    }

    // ---------------------------------------------------------------
    // 도우미
    // ---------------------------------------------------------------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class ContactChoice(val name: String, val number: String)

    companion object {
        private const val MAX_CHOICES = 3
        private const val MIN_HOLD_MS = 500L
        private const val CLICK_GUARD_MS = 400L
        private const val AUTO_LISTEN_MS = 4000L
        private const val DIAL_FALLBACK_MS = 4000L
    }
}
