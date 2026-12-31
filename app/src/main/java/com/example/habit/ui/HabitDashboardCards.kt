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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.habit.data.DelayOffer
import com.example.habit.domain.DelayOfferEngine
import com.example.habit.domain.PacePeriod
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9ArchShape
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PillButtonShape

@Composable
internal fun HabitPhaseMetricsCard(
    todayCount: Int,
    baselineMedianCount: Int?,
    successRatePercent: Int?,
    longestWaitMin: Int,
    activePeriods: Set<PacePeriod>,
    delayMinByPeriod: Map<PacePeriod, Int>,
    phaseLabel: String,
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val baselineText = baselineMedianCount?.toString() ?: "—"
    val rateText = successRatePercent?.let { "$it%" } ?: "—"
    val longestText = if (longestWaitMin > 0) {
        if (isArabic) "$longestWaitMin د" else "${longestWaitMin}m"
    } else {
        "—"
    }
    val periodsSummary = if (activePeriods.isEmpty()) {
        if (isArabic) "تُحدَّد تدريجياً" else "Selected gradually"
    } else {
        activePeriods.sortedBy { it.ordinal }.joinToString(" · ") { p ->
            val target = delayMinByPeriod[p] ?: HabitConfig.MIN_DELAY_MIN
            if (isArabic) "${p.name}: $target د" else "${p.name}: ${target}m"
        }
    }

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_phase_metrics_card"),
        shape = V9NoteShape,
        borderWidth = 1.15.dp,
        bottomGlowColor = palette.b.copy(alpha = 0.6f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = phaseLabel,
                color = palette.t2,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Text(
                text = if (isArabic) {
                    "اليوم: $todayCount · خط الأساس: $baselineText"
                } else {
                    "Today: $todayCount · Baseline: $baselineText"
                },
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniPill(
                    label = if (isArabic) "نسبة السيطرة" else "Control rate",
                    value = rateText,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniPill(
                    label = if (isArabic) "أطول انتظار" else "Longest wait",
                    value = longestText,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = if (isArabic) "الفترات النشطة: $periodsSummary" else "Active periods: $periodsSummary",
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun MetricMiniPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier,
        shape = V9NoteShape,
        borderWidth = 0.95.dp,
        activeTintColor = palette.a.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
            Text(
                text = label,
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun HabitWaitWithMeCard(
    activeOffer: DelayOffer?,
    remainingSeconds: Int,
    targetDelayMin: Int,
    reason: String?,
    copingChoices: String?,
    isArabic: Boolean,
    onStartWait: () -> Unit,
    onRefuseWait: () -> Unit,
    onLogAfterWait: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    if (activeOffer == null) {
        V9GlassSurface(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .testTag("habit_wait_with_me_button"),
            shape = V9PillButtonShape,
            borderWidth = 1.25.dp,
            activeTintColor = palette.a.copy(alpha = 0.16f),
            bottomGlowColor = palette.a,
            onClick = onStartWait
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                V9GlassIcon(type = V9IconType.CLOCK, size = 24.dp)
                Column {
                    Text(
                        text = if (isArabic) "انتظر معي ($targetDelayMin د)" else "Wait with me (${targetDelayMin}m)",
                        color = palette.t1,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = if (isArabic) {
                            "ابدأ مؤقت هدوء عند لحظة الرغبة"
                        } else {
                            "Start a calm timer right when the urge arrives"
                        },
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 11.sp
                    )
                }
            }
        }
    } else {
        val mins = (remainingSeconds / 60).coerceAtLeast(0)
        val secs = (remainingSeconds % 60).coerceAtLeast(0)
        val timeText = String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        val tips = remember(copingChoices, isArabic) {
            DelayOfferEngine.copingSuggestions(copingChoices, isArabic)
        }
        val tipIndex = if (tips.isNotEmpty()) ((remainingSeconds / 20) % tips.size).coerceAtLeast(0) else 0
        val currentTip = tips.getOrNull(tipIndex).orEmpty()

        V9GlassSurface(
            modifier = modifier
                .fillMaxWidth()
                .testTag("habit_active_countdown_card"),
            shape = V9ArchShape,
            borderWidth = 1.35.dp,
            activeTintColor = palette.b.copy(alpha = 0.12f),
            bottomGlowColor = palette.b
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (remainingSeconds > 0) {
                        if (isArabic) "انتظار هادئ" else "Calm waiting"
                    } else {
                        if (isArabic) "أتممت وقت الانتظار" else "Wait window completed"
                    },
                    color = palette.t2,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                Text(
                    text = timeText,
                    color = palette.t1,
                    fontFamily = V9Fonts.ReemKufi,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp
                )
                if (!reason.isNullOrBlank()) {
                    Text(
                        text = reason,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                if (currentTip.isNotBlank()) {
                    Text(
                        text = currentTip,
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    V9ActionPill(
                        label = if (isArabic) "لن أنتظر" else "Skip wait",
                        onClick = onRefuseWait,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("habit_refuse_wait_button")
                    )
                    V9ActionPill(
                        label = if (isArabic) "انتظرت — سجّل" else "Waited — log",
                        isActive = true,
                        onClick = onLogAfterWait,
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("habit_log_after_wait_button")
                    )
                }
            }
        }
    }
}

@Composable
internal fun HabitQuitOfferCard(
    isArabic: Boolean,
    onSelectQuitDaysAhead: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    var daysAhead by remember { mutableIntStateOf(HabitConfig.QUIT_DEFAULT_DAYS_AHEAD) }
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_quit_offer_card"),
        shape = V9NoteShape,
        borderWidth = 1.05.dp,
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (isArabic) "خطوة اختيارية: تحديد تاريخ للتوقف" else "Optional: choose a quit date",
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
            Text(
                text = if (isArabic) {
                    "لا يُفرض عليك ذلك أبداً. ننصح أيضاً باستشارة طبيب أو صيدلي حول بدائل النيكوتين أو خيارات الدعم."
                } else {
                    "This is always optional. We also recommend consulting a doctor or pharmacist about nicotine replacement or cessation support."
                },
                color = palette.soft,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9ActionPill(
                    label = if (isArabic) "-يوم" else "-1d",
                    onClick = { daysAhead = (daysAhead - 1).coerceAtLeast(HabitConfig.QUIT_MIN_DAYS_AHEAD) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                Text(
                    text = if (isArabic) "بعد $daysAhead يوماً" else "In $daysAhead days",
                    color = palette.t1,
                    fontFamily = V9Fonts.ReemKufi,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                V9ActionPill(
                    label = if (isArabic) "+يوم" else "+1d",
                    onClick = { daysAhead = (daysAhead + 1).coerceAtMost(HabitConfig.QUIT_MAX_DAYS_AHEAD) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            V9ActionPill(
                label = if (isArabic) "تثبيت التاريخ الاختياري" else "Set optional date",
                isActive = true,
                onClick = { onSelectQuitDaysAhead(daysAhead) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("habit_set_quit_date_button")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HabitQuitSupportCard(
    daysSinceQuit: Int,
    todayLogsCount: Int,
    dueCheckInDay: Int?,
    showSlipPrompt: Boolean,
    suggestSpecialist: Boolean,
    isArabic: Boolean,
    onSubmitSlipTrigger: (String) -> Unit,
    onDismissCheckIn: (Int) -> Unit,
    onChangeQuitDate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    var triggerDraft by remember { mutableStateOf("") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        V9PageRowCard(
            icon = V9IconType.SPARK,
            title = if (isArabic) "مسار التوقف الهادئ" else "Calm quit journey",
            subtitle = if (daysSinceQuit >= 0) {
                if (isArabic) "اليوم $daysSinceQuit منذ التاريخ الذي اخترته · تقدمك محفوظ دائماً"
                else "Day $daysSinceQuit since your chosen date · progress is never wiped"
            } else {
                if (isArabic) "متبقٍ ${-daysSinceQuit} يوماً حتى تاريخك المختار"
                else "${-daysSinceQuit} days until your chosen date"
            }
        )

        if (dueCheckInDay != null) {
            V9GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = V9NoteShape,
                borderWidth = 1.05.dp,
                activeTintColor = palette.b.copy(alpha = 0.08f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isArabic) {
                            "اطمئنان خفيف — اليوم $dueCheckInDay"
                        } else {
                            "Light check-in — Day $dueCheckInDay"
                        },
                        color = palette.t1,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (isArabic) "كيف تشعر اليوم؟ كل خطوة هادئة تُحسب." else "How are you feeling today? Every calm step counts.",
                        color = palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 12.sp
                    )
                    V9ActionPill(
                        label = if (isArabic) "تمام، شكراً" else "Got it, thanks",
                        isActive = true,
                        onClick = { onDismissCheckIn(dueCheckInDay) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (showSlipPrompt || todayLogsCount > 0) {
            V9GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("habit_slip_compassion_card"),
                shape = V9NoteShape,
                borderWidth = 1.05.dp,
                activeTintColor = palette.a.copy(alpha = 0.08f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isArabic) "هذا يحدث. ما الذي سبقها؟" else "This happens. What led up to it?",
                        color = palette.t1,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            if (isArabic) "توتر" else "Stress",
                            if (isArabic) "قهوة" else "Coffee",
                            if (isArabic) "رفقة" else "Social",
                            if (isArabic) "ملل" else "Boredom"
                        ).forEach { chip ->
                            V9FilterChip(
                                label = chip,
                                selected = false,
                                onClick = { onSubmitSlipTrigger(chip) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = triggerDraft,
                        onValueChange = { triggerDraft = it },
                        placeholder = {
                            Text(
                                text = if (isArabic) "ملاحظة اختيارية…" else "Optional note…",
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
                        modifier = Modifier.fillMaxWidth()
                    )
                    V9ActionPill(
                        label = if (isArabic) "حفظ الملاحظة" else "Save note",
                        onClick = {
                            if (triggerDraft.isNotBlank()) {
                                onSubmitSlipTrigger(triggerDraft)
                                triggerDraft = ""
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        if (suggestSpecialist) {
            V9NoteCard(
                title = if (isArabic) "لا بأس بالبدء من جديد بهدوء" else "It's okay to gently reset your date",
                text = if (isArabic) {
                    "سجلت عدة مرات اليوم. قد يفيدك تحديد تاريخ جديد ومراجعة طبيب أو مختص دعم الإقلاع لمساندتك."
                } else {
                    "You logged several times today. Consider picking a new target date and reaching out to a doctor or cessation specialist."
                },
                icon = V9IconType.INFO
            )
            V9ActionPill(
                label = if (isArabic) "اختيار تاريخ جديد" else "Pick a new date",
                onClick = onChangeQuitDate,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            )
        }
    }
}

@Composable
internal fun HabitEmotionalSupportCard(
    isArabic: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("habit_emotional_support_card"),
        shape = V9NoteShape,
        borderWidth = 1.2.dp,
        activeTintColor = palette.b.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isArabic) "أنت لست وحدك" else "You're not alone",
                color = palette.t1,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            Text(
                text = if (isArabic) {
                    "إذا كنت تمر بضيق شديد، ننصحك بالتواصل مع طبيب مختص أو شخص تثق به الآن. راحتك وسلامتك أهم من أي خطة."
                } else {
                    "If you're experiencing heavy distress, please reach out to a doctor or someone you trust. Your well-being matters more than any plan."
                },
                color = palette.ink,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Light,
                fontSize = 12.sp,
                lineHeight = 19.sp
            )
        }
    }
}
