package com.ddonggangaji.voicecall

import android.view.LayoutInflater
import android.view.View
import android.view.ContextThemeWrapper
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * 화면 XML 이 실제로 만들어지는지(인플레이트) 확인합니다.
 * 어르신용 앱이라 "큰 버튼이 화면 절반 이상을 차지하는지"도 함께 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class LayoutTest {

    private val context: android.content.Context
        get() = ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Ddonggangaji)

    private fun inflate(layoutId: Int): View {
        val view = LayoutInflater.from(context).inflate(layoutId, null, false)
        val metrics = context.resources.displayMetrics
        val width = (411 * metrics.density).toInt()
        val height = (891 * metrics.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, width, height)
        return view
    }

    @Test
    fun 메인화면이_만들어지고_큰버튼이_화면을_크게_차지한다() {
        val root = inflate(R.layout.activity_main)
        val height = root.measuredHeight

        val status = root.findViewById<TextView>(R.id.statusText)
        val heard = root.findViewById<TextView>(R.id.heardText)
        val button = root.findViewById<AppCompatButton>(R.id.pressButton)
        val choices = root.findViewById<LinearLayout>(R.id.choiceContainer)

        assertNotNull(status)
        assertNotNull(heard)
        assertNotNull(button)
        assertNotNull(choices)
        assertTrue("큰 버튼이 화면 절반 이상이어야 합니다", button.measuredHeight > height * 0.55f)
        assertEquals(View.GONE, choices.visibility)
        assertTrue(button.text.toString().contains("누르고"))
    }

    @Test
    fun 글씨가_아주_크다() {
        val root = inflate(R.layout.activity_main)
        val scaled = context.resources.displayMetrics.scaledDensity
        val status = root.findViewById<TextView>(R.id.statusText)
        val button = root.findViewById<AppCompatButton>(R.id.pressButton)
        assertTrue("안내 글씨는 22sp 이상", status.textSize / scaled >= 22f)
        assertTrue("버튼 글씨는 30sp 이상", button.textSize / scaled >= 30f)
    }

    @Test
    fun 설정화면도_만들어진다() {
        val root = inflate(R.layout.activity_settings)
        assertNotNull(root.findViewById<View>(R.id.keyInput))
        assertNotNull(root.findViewById<View>(R.id.keyStatusText))
        assertNotNull(root.findViewById<View>(R.id.testButton))
        assertNotNull(root.findViewById<View>(R.id.permissionStatusText))
    }
}
