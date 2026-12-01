package com.ddonggangaji.voicecall.places

import android.content.Context
import com.ddonggangaji.voicecall.R

/**
 * "근처 약국" 처럼 말했을 때: 위치를 잡고 -> 카카오에 물어보고 -> 전화번호가 있는 곳을 골라 줍니다.
 */
class PlaceFinder(private val context: Context) {

    private val locationHelper = LocationHelper(context)
    private val client = KakaoLocalClient(context)

    fun hasLocationPermission(): Boolean = locationHelper.hasPermission()

    suspend fun search(keyword: String, apiKey: String): PlaceSearchResult {
        if (apiKey.isBlank()) {
            return PlaceSearchResult.Failure(context.getString(R.string.error_no_api_key))
        }
        val coords = locationHelper.currentLocation()
        if (coords == null) {
            // 위치를 못 잡았으면 이름으로만 찾아 봅니다.
            val fallback = client.searchByKeyword(keyword, apiKey)
            return when (fallback) {
                is PlaceSearchResult.Success -> fallback
                is PlaceSearchResult.Failure ->
                    PlaceSearchResult.Failure(context.getString(R.string.error_no_location))
            }
        }
        return client.searchNearby(keyword, coords, apiKey)
    }
}
