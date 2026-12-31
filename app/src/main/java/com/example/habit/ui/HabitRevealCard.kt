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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.habit.domain.GapQuestionType
import com.example.habit.domain.PacePeriod
import com.example.habit.domain.PaceStats
import com.example.habit.domain.PendingGapQuestion
import com.example.habit.system.HabitScheduleResolver
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9ArchShape
import com.example.ui.v9.V9ChipShape
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9HangingLantern
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9PageRowCard
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitPendingGapQuestionCard(
    question: PendingGapQuestion,
    isArabic: Boolean,
    onAnswerSlept: (Boolean) -> Unit,
    onAnswerForgotten: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val t1 = formatEpochMinute(question.prevAtEpochMs, question.prevZoneOffsetSec, isArabic)
    val t2 = formatEpochMinute(question.nextAtEpochMs, question.nextZoneOffsetSec, isArabic)

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_pending_gap_${question.type.name}"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        activeTintColor = palette.a.copy(alpha = 0.08f),
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (question.type == GapQuestionType.DID_YOU_SLEEP) {
                Text(
                    text = if (isArabic) {
                        "هل نمت بين $t1 و$t2؟"
                    } else {
                        "Did you sleep between $t1 and $t2?"
                    },
                    color = palette.t1,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    V9ActionPill(
                        label = if (isArabic) "نعم" else "Yes",
                        isActive = true,
                        onClick = { onAnswerSlept(true) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("habit_gap_yes_${question.prevEventId}")
                    )
                    V9ActionPill(
                        label = if (isArabic) "لا" else "No",
                        onClick = { onAnswerSlept(false) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("habit_gap_no_${question.prevEventId}")
                    )
                }
            } else {
                Text(
                    text = if (isArabic) {
                        "هل فاتك تسجيل سجائر بين هذين اليومين؟"
                    } else {
                        "Did you miss logging cigarettes between these two days?"
                    },
                    color = palette.t1,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "0" to (if (isArabic) "لا" else "No"),
                        "1-2" to "1–2",
                        "3-5" to "3–5",
                        "6+" to (if (isArabic) "أكثر" else "More")
                    ).forEach { (bucket, label) ->
                        V9FilterChip(
                            label = label,
                            selected = false,
                            onClick = { onAnswerForgotten(bucket) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("habit_forgotten_${question.prevEventId}_$bucket")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HabitRhythmRevealCard(
    stats: PaceStats,
    isMediumConfidence: Boolean,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_rhythm_reveal_card"),
        shape = V9ArchShape,
        borderWidth = 1.35.dp,
        bottomGlowColor = palette.b,
        activeTintColor = palette.b.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            V9HangingLantern(
                isLit = true,
                extraDrop = 6f,
                width = 48.dp
            )

            Text(
                text = if (isArabic) "اكتملت خريطة إيقاعك" else "Your rhythm map is ready",
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                textAlign = TextAlign.Center
            )

            if (isMediumConfidence) {
                V9GlassSurface(
                    shape = V9ChipShape,
                    borderWidth = 1.dp,
                    activeTintColor = palette.c.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = if (isArabic) "ثقة متوسطة" else "Medium confidence",
                        color = palette.t2,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = if (isArabic) {
                    "نظرة هادئة على إيقاعك الطبيعي كما سجلته بنفسك."
                } else {
                    "A calm view of your natural rhythm from the days you logged."
                },
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(2.dp))

            V9PageRowCard(
                icon = V9IconType.SPARK,
                title = if (isArabic) "أكثر فترة تدخن فيها" else "Peak smoking period",
                subtitle = formatPeriodLabel(stats.peakPeriod, isArabic)
            )
            V9PageRowCard(
                icon = V9IconType.CLOCK,
                title = if (isArabic) "أهدأ فترة عندك" else "Calmest period",
                subtitle = formatPeriodLabel(stats.calmestPeriod, isArabic)
            )
            V9PageRowCard(
                icon = V9IconType.CHECK,
                title = if (isArabic) "أطول فاصل طبيعي صمدت فيه" else "Longest natural gap",
                subtitle = formatDurationLabel(stats.longestNaturalGapMs, isArabic)
            )
            V9PageRowCard(
                icon = V9IconType.COMPASS,
                title = if (isArabic) "أيام الدوام مقابل أيام العطلة" else "Workdays vs days off",
                subtitle = formatWorkVsOffComparison(
                    workdayMin = stats.workdayMedianMin,
                    offDayMin = stats.offDayMedianMin,
                    isArabic = isArabic
                )
            )
        }
    }
}

@Composable
internal fun HabitLoggingHelpCard(
    isArabic: Boolean,
    onRequestAddTile: () -> Unit,
    onEnableNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_logging_help_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        activeTintColor = palette.a.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) {
                    "نريد أن نجعل التسجيل أسهل عليك"
                } else {
                    "Want help making logging easier?"
                },
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = if (isArabic) {
                    "لا بأس أبداً إن فاتك بعض الأيام. يمكنك تفعيل الإشعار الهادئ أو إضافة الزر السريع لتسجل بلمسة واحدة."
                } else {
                    "No worries if a few days were missed. Enable the quiet notification or add the Quick Settings tile for one-tap logging."
                },
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "تفعيل الإشعار" else "Enable notice",
                    isActive = true,
                    onClick = onEnableNotification,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                )
                V9ActionPill(
                    label = if (isArabic) "إضافة الزر السريع" else "Add Quick Tile",
                    onClick = onRequestAddTile,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                )
            }
        }
    }
}

private fun formatEpochMinute(epochMs: Long, zoneOffsetSec: Int, isArabic: Boolean): String {
    val offset = ZoneOffset.ofTotalSeconds(zoneOffsetSec)
    val ldt = Instant.ofEpochMilli(epochMs).atOffset(offset).toLocalDateTime()
    return HabitScheduleResolver.formatMinuteOfDay(ldt.hour * 60 + ldt.minute, isArabic)
}

private fun formatPeriodLabel(period: PacePeriod?, isArabic: Boolean): String = when (period) {
    PacePeriod.P1 -> if (isArabic) "أول 4 ساعات بعد الاستيقاظ" else "First 4h after waking"
    PacePeriod.P2 -> if (isArabic) "4 إلى 8 ساعات بعد الاستيقاظ" else "4–8h after waking"
    PacePeriod.P3 -> if (isArabic) "8 إلى 12 ساعة بعد الاستيقاظ" else "8–12h after waking"
    PacePeriod.P4 -> if (isArabic) "بعد أكثر من 12 ساعة من الاستيقاظ" else "12h+ after waking"
    null -> if (isArabic) "تتضح مع المزيد من التسجيلات" else "Becomes clearer with more logs"
}

private fun formatDurationLabel(durationMs: Long, isArabic: Boolean): String {
    if (durationMs <= 0L) {
        return if (isArabic) "لا توجد بيانات كافية بعد" else "Not enough data yet"
    }
    val totalMinutes = (durationMs / 60_000L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (isArabic) {
        when {
            hours > 0 && minutes > 0 -> "$hours س و$minutes د"
            hours > 0 -> "$hours ساعة"
            else -> "$minutes دقيقة"
        }
    } else {
        when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }
}

private fun formatWorkVsOffComparison(
    workdayMin: Int?,
    offDayMin: Int?,
    isArabic: Boolean
): String {
    val workText = workdayMin?.let {
        if (isArabic) "$it د" else "${it}m"
    } ?: if (isArabic) "—" else "—"
    val offText = offDayMin?.let {
        if (isArabic) "$it د" else "${it}m"
    } ?: if (isArabic) "—" else "—"

    return if (isArabic) {
        "الدوام: $workText · العطلة: $offText (الوسيط بين السجائر)"
    } else {
        "Workdays: $workText · Days off: $offText (median gap)"
    }
}
