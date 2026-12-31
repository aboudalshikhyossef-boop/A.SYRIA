package com.example.habit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.habit.system.HabitScheduleResolver
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ChipShape
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9NoteShape
import java.time.DayOfWeek

@Composable
internal fun HabitTimeStepperCard(
    label: String,
    minuteOfDay: Int,
    isArabic: Boolean,
    onMinuteChange: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9NoteShape,
        borderWidth = 1.05.dp,
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                V9GlassSurface(
                    shape = V9ChipShape,
                    borderWidth = 1.05.dp,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("${testTagPrefix}_minus"),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMinuteChange(HabitScheduleResolver.wrapMinuteOfDay(minuteOfDay - 15))
                    }
                ) {
                    Text(
                        text = if (isArabic) "-15 د" else "-15m",
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }

                Text(
                    text = HabitScheduleResolver.formatMinuteOfDay(minuteOfDay, isArabic),
                    color = palette.t1,
                    fontFamily = V9Fonts.ReemKufi,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                V9GlassSurface(
                    shape = V9ChipShape,
                    borderWidth = 1.05.dp,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("${testTagPrefix}_plus"),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMinuteChange(HabitScheduleResolver.wrapMinuteOfDay(minuteOfDay + 15))
                    }
                ) {
                    Text(
                        text = if (isArabic) "+15 د" else "+15m",
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                V9FilterChip(
                    label = if (isArabic) "-1 ساعة" else "-1h",
                    selected = false,
                    onClick = {
                        onMinuteChange(HabitScheduleResolver.wrapMinuteOfDay(minuteOfDay - 60))
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_minus_hour")
                )
                V9FilterChip(
                    label = if (isArabic) "+1 ساعة" else "+1h",
                    selected = false,
                    onClick = {
                        onMinuteChange(HabitScheduleResolver.wrapMinuteOfDay(minuteOfDay + 60))
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_plus_hour")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitOffDaysSelector(
    offDaysBitmask: Int,
    isArabic: Boolean,
    onToggleDay: (DayOfWeek) -> Unit,
    modifier: Modifier = Modifier
) {
    val days = listOf(
        DayOfWeek.FRIDAY to (if (isArabic) "الجمعة" else "Fri"),
        DayOfWeek.SATURDAY to (if (isArabic) "السبت" else "Sat"),
        DayOfWeek.SUNDAY to (if (isArabic) "الأحد" else "Sun"),
        DayOfWeek.MONDAY to (if (isArabic) "الاثنين" else "Mon"),
        DayOfWeek.TUESDAY to (if (isArabic) "الثلاثاء" else "Tue"),
        DayOfWeek.WEDNESDAY to (if (isArabic) "الأربعاء" else "Wed"),
        DayOfWeek.THURSDAY to (if (isArabic) "الخميس" else "Thu")
    )
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        days.forEach { (day, label) ->
            val selected = HabitScheduleResolver.isOffDay(day, offDaysBitmask)
            V9FilterChip(
                label = label,
                selected = selected,
                onClick = { onToggleDay(day) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("habit_offday_${day.value}")
            )
        }
    }
}
