package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Prayer
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import com.example.data.location.NetworkLocationRepository
import com.example.prayer.PrayerAlarmScheduler
import com.example.prayer.PrayerCalculation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PrayerCityOption(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val coordinates: Coordinates?
)

/**
 * Prayer calculations use a user-selected city or approximate coordinates derived
 * from the public IP address over HTTPS. No Android location provider or GPS permission
 * is used. Damascus remains the deterministic fallback when network lookup is unavailable.
 */
class PrayerViewModel(application: Application) : AndroidViewModel(application) {

    private val networkLocationRepository = NetworkLocationRepository()
    private val preferences = application.getSharedPreferences("prayer_prefs", Application.MODE_PRIVATE)

    companion object {
        private const val KEY_NETWORK_LOCATION_ATTEMPT = "network_location_attempt_ms"
        private const val KEY_NETWORK_LOCATION_SUCCESS = "network_location_success_ms"
        private const val KEY_MANUAL_CITY_ID = "manual_city_id"
        private const val LOCATION_SUCCESS_TTL_MS = 24L * 60 * 60 * 1000
        private const val LOCATION_RETRY_TTL_MS = 6L * 60 * 60 * 1000
        const val CITY_AUTO_ID = "auto"
        val DAMASCUS = Coordinates(33.5138, 36.2765)

        val CITY_OPTIONS: List<PrayerCityOption> = listOf(
            PrayerCityOption(CITY_AUTO_ID, "تلقائي (الشبكة)", "Auto (Network)", null),
            PrayerCityOption("damascus", "دمشق", "Damascus", Coordinates(33.5138, 36.2765)),
            PrayerCityOption("aleppo", "حلب", "Aleppo", Coordinates(36.2021, 37.1343)),
            PrayerCityOption("homs", "حمص", "Homs", Coordinates(34.7324, 36.7137)),
            PrayerCityOption("hama", "حماة", "Hama", Coordinates(35.1318, 36.7578)),
            PrayerCityOption("latakia", "اللاذقية", "Latakia", Coordinates(35.5317, 35.7918)),
            PrayerCityOption("tartus", "طرطوس", "Tartus", Coordinates(34.8890, 35.8866)),
            PrayerCityOption("idlib", "إدلب", "Idlib", Coordinates(35.9306, 36.6339)),
            PrayerCityOption("deir_ez_zor", "دير الزور", "Deir ez-Zor", Coordinates(35.3359, 40.1408)),
            PrayerCityOption("raqqa", "الرقة", "Raqqa", Coordinates(35.9594, 39.0079)),
            PrayerCityOption("hasakah", "الحسكة", "Al-Hasakah", Coordinates(36.5024, 40.7477)),
            PrayerCityOption("daraa", "درعا", "Daraa", Coordinates(32.6254, 36.1055)),
            PrayerCityOption("qamishli", "القامشلي", "Qamishli", Coordinates(37.0522, 41.2314)),
            PrayerCityOption("istanbul", "إسطنبول", "Istanbul", Coordinates(41.0082, 28.9784)),
            PrayerCityOption("gaziantep", "غازي عنتاب", "Gaziantep", Coordinates(37.0662, 37.3833)),
            PrayerCityOption("amman", "عمّان", "Amman", Coordinates(31.9454, 35.9284)),
            PrayerCityOption("beirut", "بيروت", "Beirut", Coordinates(33.8938, 35.5018)),
            PrayerCityOption("cairo", "القاهرة", "Cairo", Coordinates(30.0444, 31.2357)),
            PrayerCityOption("riyadh", "الرياض", "Riyadh", Coordinates(24.7136, 46.6753)),
            PrayerCityOption("dubai", "دبي", "Dubai", Coordinates(25.2048, 55.2708)),
            PrayerCityOption("berlin", "برلين", "Berlin", Coordinates(52.5200, 13.4050)),
            PrayerCityOption("amsterdam", "أمستردام", "Amsterdam", Coordinates(52.3676, 4.9041)),
            PrayerCityOption("stockholm", "ستوكهولم", "Stockholm", Coordinates(59.3293, 18.0686)),
            PrayerCityOption("paris", "باريس", "Paris", Coordinates(48.8566, 2.3522)),
            PrayerCityOption("london", "لندن", "London", Coordinates(51.5072, -0.1276)),
            PrayerCityOption("toronto", "تورونتو", "Toronto", Coordinates(43.6532, -79.3832)),
            PrayerCityOption("new_york", "نيويورك", "New York", Coordinates(40.7128, -74.0060))
        )

        fun findCityOption(id: String): PrayerCityOption =
            CITY_OPTIONS.firstOrNull { it.id == id } ?: CITY_OPTIONS.first()
    }

    // Prayer times are stable for a local date and a coordinate pair.
    private var cachedPrayerTimes: PrayerTimes? = null
    private var cachedPrayerDateKey: String? = null
    private var cachedLatitude = Double.NaN
    private var cachedLongitude = Double.NaN
    private var cachedTomorrowFajr: Date? = null
    private var cachedTomorrowDateKey: String? = null

    private val _nextPrayerName = MutableStateFlow("...")
    val nextPrayerName: StateFlow<String> = _nextPrayerName.asStateFlow()

    private val _nextPrayerTime = MutableStateFlow("00:00")
    val nextPrayerTime: StateFlow<String> = _nextPrayerTime.asStateFlow()

    private val _allPrayerTimes = MutableStateFlow<Map<String, String>>(emptyMap())
    val allPrayerTimes: StateFlow<Map<String, String>> = _allPrayerTimes.asStateFlow()

    private val _nextPrayerCountdown = MutableStateFlow("00:00:00")
    val nextPrayerCountdown: StateFlow<String> = _nextPrayerCountdown.asStateFlow()

    private val _nextPrayerProgress = MutableStateFlow(0f)
    val nextPrayerProgress: StateFlow<Float> = _nextPrayerProgress.asStateFlow()

    private val _selectedCityId = MutableStateFlow(
        preferences.getString(KEY_MANUAL_CITY_ID, CITY_AUTO_ID)
            ?.takeIf { id -> CITY_OPTIONS.any { it.id == id } }
            ?: CITY_AUTO_ID
    )
    val selectedCityId: StateFlow<String> = _selectedCityId.asStateFlow()

    private val _coordinates = MutableStateFlow(
        run {
            preferences.edit().remove("last_lat").remove("last_lon").apply()
            val manual = findCityOption(_selectedCityId.value).coordinates
            manual ?: readCachedCoordinates()
        }
    )
    val coordinates: StateFlow<Coordinates?> = _coordinates.asStateFlow()

    private val _qiblaDirection = MutableStateFlow(0.0)
    val qiblaDirection: StateFlow<Double> = _qiblaDirection.asStateFlow()

    private val _is12HourFormat = MutableStateFlow(false)

    fun setUse12HourFormat(enabled: Boolean) {
        if (_is12HourFormat.value != enabled) {
            _is12HourFormat.value = enabled
            runCatching { calculatePrayerTimes() }
        }
    }

    fun selectCity(cityId: String) {
        val option = findCityOption(cityId)
        preferences.edit().putString(KEY_MANUAL_CITY_ID, option.id).apply()
        _selectedCityId.value = option.id
        cachedPrayerTimes = null
        cachedPrayerDateKey = null
        cachedTomorrowFajr = null
        cachedTomorrowDateKey = null

        val targetCoords = option.coordinates ?: readCachedCoordinates() ?: DAMASCUS
        publishCoordinates(targetCoords)
        runCatching { calculatePrayerTimes() }

        if (option.id == CITY_AUTO_ID) {
            refreshNetworkCoordinates()
        }
    }

    init {
        val initialCoords = findCityOption(_selectedCityId.value).coordinates ?: _coordinates.value ?: DAMASCUS
        publishCoordinates(initialCoords)
        if (_selectedCityId.value == CITY_AUTO_ID && shouldRefreshNetworkCoordinates()) {
            refreshNetworkCoordinates()
        }
        startTimer()
    }

    private fun shouldRefreshNetworkCoordinates(now: Long = System.currentTimeMillis()): Boolean {
        val hasCachedCoordinates = _coordinates.value != null
        val lastSuccess = preferences.getLong(KEY_NETWORK_LOCATION_SUCCESS, 0L)
        val lastAttempt = preferences.getLong(KEY_NETWORK_LOCATION_ATTEMPT, 0L)
        return if (hasCachedCoordinates && lastSuccess > 0L) {
            now < lastSuccess || now - lastSuccess >= LOCATION_SUCCESS_TTL_MS
        } else {
            lastAttempt <= 0L || now < lastAttempt || now - lastAttempt >= LOCATION_RETRY_TTL_MS
        }
    }

    private fun refreshNetworkCoordinates() {
        viewModelScope.launch {
            val attemptedAt = System.currentTimeMillis()
            preferences.edit().putLong(KEY_NETWORK_LOCATION_ATTEMPT, attemptedAt).apply()
            try {
                val resolved = networkLocationRepository.getCoordinates()
                preferences.edit()
                    .putFloat("network_lat", resolved.latitude.toFloat())
                    .putFloat("network_lon", resolved.longitude.toFloat())
                    .putLong(KEY_NETWORK_LOCATION_SUCCESS, System.currentTimeMillis())
                    .apply()
                if (_selectedCityId.value == CITY_AUTO_ID) {
                    cachedPrayerTimes = null
                    cachedTomorrowFajr = null
                    publishCoordinates(resolved)
                    runCatching { calculatePrayerTimes() }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep valid cached coordinates; otherwise retain the documented Damascus fallback.
                if (_selectedCityId.value == CITY_AUTO_ID && _coordinates.value == null) {
                    publishCoordinates(DAMASCUS)
                }
            }
        }
    }

    private fun publishCoordinates(coordinates: Coordinates) {
        _coordinates.value = coordinates
        _qiblaDirection.value = com.batoulapps.adhan.Qibla(coordinates).direction
        PrayerAlarmScheduler.scheduleUpcoming(getApplication())
    }

    private fun readCachedCoordinates(): Coordinates? {
        val latitude = preferences.getFloat("network_lat", Float.NaN).toDouble()
        val longitude = preferences.getFloat("network_lon", Float.NaN).toDouble()
        return if (latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
        ) Coordinates(latitude, longitude) else null
    }

    private fun startTimer() {
        viewModelScope.launch {
            while (isActive) {
                try {
                    calculatePrayerTimes()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // A local date/coordinate calculation failure must not crash the host Activity.
                    android.util.Log.e("A.SYRIA.Prayer", "Prayer-time refresh failed; keeping the last valid values", error)
                }
                delay(1_000)
            }
        }
    }

    private fun calculatePrayerTimes() {
        val coordinates = _coordinates.value ?: DAMASCUS
        val now = Date()
        val prayerTimes = getTodayPrayerTimes(coordinates, now)

        // The dashboard countdown follows the five obligatory prayers, not sunrise.
        val todayPrayers = listOf(
            Prayer.FAJR to prayerTimes.fajr,
            Prayer.DHUHR to prayerTimes.dhuhr,
            Prayer.ASR to prayerTimes.asr,
            Prayer.MAGHRIB to prayerTimes.maghrib,
            Prayer.ISHA to prayerTimes.isha
        )
        val nextEntry = todayPrayers.firstOrNull { it.second.time > now.time }
            ?: (Prayer.FAJR to getTomorrowFajr(coordinates, now))
        val nextPrayer = nextEntry.first
        val nextPrayerDate = nextEntry.second

        val arabicName = when (nextPrayer) {
            Prayer.FAJR -> "الفجر"
            Prayer.DHUHR -> "الظهر"
            Prayer.ASR -> "العصر"
            Prayer.MAGHRIB -> "المغرب"
            Prayer.ISHA -> "العشاء"
            else -> nextPrayer.name
        }
        if (_nextPrayerName.value != arabicName) _nextPrayerName.value = arabicName

        val pattern = if (_is12HourFormat.value) "hh:mm a" else "HH:mm"
        val formatter = SimpleDateFormat(pattern, Locale.getDefault())
        val nextTimeText = formatter.format(nextPrayerDate)
        if (_nextPrayerTime.value != nextTimeText) _nextPrayerTime.value = nextTimeText

        val formattedPrayerTimes = mapOf(
            "الفجر" to formatter.format(prayerTimes.fajr),
            "الشروق" to formatter.format(prayerTimes.sunrise),
            "الظهر" to formatter.format(prayerTimes.dhuhr),
            "العصر" to formatter.format(prayerTimes.asr),
            "المغرب" to formatter.format(prayerTimes.maghrib),
            "العشاء" to formatter.format(prayerTimes.isha)
        )
        if (_allPrayerTimes.value != formattedPrayerTimes) {
            _allPrayerTimes.value = formattedPrayerTimes
        }

        val remainingMillis = (nextPrayerDate.time - now.time).coerceAtLeast(0L)
        val hours = remainingMillis / 3_600_000
        val minutes = (remainingMillis % 3_600_000) / 60_000
        val seconds = (remainingMillis % 60_000) / 1_000
        val countdown = String.format(
            Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds
        )
        if (_nextPrayerCountdown.value != countdown) _nextPrayerCountdown.value = countdown

        val previousPrayerDate = todayPrayers.lastOrNull { it.second.time <= now.time }?.second ?: now
        val interval = nextPrayerDate.time - previousPrayerDate.time
        val elapsed = now.time - previousPrayerDate.time
        val progress = if (interval > 0L) {
            (elapsed.toFloat() / interval.toFloat()).coerceIn(0f, 1f)
        } else 0f
        if (kotlin.math.abs(_nextPrayerProgress.value - progress) >= 0.001f) {
            _nextPrayerProgress.value = progress
        }
    }

    private fun getTodayPrayerTimes(coordinates: Coordinates, now: Date): PrayerTimes {
        val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now)
        val cached = cachedPrayerTimes
        if (cached != null && cachedPrayerDateKey == dateKey &&
            cachedLatitude == coordinates.latitude && cachedLongitude == coordinates.longitude
        ) {
            return cached
        }

        return PrayerTimes(coordinates, DateComponents.from(now), PrayerCalculation.parameters()).also { result ->
            cachedPrayerTimes = result
            cachedPrayerDateKey = dateKey
            cachedLatitude = coordinates.latitude
            cachedLongitude = coordinates.longitude
            cachedTomorrowFajr = null
            cachedTomorrowDateKey = null
        }
    }

    private fun getTomorrowFajr(coordinates: Coordinates, now: Date): Date {
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(now)
        cachedTomorrowFajr?.takeIf {
            cachedTomorrowDateKey == todayKey &&
                cachedLatitude == coordinates.latitude && cachedLongitude == coordinates.longitude
        }?.let { return it }

        val tomorrow = Calendar.getInstance().apply {
            time = now
            add(Calendar.DAY_OF_YEAR, 1)
        }.time
        return PrayerTimes(coordinates, DateComponents.from(tomorrow), PrayerCalculation.parameters()).fajr.also { fajr ->
            cachedTomorrowFajr = fajr
            cachedTomorrowDateKey = todayKey
        }
    }
}
