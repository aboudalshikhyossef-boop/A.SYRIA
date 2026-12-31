package com.example.habit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.habit.HabitConfig
import com.example.habit.HabitRamadanState
import com.example.habit.data.HabitProfile
import com.example.habit.data.RamadanCities
import com.example.habit.data.RamadanCity
import com.example.habit.domain.RamadanPeriod
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9SectionLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitRamadanConfirmCard(
    isArabic: Boolean,
    onYes: () -> Unit,
    onNotYet: () -> Unit,
    onOptOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_ramadan_confirm_card"),
        shape = V9NoteShape,
        borderWidth = 1.2.dp,
        activeTintColor = palette.b.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) "هل غدًا أول رمضان في بلدك؟" else "Is tomorrow the first day of Ramadan where you live?",
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "نعم" else "Yes",
                    isActive = true,
                    onClick = onYes,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("habit_ramadan_yes_button")
                )
                V9ActionPill(
                    label = if (isArabic) "ليس بعد" else "Not yet",
                    onClick = onNotYet,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("habit_ramadan_not_yet_button")
                )
                V9ActionPill(
                    label = if (isArabic) "لا أصوم" else "I don't fast",
                    onClick = onOptOut,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("habit_ramadan_opt_out_button")
                )
            }
        }
    }
}

@Composable
internal fun HabitEidConfirmCard(
    isArabic: Boolean,
    onYes: () -> Unit,
    onNotYet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_eid_confirm_card"),
        shape = V9NoteShape,
        borderWidth = 1.2.dp,
        activeTintColor = palette.b.copy(alpha = 0.12f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) "هل غدًا العيد؟" else "Is Eid tomorrow?",
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "نعم" else "Yes",
                    isActive = true,
                    onClick = onYes,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("habit_eid_yes_button")
                )
                V9ActionPill(
                    label = if (isArabic) "ليس بعد" else "Not yet",
                    onClick = onNotYet,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("habit_eid_not_yet_button")
                )
            }
        }
    }
}

@Composable
internal fun HabitMaghribConfirmCard(
    maghribHHmm: String,
    cityName: String,
    isArabic: Boolean,
    onConfirm: () -> Unit,
    onChangeCity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_maghrib_confirm_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        activeTintColor = palette.a.copy(alpha = 0.10f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) {
                    "وقت المغرب المحسوب هو $maghribHHmm، صحيح؟"
                } else {
                    "Calculated Maghrib time is $maghribHHmm — is that right?"
                },
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = cityName,
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "صحيح" else "Correct",
                    isActive = true,
                    onClick = onConfirm,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("habit_maghrib_confirm_yes")
                )
                V9ActionPill(
                    label = if (isArabic) "تعديل المدينة" else "Change city",
                    onClick = onChangeCity,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("habit_change_city_button")
                )
            }
        }
    }
}

@Composable
internal fun HabitRamadanBannerCard(
    nightIndex: Int,
    currentPeriod: RamadanPeriod?,
    maghribHHmm: String,
    fajrHHmm: String,
    cityName: String,
    autoConfirmed: Boolean,
    isArabic: Boolean,
    onChangeCity: () -> Unit,
    onOptionalQuitOffer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val isSilentNight = nightIndex <= HabitConfig.RAMADAN_SILENT_NIGHTS
    val periodText = currentPeriod?.let { p ->
        when (p) {
            RamadanPeriod.R1 -> if (isArabic) "R1 (0–2 س بعد المغرب)" else "R1 (0–2h after Maghrib)"
            RamadanPeriod.R2 -> if (isArabic) "R2 (2–5 س بعد المغرب)" else "R2 (2–5h after Maghrib)"
            RamadanPeriod.R3 -> if (isArabic) "R3 (حتى الفجر)" else "R3 (5h until Fajr)"
        }
    } ?: (if (isArabic) "ساعات النهار" else "Daytime hours")

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_ramadan_banner_card"),
        shape = V9NoteShape,
        borderWidth = 1.2.dp,
        bottomGlowColor = palette.b.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isArabic) {
                    "وضع رمضان · الليلة $nightIndex"
                } else {
                    "Ramadan mode · Night $nightIndex"
                },
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = if (isArabic) {
                    "المغرب $maghribHHmm · الفجر $fajrHHmm · $cityName"
                } else {
                    "Maghrib $maghribHHmm · Fajr $fajrHHmm · $cityName"
                },
                color = palette.ink,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp
            )
            Text(
                text = if (isSilentNight) {
                    if (isArabic) "الليالي الثلاث الأولى للقياس الهادئ فقط (دون عروض انتظار)."
                    else "First 3 nights are silent measurement only (no wait prompts)."
                } else {
                    periodText
                },
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp
            )
            if (autoConfirmed) {
                Text(
                    text = if (isArabic) {
                        "اعتُمد التاريخ الفلكي تلقائياً — يمكنك تعديله من إعدادات إيقاعي."
                    } else {
                        "Astronomical date adopted automatically — adjust anytime in Settings."
                    },
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 11.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "تعديل المدينة" else "City",
                    onClick = onChangeCity,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                )
                V9ActionPill(
                    label = if (isArabic) "فرصة توقف اختيارية" else "Optional quit date",
                    onClick = onOptionalQuitOffer,
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                )
            }
        }
    }
}

@Composable
internal fun HabitPostRamadanBannerCard(
    closedPostDays: Int,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_post_ramadan_banner_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        activeTintColor = palette.b.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isArabic) "ما بعد العيد · قياس 3 أيام" else "Post-Eid · 3-day check",
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = if (isArabic) {
                    "اكتمل $closedPostDays من ${HabitConfig.POST_RAMADAN_DAYS} أيام لإعادة ضبط الإيقاع بهدوء."
                } else {
                    "$closedPostDays of ${HabitConfig.POST_RAMADAN_DAYS} days completed to calmly recalibrate your pace."
                },
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HabitCityPickerSheet(
    selectedCityKey: String?,
    isArabic: Boolean,
    onSelectCity: (RamadanCity) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalV9Palette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) { RamadanCities.search(query) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bg,
        contentColor = palette.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isArabic) "اختيار المدينة لحساب المغرب والفجر" else "Select city for Maghrib & Fajr",
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        text = if (isArabic) "ابحث عن مدينة (دمشق، حلب، عمّان…)" else "Search city (Damascus, Aleppo, Amman…)",
                        color = palette.soft,
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.t1,
                    unfocusedTextColor = palette.ink,
                    focusedBorderColor = palette.b,
                    unfocusedBorderColor = palette.soft.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("habit_city_search_input")
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.key }) { city ->
                    val label = if (isArabic) city.nameAr else city.nameEn
                    val subtitle = if (city.isSyrian) {
                        if (isArabic) "سوريا" else "Syria"
                    } else {
                        if (isArabic) "عاصمة عربية" else "Arab capital"
                    }
                    V9PageRowCard(
                        icon = V9IconType.CLOCK,
                        title = label,
                        subtitle = subtitle,
                        isChecked = city.key == selectedCityKey,
                        onClick = { onSelectCity(city) },
                        modifier = Modifier.testTag("habit_city_${city.key}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitRamadanSettingsSection(
    profile: HabitProfile,
    isArabic: Boolean,
    onOpenCityPicker: () -> Unit,
    onManualRamadan: () -> Unit,
    onManualEid: () -> Unit,
    onManualNormal: () -> Unit
) {
    val palette = LocalV9Palette.current
    val currentCity = RamadanCities.findByKey(profile.manualCityKey) ?: RamadanCities.DEFAULT_CITY
    val cityLabel = if (isArabic) currentCity.nameAr else currentCity.nameEn

    V9SectionLabel(text = if (isArabic) "رمضان والعيد (تعديل يدوي)" else "Ramadan & Eid (manual override)")
    V9PageRowCard(
        icon = V9IconType.CLOCK,
        title = if (isArabic) "مدينة حساب المغرب والفجر" else "Maghrib & Fajr city",
        subtitle = if (isArabic) "$cityLabel · لإيقاعي فقط" else "$cityLabel · for My Rhythm only",
        onClick = onOpenCityPicker,
        modifier = Modifier.testTag("habit_settings_city_row")
    )

    if (profile.ramadanConfirmedAuto) {
        Text(
            text = if (isArabic) {
                "ملاحظة: اعتُمد التاريخ الفلكي تلقائياً؛ استخدم الأزرار أدناه لتصحيحه إن اختلف الهلال."
            } else {
                "Note: astronomical date was adopted automatically; adjust below if moon sighting differed."
            },
            color = palette.soft,
            fontFamily = V9Fonts.Alexandria,
            fontWeight = FontWeight.Light,
            fontSize = 11.sp
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        V9FilterChip(
            label = if (isArabic) "وضع رمضان" else "Ramadan",
            selected = profile.ramadanState == HabitRamadanState.RAMADAN,
            onClick = onManualRamadan,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("habit_manual_ramadan_chip")
        )
        V9FilterChip(
            label = if (isArabic) "ما بعد العيد" else "Post-Eid",
            selected = profile.ramadanState == HabitRamadanState.POST_RAMADAN,
            onClick = onManualEid,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("habit_manual_eid_chip")
        )
        V9FilterChip(
            label = if (isArabic) "الوضع العادي" else "Normal",
            selected = profile.ramadanState == HabitRamadanState.NONE ||
                profile.ramadanState.startsWith(HabitRamadanState.OPT_OUT_PREFIX),
            onClick = onManualNormal,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("habit_manual_normal_chip")
        )
    }
}
