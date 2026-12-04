package com.cap0.studio.weather

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import androidx.core.content.ContextCompat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

data class WeatherState(
    val tempC: Int? = null,
    val condition: String = "--",
    val city: String = "BENGALURU",
    val isDay: Boolean = true,
    val loading: Boolean = false,
    val error: Boolean = false,
    val updatedAt: Long = 0,
) {
    val tag: String get() = if (tempC == null) "--°C" else "$tempC°C // $condition"
}

/** Live temperature for the telemetry bar + stylist context (Open-Meteo, no key needed). */
class WeatherService(private val http: OkHttpClient, private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun lastLocation(): Pair<Double, Double>? {
        if (!hasLocationPermission()) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time } ?: return null
        return loc.latitude to loc.longitude
    }

    suspend fun fetch(): WeatherState = withContext(Dispatchers.IO) {
        val loc = lastLocation()
        val (lat, lon) = loc ?: (12.9716 to 77.5946)
        val city = if (loc == null) "BENGALURU" else runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.locality?.uppercase(Locale.ROOT)
        }.getOrNull() ?: "LOCAL"
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,is_day&timezone=auto"
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                val cur = json.parseToJsonElement(body).jsonObject["current"]!!.jsonObject
                val t = (cur["temperature_2m"] as JsonPrimitive).contentOrNull!!.toDouble()
                val code = (cur["weather_code"] as JsonPrimitive).contentOrNull!!.toDouble().toInt()
                val day = (cur["is_day"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()?.toInt() != 0
                WeatherState(Math.round(t).toInt(), label(code), city, day, updatedAt = System.currentTimeMillis())
            }
        }.getOrElse { WeatherState(city = city, error = true, updatedAt = System.currentTimeMillis()) }
    }

    private fun label(code: Int) = when (code) {
        0 -> "CLEAR"
        1, 2 -> "FAIR"
        3 -> "OVERCAST"
        45, 48 -> "FOG"
        in 51..57 -> "DRIZZLE"
        in 61..67, in 80..82 -> "RAIN"
        in 71..77, 85, 86 -> "SNOW"
        in 95..99 -> "STORM"
        else -> "CLOUDY"
    }
}
