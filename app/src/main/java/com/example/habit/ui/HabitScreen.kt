package com.example.habit.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.habit.HabitConfig
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.HabitPaceStyle
import com.example.habit.HabitPhase
import com.example.habit.HabitScheduleType
import com.example.habit.data.HabitProfile
import com.example.habit.domain.RamadanCalendar
import com.example.habit.domain.RamadanPromptType
import com.example.habit.system.HabitNotifications
import com.example.habit.system.HabitScheduleResolver
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.V9ActionPill
import com.example.ui.v9.V9FilterChip
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassGaugeCard
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9NoteCard
import com.example.ui.v9.V9NoteShape
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9PillButtonShape
import com.example.ui.v9.V9SectionLabel

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HabitScreen(
    isArabic: Boolean,
    openEveningCheckIn: Boolean = false,
    onConsumeEveningCheckIn: () -> Unit = {},
    onBack: () -> Unit,
    viewModel: HabitViewModel = viewModel()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showSettingsSheet by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.postQuietNotificationNow(isArabic)
        } else {
            viewModel.showToast(
                if (isArabic) "يمكنك الاستمرار بالتسجيل من التطبيق أو الزر السريع"
                else "You can keep logging in-app or via Quick Tile"
            )
        }
    }

    LaunchedEffect(openEveningCheckIn) {
        if (openEveningCheckIn) {
            viewModel.setOpenEveningCheckIn(true)
            onConsumeEveningCheckIn()
        }
    }

    val profile = uiState.profile
    val needsOnboarding = uiState.isLoaded && (profile == null || !profile.onboardingCompleted)

    if (!uiState.isLoaded) {
        V9PageScaffold(
            title = if (isArabic) "إيقاعي" else "My Rhythm",
            subtitle = if (isArabic) "جارٍ التحميل…" else "Loading…",
            isArabic = isArabic,
            onBack = onBack,
            testTag = "habit_loading_screen"
        ) {}
        return
    }

    if (needsOnboarding || uiState.showPostOnboardingSetup) {
        HabitOnboardingScreen(
            isArabic = isArabic,
            showCompletionSetup = uiState.showPostOnboardingSetup,
            toastMessage = uiState.toastMessage,
            onDismissToast = viewModel::dismissToast,
            onBack = onBack,
            onCompleteOnboarding = { start, end, schedule, offDays, offMode, offStart, offEnd, pace ->
                viewModel.completeOnboarding(
                    sleepStartMin = start,
                    sleepEndMin = end,
                    scheduleType = schedule,
                    offDaysBitmask = offDays,
                    offDaySleepMode = offMode,
                    offDaySleepStartMin = offStart,
                    offDaySleepEndMin = offEnd,
                    paceStyle = pace
                )
            },
            onRequestAddTile = { viewModel.requestQuickSettingsTile(isArabic) },
            onPostQuietNotification = { viewModel.postQuietNotificationNow(isArabic) },
            onFinishSetup = viewModel::dismissPostOnboardingSetup
        )
        return
    }

    val activeProfile = profile ?: HabitProfile(onboardingCompleted = true)
    val isBlockedActive = uiState.activeBlockedPeriod != null
    val hasLoggedAny = uiState.hasLoggedInSession || uiState.latestEvent != null

    V9PageScaffold(
        title = if (isArabic) "إيقاعي" else "My Rhythm",
        subtitle = if (isArabic) "نظّم إيقاع عاداتك" else "Organize your habit rhythm",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "habit_screen",
        toastMessage = uiState.toastMessage,
        onDismissToast = viewModel::dismissToast
    ) {
        val isBaselinePhase = activeProfile.phase == HabitPhase.BASELINE

        if (isBaselinePhase) {
            item(key = "habit_baseline_gauge") {
                val pct = uiState.baselineProgressPercent
                V9GlassGaugeCard(
                    icon = V9IconType.CLOCK,
                    percent = pct,
                    title = if (isArabic) "خريطتك اكتملت $pct%" else "Map complete $pct%",
                    subtitle = if (activeProfile.paused) {
                        if (isArabic) "التنبيهات متوقفة مؤقتاً" else "Reminders paused"
                    } else {
                        if (isArabic) "سجّل طبيعياً دون ضغط" else "Log naturally without pressure"
                    },
                    modifier = Modifier.testTag("habit_baseline_gauge")
                )
            }
        } else {
            val phaseLabel = when (activeProfile.phase) {
                HabitPhase.SYNC -> if (isArabic) "المرحلة: معايرة التوقع" else "Phase: Sync"
                HabitPhase.PROBE -> if (isArabic) "المرحلة: تجربة الانتظار الهادئ" else "Phase: Explore"
                HabitPhase.ADAPT -> if (isArabic) "المرحلة: تدرّج الإيقاع" else "Phase: Adapt"
                HabitPhase.QUIT -> if (isArabic) "المرحلة: التوقف الاختياري" else "Phase: Quit"
                else -> if (isArabic) "إيقاعي" else "My Rhythm"
            }
            item(key = "habit_phase_metrics") {
                HabitPhaseMetricsCard(
                    todayCount = uiState.todayLoggedCount,
                    baselineMedianCount = uiState.baselineMedianCount,
                    successRatePercent = uiState.controlRatePercent,
                    longestWaitMin = uiState.longestWaitMin,
                    activePeriods = uiState.activePeriods,
                    delayMinByPeriod = uiState.delayMinByPeriod,
                    phaseLabel = phaseLabel,
                    isArabic = isArabic
                )
            }
        }

        if (uiState.ramadanPromptType == RamadanPromptType.RAMADAN_CONFIRM) {
            item(key = "habit_ramadan_confirm") {
                HabitRamadanConfirmCard(
                    isArabic = isArabic,
                    onYes = { viewModel.answerRamadanConfirmYes(isArabic) },
                    onNotYet = { viewModel.answerRamadanConfirmNotYet() },
                    onOptOut = { viewModel.answerRamadanOptOut(isArabic) }
                )
            }
        }

        if (uiState.ramadanPromptType == RamadanPromptType.EID_CONFIRM) {
            item(key = "habit_eid_confirm") {
                HabitEidConfirmCard(
                    isArabic = isArabic,
                    onYes = { viewModel.answerEidConfirmYes(isArabic) },
                    onNotYet = { viewModel.answerEidConfirmNotYet() }
                )
            }
        }

        if (uiState.isRamadanMode && uiState.showMaghribConfirmCard) {
            item(key = "habit_maghrib_confirm") {
                HabitMaghribConfirmCard(
                    maghribHHmm = uiState.ramadanMaghribHHmm,
                    cityName = if (isArabic) uiState.ramadanCityNameAr else uiState.ramadanCityNameEn,
                    isArabic = isArabic,
                    onConfirm = { viewModel.confirmMaghribTime(isArabic) },
                    onChangeCity = { viewModel.openCityPicker(true) }
                )
            }
        }

        if (uiState.isRamadanMode) {
            item(key = "habit_ramadan_banner") {
                HabitRamadanBannerCard(
                    nightIndex = uiState.ramadanNightIndex,
                    currentPeriod = uiState.ramadanCurrentPeriod,
                    maghribHHmm = uiState.ramadanMaghribHHmm,
                    fajrHHmm = uiState.ramadanFajrHHmm,
                    cityName = if (isArabic) uiState.ramadanCityNameAr else uiState.ramadanCityNameEn,
                    autoConfirmed = activeProfile.ramadanConfirmedAuto,
                    isArabic = isArabic,
                    onChangeCity = { viewModel.openCityPicker(true) },
                    onOptionalQuitOffer = { viewModel.toggleRamadanQuitOffer(!uiState.showRamadanQuitOffer) }
                )
            }
            if (uiState.showRamadanQuitOffer) {
                item(key = "habit_ramadan_quit_offer") {
                    HabitQuitOfferCard(
                        isArabic = isArabic,
                        onSelectQuitDaysAhead = { days ->
                            viewModel.toggleRamadanQuitOffer(false)
                            viewModel.setQuitDaysAhead(days, isArabic)
                        }
                    )
                }
            }
        }

        if (uiState.isPostRamadanMode) {
            item(key = "habit_post_ramadan_banner") {
                HabitPostRamadanBannerCard(
                    closedPostDays = uiState.postRamadanClosedDaysCount,
                    isArabic = isArabic
                )
            }
        }

        if (uiState.showEmotionalSupportCard) {
            item(key = "habit_emotional_support") {
                HabitEmotionalSupportCard(isArabic = isArabic)
            }
        }

        val ramadanBlocksWait = uiState.isRamadanMode &&
            (uiState.isRamadanDaytimeFast || !RamadanCalendar.isDelayAllowedInRamadan(uiState.ramadanNightIndex))

        if (!ramadanBlocksWait &&
            (activeProfile.phase == HabitPhase.PROBE ||
                activeProfile.phase == HabitPhase.ADAPT ||
                uiState.activeDelayOffer != null)
        ) {
            val targetDelay = uiState.delayMinByPeriod[uiState.currentPeriod] ?: HabitConfig.PROBE_DELAY_MIN
            item(key = "habit_wait_card") {
                HabitWaitWithMeCard(
                    activeOffer = uiState.activeDelayOffer,
                    remainingSeconds = uiState.countdownRemainingSec,
                    targetDelayMin = targetDelay,
                    reason = activeProfile.reason,
                    copingChoices = activeProfile.copingChoices,
                    isArabic = isArabic,
                    onStartWait = { viewModel.startWaitWithMe(isArabic) },
                    onRefuseWait = { viewModel.refuseActiveWait(isArabic) },
                    onLogAfterWait = { viewModel.logSmoke(backdateMinutes = 0, isArabic = isArabic) }
                )
            }
        }

        if (activeProfile.phase == HabitPhase.ADAPT) {
            item(key = "habit_quit_offer") {
                HabitQuitOfferCard(
                    isArabic = isArabic,
                    onSelectQuitDaysAhead = { days -> viewModel.setQuitDaysAhead(days, isArabic) }
                )
            }
        }

        if (activeProfile.phase == HabitPhase.QUIT) {
            item(key = "habit_quit_support") {
                HabitQuitSupportCard(
                    daysSinceQuit = uiState.daysSinceQuit,
                    todayLogsCount = uiState.todayLoggedCount,
                    dueCheckInDay = uiState.dueQuitCheckInDay,
                    showSlipPrompt = uiState.showSlipPrompt,
                    suggestSpecialist = uiState.showSpecialistSuggestion,
                    isArabic = isArabic,
                    onSubmitSlipTrigger = { trigger -> viewModel.submitSlipTrigger(trigger, isArabic) },
                    onDismissCheckIn = { day -> viewModel.acknowledgeQuitCheckIn(day) },
                    onChangeQuitDate = { viewModel.openQuitDatePicker(true) }
                )
            }
            if (uiState.showQuitDatePicker) {
                item(key = "habit_quit_redate") {
                    HabitQuitOfferCard(
                        isArabic = isArabic,
                        onSelectQuitDaysAhead = { days -> viewModel.setQuitDaysAhead(days, isArabic) }
                    )
                }
            }
        }

        if (isBaselinePhase && uiState.showRevealCard && uiState.paceStats != null) {
            val stats = uiState.paceStats!!
            item(key = "habit_reveal_card") {
                HabitRhythmRevealCard(
                    stats = stats,
                    isMediumConfidence = uiState.isMediumConfidenceReveal,
                    isArabic = isArabic
                )
            }
        }

        if (uiState.showLoggingHelpCard) {
            item(key = "habit_logging_help") {
                HabitLoggingHelpCard(
                    isArabic = isArabic,
                    onRequestAddTile = { viewModel.requestQuickSettingsTile(isArabic) },
                    onEnableNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !HabitNotifications.canPostNotifications(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.postQuietNotificationNow(isArabic)
                        }
                    }
                )
            }
        }

        if (uiState.pendingQuestions.isNotEmpty()) {
            item(key = "habit_pending_label") {
                V9SectionLabel(
                    text = if (isArabic) "تأكيدات هادئة لترتيب خريطتك" else "Calm checks to refine your map"
                )
            }
            items(
                items = uiState.pendingQuestions,
                key = { "gap_${it.type.name}_${it.prevEventId}_${it.nextEventId}" }
            ) { question ->
                HabitPendingGapQuestionCard(
                    question = question,
                    isArabic = isArabic,
                    onAnswerSlept = { slept ->
                        viewModel.answerGapQuestion(
                            prevEventId = question.prevEventId,
                            nextEventId = question.nextEventId,
                            slept = slept,
                            isArabic = isArabic
                        )
                    },
                    onAnswerForgotten = { bucket ->
                        viewModel.answerForgottenLogQuestion(
                            prevEventId = question.prevEventId,
                            nextEventId = question.nextEventId,
                            missedBucket = bucket,
                            isArabic = isArabic
                        )
                    }
                )
            }
        }

        // Large calm primary logging button
        item(key = "habit_primary_log") {
            val palette = LocalV9Palette.current
            V9GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .testTag("habit_log_now_button"),
                shape = V9PillButtonShape,
                borderWidth = 1.45.dp,
                activeTintColor = palette.b.copy(alpha = 0.16f),
                bottomGlowColor = palette.b,
                pressScale = 0.96f,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.logSmoke(backdateMinutes = 0, isArabic = isArabic)
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
                ) {
                    V9GlassIcon(type = V9IconType.TOUCH, size = 30.dp)
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            text = if (isArabic) "سجّل سيجارة" else "Log cigarette",
                            color = palette.t1,
                            fontFamily = V9Fonts.ReemKufi,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        )
                        Text(
                            text = if (isArabic) "لمسة واحدة هادئة • محفوظ محلياً" else "One calm tap • stored locally",
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // 60s Undo chip after logging
        item(key = "habit_undo_chip") {
            AnimatedVisibility(
                visible = uiState.undoEventId != null && uiState.undoRemainingSec > 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    V9ActionPill(
                        label = if (isArabic) {
                            "تراجع (${uiState.undoRemainingSec} ث)"
                        } else {
                            "Undo (${uiState.undoRemainingSec}s)"
                        },
                        isActive = true,
                        onClick = { viewModel.undoRecentLog(isArabic) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("habit_undo_button")
                    )
                }
            }
        }

        // Recent backdate options (5 / 10 / 30 min)
        item(key = "habit_backdate_section") {
            V9SectionLabel(text = if (isArabic) "دخنتها قبل قليل" else "Smoked a little while ago")
        }
        item(key = "habit_backdate_chips") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HabitConfig.MAX_RECENT_BACKDATE_OPTIONS_MIN.forEach { minutes ->
                    V9FilterChip(
                        label = if (isArabic) "قبل $minutes د" else "${minutes}m ago",
                        selected = false,
                        onClick = { viewModel.logSmoke(backdateMinutes = minutes, isArabic = isArabic) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("habit_backdate_${minutes}")
                    )
                }
            }
        }

        // Blocked period toggle
        item(key = "habit_blocked_toggle") {
            V9PageRowCard(
                icon = V9IconType.LOCK,
                title = if (isBlockedActive) {
                    if (isArabic) "إنهاء فترة عدم القدرة" else "End blocked period"
                } else {
                    if (isArabic) "لا أستطيع التدخين الآن" else "Can't smoke right now"
                },
                subtitle = if (isBlockedActive) {
                    if (isArabic) "فترة التوقف المؤقت نشطة حالياً" else "Temporarily unable to smoke is active"
                } else {
                    if (isArabic) "لحساب الفترات التي لا يمكنك التدخين فيها" else "Marks times when smoking isn't possible"
                },
                isChecked = isBlockedActive,
                onClick = { viewModel.toggleBlockedPeriod(isArabic) },
                modifier = Modifier.testTag("habit_blocked_toggle")
            )
        }

        // Evening check-in card (when opened from evening notification)
        if (uiState.showEveningCheckInCard) {
            item(key = "habit_evening_card") {
                V9GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = V9NoteShape,
                    borderWidth = 1.15.dp,
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (isArabic) "هل فاتك تسجيل سيجارة اليوم؟" else "Did you miss logging any today?",
                            color = LocalV9Palette.current.t1,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        val answers = listOf(
                            "0" to (if (isArabic) "لا" else "No"),
                            "1-2" to "1–2",
                            "3-5" to "3–5",
                            "6+" to (if (isArabic) "أكثر" else "More")
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            answers.forEach { (bucket, label) ->
                                V9FilterChip(
                                    label = label,
                                    selected = uiState.latestDayNote?.missedBucket == bucket,
                                    onClick = { viewModel.saveEveningMissedBucket(bucket, isArabic) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("habit_evening_answer_$bucket")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Progressive 1-tap optional cards shown calmly after logging (never forced in onboarding)
        if (hasLoggedAny) {
            item(key = "habit_optional_label") {
                V9SectionLabel(
                    text = if (isArabic) "بطاقات اختيارية سريعة (بلمسة واحدة)" else "Optional quick cards (1 tap)"
                )
            }

            if (activeProfile.waitTolerance == null) {
                item(key = "opt_wait_tolerance") {
                    OptionalChoiceCard(
                        title = if (isArabic) "كم يريحك الانتظار عادةً؟" else "How long feels comfortable to wait?",
                        options = listOf(
                            "LOW" to (if (isArabic) "لا أحتمل" else "Very hard"),
                            "SHORT" to (if (isArabic) "دقائق قليلة" else "A few min"),
                            "MEDIUM" to (if (isArabic) "ربع ساعة" else "~15 min"),
                            "LONG" to (if (isArabic) "نصف ساعة" else "~30 min")
                        ),
                        onSelect = { viewModel.updateOptionalField(waitTolerance = it, isArabic = isArabic) }
                    )
                }
            }

            if (activeProfile.calmPeriod == null) {
                item(key = "opt_calm_period") {
                    OptionalChoiceCard(
                        title = if (isArabic) "أهدأ وقت في يومك عادةً؟" else "Calmest part of your day?",
                        options = listOf(
                            "MORNING" to (if (isArabic) "الصباح" else "Morning"),
                            "AFTERNOON" to (if (isArabic) "الظهر" else "Afternoon"),
                            "EVENING" to (if (isArabic) "المساء" else "Evening"),
                            "NIGHT" to (if (isArabic) "الليل" else "Night")
                        ),
                        onSelect = { viewModel.updateOptionalField(calmPeriod = it, isArabic = isArabic) }
                    )
                }
            }

            if (activeProfile.copingChoices == null) {
                item(key = "opt_coping") {
                    OptionalChoiceCard(
                        title = if (isArabic) "بديل هادئ تفضّله؟" else "Preferred calm alternative?",
                        options = listOf(
                            "WATER" to (if (isArabic) "شرب ماء" else "Water"),
                            "BREATH" to (if (isArabic) "تنفس" else "Breathing"),
                            "WALK" to (if (isArabic) "مشي" else "Walk"),
                            "DHIKR" to (if (isArabic) "ذكر" else "Dhikr"),
                            "TALK" to (if (isArabic) "حديث مع أحد" else "Talk")
                        ),
                        onSelect = { viewModel.updateOptionalField(copingChoices = it, isArabic = isArabic) }
                    )
                }
            }

            if (activeProfile.reason == null) {
                item(key = "opt_reason") {
                    OptionalChoiceCard(
                        title = if (isArabic) "دافعك الأساسي؟" else "Your main reason?",
                        options = listOf(
                            "HEALTH" to (if (isArabic) "الصحة" else "Health"),
                            "FAMILY" to (if (isArabic) "العائلة" else "Family"),
                            "FOCUS" to (if (isArabic) "التركيز" else "Focus"),
                            "SAVE" to (if (isArabic) "التوفير" else "Saving")
                        ),
                        onSelect = { viewModel.updateOptionalField(reason = it, isArabic = isArabic) }
                    )
                }
            }

            if (uiState.latestDayNote?.ttfcBucket == null) {
                item(key = "opt_ttfc") {
                    OptionalChoiceCard(
                        title = if (isArabic) "أول سيجارة اليوم بعد الاستيقاظ؟" else "First cigarette after waking today?",
                        options = listOf(
                            "<5" to (if (isArabic) "أقل من 5 د" else "< 5m"),
                            "5-30" to (if (isArabic) "5–30 د" else "5–30m"),
                            "31-60" to (if (isArabic) "31–60 د" else "31–60m"),
                            ">60" to (if (isArabic) "أكثر من ساعة" else "> 60m")
                        ),
                        onSelect = { viewModel.saveTtfcBucket(it, isArabic) }
                    )
                }
            }
        }

        // Settings entry + Quick Tile
        item(key = "habit_settings_label") {
            V9SectionLabel(text = if (isArabic) "أدوات وإعدادات إيقاعي" else "Tools & Settings")
        }
        item(key = "habit_tile_shortcut") {
            V9PageRowCard(
                icon = V9IconType.TOUCH,
                title = if (isArabic) "زر الشريط السريع" else "Quick Settings Tile",
                subtitle = if (isArabic) "إضافة زر سجّل سيجارة إلى شريط الإعدادات السريعة" else "Add one-tap tile to Quick Settings",
                onClick = { viewModel.requestQuickSettingsTile(isArabic) },
                modifier = Modifier.testTag("habit_settings_tile_row")
            )
        }
        item(key = "habit_settings_row") {
            V9PageRowCard(
                icon = V9IconType.SETTINGS,
                title = if (isArabic) "إعدادات إيقاعي" else "My Rhythm Settings",
                subtitle = if (isArabic) "أوقات النوم، أيام العطلة، الإيقاف المؤقت، وحذف البيانات" else "Sleep windows, off days, pause, and delete data",
                onClick = { showSettingsSheet = true },
                modifier = Modifier.testTag("habit_open_settings_button")
            )
        }
        item(key = "habit_privacy_note") {
            V9NoteCard(
                title = if (isArabic) "محلي بالكامل" else "Fully local",
                text = if (isArabic) {
                    "لا توجد عدادات أو رسوم في مرحلة التأسيس. جميع البيانات تبقى داخل هذا الجهاز فقط."
                } else {
                    "No counts or charts are shown during baseline. All data remains strictly on this device."
                },
                icon = V9IconType.SHIELD
            )
        }
    }

    if (showSettingsSheet) {
        HabitSettingsSheet(
            profile = activeProfile,
            isArabic = isArabic,
            onDismiss = { showSettingsSheet = false },
            onSave = { start, end, schedule, offDays, offMode, offStart, offEnd, pace, paused, reduced ->
                viewModel.saveSettings(
                    sleepStartMin = start,
                    sleepEndMin = end,
                    scheduleType = schedule,
                    offDaysBitmask = offDays,
                    offDaySleepMode = offMode,
                    offDaySleepStartMin = offStart,
                    offDaySleepEndMin = offEnd,
                    paceStyle = pace,
                    paused = paused,
                    reducedNotifications = reduced,
                    isArabic = isArabic
                )
                showSettingsSheet = false
            },
            onRequestAddTile = { viewModel.requestQuickSettingsTile(isArabic) },
            onPostQuietNotification = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !HabitNotifications.canPostNotifications(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.postQuietNotificationNow(isArabic)
                }
            },
            onDeleteAllData = {
                showSettingsSheet = false
                viewModel.deleteAllData(isArabic)
            },
            onOpenCityPicker = {
                showSettingsSheet = false
                viewModel.openCityPicker(true)
            },
            onManualRamadan = { viewModel.manualSetRamadanMode(isArabic) },
            onManualEid = { viewModel.manualSetPostRamadanMode(isArabic) },
            onManualNormal = { viewModel.manualClearRamadanMode(isArabic) }
        )
    }

    if (uiState.showCityPickerSheet) {
        HabitCityPickerSheet(
            selectedCityKey = activeProfile.manualCityKey,
            isArabic = isArabic,
            onSelectCity = { city -> viewModel.selectManualCity(city, isArabic) },
            onDismiss = { viewModel.openCityPicker(false) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionalChoiceCard(
    title: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = Modifier.fillMaxWidth(),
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
                text = title,
                color = palette.ink,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (key, label) ->
                    V9FilterChip(
                        label = label,
                        selected = false,
                        onClick = { onSelect(key) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HabitSettingsSheet(
    profile: HabitProfile,
    isArabic: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        sleepStartMin: Int,
        sleepEndMin: Int,
        scheduleType: String,
        offDaysBitmask: Int,
        offDaySleepMode: String,
        offDaySleepStartMin: Int?,
        offDaySleepEndMin: Int?,
        paceStyle: String,
        paused: Boolean,
        reducedNotifications: Boolean
    ) -> Unit,
    onRequestAddTile: () -> Unit,
    onPostQuietNotification: () -> Unit,
    onDeleteAllData: () -> Unit,
    onOpenCityPicker: () -> Unit,
    onManualRamadan: () -> Unit,
    onManualEid: () -> Unit,
    onManualNormal: () -> Unit
) {
    val palette = LocalV9Palette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sleepStartMin by remember(profile) { mutableIntStateOf(profile.sleepStartMin) }
    var sleepEndMin by remember(profile) { mutableIntStateOf(profile.sleepEndMin) }
    var scheduleType by remember(profile) { mutableStateOf(profile.scheduleType) }
    var offDaysBitmask by remember(profile) { mutableIntStateOf(profile.offDaysBitmask) }
    var offDaySleepMode by remember(profile) { mutableStateOf(profile.offDaySleepMode) }
    var offDaySleepStartMin by remember(profile) {
        mutableIntStateOf(profile.offDaySleepStartMin ?: profile.sleepStartMin)
    }
    var offDaySleepEndMin by remember(profile) {
        mutableIntStateOf(profile.offDaySleepEndMin ?: profile.sleepEndMin)
    }
    var paceStyle by remember(profile) { mutableStateOf(profile.paceStyle) }
    var paused by remember(profile) { mutableStateOf(profile.paused) }
    var reducedNotifications by remember(profile) { mutableStateOf(profile.reducedNotifications) }
    var confirmDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.bg,
        contentColor = palette.ink
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isArabic) "إعدادات إيقاعي" else "My Rhythm Settings",
                color = palette.t1,
                fontFamily = V9Fonts.ReemKufi,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            HabitTimeStepperCard(
                label = if (isArabic) "نوم أيام العمل" else "Workday bedtime",
                minuteOfDay = sleepStartMin,
                isArabic = isArabic,
                onMinuteChange = { sleepStartMin = it },
                testTagPrefix = "settings_sleep_start"
            )
            HabitTimeStepperCard(
                label = if (isArabic) "استيقاظ أيام العمل" else "Workday wake time",
                minuteOfDay = sleepEndMin,
                isArabic = isArabic,
                onMinuteChange = { sleepEndMin = it },
                testTagPrefix = "settings_sleep_end"
            )

            V9SectionLabel(text = if (isArabic) "أيام العطلة" else "Days off")
            HabitOffDaysSelector(
                offDaysBitmask = offDaysBitmask,
                isArabic = isArabic,
                onToggleDay = { day ->
                    offDaysBitmask = HabitScheduleResolver.toggleOffDay(day, offDaysBitmask)
                }
            )

            V9SectionLabel(text = if (isArabic) "نوم العطلة" else "Off-day sleep rule")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    HabitOffDaySleepMode.SAME to (if (isArabic) "نفس الوقت" else "Same"),
                    HabitOffDaySleepMode.LATER_2H to (if (isArabic) "أنام أكثر ساعتين" else "+2h"),
                    HabitOffDaySleepMode.CUSTOM to (if (isArabic) "مخصص" else "Custom")
                ).forEach { (key, label) ->
                    V9FilterChip(
                        label = label,
                        selected = offDaySleepMode == key,
                        onClick = { offDaySleepMode = key }
                    )
                }
            }

            if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) {
                HabitTimeStepperCard(
                    label = if (isArabic) "نوم العطلة" else "Off-day bedtime",
                    minuteOfDay = offDaySleepStartMin,
                    isArabic = isArabic,
                    onMinuteChange = { offDaySleepStartMin = it },
                    testTagPrefix = "settings_offday_start"
                )
                HabitTimeStepperCard(
                    label = if (isArabic) "استيقاظ العطلة" else "Off-day wake time",
                    minuteOfDay = offDaySleepEndMin,
                    isArabic = isArabic,
                    onMinuteChange = { offDaySleepEndMin = it },
                    testTagPrefix = "settings_offday_end"
                )
            }

            V9SectionLabel(text = if (isArabic) "نمط الجدول والإيقاع" else "Schedule & pace")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    HabitScheduleType.FIXED to (if (isArabic) "ثابت" else "Fixed"),
                    HabitScheduleType.SHIFTING to (if (isArabic) "متقلب" else "Shifting"),
                    HabitScheduleType.NIGHT to (if (isArabic) "ليلي" else "Night")
                ).forEach { (key, label) ->
                    V9FilterChip(
                        label = label,
                        selected = scheduleType == key,
                        onClick = { scheduleType = key }
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    HabitPaceStyle.GENTLE_3 to (if (isArabic) "+3 د" else "+3m"),
                    HabitPaceStyle.STEADY_5 to (if (isArabic) "+5 د" else "+5m")
                ).forEach { (key, label) ->
                    V9FilterChip(
                        label = label,
                        selected = paceStyle == key,
                        onClick = { paceStyle = key }
                    )
                }
            }

            V9PageRowCard(
                icon = V9IconType.CLOCK,
                title = if (isArabic) "إيقاف مؤقت" else "Paused",
                subtitle = if (isArabic) "إيقاف التذكير المسائي وإشعار التسجيل مؤقتاً" else "Temporarily pause evening alarm & quiet notification",
                isChecked = paused,
                onClick = { paused = !paused },
                modifier = Modifier.testTag("habit_toggle_paused")
            )
            V9PageRowCard(
                icon = V9IconType.BELL,
                title = if (isArabic) "إشعارات مخفّضة" else "Reduced notifications",
                subtitle = if (isArabic) "إيقاف إعادة إظهار إشعار التسجيل تلقائياً" else "Avoid re-posting the persistent quiet logger",
                isChecked = reducedNotifications,
                onClick = { reducedNotifications = !reducedNotifications },
                modifier = Modifier.testTag("habit_toggle_reduced_notif")
            )

            HabitRamadanSettingsSection(
                profile = profile,
                isArabic = isArabic,
                onOpenCityPicker = onOpenCityPicker,
                onManualRamadan = onManualRamadan,
                onManualEid = onManualEid,
                onManualNormal = onManualNormal
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                V9ActionPill(
                    label = if (isArabic) "إضافة الزر السريع" else "Add Tile",
                    onClick = onRequestAddTile,
                    modifier = Modifier.weight(1f)
                )
                V9ActionPill(
                    label = if (isArabic) "إظهار الإشعار" else "Show Notice",
                    onClick = onPostQuietNotification,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            V9ActionPill(
                label = if (isArabic) "حفظ الإعدادات" else "Save settings",
                isActive = true,
                onClick = {
                    onSave(
                        sleepStartMin,
                        sleepEndMin,
                        scheduleType,
                        offDaysBitmask,
                        offDaySleepMode,
                        if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) offDaySleepStartMin else null,
                        if (offDaySleepMode == HabitOffDaySleepMode.CUSTOM) offDaySleepEndMin else null,
                        paceStyle,
                        paused,
                        reducedNotifications
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("habit_settings_save_button")
            )

            if (!confirmDelete) {
                V9PageRowCard(
                    icon = V9IconType.DELETE,
                    title = if (isArabic) "حذف كل البيانات" else "Delete all data",
                    subtitle = if (isArabic) "يمسح قاعدة habit.db ويلغي كل المنبهات والإشعارات" else "Wipes habit.db and cancels all habit alarms & notifications",
                    onClick = { confirmDelete = true },
                    modifier = Modifier.testTag("habit_delete_all_button")
                )
            } else {
                V9GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = V9NoteShape,
                    borderWidth = 1.2.dp,
                    activeTintColor = palette.c.copy(alpha = 0.18f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isArabic) "هل تريد حذف جميع بيانات إيقاعي نهائياً؟" else "Permanently delete all rhythm data?",
                            color = palette.t1,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            V9ActionPill(
                                label = if (isArabic) "إلغاء" else "Cancel",
                                onClick = { confirmDelete = false },
                                modifier = Modifier.weight(1f)
                            )
                            V9ActionPill(
                                label = if (isArabic) "تأكيد الحذف" else "Confirm delete",
                                isActive = true,
                                onClick = onDeleteAllData,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("habit_confirm_delete_all_button")
                            )
                        }
                    }
                }
            }
        }
    }
}
