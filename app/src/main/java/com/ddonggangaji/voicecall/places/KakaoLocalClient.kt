package com.ddonggangaji.voicecall.places

import android.content.Context
import com.ddonggangaji.voicecall.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 카카오 로컬 "키워드로 장소 검색" API
 * https://dapi.kakao.com/v2/local/search/keyword.json
 */
class KakaoLocalClient(private val context: Context) {

    suspend fun searchNearby(
        keyword: String,
        coords: LocationHelper.Coords,
        apiKey: String
    ): PlaceSearchResult = withContext(Dispatchers.IO) {
        request(keyword = keyword, coords = coords, apiKey = apiKey)
    }

    /** 위치 없이 이름으로만 검색 (설정 화면의 연결 확인용) */
    suspend fun searchByKeyword(keyword: String, apiKey: String): PlaceSearchResult =
        withContext(Dispatchers.IO) {
            request(keyword = keyword, coords = null, apiKey = apiKey)
        }

    private fun request(
        keyword: String,
        coords: LocationHelper.Coords?,
        apiKey: String
    ): PlaceSearchResult {
        if (apiKey.isBlank()) {
            return PlaceSearchResult.Failure(context.getString(R.string.error_no_api_key))
        }
        if (keyword.isBlank()) {
            return PlaceSearchResult.Failure(context.getString(R.string.error_no_place))
        }

        val urlText = buildString {
            append(BASE_URL)
            append("?query=").append(URLEncoder.encode(keyword, "UTF-8"))
            append("&size=").append(MAX_RESULTS)
            if (coords != null) {
                append("&x=").append(coords.longitude)
                append("&y=").append(coords.latitude)
                append("&radius=").append(RADIUS_METERS)
                append("&sort=distance")
            } else {
                append("&sort=accuracy")
            }
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlText).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Authorization", "KakaoAK $apiKey")
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            when {
                code in 200..299 -> parse(body)
                code == 401 -> PlaceSearchResult.Failure(context.getString(R.string.error_unauthorized))
                code == 403 -> PlaceSearchResult.Failure(context.getString(R.string.error_quota))
                code == 429 -> PlaceSearchResult.Failure(context.getString(R.string.error_quota))
                else -> PlaceSearchResult.Failure(context.getString(R.string.error_search))
            }
        } catch (e: IOException) {
            PlaceSearchResult.Failure(context.getString(R.string.error_network))
        } catch (e: Exception) {
            PlaceSearchResult.Failure(context.getString(R.string.error_search))
        } finally {
            try {
                connection?.disconnect()
            } catch (e: Exception) {
                // 무시
            }
        }
    }

    private fun parse(body: String): PlaceSearchResult {
        return try {
            val root = JSONObject(body)
            val documents = root.optJSONArray("documents") ?: JSONArray()
            val places = ArrayList<Place>()
            for (index in 0 until documents.length()) {
                val item = documents.optJSONObject(index) ?: continue
                val name = item.optString("place_name").trim()
                if (name.isBlank()) continue
                val phone = item.optString("phone").trim()
                val distance = item.optString("distance").trim().toIntOrNull()
                val roadAddress = item.optString("road_address_name").trim()
                val address = roadAddress.ifBlank { item.optString("address_name").trim() }
                places.add(
                    Place(
                        name = name,
                        phone = phone,
                        distanceMeters = distance,
                        address = address,
                        category = item.optString("category_name").trim()
                    )
                )
            }
            val sorted = places.sortedWith(
                compareBy({ it.distanceMeters ?: Int.MAX_VALUE }, { it.name })
            )
            PlaceSearchResult.Success(sorted)
        } catch (e: Exception) {
            PlaceSearchResult.Failure(context.getString(R.string.error_search))
        }
    }

    companion object {
        private const val BASE_URL = "https://dapi.kakao.com/v2/local/search/keyword.json"
        private const val MAX_RESULTS = 10
        private const val RADIUS_METERS = 5000
        private const val CONNECT_TIMEOUT_MS = 8000
        private const val READ_TIMEOUT_MS = 8000
    }
}
