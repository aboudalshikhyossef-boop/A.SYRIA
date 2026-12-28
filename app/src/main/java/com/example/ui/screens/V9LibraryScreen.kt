package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.prayer.PrayerScheduleHelper
import com.example.ui.v9.LocalV9BackdropState
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9ChipShape
import com.example.ui.v9.V9EmptyState
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassGaugeCard
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GlassTextField
import com.example.ui.v9.V9GradientText
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9IconWell
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9RowShape
import com.example.ui.v9.V9SectionLabel
import com.example.ui.v9.drawV9RotatingRim
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.PrayerViewModel
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val V9_LIBRARY_PREFS = "v9_library_prefs"
private const val KEY_FAVORITES = "favorite_entry_keys"
private const val KEY_TASBEEH_PRESET = "tasbeeh_preset_id"
private const val KEY_TASBEEH_COUNT = "tasbeeh_count"
private const val KEY_TASBEEH_TARGET = "tasbeeh_target"
private const val KEY_TASBEEH_TOTAL = "tasbeeh_total"
private const val KEY_TASBEEH_HAPTIC = "tasbeeh_haptic"

private data class TasbeehPreset(
    val id: String,
    val labelAr: String,
    val phraseAr: String,
    val labelEn: String,
    val defaultTarget: Int
)

private val TASBEEH_PRESETS = listOf(
    TasbeehPreset("subhanallah", "سبحان الله", "سُبْحَانَ اللَّهِ", "SubhanAllah", 33),
    TasbeehPreset("alhamdulillah", "الحمد لله", "الْحَمْدُ لِلَّهِ", "Alhamdulillah", 33),
    TasbeehPreset("allahuakbar", "الله أكبر", "اللَّهُ أَكْبَرُ", "Allahu Akbar", 33),
    TasbeehPreset("tahlil", "لا إله إلا الله", "لَا إِلَهَ إِلَّا اللَّهُ", "La ilaha illa Allah", 100),
    TasbeehPreset("istighfar", "أستغفر الله", "أَسْتَغْفِرُ اللَّهَ الْعَظِيمَ", "Astaghfirullah", 100),
    TasbeehPreset("salawat", "الصلاة على النبي ﷺ", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ", "Salawat ﷺ", 100)
)

private fun libraryFavKey(tab: String, item: LibraryItem): String =
    "$tab:${item.id}:${item.body.hashCode()}"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun V9LibraryScreen(
    viewModel: DashboardViewModel,
    prayerViewModel: PrayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember(context) {
        context.getSharedPreferences(V9_LIBRARY_PREFS, Context.MODE_PRIVATE)
    }

    val isArabic by viewModel.isArabic.collectAsState()
    val nextPrayerName by prayerViewModel.nextPrayerName.collectAsState()
    val nextPrayerTime by prayerViewModel.nextPrayerTime.collectAsState()
    val nextPrayerCountdown by prayerViewModel.nextPrayerCountdown.collectAsState()
    val nextPrayerProgress by prayerViewModel.nextPrayerProgress.collectAsState()
    val qiblaDirection by prayerViewModel.qiblaDirection.collectAsState()
    val prayerTimes by prayerViewModel.allPrayerTimes.collectAsState()
    val coordinates by prayerViewModel.coordinates.collectAsState()
    val selectedCityId by prayerViewModel.selectedCityId.collectAsState()
    val selectedCityOption = remember(selectedCityId) { PrayerViewModel.findCityOption(selectedCityId) }
    val hasCompassSensors by viewModel.hasCompassSensors.collectAsState()
    val hasOrientationReading by viewModel.hasOrientationReading.collectAsState()
    val rawAzimuth by viewModel.azimuth.collectAsState()
    val quantizedAzimuth = remember(rawAzimuth) { ((rawAzimuth.roundToInt() / 3) * 3).toFloat() }

    val allData = remember(context) { loadLibraryData(context) }
    var selectedTab by remember { mutableStateOf("duas") }
    var searchQuery by remember { mutableStateOf("") }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var showCityPicker by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    var favoriteKeys by remember(prefs) {
        mutableStateOf(prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet().orEmpty())
    }
    var tasbeehPresetId by remember(prefs) {
        mutableStateOf(prefs.getString(KEY_TASBEEH_PRESET, TASBEEH_PRESETS.first().id) ?: TASBEEH_PRESETS.first().id)
    }
    var tasbeehCount by remember(prefs) {
        mutableIntStateOf(prefs.getInt(KEY_TASBEEH_COUNT, 0).coerceAtLeast(0))
    }
    var tasbeehTarget by remember(prefs) {
        mutableIntStateOf(prefs.getInt(KEY_TASBEEH_TARGET, 33).coerceAtLeast(1))
    }
    var tasbeehTotal by remember(prefs) {
        mutableIntStateOf(prefs.getInt(KEY_TASBEEH_TOTAL, 0).coerceAtLeast(0))
    }
    var tasbeehHaptic by remember(prefs) {
        mutableStateOf(prefs.getBoolean(KEY_TASBEEH_HAPTIC, true))
    }

    fun toggleFavorite(tab: String, item: LibraryItem) {
        val k = libraryFavKey(tab, item)
        val updated = favoriteKeys.toMutableSet()
        val added = if (k in updated) {
            updated.remove(k)
            false
        } else {
            updated.add(k)
            true
        }
        favoriteKeys = updated
        prefs.edit().putStringSet(KEY_FAVORITES, updated).apply()
        toastMessage = when {
            added && isArabic -> "أُضيف إلى المفضلة."
            added -> "Added to favorites."
            isArabic -> "أُزيل من المفضلة."
            else -> "Removed from favorites."
        }
    }

    fun saveTasbeehState(
        presetId: String = tasbeehPresetId,
        count: Int = tasbeehCount,
        target: Int = tasbeehTarget,
        total: Int = tasbeehTotal,
        hapticEnabled: Boolean = tasbeehHaptic
    ) {
        tasbeehPresetId = presetId
        tasbeehCount = count
        tasbeehTarget = target
        tasbeehTotal = total
        tasbeehHaptic = hapticEnabled
        prefs.edit()
            .putString(KEY_TASBEEH_PRESET, presetId)
            .putInt(KEY_TASBEEH_COUNT, count)
            .putInt(KEY_TASBEEH_TARGET, target)
            .putInt(KEY_TASBEEH_TOTAL, total)
            .putBoolean(KEY_TASBEEH_HAPTIC, hapticEnabled)
            .apply()
    }

    val activePreset = remember(tasbeehPresetId) {
        TASBEEH_PRESETS.firstOrNull { it.id == tasbeehPresetId } ?: TASBEEH_PRESETS.first()
    }

    val todayKey = LocalDate.now().toString()
    val todayHijriDate = remember(todayKey, isArabic) {
        PrayerScheduleHelper.formatHijriDate(LocalDate.now(), isArabic)
    }
    val uiConfig = com.example.adaptive.LocalAdaptiveConfig.current
    val monthlySchedule = remember(coordinates, todayKey, isArabic, uiConfig.is12HourFormat) {
        PrayerScheduleHelper.computeMonthlyPrayerSchedule(
            coordinates = coordinates ?: PrayerViewModel.DAMASCUS,
            startDate = LocalDate.now(),
            days = 30,
            isArabic = isArabic,
            is12HourFormat = uiConfig.is12HourFormat
        )
    }

    val qiblaGuidance = remember(qiblaDirection, quantizedAzimuth, hasCompassSensors, hasOrientationReading, isArabic) {
        computeQiblaCompassGuidance(
            qiblaDegrees = qiblaDirection.toDouble(),
            azimuthDegrees = quantizedAzimuth,
            hasCompassSensors = hasCompassSensors,
            hasOrientationReading = hasOrientationReading,
            isArabic = isArabic
        )
    }

    val tabFavoriteCount = remember(selectedTab, allData, favoriteKeys) {
        if (selectedTab != "duas" && selectedTab != "hadiths") 0
        else allData[selectedTab].orEmpty().count { libraryFavKey(selectedTab, it) in favoriteKeys }
    }

    val displayedItems = remember(selectedTab, searchQuery, favoritesOnly, favoriteKeys, allData) {
        if (selectedTab != "duas" && selectedTab != "hadiths") emptyList()
        else {
            val source = allData[selectedTab].orEmpty()
            val favFiltered = if (favoritesOnly) {
                source.filter { libraryFavKey(selectedTab, it) in favoriteKeys }
            } else {
                source
            }
            val q = searchQuery.trim()
            if (q.isBlank()) favFiltered
            else favFiltered.filter { item ->
                item.title.contains(q, ignoreCase = true) ||
                    item.body.contains(q, ignoreCase = true) ||
                    item.tag.contains(q, ignoreCase = true) ||
                    item.reference.contains(q, ignoreCase = true)
            }
        }
    }

    val filteredSchedule = remember(monthlySchedule, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) monthlySchedule
        else monthlySchedule.filter { day ->
            day.hijriLabel.contains(q, ignoreCase = true) ||
                day.gregorianLabel.contains(q, ignoreCase = true) ||
                day.dayOfWeekLabel.contains(q, ignoreCase = true) ||
                day.dateKey.contains(q, ignoreCase = true)
        }
    }

    val displayNextPrayer = localizePrayerLabel(nextPrayerName, isArabic)
    val headerSubtitle = when {
        selectedTab == "tasbeeh" -> if (isArabic) "المسبحة الزجاجية · المجموع $tasbeehTotal" else "Glass Tasbeeh · Total $tasbeehTotal"
        selectedTab == "schedule" -> todayHijriDate
        isArabic -> "${displayedItems.size} مدخل · $todayHijriDate"
        else -> "${displayedItems.size} entries · $todayHijriDate"
    }

    V9PageScaffold(
        title = if (isArabic) "مكتبة السكينة" else "Quiet Library",
        subtitle = headerSubtitle,
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_library_screen",
        toastMessage = toastMessage,
        onDismissToast = { toastMessage = null }
    ) {
        item(key = "lib_gauge") {
            V9GlassGaugeCard(
                icon = V9IconType.CLOCK,
                percent = (nextPrayerProgress * 100f).roundToInt().coerceIn(0, 100),
                title = "$displayNextPrayer · $nextPrayerTime",
                subtitle = "$todayHijriDate · $nextPrayerCountdown · ${qiblaGuidance.summaryLabel}"
            )
        }

        item(key = "lib_qibla_dial") {
            V9QiblaCompassCard(
                guidance = qiblaGuidance,
                isArabic = isArabic
            )
        }

        if (prayerTimes.isNotEmpty()) {
            item(key = "lib_today_times") {
                val summary = prayerTimes.toList().joinToString("  ·  ") { (name, time) ->
                    "${localizePrayerLabel(name, isArabic)} $time"
                }
                V9NoteCard(
                    icon = V9IconType.CLOCK,
                    title = if (isArabic) "مواقيت اليوم · $todayHijriDate" else "Today · $todayHijriDate",
                    text = summary
                )
            }
        }

        item(key = "lib_city_selector") {
            val cityName = if (isArabic) selectedCityOption.nameAr else selectedCityOption.nameEn
            V9PageRowCard(
                icon = V9IconType.COMPASS,
                title = if (isArabic) "المدينة: $cityName" else "City: $cityName",
                subtitle = if (isArabic) {
                    "اضغط لاختيار مدينة يدوياً للمواقيت والقبلة أو العودة للوضع التلقائي"
                } else {
                    "Tap to choose a city manually for prayer times & Qibla or stay on Auto"
                },
                badge = if (selectedCityId == PrayerViewModel.CITY_AUTO_ID) {
                    if (isArabic) "تلقائي" else "Auto"
                } else {
                    if (isArabic) "يدوي" else "Manual"
                },
                isChecked = showCityPicker,
                onClick = { showCityPicker = !showCityPicker },
                modifier = Modifier.testTag("v9_lib_city_selector")
            )
        }

        if (showCityPicker) {
            item(key = "lib_city_chips") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PrayerViewModel.CITY_OPTIONS.forEach { city ->
                        V9FilterChip(
                            label = if (isArabic) city.nameAr else city.nameEn,
                            selected = selectedCityId == city.id,
                            onClick = {
                                prayerViewModel.selectCity(city.id)
                                showCityPicker = false
                            },
                            modifier = Modifier.testTag("v9_city_${city.id}")
                        )
                    }
                }
            }
        }

        item(key = "lib_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9FilterChip(
                    label = if (isArabic) "الأدعية" else "Duas",
                    selected = selectedTab == "duas",
                    onClick = {
                        selectedTab = "duas"
                        searchQuery = ""
                        expandedKey = null
                    },
                    modifier = Modifier.testTag("v9_lib_tab_duas")
                )
                V9FilterChip(
                    label = if (isArabic) "الأحاديث" else "Hadiths",
                    selected = selectedTab == "hadiths",
                    onClick = {
                        selectedTab = "hadiths"
                        searchQuery = ""
                        expandedKey = null
                    },
                    modifier = Modifier.testTag("v9_lib_tab_hadiths")
                )
                V9FilterChip(
                    label = if (isArabic) "المسبحة" else "Tasbeeh",
                    selected = selectedTab == "tasbeeh",
                    onClick = {
                        selectedTab = "tasbeeh"
                        expandedKey = null
                    },
                    modifier = Modifier.testTag("v9_lib_tab_tasbeeh")
                )
                V9FilterChip(
                    label = if (isArabic) "جدول الشهر" else "Monthly",
                    selected = selectedTab == "schedule",
                    onClick = {
                        selectedTab = "schedule"
                        searchQuery = ""
                        expandedKey = null
                    },
                    modifier = Modifier.testTag("v9_lib_tab_schedule")
                )
            }
        }

        if (selectedTab != "tasbeeh") {
            item(key = "lib_search") {
                val palette = LocalV9Palette.current
                V9GlassTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        expandedKey = null
                    },
                    placeholder = when {
                        selectedTab == "schedule" && isArabic -> "ابحث باليوم أو التاريخ الهجري..."
                        selectedTab == "schedule" -> "Filter by day or Hijri date..."
                        isArabic -> "ابحث في الأدعية والأحاديث..."
                        else -> "Search duas and hadiths..."
                    },
                    trailing = if (searchQuery.isNotBlank()) {
                        {
                            Text(
                                text = if (isArabic) "مسح" else "Clear",
                                color = palette.t2,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { searchQuery = "" }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    } else null
                )
            }
        }

        if (selectedTab == "duas" || selectedTab == "hadiths") {
            item(key = "lib_favorites_filter") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    V9FilterChip(
                        label = if (isArabic) "الكل" else "All",
                        selected = !favoritesOnly,
                        onClick = { favoritesOnly = false },
                        modifier = Modifier.testTag("v9_lib_filter_all")
                    )
                    V9FilterChip(
                        label = if (isArabic) "★ المفضلة ($tabFavoriteCount)" else "★ Favorites ($tabFavoriteCount)",
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        modifier = Modifier.testTag("v9_lib_filter_favs")
                    )
                }
            }
        }

        when (selectedTab) {
            "tasbeeh" -> {
                item(key = "tasbeeh_presets") {
                    V9SectionLabel(if (isArabic) "اختر الذكر" else "Choose Dhikr")
                }
                item(key = "tasbeeh_preset_chips") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TASBEEH_PRESETS.forEach { preset ->
                            V9FilterChip(
                                label = if (isArabic) preset.labelAr else preset.labelEn,
                                selected = tasbeehPresetId == preset.id,
                                onClick = {
                                    saveTasbeehState(
                                        presetId = preset.id,
                                        count = 0,
                                        target = preset.defaultTarget
                                    )
                                },
                                modifier = Modifier.testTag("v9_tasbeeh_preset_${preset.id}")
                            )
                        }
                    }
                }
                item(key = "tasbeeh_target_chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(33, 99, 100).forEach { targetValue ->
                            V9FilterChip(
                                label = if (isArabic) "الهدف $targetValue" else "Target $targetValue",
                                selected = tasbeehTarget == targetValue,
                                onClick = { saveTasbeehState(target = targetValue) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("v9_tasbeeh_target_$targetValue")
                            )
                        }
                    }
                }
                item(key = "tasbeeh_orb") {
                    V9TasbeehOrbCard(
                        phraseAr = activePreset.phraseAr,
                        subtitleEn = activePreset.labelEn,
                        count = tasbeehCount,
                        target = tasbeehTarget,
                        total = tasbeehTotal,
                        isArabic = isArabic,
                        onTap = {
                            val nextTotal = tasbeehTotal + 1
                            val rawNext = tasbeehCount + 1
                            val completedRound = rawNext >= tasbeehTarget
                            val finalCount = if (completedRound) 0 else rawNext
                            if (tasbeehHaptic) {
                                haptic.performHapticFeedback(
                                    if (completedRound) HapticFeedbackType.LongPress
                                    else HapticFeedbackType.TextHandleMove
                                )
                            }
                            saveTasbeehState(count = finalCount, total = nextTotal)
                            if (completedRound) {
                                toastMessage = if (isArabic) {
                                    "تقبّل الله · أتممت $tasbeehTarget من ${activePreset.labelAr}"
                                } else {
                                    "Completed $tasbeehTarget of ${activePreset.labelEn}"
                                }
                            }
                        }
                    )
                }
                item(key = "tasbeeh_controls") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        V9ActionPill(
                            label = if (isArabic) "تصفير الدورة" else "Reset Round",
                            onClick = { saveTasbeehState(count = 0) },
                            modifier = Modifier.testTag("v9_tasbeeh_reset_round")
                        )
                        V9ActionPill(
                            label = if (isArabic) "تصفير المجموع" else "Reset Total",
                            onClick = { saveTasbeehState(count = 0, total = 0) },
                            modifier = Modifier.testTag("v9_tasbeeh_reset_total")
                        )
                        V9ActionPill(
                            label = if (isArabic) {
                                if (tasbeehHaptic) "الاهتزاز: مفعّل" else "الاهتزاز: متوقف"
                            } else {
                                if (tasbeehHaptic) "Haptic: On" else "Haptic: Off"
                            },
                            isActive = tasbeehHaptic,
                            onClick = { saveTasbeehState(hapticEnabled = !tasbeehHaptic) },
                            modifier = Modifier.testTag("v9_tasbeeh_haptic")
                        )
                    }
                }
            }

            "schedule" -> {
                if (filteredSchedule.isEmpty()) {
                    item(key = "lib_schedule_empty") {
                        V9EmptyState(
                            text = if (isArabic) "لا توجد أيام مطابقة للبحث." else "No matching schedule days."
                        )
                    }
                } else {
                    item(key = "lib_schedule_label") {
                        V9SectionLabel(
                            if (isArabic) "مواقيت الـ ${filteredSchedule.size} يوماً القادمة (هجري وميلادي)"
                            else "Upcoming ${filteredSchedule.size}-Day Prayer Timetable"
                        )
                    }
                    items(items = filteredSchedule, key = { it.dateKey }) { day ->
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

                        V9PageRowCard(
                            icon = V9IconType.CLOCK,
                            title = "${day.dayOfWeekLabel} · ${day.hijriLabel}",
                            subtitle = "${day.gregorianLabel} · ${localizePrayerLabel("FAJR", isArabic)} ${day.fajr} · ${localizePrayerLabel("MAGHRIB", isArabic)} ${day.maghrib}",
                            badge = if (day.isToday) (if (isArabic) "اليوم" else "Today") else day.gregorianLabel,
                            isChecked = day.isToday,
                            isExpanded = isExpanded,
                            detail = fullTimes,
                            onClick = {
                                val isDefaultExpanded = expandedKey == null && day.isToday
                                expandedKey = if (expandedKey == rowKey || isDefaultExpanded) "__none__" else rowKey
                            }
                        )
                    }
                }
            }

            else -> {
                if (displayedItems.isEmpty()) {
                    item(key = "lib_empty") {
                        V9EmptyState(
                            text = when {
                                favoritesOnly && isArabic -> "لا توجد عناصر محفوظة في المفضلة بعد. اضغط على ★ لإضافة أدعية أو أحاديث."
                                favoritesOnly -> "No favorites saved yet. Tap ★ on any entry to save it."
                                isArabic -> "لا توجد نتائج مطابقة."
                                else -> "No matching entries."
                            }
                        )
                    }
                } else {
                    items(items = displayedItems, key = { "${selectedTab}_${it.id}_${it.body.hashCode()}" }) { item ->
                        val itemKey = "${selectedTab}_${item.id}_${item.body.hashCode()}"
                        val isExpanded = expandedKey == itemKey
                        val isFavorite = libraryFavKey(selectedTab, item) in favoriteKeys
                        val hasSafeUrl = item.sourceUrl.isNotBlank() && isSafeExternalHttpsUrl(item.sourceUrl)
                        V9LibraryEntryCard(
                            icon = if (selectedTab == "duas") V9IconType.BOOK else V9IconType.NOTE,
                            item = item,
                            isFavorite = isFavorite,
                            isExpanded = isExpanded,
                            isArabic = isArabic,
                            onToggleFavorite = { toggleFavorite(selectedTab, item) },
                            onCopy = {
                                val fullCopy = buildString {
                                    append(item.title)
                                    append("\n\n")
                                    append(item.body)
                                    if (item.reference.isNotBlank()) {
                                        append("\n\n— ")
                                        append(item.reference)
                                    }
                                }
                                clipboard.setText(AnnotatedString(fullCopy))
                                toastMessage = if (isArabic) "تم نسخ النص." else "Text copied."
                            },
                            onOpenSource = if (hasSafeUrl) {
                                {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.sourceUrl)))
                                    }
                                }
                            } else null,
                            onClick = { expandedKey = if (isExpanded) null else itemKey }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun V9LibraryEntryCard(
    icon: V9IconType,
    item: LibraryItem,
    isFavorite: Boolean,
    isExpanded: Boolean,
    isArabic: Boolean,
    onToggleFavorite: () -> Unit,
    onCopy: () -> Unit,
    onOpenSource: (() -> Unit)?,
    onClick: () -> Unit
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    V9GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = V9RowShape,
        borderWidth = 1.15.dp,
        bottomGlowColor = if (isFavorite) palette.b else null,
        activeTintColor = if (isFavorite) palette.b.copy(alpha = 0.08f) else null,
        contentAlignment = Alignment.CenterStart,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        clickRole = Role.Button,
        pressScale = 0.975f
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9IconWell(icon = icon, isChecked = isFavorite)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = item.title,
                            color = if (isFavorite) palette.t1 else palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = if (isExpanded) 4 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.tag.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(V9ChipShape)
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.tag,
                                    color = palette.t2,
                                    fontFamily = V9Fonts.Alexandria,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (item.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.5.sp,
                            maxLines = if (isExpanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val favInteraction = remember { MutableInteractionSource() }
                val favPressed by favInteraction.collectIsPressedAsState()
                val favScale by animateFloatAsState(
                    targetValue = if (favPressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = 520f),
                    label = "v9_lib_fav_scale"
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .graphicsLayer(scaleX = favScale, scaleY = favScale)
                        .clip(CircleShape)
                        .background(if (favPressed) palette.b.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable(
                            interactionSource = favInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite()
                            }
                        )
                        .testTag("v9_lib_fav_btn_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isArabic) "تبديل المفضلة" else "Toggle favorite",
                        tint = if (isFavorite) palette.b else palette.soft.copy(alpha = 0.72f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = item.body,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.5.sp,
                        lineHeight = 22.sp
                    )
                    if (item.reference.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.reference,
                            color = palette.soft.copy(alpha = 0.85f),
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        V9ActionPill(
                            label = if (isArabic) "نسخ" else "Copy",
                            onClick = onCopy,
                            modifier = Modifier.testTag("v9_lib_copy_${item.id}")
                        )
                        V9ActionPill(
                            label = if (isFavorite) {
                                if (isArabic) "إزالة من المفضلة" else "Unfavorite"
                            } else {
                                if (isArabic) "إضافة للمفضلة" else "Favorite"
                            },
                            isActive = isFavorite,
                            onClick = onToggleFavorite
                        )
                        if (onOpenSource != null) {
                            V9ActionPill(
                                label = if (isArabic) "فتح المصدر والتحقق" else "Open source",
                                onClick = onOpenSource
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun V9TasbeehOrbCard(
    phraseAr: String,
    subtitleEn: String,
    count: Int,
    target: Int,
    total: Int,
    isArabic: Boolean,
    onTap: () -> Unit
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    val interactionSource = remember { MutableInteractionSource() }
    val targetFraction = (count.toFloat() / target.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "v9_tasbeeh_progress"
    )
    val orbScale by animateFloatAsState(
        targetValue = if (count == 0) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium),
        label = "v9_tasbeeh_scale"
    )

    V9GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = V9RowShape,
        borderWidth = 1.2.dp,
        bottomGlowColor = palette.b
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            V9GradientText(
                text = phraseAr,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = V9Fonts.ReemKufi,
                textAlign = TextAlign.Center
            )
            if (!isArabic) {
                Text(
                    text = subtitleEn,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(220.dp)
                    .graphicsLayer(scaleX = orbScale, scaleY = orbScale)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onTap
                    )
                    .semantics {
                        contentDescription = if (isArabic) {
                            "زر المسبحة: $count من $target"
                        } else {
                            "Tasbeeh counter: $count of $target"
                        }
                    }
                    .testTag("v9_tasbeeh_orb"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    val inset = strokePx / 2f + 4.dp.toPx()
                    val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)

                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to palette.a.copy(alpha = 0.24f),
                            0.72f to palette.c.copy(alpha = 0.14f),
                            1.0f to Color.Transparent
                        ),
                        radius = size.minDimension * 0.46f
                    )

                    drawV9RotatingRim(
                        shape = CircleShape,
                        borderWidth = 1.4.dp,
                        palette = palette,
                        angleDeg = backdropState?.prismAngle ?: 210f,
                        alphaScale = 0.85f
                    )

                    drawArc(
                        color = Color.White.copy(alpha = 0.12f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )

                    if (animatedFraction > 0.002f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                0.0f to palette.b,
                                0.45f to palette.t2,
                                0.85f to palette.a,
                                1.0f to palette.b
                            ),
                            startAngle = -90f,
                            sweepAngle = 360f * animatedFraction,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    V9GradientText(
                        text = count.toString(),
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = V9Fonts.ReemKufi
                    )
                    Text(
                        text = "$count / $target",
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (isArabic) "اضغط للتسبيح" else "Tap to count",
                        color = palette.t2.copy(alpha = 0.88f),
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = if (isArabic) "المجموع التراكمي: $total" else "Cumulative total: $total",
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
private fun V9QiblaCompassCard(
    guidance: QiblaCompassGuidance,
    isArabic: Boolean
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    val targetNeedleAngle = (guidance.deltaDegrees ?: guidance.qiblaDegrees).toFloat()
    val animatedNeedle by animateFloatAsState(
        targetValue = targetNeedleAngle,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
        label = "v9_qibla_needle"
    )

    V9GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = if (isArabic) {
                    "بوصلة القبلة ${guidance.qiblaDegrees} درجة"
                } else {
                    "Qibla compass ${guidance.qiblaDegrees} degrees"
                }
            },
        shape = V9RowShape,
        borderWidth = 1.2.dp,
        bottomGlowColor = if (guidance.isAligned) palette.b else palette.a
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(92.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = size.minDimension / 2f - 4.dp.toPx()

                    drawV9RotatingRim(
                        shape = CircleShape,
                        borderWidth = 1.3.dp,
                        palette = palette,
                        angleDeg = backdropState?.prismAngle ?: 200f,
                        alphaScale = if (guidance.isAligned) 0.92f else 0.72f
                    )

                    var deg = 0
                    while (deg < 360) {
                        val rad = deg * (PI / 180.0)
                        val isMajor = deg % 90 == 0
                        val innerR = r - (if (isMajor) 8.dp else 4.dp).toPx()
                        drawLine(
                            color = palette.t2.copy(alpha = if (isMajor) 0.70f else 0.28f),
                            start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                            end = Offset(cx + (cos(rad) * r).toFloat(), cy + (sin(rad) * r).toFloat()),
                            strokeWidth = (if (isMajor) 1.4.dp else 0.85.dp).toPx(),
                            cap = StrokeCap.Round
                        )
                        deg += 15
                    }

                    rotate(degrees = animatedNeedle, pivot = Offset(cx, cy)) {
                        val needlePath = Path().apply {
                            moveTo(cx, cy - r * 0.72f)
                            lineTo(cx + 6.dp.toPx(), cy)
                            lineTo(cx - 6.dp.toPx(), cy)
                            close()
                        }
                        drawPath(
                            path = needlePath,
                            brush = Brush.verticalGradient(
                                0.0f to if (guidance.isAligned) Color.White else palette.t1,
                                1.0f to palette.b
                            )
                        )
                        drawLine(
                            color = palette.soft.copy(alpha = 0.55f),
                            start = Offset(cx, cy),
                            end = Offset(cx, cy + r * 0.52f),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    drawCircle(
                        color = if (guidance.isAligned) palette.b else palette.t1,
                        radius = 4.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = palette.bg,
                        radius = 1.6.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                V9GradientText(
                    text = if (isArabic) "بوصلة القبلة الحية (${guidance.qiblaDegrees}°)"
                    else "Live Qibla Compass (${guidance.qiblaDegrees}°)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.ReemKufi,
                    textAlign = TextAlign.Start
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = guidance.summaryLabel,
                    color = if (guidance.isAligned) palette.b else palette.t1,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = guidance.detailLabel,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}
