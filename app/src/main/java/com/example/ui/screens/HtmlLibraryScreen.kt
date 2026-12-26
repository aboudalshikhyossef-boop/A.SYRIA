package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.prayer.MonthlyPrayerDay
import com.example.prayer.PrayerScheduleHelper
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

data class LibraryItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val body: String,
    val tag: String,
    val source: String = "",
    val reference: String = "",
    val sourceUrl: String = ""
)

internal data class QiblaCompassGuidance(
    val qiblaDegrees: Int,
    val headingDegrees: Int?,
    val deltaDegrees: Int?,
    val isAligned: Boolean,
    val summaryLabel: String,
    val detailLabel: String
)

internal fun normalizeBearingDegrees(degrees: Double): Int {
    if (!degrees.isFinite()) return 0
    return (((degrees % 360.0) + 360.0) % 360.0).roundToInt() % 360
}

internal fun shortestSignedTurnDegrees(fromHeadingDeg: Int, toTargetDeg: Int): Int {
    var diff = ((toTargetDeg - fromHeadingDeg) % 360 + 540) % 360 - 180
    if (diff == -180) diff = 180
    return diff
}

internal fun computeQiblaCompassGuidance(
    qiblaDegrees: Double,
    azimuthDegrees: Float,
    hasCompassSensors: Boolean,
    hasOrientationReading: Boolean,
    isArabic: Boolean
): QiblaCompassGuidance {
    val qibla = normalizeBearingDegrees(qiblaDegrees)
    if (!hasCompassSensors) {
        return QiblaCompassGuidance(
            qiblaDegrees = qibla,
            headingDegrees = null,
            deltaDegrees = null,
            isAligned = false,
            summaryLabel = if (isArabic) "القبلة $qibla°" else "Qibla $qibla°",
            detailLabel = if (isArabic) {
                "حسّاس البوصلة غير متوفر على هذا الجهاز. اتجه نحو $qibla° مع عقارب الساعة من الشمال."
            } else {
                "Compass sensor unavailable on this device. Face $qibla° clockwise from North."
            }
        )
    }
    if (!hasOrientationReading || !azimuthDegrees.isFinite()) {
        return QiblaCompassGuidance(
            qiblaDegrees = qibla,
            headingDegrees = null,
            deltaDegrees = null,
            isAligned = false,
            summaryLabel = if (isArabic) "القبلة $qibla° · قيد القراءة" else "Qibla $qibla° · Reading",
            detailLabel = if (isArabic) {
                "حرّك الهاتف بشكل رقم 8 لمعايرة البوصلة الحية — اتجاه القبلة $qibla° من الشمال."
            } else {
                "Move your phone in a figure-8 to calibrate live heading — Qibla is $qibla° from North."
            }
        )
    }

    val heading = normalizeBearingDegrees(azimuthDegrees.toDouble())
    val delta = shortestSignedTurnDegrees(heading, qibla)
    val absDelta = abs(delta)
    val aligned = absDelta <= 5

    val summary = when {
        aligned -> if (isArabic) "متجه نحو القبلة ✓" else "Aligned with Qibla ✓"
        delta > 0 -> if (isArabic) "استدر يميناً $absDelta°" else "Turn right $absDelta°"
        else -> if (isArabic) "استدر يساراً $absDelta°" else "Turn left $absDelta°"
    }
    val detail = when {
        aligned -> if (isArabic) {
            "اتجاهك الحالي $heading° يطابق القبلة ($qibla°)."
        } else {
            "Current heading $heading° matches Qibla ($qibla°)."
        }
        delta > 0 -> if (isArabic) {
            "اتجاهك الحالي $heading° · القبلة $qibla° · أدر الهاتف $absDelta° لليمين."
        } else {
            "Current heading $heading° · Qibla $qibla° · Turn $absDelta° right."
        }
        else -> if (isArabic) {
            "اتجاهك الحالي $heading° · القبلة $qibla° · أدر الهاتف $absDelta° لليسار."
        } else {
            "Current heading $heading° · Qibla $qibla° · Turn $absDelta° left."
        }
    }

    return QiblaCompassGuidance(
        qiblaDegrees = qibla,
        headingDegrees = heading,
        deltaDegrees = delta,
        isAligned = aligned,
        summaryLabel = summary,
        detailLabel = detail
    )
}

internal fun isSafeExternalHttpsUrl(raw: String): Boolean {
    val uri = runCatching { Uri.parse(raw.trim()) }.getOrNull() ?: return false
    return uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
}

internal fun buildLibraryPagePayload(
    isArabic: Boolean,
    selectedTab: String,
    searchQuery: String,
    expandedKey: String?,
    items: List<LibraryItem>,
    nextPrayerName: String,
    nextPrayerTime: String,
    nextPrayerCountdown: String,
    nextPrayerProgress: Float,
    qiblaDirection: Double,
    allPrayerTimes: List<Pair<String, String>>,
    hasCompassSensors: Boolean = false,
    hasOrientationReading: Boolean = false,
    azimuthDegrees: Float = 0f,
    todayHijriDate: String = PrayerScheduleHelper.formatHijriDate(isArabic = isArabic),
    monthlySchedule: List<MonthlyPrayerDay> = emptyList()
): JSONObject {
    val qiblaGuidance = computeQiblaCompassGuidance(
        qiblaDegrees = qiblaDirection,
        azimuthDegrees = azimuthDegrees,
        hasCompassSensors = hasCompassSensors,
        hasOrientationReading = hasOrientationReading,
        isArabic = isArabic
    )
    val displayNextPrayer = localizePrayerLabel(nextPrayerName, isArabic)
    val filteredSchedule = if (searchQuery.isBlank()) {
        monthlySchedule
    } else {
        monthlySchedule.filter { day ->
            day.hijriLabel.contains(searchQuery, ignoreCase = true) ||
                day.gregorianLabel.contains(searchQuery, ignoreCase = true) ||
                day.dayOfWeekLabel.contains(searchQuery, ignoreCase = true) ||
                day.dateKey.contains(searchQuery, ignoreCase = true)
        }
    }

    val blocks = JSONArray().apply {
        put(
            pageBlock("gauge") {
                put("icon", "book")
                put("percent", (nextPrayerProgress * 100f).roundToInt().coerceIn(0, 100))
                put("title", "$displayNextPrayer · $nextPrayerTime")
                put(
                    "subtitle",
                    "$todayHijriDate · $nextPrayerCountdown · ${qiblaGuidance.summaryLabel}"
                )
            }
        )
        put(
            pageBlock("note") {
                put("icon", "learn")
                put(
                    "title",
                    if (isArabic) "بوصلة القبلة الحية (${qiblaGuidance.qiblaDegrees}°)"
                    else "Live Qibla Compass (${qiblaGuidance.qiblaDegrees}°)"
                )
                put("text", qiblaGuidance.detailLabel)
            }
        )
        if (allPrayerTimes.isNotEmpty()) {
            val summary = allPrayerTimes.joinToString("  ·  ") { (name, time) ->
                "${localizePrayerLabel(name, isArabic)} $time"
            }
            put(
                pageBlock("note") {
                    put("icon", "book")
                    put(
                        "title",
                        if (isArabic) "مواقيت اليوم · $todayHijriDate"
                        else "Today · $todayHijriDate"
                    )
                    put("text", summary)
                }
            )
        }
        put(
            pageBlock("chips") {
                put("items", JSONArray().apply {
                    put(pageChip(if (isArabic) "الأدعية" else "Duas", "tab:duas", selectedTab == "duas"))
                    put(pageChip(if (isArabic) "الأحاديث" else "Hadiths", "tab:hadiths", selectedTab == "hadiths"))
                    put(pageChip(if (isArabic) "جدول الشهر" else "Monthly", "tab:schedule", selectedTab == "schedule"))
                })
            }
        )
        put(
            pageBlock("field") {
                put("id", "library_search")
                put("inputType", "search")
                put(
                    "placeholder",
                    when {
                        selectedTab == "schedule" && isArabic -> "ابحث باليوم أو التاريخ الهجري..."
                        selectedTab == "schedule" -> "Filter by day or Hijri date..."
                        isArabic -> "ابحث في الأدعية والأحاديث..."
                        else -> "Search duas and hadiths..."
                    }
                )
                put("value", searchQuery)
                put("submitAction", "search")
                put("submitLabel", if (isArabic) "بحث" else "Search")
                if (searchQuery.isNotBlank()) {
                    put("secondaryAction", "clear_search")
                    put("secondaryLabel", if (isArabic) "مسح" else "Clear")
                }
            }
        )
        if (selectedTab == "schedule") {
            if (filteredSchedule.isEmpty()) {
                put(
                    pageBlock("empty") {
                        put(
                            "text",
                            if (isArabic) "لا توجد أيام مطابقة للبحث." else "No matching schedule days."
                        )
                    }
                )
            } else {
                put(
                    pageBlock("section") {
                        put(
                            "text",
                            if (isArabic) "مواقيت الـ ${filteredSchedule.size} يوماً القادمة (هجري وميلادي)"
                            else "Upcoming ${filteredSchedule.size}-Day Prayer Timetable"
                        )
                    }
                )
                filteredSchedule.forEach { day ->
                    val rowKey = "schedule_${day.dateKey}"
                    val isExpanded = expandedKey == rowKey || (expandedKey == null && day.isToday)
                    val fullTimes = listOf(
                        localizePrayerLabel("FAJR", isArabic) to day.fajr,
                        localizePrayerLabel("الشروق", isArabic) to day.sunrise,
                        localizePrayerLabel("DHUHR", isArabic) to day.dhuhr,
                        localizePrayerLabel("ASR", isArabic) to day.asr,
                        localizePrayerLabel("MAGHRIB", isArabic) to day.maghrib,
                        localizePrayerLabel("ISHA", isArabic) to day.isha
                    ).joinToString("  ·  ") { (label, t) -> "$label $t" }

                    put(
                        pageBlock("row") {
                            put("icon", "book")
                            put("title", "${day.dayOfWeekLabel} · ${day.hijriLabel}")
                            put(
                                "subtitle",
                                "${day.gregorianLabel} · ${localizePrayerLabel("FAJR", isArabic)} ${day.fajr} · ${localizePrayerLabel("MAGHRIB", isArabic)} ${day.maghrib}"
                            )
                            put(
                                "badge",
                                if (day.isToday) (if (isArabic) "اليوم" else "Today") else day.gregorianLabel
                            )
                            put("checked", day.isToday)
                            put("expanded", isExpanded)
                            put("detail", fullTimes)
                            put("action", "expand:$rowKey")
                        }
                    )
                }
            }
        } else if (items.isEmpty()) {
            put(
                pageBlock("empty") {
                    put(
                        "text",
                        if (isArabic) "لا توجد نتائج مطابقة." else "No matching entries."
                    )
                }
            )
        } else {
            items.forEach { item ->
                val itemKey = "${selectedTab}_${item.id}"
                val isExpanded = expandedKey == itemKey
                val hasSafeUrl = item.sourceUrl.isNotBlank() && isSafeExternalHttpsUrl(item.sourceUrl)
                put(
                    pageBlock("row") {
                        put("icon", if (selectedTab == "duas") "book" else "learn")
                        put("title", item.title)
                        put("subtitle", item.subtitle)
                        if (item.tag.isNotBlank()) put("badge", item.tag)
                        put("expanded", isExpanded)
                        put("detail", item.body)
                        if (item.reference.isNotBlank()) put("footnote", item.reference)
                        if (hasSafeUrl) {
                            put("detailAction", "source:$itemKey")
                            put("detailActionLabel", if (isArabic) "فتح المصدر والتحقق" else "Open source")
                        }
                        put("action", "expand:$itemKey")
                    }
                )
            }
        }
    }
    val headerSubtitle = when {
        selectedTab == "schedule" -> todayHijriDate
        isArabic -> "${items.size} مدخل · $todayHijriDate"
        else -> "${items.size} entries · $todayHijriDate"
    }
    return blocksPage(
        isArabic = isArabic,
        title = if (isArabic) "مكتبة السكينة" else "Quiet Library",
        subtitle = headerSubtitle,
        blocks = blocks
    )
}

@Composable
fun HtmlLibraryScreen(
    viewModel: DashboardViewModel,
    prayerViewModel: PrayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isArabic by viewModel.isArabic.collectAsState()
    val nextPrayerName by prayerViewModel.nextPrayerName.collectAsState()
    val nextPrayerTime by prayerViewModel.nextPrayerTime.collectAsState()
    val nextPrayerCountdown by prayerViewModel.nextPrayerCountdown.collectAsState()
    val nextPrayerProgress by prayerViewModel.nextPrayerProgress.collectAsState()
    val qiblaDirection by prayerViewModel.qiblaDirection.collectAsState()
    val prayerTimes by prayerViewModel.allPrayerTimes.collectAsState()
    val coordinates by prayerViewModel.coordinates.collectAsState()
    val hasCompassSensors by viewModel.hasCompassSensors.collectAsState()
    val hasOrientationReading by viewModel.hasOrientationReading.collectAsState()
    val rawAzimuth by viewModel.azimuth.collectAsState()
    // Quantize live heading updates to 3-degree steps to keep reading smooth while still responsive.
    val quantizedAzimuth = remember(rawAzimuth) { ((rawAzimuth.roundToInt() / 3) * 3).toFloat() }
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }

    val allData = remember(context) { loadLibraryData(context) }
    var selectedTab by remember { mutableStateOf("duas") }
    var searchQuery by remember { mutableStateOf("") }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var clearDraftSignal by remember { mutableIntStateOf(0) }

    val todayKey = LocalDate.now().toString()
    val todayHijriDate = remember(todayKey, isArabic) {
        PrayerScheduleHelper.formatHijriDate(LocalDate.now(), isArabic)
    }
    val monthlySchedule = remember(coordinates, todayKey, isArabic) {
        PrayerScheduleHelper.computeMonthlyPrayerSchedule(
            coordinates = coordinates ?: PrayerViewModel.DAMASCUS,
            startDate = LocalDate.now(),
            days = 30,
            isArabic = isArabic
        )
    }

    val displayedItems = remember(selectedTab, searchQuery, allData) {
        if (selectedTab == "schedule") {
            emptyList()
        } else {
            val source = allData[selectedTab].orEmpty()
            if (searchQuery.isBlank()) source
            else source.filter { item ->
                item.title.contains(searchQuery, ignoreCase = true) ||
                    item.body.contains(searchQuery, ignoreCase = true) ||
                    item.tag.contains(searchQuery, ignoreCase = true) ||
                    item.reference.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val payload = remember(
        isArabic, selectedTab, searchQuery, expandedKey, displayedItems,
        nextPrayerName, nextPrayerTime, nextPrayerCountdown, nextPrayerProgress,
        qiblaDirection, prayerTimes, hasCompassSensors, hasOrientationReading, quantizedAzimuth,
        todayHijriDate, monthlySchedule
    ) {
        buildLibraryPagePayload(
            isArabic = isArabic,
            selectedTab = selectedTab,
            searchQuery = searchQuery,
            expandedKey = expandedKey,
            items = displayedItems,
            nextPrayerName = nextPrayerName,
            nextPrayerTime = nextPrayerTime,
            nextPrayerCountdown = nextPrayerCountdown,
            nextPrayerProgress = nextPrayerProgress,
            qiblaDirection = qiblaDirection.toDouble(),
            allPrayerTimes = prayerTimes.toList(),
            hasCompassSensors = hasCompassSensors,
            hasOrientationReading = hasOrientationReading,
            azimuthDegrees = quantizedAzimuth,
            todayHijriDate = todayHijriDate,
            monthlySchedule = monthlySchedule
        )
    }

    NativePageScaffold(
        payload = payload,
        isAmber = isAmber,
        testTag = "native_library_screen",
        contentDescription = if (isArabic) "مكتبة السكينة" else "Quiet Library",
        onBack = onBack,
        clearDraftSignal = clearDraftSignal,
        onInput = { action, value ->
            if (action == "search") {
                searchQuery = value.trim()
                expandedKey = null
            }
        },
        onAction = { action ->
            when {
                action == "tab:duas" -> {
                    selectedTab = "duas"
                    searchQuery = ""
                    expandedKey = null
                    clearDraftSignal++
                }
                action == "tab:hadiths" -> {
                    selectedTab = "hadiths"
                    searchQuery = ""
                    expandedKey = null
                    clearDraftSignal++
                }
                action == "tab:schedule" -> {
                    selectedTab = "schedule"
                    searchQuery = ""
                    expandedKey = null
                    clearDraftSignal++
                }
                action == "clear_search" -> {
                    searchQuery = ""
                    clearDraftSignal++
                }
                action.startsWith("expand:") -> {
                    val key = action.removePrefix("expand:")
                    val isCurrentlyDefaultExpanded = selectedTab == "schedule" &&
                        expandedKey == null &&
                        key == "schedule_$todayKey"
                    expandedKey = if (expandedKey == key || isCurrentlyDefaultExpanded) "__none__" else key
                }
                action.startsWith("source:") -> {
                    val key = action.removePrefix("source:")
                    val item = displayedItems.firstOrNull { "${selectedTab}_${it.id}" == key }
                    val url = item?.sourceUrl.orEmpty()
                    if (isSafeExternalHttpsUrl(url)) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }
                }
            }
        }
    )
}

fun loadLibraryData(context: Context): Map<String, List<LibraryItem>> {
    return try {
        val json = JSONObject(
            context.assets.open("islamic_library.json")
                .bufferedReader()
                .use { it.readText() }
        )
        mapOf(
            "duas" to parseDuas(json.optJSONArray("duas")),
            "hadiths" to parseHadiths(json.optJSONArray("hadiths"))
        )
    } catch (error: Exception) {
        android.util.Log.e("A.SYRIA.Library", "Could not read the verified Islamic library asset", error)
        mapOf("duas" to emptyList(), "hadiths" to emptyList())
    }
}

private fun parseDuas(arr: JSONArray?): List<LibraryItem> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        val item = arr.optJSONObject(index) ?: return@mapNotNull null
        val arabic = item.optString("arabic").trim()
        if (arabic.isBlank()) return@mapNotNull null
        val source = item.optString("source").trim()
        val reference = item.optString("reference").trim()
        val occasion = item.optString("occasion", "دعاء").ifBlank { "دعاء" }

        LibraryItem(
            id = item.optInt("id", index),
            title = occasion,
            subtitle = listOf(source, reference).filter { it.isNotBlank() }.joinToString(" · "),
            body = arabic,
            tag = item.optString("grade").ifBlank {
                item.optString("kind").ifBlank { "دعاء" }
            },
            source = source,
            reference = reference,
            sourceUrl = item.optString("source_url").trim()
        )
    }.distinctBy { it.body to it.reference }
}

private fun parseHadiths(arr: JSONArray?): List<LibraryItem> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).mapNotNull { index ->
        val item = arr.optJSONObject(index) ?: return@mapNotNull null
        val arabic = item.optString("arabic").trim()
        if (arabic.isBlank()) return@mapNotNull null
        val narrator = item.optString("narrator").trim()
        val source = item.optString("source").trim()
        val reference = item.optString("reference").trim()
        val topic = item.optString("topic").ifBlank { arabic.take(48) }
        val meta = listOf(
            narrator.takeIf { it.isNotBlank() }?.let { "عن $it" },
            source.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" · ")

        LibraryItem(
            id = item.optInt("id", index),
            title = topic,
            subtitle = meta,
            body = arabic,
            tag = item.optString("grade").ifBlank { "لم تُسجَّل الدرجة" },
            source = source,
            reference = reference,
            sourceUrl = item.optString("source_url").trim()
        )
    }.distinctBy { it.body to it.reference }
}

