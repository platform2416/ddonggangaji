package com.ddonggangaji.voicecall.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * 현재 위치를 한 번만 가져옵니다. (구글 플레이 서비스 없이 동작)
 */
class LocationHelper(private val context: Context) {

    data class Coords(val latitude: Double, val longitude: Double)

    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    /** 위치를 가져옵니다. 실패하면 null. */
    suspend fun currentLocation(timeoutMillis: Long = 8000L): Coords? {
        if (!hasPermission()) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        recentLastKnown(manager)?.let { return Coords(it.latitude, it.longitude) }

        val deadline = System.currentTimeMillis() + timeoutMillis
        for (provider in PROVIDERS) {
            if (!isEnabled(manager, provider)) continue
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0) break
            val location = withTimeoutOrNull(remaining) { awaitSingleUpdate(manager, provider) }
            if (location != null) return Coords(location.latitude, location.longitude)
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun recentLastKnown(manager: LocationManager): Location? {
        var best: Location? = null
        for (provider in PROVIDERS) {
            val location = try {
                if (isEnabled(manager, provider)) manager.getLastKnownLocation(provider) else null
            } catch (e: Exception) {
                null
            }
            if (location == null) continue
            val current = best
            if (current == null || location.time > current.time) best = location
        }
        val found = best ?: return null
        val ageMillis = System.currentTimeMillis() - found.time
        return if (ageMillis in 0..MAX_LAST_KNOWN_AGE_MS) found else null
    }

    private fun isEnabled(manager: LocationManager, provider: String): Boolean = try {
        manager.isProviderEnabled(provider)
    } catch (e: Exception) {
        false
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitSingleUpdate(
        manager: LocationManager,
        provider: String
    ): Location? = suspendCancellableCoroutine { continuation ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                manager.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    if (continuation.isActive) continuation.resume(location)
                }

                override fun onProviderDisabled(provider: String) = Unit

                override fun onProviderEnabled(provider: String) = Unit

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            }
            try {
                @Suppress("DEPRECATION")
                manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                continuation.invokeOnCancellation {
                    @Suppress("DEPRECATION")
                    manager.removeUpdates(listener)
                }
            } catch (e: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    companion object {
        private val PROVIDERS = listOf(
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        private const val MAX_LAST_KNOWN_AGE_MS = 10 * 60 * 1000L
    }
}
