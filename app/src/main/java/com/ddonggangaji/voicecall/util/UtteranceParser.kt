package com.ddonggangaji.voicecall.util

/**
 * 어르신이 하신 말씀에서 "누구에게/어디에 전화할지"를 뽑아냅니다.
 *
 * 예)
 *  - "아들한테 전화해"      -> 대상: "아들"
 *  - "김철수"               -> 대상: "김철수"
 *  - "딸 전화 걸어줘"       -> 대상: "딸"
 *  - "근처 김밥집 전화해줘" -> 가게: "김밥집"
 */
object UtteranceParser {

    private val SPACES = Regex("\\s+")
    private val PUNCTUATION = Regex("[\\p{Punct}·…“”‘’]")

    /** 전화 걸기 동작을 뜻하는 말들 (긴 것부터 지웁니다) */
    private val VERB_PHRASES = listOf(
        "전화를 걸어 주세요", "전화 걸어 주세요", "전화를 걸어줘", "전화 걸어줘", "전화를 걸어",
        "전화 걸어", "전화해 주세요", "전화해줘", "전화해", "전화 좀 해줘", "전화좀해줘",
        "전화 연결해줘", "전화 연결", "연결해 주세요", "연결해줘", "연결해", "연결",
        "불러 주세요", "불러줘", "불러", "걸어 주세요", "걸어줘", "걸어",
        "해 주세요", "해줘", "주세요", "줘", "좀"
    )

    /** VERB_PHRASES 를 "띄어쓰기가 있어도 잡아내는" 정규식으로 바꿔 둡니다. */
    private val VERB_REGEXES: List<Regex> = VERB_PHRASES
        .sortedByDescending { it.length }
        .map { phrase ->
            val body = phrase.filterNot { it.isWhitespace() }
                .map { Regex.escape(it.toString()) }
                .joinToString("\\s*")
            Regex(body)
        }

    /** 이름 뒤에 붙는 조사 */
    private val PARTICLES = listOf(
        "한테는", "에게는", "한테", "에게", "께서", "께", "이랑", "랑", "하고",
        "으로", "로", "은", "는", "이", "가", "을", "를", "도", "만", "에", "요"
    )

    /** 이름 앞에 붙는 말 */
    private val LEADING_WORDS = setOf(
        "우리", "내", "나", "저", "제", "나의", "저의", "그", "이", "좀", "저기"
    )

    /** 존칭 */
    private val HONORIFICS = listOf("님", "씨")

    /** "근처", "주변" 처럼 가까운 곳을 찾는다는 뜻 */
    private val NEARBY_WORDS = listOf(
        "근처", "주변", "가까운", "가까이", "동네", "인근", "근방", "이근처"
    )

    /** 업종 이름 (연락처보다 주변 검색을 먼저 해야 하는 말) */
    private val PLACE_CATEGORIES = listOf(
        "식당", "맛집", "밥집", "음식점", "국밥", "분식", "약국", "병원", "의원",
        "치과", "한의원", "마트", "편의점", "슈퍼", "카페", "커피", "미용실",
        "이발소", "세탁소", "부동산", "은행", "주유소", "정육점", "빵집", "철물점"
    )

    /** 가게 이름을 뽑을 때 같이 지우는 말 */
    private val PLACE_FILLERS = listOf(
        "가장", "제일", "근처에", "근처", "주변에", "주변", "가까운", "가까이에",
        "가까이", "동네", "인근", "근방", "에 있는", "있는", "찾아", "알려"
    )

    fun normalize(raw: String): String =
        raw.replace(PUNCTUATION, " ").replace(SPACES, " ").trim()

    /** 말씀에서 대상 이름만 남깁니다. */
    fun extractTargetName(raw: String): String {
        var text = normalize(raw)
        for (regex in VERB_REGEXES) {
            text = regex.replace(text, " ")
        }
        text = normalize(text)
        text = stripLeadingWords(text)
        text = stripParticles(text)
        text = stripHonorifics(text)
        text = stripLeadingWords(text)
        return text.trim()
    }

    /** "근처", "주변" 같은 말이 들어 있는지 */
    fun hasNearbyWord(raw: String): Boolean {
        val text = raw.replace(" ", "")
        return NEARBY_WORDS.any { text.contains(it) }
    }

    /** "약국", "식당" 처럼 업종을 말했는지 */
    fun isPlaceCategoryRequest(raw: String): Boolean {
        val text = raw.replace(" ", "")
        return PLACE_CATEGORIES.any { text.contains(it) }
    }

    /** 주변 검색에 쓸 검색어(가게 이름/업종)를 뽑습니다. */
    fun extractPlaceKeyword(raw: String): String {
        var text = normalize(raw)
        for (regex in VERB_REGEXES) {
            text = regex.replace(text, " ")
        }
        for (filler in PLACE_FILLERS) {
            text = text.replace(filler, " ")
        }
        text = normalize(text)
        text = stripParticles(text)
        text = stripLeadingWords(text)
        return text.trim()
    }

    private fun stripLeadingWords(text: String): String {
        val parts = text.split(" ").filter { it.isNotBlank() }.toMutableList()
        while (parts.size > 1 && parts.first() in LEADING_WORDS) {
            parts.removeAt(0)
        }
        return parts.joinToString(" ")
    }

    private fun stripParticles(text: String): String {
        var result = text.trim()
        var changed = true
        while (changed) {
            changed = false
            for (particle in PARTICLES.sortedByDescending { it.length }) {
                if (result.length > particle.length + 1 && result.endsWith(particle)) {
                    result = result.dropLast(particle.length).trim()
                    changed = true
                    break
                }
            }
        }
        return result
    }

    private fun stripHonorifics(text: String): String {
        var result = text.trim()
        var changed = true
        while (changed) {
            changed = false
            for (honorific in HONORIFICS) {
                if (result.length > honorific.length + 1 && result.endsWith(honorific)) {
                    result = result.dropLast(honorific.length).trim()
                    changed = true
                    break
                }
            }
        }
        return result
    }
}
