package com.example.habit.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.habit.HabitConfig
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.HabitPaceStyle
import com.example.habit.HabitScheduleType
import com.example.habit.system.HabitNotifications
import com.example.habit.system.HabitScheduleResolver
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9HeroCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9SectionLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HabitOnboardingScreen(
    isArabic: Boolean,
    showCompletionSetup: Boolean,
    toastMessage: String?,
    onDismissToast: () -> Unit,
    onBack: () -> Unit,
    onCompleteOnboarding: (
        sleepStartMin: Int,
        sleepEndMin: Int,
        scheduleType: String,
        offDaysBitmask: Int,
        offDaySleepMode: String,
        offDaySleepStartMin: Int?,
        offDaySleepEndMin: Int?,
        paceStyle: String
    ) -> Unit,
    onRequestAddTile: () -> Unit,
    onPostQuietNotification: () -> Unit,
    onFinishSetup: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) } // 0=intro, 1..4=fast setup
    var sleepStartMin by remember { mutableIntStateOf(HabitConfig.DEFAULT_SLEEP_START_MIN) }
    var sleepEndMin by remember { mutableIntStateOf(HabitConfig.DEFAULT_SLEEP_END_MIN) }
    var scheduleType by remember { mutableStateOf(HabitScheduleType.FIXED) }
    var offDaysBitmask by remember { mutableIntStateOf(HabitConfig.DEFAULT_OFF_DAYS_BITMASK) }
    var offDaySleepMode by remember { mutableStateOf(HabitOffDaySleepMode.LATER_2H) }
    var offDaySleepStartMin by remember { mutableIntStateOf(HabitConfig.DEFAULT_SLEEP_START_MIN) }
    var offDaySleepEndMin by remember { mutableIntStateOf(HabitConfig.DEFAULT_SLEEP_END_MIN + 120) }
    var paceStyle by remember { mutableStateOf(HabitPaceStyle.GENTLE_3) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onPostQuietNotification()
        }
    }

    val title = if (isArabic) "إيقاعي" else "My Rhythm"
    val subtitle = when {
        showCompletionSetup -> if (isArabic) "جاهز للتسجيل السريع" else "Ready for quick logging"
        step == 0 -> if (isArabic) "البداية الهادئة" else "Calm Introduction"
        else -> if (isArabic) "الخطوة $step من 4" else "Step $step of 4"
    }

    V9PageScaffold(
        title = title,
        subtitle = subtitle,
        isArabic = isArabic,
        onBack = {
            if (!showCompletionSetup && step > 0) {
                step -= 1
            } else {
                onBack()
            }
        },
        testTag = "habit_onboarding_screen",
        toastMessage = toastMessage,
        onDismissToast = onDismissToast
    ) {
        if (showCompletionSetup) {
            item(key = "setup_done_hero") {
                V9HeroCard(
                    icon = V9IconType.CHECK,
                    title = if (isArabic) "تم إعداد إيقاعك" else "Your rhythm is set",
                    subtitle = if (isArabic) "تسجيل هادئ بلمسة واحدة" else "Calm one-tap logging",
                    description = if (isArabic) {
                        "لأسهل تسجيل دون فتح التطبيق، يمكنك إضافة زر الشريط السريع وتفعيل الإشعار الصامت."
                    } else {
                        "For the easiest logging without opening the app, add the Quick Settings tile and enable the silent notification."
                    }
                )
            }
            item(key = "setup_add_tile") {
                V9PageRowCard(
                    icon = V9IconType.TOUCH,
                    title = if (isArabic) "إضافة زر سجّل سيجارة" else "Add Quick Settings tile",
                    subtitle = if (isArabic) {
                        "يعمل حتى مع قفل الشاشة ولا يعرض أي أرقام"
                    } else {
                        "Works even while locked and never shows counts"
                    },
                    onClick = onRequestAddTile,
                    modifier = Modifier.testTag("habit_add_tile_button")
                )
            }
            item(key = "setup_post_notif") {
                V9PageRowCard(
                    icon = V9IconType.BELL,
                    title = if (isArabic) "إظهار إشعار التسجيل الهادئ" else "Show quiet logging notification",
                    subtitle = if (isArabic) {
                        "إشعار صامت وخاص (محتوى محمي على شاشة القفل)"
                    } else {
                        "Silent private notification (content hidden on lock screen)"
                    },
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !HabitNotifications.canPostNotifications(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onPostQuietNotification()
                        }
                    },
                    modifier = Modifier.testTag("habit_enable_notif_button")
                )
            }
            item(key = "setup_continue") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    V9ActionPill(
                        label = if (isArabic) "الانتقال إلى إيقاعي" else "Open My Rhythm",
                        isActive = true,
                        onClick = onFinishSetup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("habit_finish_setup_button")
                    )
                }
            }
            return@V9PageScaffold
        }

        when (step) {
            0 -> {
                item(key = "intro_hero") {
                    V9HeroCard(
                        icon = V9IconType.CLOCK,
                        title = if (isArabic) "إيقاعي" else "My Rhythm",
                        subtitle = if (isArabic) "نظّم إيقاع عاداتك" else "Organize your habit rhythm",
                        description = if (isArabic) {
                            "أربع خطوات سريعة (حوالي 20 ثانية) لتفهم الأداة جدول يومك بهدوء."
                        } else {
                            "Four quick steps (~20 seconds) so the tool understands your daily schedule."
                        }
                    )
                }
                item(key = "intro_note_1") {
                    V9NoteCard(
                        title = if (isArabic) "أول 5 أيام للتسجيل الطبيعي فقط" else "First 5 days: natural logging only",
                        text = if (isArabic) {
                            "خلال البداية لا يوجد أي ضغط لتقليل التدخين، ولا تظهر عدادات أو رسوم بيانية."
                        } else {
                            "No pressure to cut down during baseline, and no counts or charts are shown."
                        },
                        icon = V9IconType.CLOCK
                    )
                }
                item(key = "intro_note_2") {
                    V9NoteCard(
                        title = if (isArabic) "بياناتك لا تغادر هذا الجهاز" else "Your data never leaves this device",
                        text = if (isArabic) {
                            "تُحفظ كل البيانات محلياً في قاعدة بيانات منفصلة دون إنترنت أو سحابة، ويمكنك حذفها بالكامل في أي وقت."
                        } else {
                            "All data stays locally in a separate offline database with zero network calls. Delete everything anytime."
                        },
                        icon = V9IconType.LOCK
                    )
                }
                item(key = "intro_note_3") {
                    V9NoteCard(
                        title = if (isArabic) "أداة مساعدة وليست نصيحة طبية" else "A helper tool, not medical advice",
                        text = if (isArabic) {
                            "هذا القسم مخصص لتنظيم العادة وملاحظة الإيقاع اليومي فقط، ولا يُعد بديلاً عن الاستشارة الطبية."
                        } else {
                            "This feature helps organize habits and observe your daily rhythm; it is not medical advice."
                        },
                        icon = V9IconType.INFO
                    )
                }
                item(key = "intro_start") {
                    Spacer(modifier = Modifier.height(6.dp))
                    V9ActionPill(
                        label = if (isArabic) "ابدأ الإعداد السريع" else "Start quick setup",
                        isActive = true,
                        onClick = { step = 1 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("habit_onboarding_start")
                    )
                }
            }

            1 -> {
                item(key = "step1_label") {
                    V9SectionLabel(
                        text = if (isArabic) "أوقات النوم والاستيقاظ في أيام العمل" else "Workday sleep & wake times"
                    )
                }
                item(key = "step1_sleep_start") {
                    HabitTimeStepperCard(
                        label = if (isArabic) "وقت النوم المعتاد" else "Usual bedtime",
                        minuteOfDay = sleepStartMin,
                        isArabic = isArabic,
                        onMinuteChange = { sleepStartMin = it },
                        testTagPrefix = "habit_sleep_start"
                    )
                }
                item(key = "step1_sleep_end") {
                    HabitTimeStepperCard(
                        label = if (isArabic) "وقت الاستيقاظ المعتاد" else "Usual wake time",
                        minuteOfDay = sleepEndMin,
                        isArabic = isArabic,
                        onMinuteChange = { sleepEndMin = it },
                        testTagPrefix = "habit_sleep_end"
                    )
                }
                item(key = "step1_next") {
                    OnboardingStepFooter(
                        isArabic = isArabic,
                        onPrev = { step = 0 },
                        onNext = { step = 2 },
                        nextLabel = if (isArabic) "التالي" else "Next"
                    )
                }
            }

            2 -> {
                item(key = "step2_label") {
                    V9SectionLabel(text = if (isArabic) "طبيعة جدول يومك" else "Your schedule type")
                }
                item(key = "step2_chips") {
                    val options = listOf(
                        HabitScheduleType.FIXED to (if (isArabic) "ثابت" else "Fixed"),
                        HabitScheduleType.SHIFTING to (if (isArabic) "متقلب" else "Shifting"),
                        HabitScheduleType.NIGHT to (if (isArabic) "ليلي" else "Night")
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        options.forEach { (key, label) ->
                            V9FilterChip(
                                label = label,
                                selected = scheduleType == key,
                                onClick = { scheduleType = key },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("habit_schedule_$key")
                            )
                        }
                    }
                }
                item(key = "step2_hint") {
                    V9NoteCard(
                        text = when (scheduleType) {
                            HabitScheduleType.SHIFTING -> if (isArabic) "يناسب أوقات العمل المتغيرة بين الأيام." else "Fits rotating or changing daily hours."
                            HabitScheduleType.NIGHT -> if (isArabic) "يناسب الدوام الليلي أو النوم النهاري." else "Fits night shifts or daytime sleep."
                            else -> if (isArabic) "يناسب الأوقات المستقرة تقريباً كل يوم." else "Fits a mostly steady daily routine."
                        }
                    )
                }
                item(key = "step2_next") {
                    OnboardingStepFooter(
                        isArabic = isArabic,
                        onPrev = { step = 1 },
                        onNext = { step = 3 },
                        nextLabel = if (isArabic) "التالي" else "Next"
                    )
                }
            }

            3 -> {
                item(key = "step3_days_label") {
                    V9SectionLabel(text = if (isArabic) "أيام العطلة الأسبوعية" else "Weekly days off")
                }
                item(key = "step3_days_picker") {
                    HabitOffDaysSelector(
                        offDaysBitmask = offDaysBitmask,
                        isArabic = isArabic,
                        onToggleDay = { day ->
                            offDaysBitmask = HabitScheduleResolver.toggleOffDay(day, offDaysBitmask)
                        }
                    )
                }
                item(key = "step3_mode_label") {
                    V9SectionLabel(text = if (isArabic) "نوم أيام العطلة" else "Off-day sleep rule")
                }
                item(key = "step3_modes") {
                    val modes = listOf(
                        HabitOffDaySleepMode.SAME to (if (isArabic) "نفس الوقت" else "Same time"),
                        HabitOffDaySleepMode.LATER_2H to (if (isArabic) "أنام أكثر ساعتين" else "2 hours later"),
                        HabitOffDaySleepMode.CUSTOM to (if (isArabic) "وقت مخصص" else "Custom")
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        modes.forEach { (key, label) ->
                            V9FilterChip(
                                label = label,
                                selected = offDaySleepMode == key,
                                onClick = { offDaySleepMode = key },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("habit_offday_mode_$key")
                            )
                        }
                    }
                }
                if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) {
                    item(key = "step3_custom_start") {
                        HabitTimeStepperCard(
                            label = if (isArabic) "نوم العطلة" else "Off-day bedtime",
                            minuteOfDay = offDaySleepStartMin,
                            isArabic = isArabic,
                            onMinuteChange = { offDaySleepStartMin = it },
                            testTagPrefix = "habit_offday_sleep_start"
                        )
                    }
                    item(key = "step3_custom_end") {
                        HabitTimeStepperCard(
                            label = if (isArabic) "استيقاظ العطلة" else "Off-day wake time",
                            minuteOfDay = offDaySleepEndMin,
                            isArabic = isArabic,
                            onMinuteChange = { offDaySleepEndMin = it },
                            testTagPrefix = "habit_offday_sleep_end"
                        )
                    }
                }
                item(key = "step3_next") {
                    OnboardingStepFooter(
                        isArabic = isArabic,
                        onPrev = { step = 2 },
                        onNext = { step = 4 },
                        nextLabel = if (isArabic) "التالي" else "Next"
                    )
                }
            }

            4 -> {
                item(key = "step4_label") {
                    V9SectionLabel(text = if (isArabic) "تفضيل الإيقاع لاحقاً" else "Preferred future pace")
                }
                item(key = "step4_pace") {
                    val palette = LocalV9Palette.current
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        V9PageRowCard(
                            icon = V9IconType.CHECK,
                            title = if (isArabic) "خطوات صغيرة +3 د" else "Gentle steps (+3 min)",
                            subtitle = if (isArabic) "تدرّج هادئ جداً ومريح" else "Very calm gradual spacing",
                            isChecked = paceStyle == HabitPaceStyle.GENTLE_3,
                            onClick = { paceStyle = HabitPaceStyle.GENTLE_3 },
                            modifier = Modifier.testTag("habit_pace_GENTLE_3")
                        )
                        V9PageRowCard(
                            icon = V9IconType.SPARK,
                            title = if (isArabic) "خطوات أكبر +5 د" else "Steady steps (+5 min)",
                            subtitle = if (isArabic) "وتيرة أسرع قليلاً ومستقرة" else "Slightly faster steady spacing",
                            isChecked = paceStyle == HabitPaceStyle.STEADY_5,
                            onClick = { paceStyle = HabitPaceStyle.STEADY_5 },
                            modifier = Modifier.testTag("habit_pace_STEADY_5")
                        )
                        Text(
                            text = if (isArabic) {
                                "لن نبدأ أي تعديل الآن — أول 5 أيام للتسجيل الطبيعي فقط."
                            } else {
                                "No pacing changes start now — the first 5 days are logging only."
                            },
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
                item(key = "step4_save") {
                    OnboardingStepFooter(
                        isArabic = isArabic,
                        onPrev = { step = 3 },
                        onNext = {
                            onCompleteOnboarding(
                                sleepStartMin,
                                sleepEndMin,
                                scheduleType,
                                offDaysBitmask,
                                offDaySleepMode,
                                if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) offDaySleepStartMin else null,
                                if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) offDaySleepEndMin else null,
                                paceStyle
                            )
                        },
                        nextLabel = if (isArabic) "حفظ والبدء" else "Save & start"
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingStepFooter(
    isArabic: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    nextLabel: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        V9ActionPill(
            label = if (isArabic) "السابق" else "Back",
            onClick = onPrev,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .testTag("habit_onboarding_prev")
        )
        V9ActionPill(
            label = nextLabel,
            isActive = true,
            onClick = onNext,
            modifier = Modifier
                .weight(1.4f)
                .heightIn(min = 48.dp)
                .testTag("habit_onboarding_next")
        )
    }
}
