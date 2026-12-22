package com.pixelpet.companion.triggers

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.pixelpet.companion.engine.WeatherCondition
import com.pixelpet.companion.state.CachedWeatherSnapshot
import com.pixelpet.companion.state.PetPreferences
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GeocodingResult(
    val name: String,
    val country: String?,
    val latitude: Double,
    val longitude: Double
) {
    fun displayLabel(): String = if (country.isNullOrBlank()) name else "$name ($country)"
}

data class WeatherReading(
    val weatherCode: Int,
    val windSpeedKmh: Float
)

/**
 * Maps WMO weather_code + wind_speed_10m (km/h) to cozy companion weather reactions.
 */
object WeatherClassifier {
    fun classify(weatherCode: Int, windSpeedKmh: Float): WeatherCondition = when {
        weatherCode in setOf(95, 96, 99) -> WeatherCondition.THUNDERSTORM
        weatherCode in setOf(71, 73, 75, 77, 85, 86) -> WeatherCondition.SNOW
        weatherCode in 51..67 || weatherCode in 80..82 -> WeatherCondition.RAIN
        windSpeedKmh >= 30f -> WeatherCondition.STRONG_WIND
        weatherCode == 0 || weatherCode == 1 -> WeatherCondition.CLEAR_SUN
        else -> WeatherCondition.NEUTRAL
    }
}

/**
 * Pure-Kotlin Open-Meteo JSON parser (no android.json / org.json dependency, fully JVM-testable).
 */
object OpenMeteoParser {

    fun parseGeocodingResponse(json: String): GeocodingResult? {
        val resultsArray = extractBracketBlock(json, "\"results\"") ?: return null
        val firstObj = extractFirstBraceBlock(resultsArray) ?: return null
        val name = extractStringField(firstObj, "name") ?: return null
        val lat = extractNumberField(firstObj, "latitude") ?: return null
        val lon = extractNumberField(firstObj, "longitude") ?: return null
        val country = extractStringField(firstObj, "country")
        return GeocodingResult(
            name = name,
            country = country,
            latitude = lat,
            longitude = lon
        )
    }

    fun parseForecastResponse(json: String): WeatherReading? {
        val currentObj = extractObjectField(json, "\"current\"") ?: return null
        val code = extractNumberField(currentObj, "weather_code")?.toInt() ?: return null
        val wind = extractNumberField(currentObj, "wind_speed_10m")?.toFloat() ?: 0f
        return WeatherReading(weatherCode = code, windSpeedKmh = wind)
    }

    private fun extractObjectField(json: String, keyQuoted: String): String? {
        var idx = json.indexOf(keyQuoted)
        while (idx >= 0) {
            val afterKey = skipWhitespace(json, idx + keyQuoted.length)
            if (afterKey < json.length && json[afterKey] == ':') {
                val valStart = skipWhitespace(json, afterKey + 1)
                if (valStart < json.length && json[valStart] == '{') {
                    return extractBalanced(json, valStart, '{', '}')
                }
            }
            idx = json.indexOf(keyQuoted, idx + keyQuoted.length)
        }
        return null
    }

    private fun extractBracketBlock(json: String, keyQuoted: String): String? {
        val idx = json.indexOf(keyQuoted)
        if (idx < 0) return null
        val colon = json.indexOf(':', idx + keyQuoted.length)
        if (colon < 0) return null
        val start = skipWhitespace(json, colon + 1)
        if (start >= json.length || json[start] != '[') return null
        return extractBalanced(json, start, '[', ']')
    }

    private fun extractFirstBraceBlock(text: String): String? {
        val start = text.indexOf('{')
        if (start < 0) return null
        return extractBalanced(text, start, '{', '}')
    }

    private fun extractBalanced(text: String, openIdx: Int, openCh: Char, closeCh: Char): String? {
        var depth = 0
        var inString = false
        var escape = false
        for (i in openIdx until text.length) {
            val ch = text[i]
            if (escape) {
                escape = false
                continue
            }
            if (inString) {
                if (ch == '\\') escape = true else if (ch == '"') inString = false
                continue
            }
            when (ch) {
                '"' -> inString = true
                openCh -> depth++
                closeCh -> {
                    depth--
                    if (depth == 0) return text.substring(openIdx, i + 1)
                }
            }
        }
        return null
    }

    private fun extractStringField(obj: String, field: String): String? {
        val regex = Regex(""""${Regex.escape(field)}"\s*:\s*"((?:\\.|[^"\\])*)"""")
        val raw = regex.find(obj)?.groupValues?.getOrNull(1) ?: return null
        return unescapeJson(raw)
    }

    private fun extractNumberField(obj: String, field: String): Double? {
        val regex = Regex(""""${Regex.escape(field)}"\s*:\s*(-?\d+(?:\.\d+)?)""")
        return regex.find(obj)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    private fun skipWhitespace(s: String, start: Int): Int {
        var i = start
        while (i < s.length && s[i].isWhitespace()) i++
        return i
    }

    private fun unescapeJson(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '"', '\\', '/' -> {
                        sb.append(next)
                        i += 2
                        continue
                    }
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                    }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }
}

/**
 * When the next weather request is allowed: at most one attempt per hour, successful or not, across restarts,
 * place changes and switching off and on.
 */
object WeatherFetchPolicy {
    const val FETCH_INTERVAL_MS = 60L * 60L * 1000L
    private const val MAX_SHOWN_AGE_MS = 3L * FETCH_INTERVAL_MS

    /** 0 = a request is allowed now. A last attempt in the future (clock set back) counts as "just now". */
    fun waitMs(nowEpochMs: Long, lastAttemptEpochMs: Long): Long {
        if (lastAttemptEpochMs <= 0L) return 0L
        val ageMs = (nowEpochMs - lastAttemptEpochMs).coerceAtLeast(0L)
        return (FETCH_INTERVAL_MS - ageMs).coerceAtLeast(0L)
    }

    /** Weather of another place, or from many hours ago, is not shown. */
    fun conditionToShow(cached: CachedWeatherSnapshot?, place: String, nowEpochMs: Long): WeatherCondition {
        if (cached == null || cached.place != place) return WeatherCondition.NEUTRAL
        if (nowEpochMs - cached.fetchedAtEpochMs !in 0L..MAX_SHOWN_AGE_MS) return WeatherCondition.NEUTRAL
        return WeatherClassifier.classify(cached.weatherCode, cached.windSpeedKmh)
    }
}

/**
 * The app's only internet access. Open-Meteo gets the typed place name once (when it is saved) and afterwards only
 * coordinates rounded to 0.1° (about 10 km); no key, no account, no device details in the headers.
 */
object OpenMeteoClient {
    private const val TIMEOUT_MS = 5_000

    /** One decimal ≈ 11 km north–south: enough for the weather, too coarse for an address. */
    fun coarse(degrees: Double): String = String.format(Locale.US, "%.1f", degrees)

    fun forecastUrl(latitude: Double, longitude: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${coarse(latitude)}&longitude=${coarse(longitude)}" +
            "&current=weather_code,wind_speed_10m"

    fun geocodeCity(cityName: String): GeocodingResult? {
        val trimmed = cityName.trim()
        if (trimmed.isBlank()) return null
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=de&format=json"
        val body = httpGet(url) ?: return null
        return OpenMeteoParser.parseGeocodingResponse(body)
    }

    fun fetchCurrentWeather(latitude: Double, longitude: Double): WeatherReading? {
        val body = httpGet(forecastUrl(latitude, longitude)) ?: return null
        return OpenMeteoParser.parseForecastResponse(body)
    }

    private fun httpGet(urlStr: String): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            // Without this, Android would add the phone model and system version.
            setRequestProperty("User-Agent", "app")
            instanceFollowRedirects = false
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                reader.readText()
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

/**
 * Throttled Open-Meteo background monitor:
 * - Zero API key, zero GPS permission.
 * - At most one attempt every 60 minutes, see [WeatherFetchPolicy]; the attempt is stored before it is made.
 * - Only fetches when network is active and screen is ON + pet not paused.
 * - Pauses cleanly on ACTION_SCREEN_OFF.
 */
class WeatherTriggerMonitor(
    context: Context,
    private val preferences: PetPreferences,
    private val epochClockMs: () -> Long = { System.currentTimeMillis() },
    private val onTrigger: (TriggerEvent) -> Unit
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var enabled = false
    private var lat: Double? = null
    private var lon: Double? = null
    @Volatile
    private var screenOn = true
    @Volatile
    private var paused = false
    private var scheduled = false
    private var activeFetchJob: Job? = null
    private var lastEmittedCondition: WeatherCondition = WeatherCondition.NEUTRAL

    private val pollRunnable = Runnable {
        scheduled = false
        evaluateAndFetchIfNeeded()
    }

    fun updateState(
        enabled: Boolean,
        latitude: Double?,
        longitude: Double?,
        isScreenOn: Boolean,
        isPaused: Boolean
    ) {
        this.enabled = enabled
        this.lat = latitude
        this.lon = longitude
        this.screenOn = isScreenOn
        this.paused = isPaused

        if (!enabled || latitude == null || longitude == null) {
            cancelScheduled()
            emitConditionIfChanged(WeatherCondition.NEUTRAL)
            return
        }

        if (!isScreenOn || isPaused) {
            cancelScheduled()
            return
        }

        evaluateAndFetchIfNeeded()
    }

    fun stop() {
        cancelScheduled()
        activeFetchJob?.cancel()
        scope.cancel()
    }

    private fun evaluateAndFetchIfNeeded() {
        val latitude = lat ?: return
        val longitude = lon ?: return
        if (!enabled || !screenOn || paused) return

        val nowEpoch = epochClockMs()
        val place = placeKey(latitude, longitude)
        emitConditionIfChanged(WeatherFetchPolicy.conditionToShow(preferences.loadCachedWeather(), place, nowEpoch))

        val lastAttempt = preferences.getLastWeatherAttemptEpochMs()
        if (lastAttempt > nowEpoch) preferences.setLastWeatherAttemptEpochMs(nowEpoch) // clock was set back
        val waitMs = WeatherFetchPolicy.waitMs(nowEpoch, lastAttempt)
        if (waitMs > 0L) {
            scheduleNext(waitMs)
            return
        }

        if (!isNetworkAvailable()) {
            scheduleNext(RETRY_OFFLINE_MS)
            return
        }

        if (activeFetchJob?.isActive == true) return
        activeFetchJob = scope.launch {
            val reading = withContext(Dispatchers.IO) {
                // On disk before anything is sent: a crash or restart must not allow a second request.
                if (!preferences.setLastWeatherAttemptEpochMs(nowEpoch)) return@withContext null
                if (!enabled || !screenOn || paused) return@withContext null
                OpenMeteoClient.fetchCurrentWeather(latitude, longitude)
            }
            if (reading != null) {
                // Keep the answer even if the display went off meanwhile; the next request is an hour away.
                preferences.saveCachedWeather(
                    CachedWeatherSnapshot(
                        fetchedAtEpochMs = nowEpoch,
                        weatherCode = reading.weatherCode,
                        windSpeedKmh = reading.windSpeedKmh,
                        place = place
                    )
                )
            }
            evaluateAfterFetch()
        }
    }

    private fun evaluateAfterFetch() {
        val latitude = lat ?: return
        val longitude = lon ?: return
        if (!enabled || !screenOn || paused) return
        val now = epochClockMs()
        emitConditionIfChanged(
            WeatherFetchPolicy.conditionToShow(preferences.loadCachedWeather(), placeKey(latitude, longitude), now)
        )
        scheduleNext(FETCH_INTERVAL_MS)
    }

    private fun placeKey(latitude: Double, longitude: Double): String =
        OpenMeteoClient.coarse(latitude) + "," + OpenMeteoClient.coarse(longitude)

    private fun scheduleNext(delayMs: Long) {
        cancelScheduled()
        if (!enabled || !screenOn || paused) return
        scheduled = true
        mainHandler.postDelayed(pollRunnable, delayMs.coerceIn(60_000L, FETCH_INTERVAL_MS))
    }

    private fun cancelScheduled() {
        if (scheduled) {
            scheduled = false
            mainHandler.removeCallbacks(pollRunnable)
        }
    }

    private fun emitConditionIfChanged(condition: WeatherCondition) {
        if (condition != lastEmittedCondition) {
            lastEmittedCondition = condition
            onTrigger(TriggerEvent.WeatherChanged(condition))
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = connectivityManager ?: return false
        val network = runCatching { cm.activeNetwork }.getOrNull() ?: return false
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        private const val FETCH_INTERVAL_MS = WeatherFetchPolicy.FETCH_INTERVAL_MS
        /** Only looks whether the phone is online again; nothing is sent. */
        private const val RETRY_OFFLINE_MS = 5L * 60L * 1000L
    }
}
