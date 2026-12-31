package com.example.habit.data

/**
 * Built-in offline fallback city catalog for Ramadan Maghrib/Fajr calculation inside "إيقاعي".
 * Covers all 12 major Syrian cities and 16 main Arab capitals.
 * Contains zero network calls and never modifies the main app's prayer preferences.
 */
data class RamadanCity(
    val key: String,
    val nameAr: String,
    val nameEn: String,
    val lat: Double,
    val lon: Double,
    val isSyrian: Boolean
)

object RamadanCities {

    val SYRIAN_CITIES: List<RamadanCity> = listOf(
        RamadanCity("damascus", "دمشق", "Damascus", 33.5138, 36.2765, true),
        RamadanCity("aleppo", "حلب", "Aleppo", 36.2021, 37.1343, true),
        RamadanCity("homs", "حمص", "Homs", 34.7324, 36.7137, true),
        RamadanCity("hama", "حماة", "Hama", 35.1318, 36.7578, true),
        RamadanCity("latakia", "اللاذقية", "Latakia", 35.5317, 35.7918, true),
        RamadanCity("tartus", "طرطوس", "Tartus", 34.8959, 35.8867, true),
        RamadanCity("idlib", "إدلب", "Idlib", 35.9306, 36.6339, true),
        RamadanCity("deir_ez_zor", "دير الزور", "Deir ez-Zor", 35.3359, 40.1408, true),
        RamadanCity("hasakah", "الحسكة", "Hasakah", 36.5072, 40.7485, true),
        RamadanCity("raqqa", "الرقة", "Raqqa", 35.9505, 39.0079, true),
        RamadanCity("daraa", "درعا", "Daraa", 32.6189, 36.1021, true),
        RamadanCity("suwayda", "السويداء", "Suwayda", 32.7089, 36.5695, true)
    )

    val ARAB_CAPITALS: List<RamadanCity> = listOf(
        RamadanCity("amman", "عمّان", "Amman", 31.9454, 35.9284, false),
        RamadanCity("beirut", "بيروت", "Beirut", 33.8938, 35.5018, false),
        RamadanCity("cairo", "القاهرة", "Cairo", 30.0444, 31.2357, false),
        RamadanCity("riyadh", "الرياض", "Riyadh", 24.7136, 46.6753, false),
        RamadanCity("baghdad", "بغداد", "Baghdad", 33.3152, 44.3661, false),
        RamadanCity("kuwait", "الكويت", "Kuwait City", 29.3759, 47.9774, false),
        RamadanCity("doha", "الدوحة", "Doha", 25.2854, 51.5310, false),
        RamadanCity("dubai", "دبي", "Dubai", 25.2048, 55.2708, false),
        RamadanCity("muscat", "مسقط", "Muscat", 23.5880, 58.3829, false),
        RamadanCity("manama", "المنامة", "Manama", 26.2285, 50.5860, false),
        RamadanCity("sanaa", "صنعاء", "Sana'a", 15.3694, 44.1910, false),
        RamadanCity("tunis", "تونس", "Tunis", 36.8065, 10.1815, false),
        RamadanCity("algiers", "الجزائر", "Algiers", 36.7538, 3.0588, false),
        RamadanCity("rabat", "الرباط", "Rabat", 34.0209, -6.8416, false),
        RamadanCity("khartoum", "الخرطوم", "Khartoum", 15.5007, 32.5599, false),
        RamadanCity("tripoli", "طرابلس", "Tripoli", 32.8872, 13.1913, false)
    )

    val ALL: List<RamadanCity> = SYRIAN_CITIES + ARAB_CAPITALS

    val DEFAULT_CITY: RamadanCity = SYRIAN_CITIES.first() // Damascus

    fun findByKey(key: String?): RamadanCity? {
        if (key.isNullOrBlank()) return null
        return ALL.firstOrNull { it.key == key }
    }

    fun resolveCoordinates(profile: HabitProfile?): Pair<Double, Double> {
        if (profile?.manualLat != null && profile.manualLon != null) {
            return profile.manualLat to profile.manualLon
        }
        val city = findByKey(profile?.manualCityKey) ?: DEFAULT_CITY
        return city.lat to city.lon
    }

    fun search(query: String): List<RamadanCity> {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) return ALL
        return ALL.filter { city ->
            city.nameAr.contains(trimmed) ||
                normalizeArabic(city.nameAr).contains(normalizeArabic(trimmed)) ||
                city.nameEn.lowercase().contains(trimmed) ||
                city.key.contains(trimmed)
        }
    }

    private fun normalizeArabic(value: String): String {
        return value
            .replace("أ", "ا")
            .replace("إ", "ا")
            .replace("آ", "ا")
            .replace("ّ", "")
            .replace("ة", "ه")
            .replace("ى", "ي")
    }
}
