package com.ddonggangaji.voicecall.places

/** 주변 검색 결과 */
sealed class PlaceSearchResult {
    data class Success(val places: List<Place>) : PlaceSearchResult()
    data class Failure(val userMessage: String) : PlaceSearchResult()
}

/** 카카오 로컬 검색이 돌려주는 가게 하나 */
data class Place(
    val name: String,
    val phone: String,
    val distanceMeters: Int?,
    val address: String,
    val category: String
) {
    val hasPhone: Boolean
        get() = phone.isNotBlank()

    /** "350미터" / "1.2킬로미터" 처럼 읽기 좋게 */
    val distanceLabel: String?
        get() {
            val distance = distanceMeters ?: return null
            return if (distance >= 1000) {
                String.format(java.util.Locale.KOREA, "%.1f킬로미터", distance / 1000.0)
            } else {
                "${distance}미터"
            }
        }
}
