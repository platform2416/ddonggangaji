package com.ddonggangaji.voicecall.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 어르신이 실제로 하실 만한 말을 넣어 파서를 확인합니다.
 * (안드로이드 없이 PC에서 도는 순수 코틀린 테스트)
 */
class UtteranceParserTest {

    @Test
    fun 이름_뒤_조사를_떼어_낸다() {
        assertEquals("아들", UtteranceParser.extractTargetName("아들한테 전화해"))
        assertEquals("딸", UtteranceParser.extractTargetName("딸 전화 걸어줘"))
        assertEquals("엄마", UtteranceParser.extractTargetName("엄마한테 전화 걸어 주세요"))
        assertEquals("김철수", UtteranceParser.extractTargetName("김철수에게 전화 좀 해줘"))
    }

    @Test
    fun 이름만_말해도_찾는다() {
        assertEquals("김철수", UtteranceParser.extractTargetName("김철수"))
        assertEquals("김철수", UtteranceParser.extractTargetName("김철수."))
        assertEquals("아들", UtteranceParser.extractTargetName("우리 아들한테 전화해줘"))
    }

    @Test
    fun 존칭도_떼어_낸다() {
        assertEquals("김철수", UtteranceParser.extractTargetName("김철수님께 전화해"))
    }

    @Test
    fun 근처라는_말을_알아본다() {
        assertTrue(UtteranceParser.hasNearbyWord("근처 약국 찾아줘"))
        assertTrue(UtteranceParser.hasNearbyWord("주변 식당 전화해"))
        assertTrue(UtteranceParser.hasNearbyWord("가까운 병원"))
        assertFalse(UtteranceParser.hasNearbyWord("아들한테 전화해"))
    }

    @Test
    fun 업종을_말하면_주변_검색으로_간다() {
        assertTrue(UtteranceParser.isPlaceCategoryRequest("약국 전화해"))
        assertTrue(UtteranceParser.isPlaceCategoryRequest("식당 좀 연결해줘"))
        assertFalse(UtteranceParser.isPlaceCategoryRequest("김철수"))
    }

    @Test
    fun 가게_이름을_뽑아낸다() {
        assertEquals("김밥집", UtteranceParser.extractPlaceKeyword("근처 김밥집 전화해줘"))
        assertEquals("김밥천국", UtteranceParser.extractPlaceKeyword("가까운 김밥천국 연결해줘"))
        assertEquals("약국", UtteranceParser.extractPlaceKeyword("근처에 있는 약국"))
        assertEquals("김밥천국", UtteranceParser.extractPlaceKeyword("김밥천국"))
    }

    @Test
    fun 알아듣지_못한_말은_비어_있다() {
        assertTrue(UtteranceParser.extractTargetName("전화해").isBlank())
        assertTrue(UtteranceParser.extractTargetName("  ").isBlank())
    }
}
