package com.example.habit.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.habit.HabitConfig
import com.example.habit.HabitPhase
import com.example.habit.HabitSource
import com.example.habit.data.BlockedPeriod
import com.example.habit.data.DayNote
import com.example.habit.data.DelayOffer
import com.example.habit.data.GapAnswer
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitProfile
import com.example.habit.data.HabitRepository
import com.example.habit.data.LogSmokeResult
import com.example.habit.data.SmokeEvent
import com.example.habit.domain.BioDayResolver
import com.example.habit.domain.DelayOfferEngine
import com.example.habit.domain.PaceEngine
import com.example.habit.domain.PacePeriod
import com.example.habit.domain.PaceStats
import com.example.habit.domain.PendingGapQuestion
import com.example.habit.domain.PhaseMachine
import com.example.habit.system.HabitAlarmScheduler
import com.example.habit.system.HabitNotifications
import com.example.habit.system.HabitScheduleResolver
import com.example.habit.system.LogTileService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.example.habit.HabitRamadanState
import com.example.habit.data.RamadanCities
import com.example.habit.data.RamadanCity
import com.example.habit.domain.RamadanCalendar
import com.example.habit.domain.RamadanPeriod
import com.example.habit.domain.RamadanPromptType
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class HabitUiState(
    val isLoaded: Boolean = false,
    val profile: HabitProfile? = null,
    val activeBlockedPeriod: BlockedPeriod? = null,
    val latestEvent: SmokeEvent? = null,
    val latestDayNote: DayNote? = null,
    val undoEventId: Long? = null,
    val undoLoggedWallMs: Long = 0L,
    val undoRemainingSec: Int = 0,
    val showEveningCheckInCard: Boolean = false,
    val showPostOnboardingSetup: Boolean = false,
    val toastMessage: String? = null,
    val hasLoggedInSession: Boolean = false,
    // Phase 2 dynamically computed rhythm state
    val baselineProgressPercent: Int = 0,
    val goodDaysCount: Int = 0,
    val calendarDaysElapsed: Int = 0,
    val pendingQuestions: List<PendingGapQuestion> = emptyList(),
    val paceStats: PaceStats? = null,
    val showRevealCard: Boolean = false,
    val isMediumConfidenceReveal: Boolean = false,
    val showLoggingHelpCard: Boolean = false,
    // Phase 3 state
    val activeDelayOffer: DelayOffer? = null,
    val countdownRemainingSec: Int = 0,
    val todayLoggedCount: Int = 0,
    val baselineMedianCount: Int? = null,
    val controlRatePercent: Int? = null,
    val longestWaitMin: Int = 0,
    val activePeriods: Set<PacePeriod> = emptySet(),
    val delayMinByPeriod: Map<PacePeriod, Int> = emptyMap(),
    val currentPeriod: PacePeriod = PacePeriod.P1,
    val dueQuitCheckInDay: Int? = null,
    val daysSinceQuit: Int = 0,
    val showSlipPrompt: Boolean = false,
    val showSpecialistSuggestion: Boolean = false,
    val showEmotionalSupportCard: Boolean = false,
    val showQuitDatePicker: Boolean = false,
    // Phase 4 Ramadan & Post-Ramadan state
    val ramadanPromptType: RamadanPromptType = RamadanPromptType.NONE,
    val isRamadanMode: Boolean = false,
    val isPostRamadanMode: Boolean = false,
    val isRamadanDaytimeFast: Boolean = false,
    val ramadanNightIndex: Int = 0,
    val ramadanCurrentPeriod: RamadanPeriod? = null,
    val ramadanMaghribHHmm: String = "",
    val ramadanFajrHHmm: String = "",
    val ramadanCityNameAr: String = RamadanCities.DEFAULT_CITY.nameAr,
    val ramadanCityNameEn: String = RamadanCities.DEFAULT_CITY.nameEn,
    val showMaghribConfirmCard: Boolean = false,
    val showCityPickerSheet: Boolean = false,
    val showRamadanQuitOffer: Boolean = false,
    val postRamadanClosedDaysCount: Int = 0
)

class HabitViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = HabitRepository(HabitDatabase.getInstance(appContext))
    private val bioDayResolver = BioDayResolver(Clock.systemDefaultZone())
    private val phaseMachine = PhaseMachine(Clock.systemDefaultZone())
    private val ramadanCalendar = RamadanCalendar(Clock.systemDefaultZone())

    private val _uiState = MutableStateFlow(HabitUiState())
    val uiState: StateFlow<HabitUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val baseFlow = combine(
                repository.profileFlow,
                repository.allEventsFlow,
                repository.allGapAnswersFlow,
                repository.allBlockedPeriodsFlow,
                repository.allDayNotesFlow
            ) { profile, events, gapAnswers, blockedPeriods, dayNotes ->
                BaseSnapshot(profile, events, gapAnswers, blockedPeriods, dayNotes)
            }

            combine(baseFlow, repository.allDelayOffersFlow) { base, offers ->
                FullSnapshot(base, offers)
            }.collect { (snap, offers) ->
                val activeBlocked = snap.blockedPeriods.firstOrNull { it.endEpochMs == null }
                val latestEvent = snap.events.maxByOrNull { it.atEpochMs }
                val latestNote = snap.dayNotes.maxByOrNull { it.firstEventId }
                val activeOffer = offers.firstOrNull { it.outcome == null }

                val isRamadan = snap.profile?.ramadanState == HabitRamadanState.RAMADAN
                val isPostRamadan = snap.profile?.ramadanState == HabitRamadanState.POST_RAMADAN
                val (lat, lon) = RamadanCities.resolveCoordinates(snap.profile)
                val zoneId = ZoneId.systemDefault()
                val nowMs = System.currentTimeMillis()
                val todayDate = LocalDate.now(zoneId)
                val todaySun = ramadanCalendar.sunTimesFor(todayDate, lat, lon)
                val nightWindow = ramadanCalendar.nightWindowStartingOn(todayDate, lat, lon)
                val isDaytimeFast = isRamadan && ramadanCalendar.isDaytimeFast(nowMs, lat, lon, zoneId)
                val nightIdx = if (isRamadan) {
                    RamadanCalendar.ramadanNightIndex(todayDate, snap.profile?.ramadanStartEpochDay)
                } else {
                    0
                }
                val ramadanPeriod = if (isRamadan && !isDaytimeFast) {
                    val activeBounds = if (nowMs >= todaySun.maghribEpochMs) {
                        nightWindow.maghribEpochMs to nightWindow.nextFajrEpochMs
                    } else {
                        val prevWindow = ramadanCalendar.nightWindowStartingOn(todayDate.minusDays(1), lat, lon)
                        prevWindow.maghribEpochMs to prevWindow.nextFajrEpochMs
                    }
                    RamadanCalendar.ramadanPeriodFor(nowMs, activeBounds.first, activeBounds.second)
                } else {
                    null
                }
                val selectedCity = RamadanCities.findByKey(snap.profile?.manualCityKey) ?: RamadanCities.DEFAULT_CITY

                val bioResult = if (snap.profile != null) {
                    if (isRamadan) {
                        bioDayResolver.resolveRamadanNights(
                            events = snap.events.filter { it.mode == com.example.habit.HabitMode.RAMADAN || it.atEpochMs >= (snap.profile.ramadanStartEpochDay ?: 0L) * 86_400_000L },
                            lat = lat,
                            lon = lon,
                            ramadanCalendar = ramadanCalendar,
                            dayNotes = snap.dayNotes
                        )
                    } else {
                        bioDayResolver.resolve(
                            events = snap.events,
                            profile = snap.profile,
                            gapAnswers = snap.gapAnswers,
                            dayNotes = snap.dayNotes
                        )
                    }
                } else {
                    null
                }

                // Phase 2 sleep auto-update (normal mode only)
                val suggestedUpdate = if (!isRamadan) bioResult?.suggestedSleepUpdate else null
                var effectiveProfile = snap.profile
                if (effectiveProfile != null && effectiveProfile.onboardingCompleted && suggestedUpdate != null) {
                    val updatedProfile = repository.applySleepWindowUpdate(suggestedUpdate)
                    if (updatedProfile != null) {
                        effectiveProfile = updatedProfile
                        if (suggestedUpdate.workdayStartMin != null || suggestedUpdate.offDayStartMin != null) {
                            HabitAlarmScheduler.scheduleEveningCheckIn(appContext, updatedProfile)
                        }
                    }
                }

                // Phase 3 PhaseMachine transitions & daily adjustments
                val phaseEval = if (effectiveProfile != null && bioResult != null && effectiveProfile.onboardingCompleted) {
                    phaseMachine.evaluate(effectiveProfile, bioResult, offers).also { eval ->
                        if (eval.changed) {
                            repository.saveProfile(eval.updatedProfile)
                            effectiveProfile = eval.updatedProfile
                        }
                    }
                } else {
                    null
                }

                val paceStats = bioResult?.let { PaceEngine.compute(it, snap.blockedPeriods) }
                val goodDays = bioResult?.goodDaysCount ?: 0
                val calendarDays = bioResult?.calendarDaysElapsed ?: 0
                val progressPct = ((goodDays * 100) / HabitConfig.BASELINE_REQUIRED_GOOD_DAYS)
                    .coerceIn(0, 100)
                val highConfidenceReveal = goodDays >= HabitConfig.BASELINE_REQUIRED_GOOD_DAYS
                val fallbackReveal = !highConfidenceReveal &&
                    calendarDays >= HabitConfig.BASELINE_FALLBACK_CALENDAR_DAYS &&
                    goodDays >= HabitConfig.BASELINE_FALLBACK_MIN_GOOD_DAYS
                val showLoggingHelp = (phaseEval?.suggestEasierLogging == true) ||
                    (calendarDays >= HabitConfig.BASELINE_FALLBACK_CALENDAR_DAYS &&
                        goodDays < HabitConfig.BASELINE_FALLBACK_MIN_GOOD_DAYS)

                // Schedule single sleep-guarded SYNC prompt if entering SYNC
                if (effectiveProfile != null &&
                    effectiveProfile!!.phase == HabitPhase.SYNC &&
                    paceStats?.nextPredictedUrgeEpochMs != null &&
                    !effectiveProfile!!.paused &&
                    !effectiveProfile!!.reducedNotifications
                ) {
                    val predMs = paceStats.nextPredictedUrgeEpochMs!!
                    val intervalMs = paceStats.overallMedianMs ?: HabitConfig.SYNC_ACCURACY_MIN_MS
                    if (predMs != effectiveProfile!!.lastPredictedUrgeEpochMs) {
                        repository.saveSyncPrediction(predMs, intervalMs)
                        HabitAlarmScheduler.schedulePromptIfAwake(
                            context = appContext,
                            profile = effectiveProfile,
                            triggerAtMs = predMs,
                            promptKind = HabitNotifications.PROMPT_KIND_SYNC
                        )
                    }
                }

                // Schedule Day 7 morning prompt once when entering PROBE (at next wake time, sleep-guarded)
                if (effectiveProfile != null &&
                    effectiveProfile!!.phase == HabitPhase.PROBE &&
                    !effectiveProfile!!.day7PromptSent &&
                    !effectiveProfile!!.paused &&
                    !effectiveProfile!!.reducedNotifications
                ) {
                    val nowZoned = ZonedDateTime.now(ZoneId.systemDefault())
                    val wakeTriggerMs = HabitScheduleResolver.nextWakeTriggerMs(effectiveProfile!!, nowZoned)
                    val scheduled = HabitAlarmScheduler.schedulePromptIfAwake(
                        context = appContext,
                        profile = effectiveProfile,
                        triggerAtMs = wakeTriggerMs,
                        promptKind = HabitNotifications.PROMPT_KIND_DAY7
                    )
                    if (scheduled) {
                        repository.markDay7PromptSent()
                        effectiveProfile = effectiveProfile!!.copy(day7PromptSent = true)
                    }
                }

                val todayLogged = bioResult?.days?.lastOrNull()?.takeIf { !it.closed }?.loggedCount ?: 0
                val baselineCounts = bioResult?.days
                    ?.filter { it.closed && it.goodDay }
                    ?.map { it.loggedCount.toLong() }
                    .orEmpty()
                val baselineMedianCount = PaceEngine.median(baselineCounts)?.toInt()

                val controlRate = DelayOfferEngine.successRate(offers)?.let { (it * 100.0).toInt() }
                val longestWait = DelayOfferEngine.longestCompletedWaitMin(offers)

                val currentPeriod = if (bioResult?.days?.lastOrNull() != null) {
                    val wakeMs = PaceEngine.estimatedWakeEpochMs(bioResult.days.last())
                    PaceEngine.periodForElapsedMs(System.currentTimeMillis() - wakeMs)
                } else {
                    PacePeriod.P1
                }

                val remainingSec = activeOffer?.let {
                    ((DelayOfferEngine.countdownEndEpochMs(it) - System.currentTimeMillis() + 999L) / 1_000L)
                        .toInt()
                        .coerceAtLeast(0)
                } ?: 0

                val todayEpochDay = LocalDate.now().toEpochDay()
                val daysSinceQuit = effectiveProfile?.quitDateEpochDay?.let { (todayEpochDay - it).toInt() } ?: 0
                val distressDetected = PhaseMachine.detectEmotionalDistress(effectiveProfile?.reason) ||
                    PhaseMachine.detectEmotionalDistress(effectiveProfile?.lastSlipTrigger)

                // Phase 4: Evaluate Ramadan/Eid confirmation prompt and POST_RAMADAN 3-day completion
                var postRamadanClosedCount = 0
                if (effectiveProfile != null && effectiveProfile!!.onboardingCompleted) {
                    if (effectiveProfile!!.ramadanState == HabitRamadanState.POST_RAMADAN && bioResult != null) {
                        val postStartMs = (effectiveProfile!!.postRamadanStartEpochDay ?: 0L) * 86_400_000L
                        val postClosed = bioResult.days.filter { it.closed && it.endEpochMs >= postStartMs }
                        postRamadanClosedCount = postClosed.size
                        val completion = ramadanCalendar.evaluatePostRamadanCompletion(effectiveProfile!!, postClosed)
                        if (completion.ready) {
                            repository.saveProfile(completion.updatedProfile)
                            effectiveProfile = completion.updatedProfile
                        }
                    }
                }

                val ramadanPromptType = if (effectiveProfile != null) {
                    val evalType = ramadanCalendar.evaluatePrompt(effectiveProfile!!)
                    if (evalType == RamadanPromptType.AUTO_ADOPT_RAMADAN) {
                        val adopted = ramadanCalendar.autoAdoptRamadan(
                            profile = effectiveProfile!!,
                            baselineMedianCount = baselineMedianCount
                        )
                        repository.saveProfile(adopted)
                        effectiveProfile = adopted
                        RamadanPromptType.NONE
                    } else if (evalType == RamadanPromptType.AUTO_ADOPT_EID) {
                        val adopted = ramadanCalendar.autoAdoptEid(effectiveProfile!!)
                        repository.saveProfile(adopted)
                        effectiveProfile = adopted
                        RamadanPromptType.NONE
                    } else {
                        evalType
                    }
                } else {
                    RamadanPromptType.NONE
                }

                val isRamadanFinal = effectiveProfile?.ramadanState == HabitRamadanState.RAMADAN
                val isPostRamadanFinal = effectiveProfile?.ramadanState == HabitRamadanState.POST_RAMADAN

                _uiState.update { state ->
                    state.copy(
                        isLoaded = true,
                        profile = effectiveProfile,
                        activeBlockedPeriod = activeBlocked,
                        latestEvent = latestEvent,
                        latestDayNote = latestNote,
                        baselineProgressPercent = progressPct,
                        goodDaysCount = goodDays,
                        calendarDaysElapsed = calendarDays,
                        pendingQuestions = bioResult?.pendingQuestions.orEmpty(),
                        paceStats = paceStats,
                        showRevealCard = highConfidenceReveal || fallbackReveal,
                        isMediumConfidenceReveal = fallbackReveal || effectiveProfile?.lowConfidence == true,
                        showLoggingHelpCard = showLoggingHelp,
                        activeDelayOffer = activeOffer,
                        countdownRemainingSec = remainingSec,
                        todayLoggedCount = todayLogged,
                        baselineMedianCount = baselineMedianCount,
                        controlRatePercent = controlRate,
                        longestWaitMin = longestWait,
                        activePeriods = phaseEval?.activePeriods ?: PhaseMachine.decodeActivePeriods(effectiveProfile?.activePeriods),
                        delayMinByPeriod = phaseEval?.delayMinByPeriod ?: PhaseMachine.decodeDelayMap(effectiveProfile?.delayMinByPeriod),
                        currentPeriod = currentPeriod,
                        dueQuitCheckInDay = phaseEval?.dueQuitCheckInDay,
                        daysSinceQuit = daysSinceQuit,
                        showSpecialistSuggestion = effectiveProfile?.phase == HabitPhase.QUIT &&
                            PhaseMachine.shouldSuggestSpecialist(todayLogged),
                        showEmotionalSupportCard = distressDetected,
                        ramadanPromptType = ramadanPromptType,
                        isRamadanMode = isRamadanFinal,
                        isPostRamadanMode = isPostRamadanFinal,
                        isRamadanDaytimeFast = isRamadanFinal && isDaytimeFast,
                        ramadanNightIndex = nightIdx,
                        ramadanCurrentPeriod = ramadanPeriod,
                        ramadanMaghribHHmm = RamadanCalendar.formatEpochTimeHHmm(todaySun.maghribEpochMs, zoneId),
                        ramadanFajrHHmm = RamadanCalendar.formatEpochTimeHHmm(todaySun.fajrEpochMs, zoneId),
                        ramadanCityNameAr = selectedCity.nameAr,
                        ramadanCityNameEn = selectedCity.nameEn,
                        showMaghribConfirmCard = isRamadanFinal && effectiveProfile?.ramadanMaghribConfirmed == false,
                        postRamadanClosedDaysCount = postRamadanClosedCount
                    )
                }
            }
        }

        // Countdown ticker for both 60s Undo and active Wait-with-me DelayOffer
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val nowMs = System.currentTimeMillis()
                val current = _uiState.value

                var nextUndoId = current.undoEventId
                var nextUndoWall = current.undoLoggedWallMs
                var nextUndoSec = current.undoRemainingSec
                if (nextUndoId != null && nextUndoWall > 0L) {
                    val remainingMs = HabitConfig.UNDO_WINDOW_MS - (nowMs - nextUndoWall)
                    if (remainingMs <= 0L) {
                        nextUndoId = null
                        nextUndoWall = 0L
                        nextUndoSec = 0
                    } else {
                        nextUndoSec = ((remainingMs + 999L) / 1_000L).toInt()
                    }
                }

                val offerSec = current.activeDelayOffer?.let {
                    ((DelayOfferEngine.countdownEndEpochMs(it) - nowMs + 999L) / 1_000L)
                        .toInt()
                        .coerceAtLeast(0)
                } ?: 0

                if (nextUndoSec != current.undoRemainingSec ||
                    nextUndoId != current.undoEventId ||
                    offerSec != current.countdownRemainingSec
                ) {
                    _uiState.update {
                        it.copy(
                            undoEventId = nextUndoId,
                            undoLoggedWallMs = nextUndoWall,
                            undoRemainingSec = nextUndoSec,
                            countdownRemainingSec = offerSec
                        )
                    }
                }
            }
        }
    }

    fun setOpenEveningCheckIn(open: Boolean) {
        _uiState.update { it.copy(showEveningCheckInCard = open) }
    }

    fun dismissToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun dismissPostOnboardingSetup() {
        _uiState.update { it.copy(showPostOnboardingSetup = false) }
    }

    fun openQuitDatePicker(open: Boolean) {
        _uiState.update { it.copy(showQuitDatePicker = open) }
    }

    fun completeOnboarding(
        sleepStartMin: Int,
        sleepEndMin: Int,
        scheduleType: String,
        offDaysBitmask: Int,
        offDaySleepMode: String,
        offDaySleepStartMin: Int?,
        offDaySleepEndMin: Int?,
        paceStyle: String
    ) {
        viewModelScope.launch {
            val saved = repository.completeOnboarding(
                sleepStartMin = sleepStartMin,
                sleepEndMin = sleepEndMin,
                scheduleType = scheduleType,
                offDaysBitmask = offDaysBitmask,
                offDaySleepMode = offDaySleepMode,
                offDaySleepStartMin = offDaySleepStartMin,
                offDaySleepEndMin = offDaySleepEndMin,
                paceStyle = paceStyle
            )
            HabitAlarmScheduler.scheduleEveningCheckIn(appContext, saved)
            HabitAlarmScheduler.scheduleRamadanCheck(appContext, saved)
            if (!saved.paused && !saved.reducedNotifications) {
                HabitNotifications.postQuietLogger(appContext, isBlockedActive = false)
            }
            _uiState.update { it.copy(showPostOnboardingSetup = true) }
        }
    }

    fun logSmoke(backdateMinutes: Int = 0, isArabic: Boolean) {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val profile = _uiState.value.profile
            val (lat, lon) = RamadanCities.resolveCoordinates(profile)
            val isRamadanDaytime = profile?.ramadanState == HabitRamadanState.RAMADAN &&
                ramadanCalendar.isDaytimeFast(nowMs, lat, lon, ZoneId.systemDefault())
            val result = repository.logSmoke(
                source = HabitSource.APP,
                backdateMinutes = backdateMinutes,
                nowEpochMs = nowMs
            )
            HabitNotifications.pulseShortHaptic(appContext)
            when (result) {
                is LogSmokeResult.Logged -> {
                    val resolvedOffer = repository.resolveActiveOfferOnSmoke(result.event.atEpochMs)
                    if (resolvedOffer != null) {
                        HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
                    }
                    // Daytime Ramadan log: save silently with ZERO comment, judgment, or prompt
                    if (isRamadanDaytime) {
                        _uiState.update {
                            it.copy(
                                undoEventId = result.event.id,
                                undoLoggedWallMs = nowMs,
                                undoRemainingSec = (HabitConfig.UNDO_WINDOW_MS / 1_000L).toInt(),
                                hasLoggedInSession = true,
                                showSlipPrompt = false
                            )
                        }
                        return@launch
                    }
                    val isQuitPhase = profile?.phase == HabitPhase.QUIT
                    _uiState.update {
                        it.copy(
                            undoEventId = result.event.id,
                            undoLoggedWallMs = nowMs,
                            undoRemainingSec = (HabitConfig.UNDO_WINDOW_MS / 1_000L).toInt(),
                            hasLoggedInSession = true,
                            showSlipPrompt = isQuitPhase,
                            toastMessage = if (isArabic) {
                                when {
                                    isQuitPhase -> "تم التسجيل — لا بأس، تقدمك محفوظ"
                                    backdateMinutes > 0 -> "تم التسجيل (قبل $backdateMinutes د)"
                                    else -> "تم تسجيل سيجارة"
                                }
                            } else {
                                when {
                                    isQuitPhase -> "Logged — your progress stays intact"
                                    backdateMinutes > 0 -> "Logged ($backdateMinutes min ago)"
                                    else -> "Cigarette logged"
                                }
                            }
                        )
                    }
                    if (profile != null && !profile.paused && !profile.reducedNotifications) {
                        HabitNotifications.postLoggedConfirmation(
                            context = appContext,
                            eventId = result.event.id,
                            loggedWallMs = nowMs,
                            deduplicated = false
                        )
                    }
                }
                is LogSmokeResult.Deduplicated -> {
                    _uiState.update {
                        it.copy(
                            toastMessage = if (isArabic) "سُجّلت قبل لحظات" else "Already logged moments ago"
                        )
                    }
                }
            }
        }
    }

    fun startWaitWithMe(isArabic: Boolean) {
        val state = _uiState.value
        val profile = state.profile ?: return
        if (state.isRamadanMode &&
            (state.isRamadanDaytimeFast || !RamadanCalendar.isDelayAllowedInRamadan(state.ramadanNightIndex))
        ) {
            return
        }
        viewModelScope.launch {
            val targetPeriod = state.currentPeriod
            val delayMin = state.delayMinByPeriod[targetPeriod] ?: HabitConfig.PROBE_DELAY_MIN
            val recordedPeriod = if (state.isRamadanMode && state.ramadanCurrentPeriod != null) {
                state.ramadanCurrentPeriod.name
            } else {
                targetPeriod.name
            }
            val offer = repository.startDelayOffer(
                delayMin = delayMin,
                period = recordedPeriod,
                phase = profile.phase
            )
            HabitAlarmScheduler.scheduleNoSmokeResolution(appContext, offer)
            HabitNotifications.pulseShortHaptic(appContext)
            if (!profile.paused && !profile.reducedNotifications) {
                HabitNotifications.postActiveCountdown(
                    context = appContext,
                    offer = offer,
                    reason = profile.reason,
                    copingChoices = profile.copingChoices
                )
            }
            _uiState.update {
                it.copy(
                    toastMessage = if (isArabic) "بدأ انتظار هادئ لمدة $delayMin د" else "Calm ${delayMin}m wait started"
                )
            }
        }
    }

    fun refuseActiveWait(isArabic: Boolean) {
        viewModelScope.launch {
            repository.refuseActiveOffer()
            HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
            val profile = _uiState.value.profile
            if (profile != null && !profile.paused && !profile.reducedNotifications) {
                val showWait = profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT
                HabitNotifications.postQuietLogger(
                    context = appContext,
                    isBlockedActive = _uiState.value.activeBlockedPeriod != null,
                    showWaitAction = showWait
                )
            }
            _uiState.update {
                it.copy(
                    toastMessage = if (isArabic) "لا بأس، متى ما أردت يمكنك المحاولة مجدداً" else "No pressure — try again whenever you're ready"
                )
            }
        }
    }

    fun setQuitDaysAhead(daysAhead: Int, isArabic: Boolean) {
        val clamped = daysAhead.coerceIn(HabitConfig.QUIT_MIN_DAYS_AHEAD, HabitConfig.QUIT_MAX_DAYS_AHEAD)
        val targetEpochDay = LocalDate.now().plusDays(clamped.toLong()).toEpochDay()
        viewModelScope.launch {
            repository.setQuitDate(targetEpochDay)
            _uiState.update {
                it.copy(
                    showQuitDatePicker = false,
                    toastMessage = if (isArabic) "تم تثبيت تاريخك الاختياري" else "Optional quit date saved"
                )
            }
        }
    }

    fun submitSlipTrigger(trigger: String, isArabic: Boolean) {
        viewModelScope.launch {
            repository.saveSlipTrigger(trigger)
            _uiState.update {
                it.copy(
                    showSlipPrompt = false,
                    toastMessage = if (isArabic) "تم حفظ الملاحظة محلياً" else "Note saved locally"
                )
            }
        }
    }

    fun acknowledgeQuitCheckIn(day: Int) {
        viewModelScope.launch {
            repository.markQuitCheckInSent(day)
        }
    }

    fun undoRecentLog(isArabic: Boolean) {
        val state = _uiState.value
        val eventId = state.undoEventId ?: return
        val loggedWallMs = state.undoLoggedWallMs
        viewModelScope.launch {
            val undone = repository.undoLog(eventId = eventId, loggedAtWallMs = loggedWallMs)
            _uiState.update {
                it.copy(
                    undoEventId = null,
                    undoLoggedWallMs = 0L,
                    undoRemainingSec = 0,
                    toastMessage = if (undone) {
                        if (isArabic) "تم التراجع عن التسجيل" else "Log undone"
                    } else {
                        if (isArabic) "انتهت مهلة التراجع" else "Undo window expired"
                    }
                )
            }
            val profile = _uiState.value.profile
            if (profile != null && !profile.paused && !profile.reducedNotifications) {
                val showWait = profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT
                HabitNotifications.postQuietLogger(
                    context = appContext,
                    isBlockedActive = _uiState.value.activeBlockedPeriod != null,
                    showWaitAction = showWait
                )
            }
        }
    }

    fun answerGapQuestion(prevEventId: Long, nextEventId: Long, slept: Boolean, isArabic: Boolean) {
        viewModelScope.launch {
            repository.saveGapAnswer(prevEventId = prevEventId, nextEventId = nextEventId, slept = slept)
            _uiState.update {
                it.copy(toastMessage = if (isArabic) "تم تحديث خريطتك" else "Your rhythm map updated")
            }
        }
    }

    fun answerForgottenLogQuestion(
        prevEventId: Long,
        nextEventId: Long,
        missedBucket: String,
        isArabic: Boolean
    ) {
        viewModelScope.launch {
            repository.resolveForgottenLog(
                prevEventId = prevEventId,
                nextEventId = nextEventId,
                missedBucket = missedBucket
            )
            _uiState.update {
                it.copy(toastMessage = if (isArabic) "تم حفظ إجابتك محلياً" else "Answer saved locally")
            }
        }
    }

    fun toggleBlockedPeriod(isArabic: Boolean) {
        viewModelScope.launch {
            val active = repository.toggleBlockedPeriod()
            HabitNotifications.pulseShortHaptic(appContext)
            val profile = _uiState.value.profile
            if (profile != null && !profile.paused && !profile.reducedNotifications) {
                val showWait = profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT
                HabitNotifications.postQuietLogger(
                    context = appContext,
                    isBlockedActive = active != null,
                    showWaitAction = showWait
                )
            }
            _uiState.update {
                it.copy(
                    toastMessage = if (active != null) {
                        if (isArabic) "بدأت فترة عدم القدرة على التدخين" else "Blocked period started"
                    } else {
                        if (isArabic) "انتهت فترة عدم القدرة" else "Blocked period ended"
                    }
                )
            }
        }
    }

    fun saveEveningMissedBucket(bucket: String, isArabic: Boolean) {
        viewModelScope.launch {
            repository.saveEveningMissedBucket(bucket)
            HabitNotifications.cancelEveningCheckIn(appContext)
            _uiState.update {
                it.copy(
                    showEveningCheckInCard = false,
                    toastMessage = if (isArabic) "تم حفظ ملاحظة اليوم" else "Today's note saved"
                )
            }
        }
    }

    fun saveTtfcBucket(bucket: String, isArabic: Boolean) {
        viewModelScope.launch {
            repository.saveTtfcBucket(bucket)
            _uiState.update {
                it.copy(toastMessage = if (isArabic) "تم الحفظ محلياً" else "Saved locally")
            }
        }
    }

    fun updateOptionalField(
        waitTolerance: String? = null,
        calmPeriod: String? = null,
        copingChoices: String? = null,
        reason: String? = null,
        isArabic: Boolean
    ) {
        viewModelScope.launch {
            repository.updateOptionalCard(
                waitTolerance = waitTolerance,
                calmPeriod = calmPeriod,
                copingChoices = copingChoices,
                reason = reason
            )
            _uiState.update {
                it.copy(toastMessage = if (isArabic) "تم التحديث محلياً" else "Updated locally")
            }
        }
    }

    fun saveSettings(
        sleepStartMin: Int,
        sleepEndMin: Int,
        scheduleType: String,
        offDaysBitmask: Int,
        offDaySleepMode: String,
        offDaySleepStartMin: Int?,
        offDaySleepEndMin: Int?,
        paceStyle: String,
        paused: Boolean,
        reducedNotifications: Boolean,
        isArabic: Boolean
    ) {
        viewModelScope.launch {
            val existing = repository.getProfile() ?: HabitProfile()
            val updated = existing.copy(
                id = HabitConfig.PROFILE_SINGLETON_ID,
                sleepStartMin = HabitRepository.normalizeMinuteOfDay(sleepStartMin),
                sleepEndMin = HabitRepository.normalizeMinuteOfDay(sleepEndMin),
                scheduleType = scheduleType,
                offDaysBitmask = offDaysBitmask,
                offDaySleepMode = offDaySleepMode,
                offDaySleepStartMin = offDaySleepStartMin?.let(HabitRepository::normalizeMinuteOfDay),
                offDaySleepEndMin = offDaySleepEndMin?.let(HabitRepository::normalizeMinuteOfDay),
                paceStyle = paceStyle,
                paused = paused,
                reducedNotifications = reducedNotifications,
                onboardingCompleted = true
            )
            repository.saveProfile(updated)
            HabitAlarmScheduler.scheduleEveningCheckIn(appContext, updated)
            HabitAlarmScheduler.scheduleRamadanCheck(appContext, updated)
            if (paused || reducedNotifications) {
                HabitAlarmScheduler.cancelPrompt(appContext)
                HabitNotifications.cancelAll(appContext)
            } else {
                val isRamadan = updated.ramadanState == HabitRamadanState.RAMADAN
                val showWait = !isRamadan && (updated.phase == HabitPhase.PROBE || updated.phase == HabitPhase.ADAPT)
                HabitNotifications.postQuietLogger(
                    context = appContext,
                    isBlockedActive = _uiState.value.activeBlockedPeriod != null,
                    showWaitAction = showWait
                )
            }
            _uiState.update {
                it.copy(toastMessage = if (isArabic) "تم حفظ الإعدادات" else "Settings saved")
            }
        }
    }

    // Phase 4 actions
    fun openCityPicker(open: Boolean) {
        _uiState.update { it.copy(showCityPickerSheet = open) }
    }

    fun toggleRamadanQuitOffer(show: Boolean) {
        _uiState.update { it.copy(showRamadanQuitOffer = show) }
    }

    fun confirmMaghribTime(isArabic: Boolean) {
        viewModelScope.launch {
            repository.confirmMaghribTime()
            showToast(if (isArabic) "تم تأكيد وقت المغرب" else "Maghrib time confirmed")
        }
    }

    fun selectManualCity(city: RamadanCity, isArabic: Boolean) {
        viewModelScope.launch {
            repository.saveManualCity(city)
            _uiState.update {
                it.copy(
                    showCityPickerSheet = false,
                    toastMessage = if (isArabic) "تم تحديث المدينة لإيقاعي: ${city.nameAr}" else "City updated for My Rhythm: ${city.nameEn}"
                )
            }
        }
    }

    fun answerRamadanConfirmYes(isArabic: Boolean) {
        val state = _uiState.value
        val profile = state.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(
                ramadanCalendar.onRamadanConfirmYes(
                    profile = profile,
                    baselineMedianCount = state.baselineMedianCount
                )
            )
            HabitNotifications.cancelRamadanPrompt(appContext)
            showToast(if (isArabic) "تم تفعيل وضع رمضان بهدوء" else "Ramadan mode enabled")
        }
    }

    fun answerRamadanConfirmNotYet() {
        val state = _uiState.value
        val profile = state.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(
                ramadanCalendar.onRamadanConfirmNotYet(
                    profile = profile,
                    baselineMedianCount = state.baselineMedianCount
                )
            )
            HabitNotifications.cancelRamadanPrompt(appContext)
        }
    }

    fun answerRamadanOptOut(isArabic: Boolean) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(ramadanCalendar.onRamadanOptOut(profile))
            HabitNotifications.cancelRamadanPrompt(appContext)
            showToast(if (isArabic) "سيستمر الوضع العادي هذا العام" else "Normal mode will continue this year")
        }
    }

    fun answerEidConfirmYes(isArabic: Boolean) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(ramadanCalendar.onEidConfirmYes(profile))
            HabitNotifications.cancelRamadanPrompt(appContext)
            showToast(if (isArabic) "عيد مبارك — بدأ قياس 3 أيام بعد العيد" else "Eid Mubarak — 3-day post-Eid check started")
        }
    }

    fun answerEidConfirmNotYet() {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(ramadanCalendar.onEidConfirmNotYet(profile))
            HabitNotifications.cancelRamadanPrompt(appContext)
        }
    }

    fun manualSetRamadanMode(isArabic: Boolean) {
        val state = _uiState.value
        val profile = state.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(
                ramadanCalendar.manualSetRamadanActive(
                    profile = profile,
                    baselineMedianCount = state.baselineMedianCount
                )
            )
            showToast(if (isArabic) "تم التبديل إلى وضع رمضان" else "Switched to Ramadan mode")
        }
    }

    fun manualSetPostRamadanMode(isArabic: Boolean) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(ramadanCalendar.manualSetPostRamadan(profile))
            showToast(if (isArabic) "تم التبديل إلى وضع ما بعد العيد" else "Switched to Post-Eid mode")
        }
    }

    fun manualClearRamadanMode(isArabic: Boolean) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            repository.saveProfile(ramadanCalendar.manualClearRamadanOverlay(profile))
            showToast(if (isArabic) "تم العودة إلى الوضع العادي" else "Returned to normal mode")
        }
    }

    fun postQuietNotificationNow(isArabic: Boolean) {
        if (!HabitNotifications.canPostNotifications(appContext)) {
            showToast(
                if (isArabic) "إذن الإشعارات غير مفعّل — يمكنك التسجيل من التطبيق أو الشريط السريع"
                else "Notifications are off — you can still log in-app or via Quick Tile"
            )
            return
        }
        val profile = _uiState.value.profile
        val showWait = profile?.phase == HabitPhase.PROBE || profile?.phase == HabitPhase.ADAPT
        HabitNotifications.postQuietLogger(
            context = appContext,
            isBlockedActive = _uiState.value.activeBlockedPeriod != null,
            showWaitAction = showWait
        )
        showToast(if (isArabic) "تم إظهار إشعار التسجيل الهادئ" else "Quiet logging notification posted")
    }

    fun requestQuickSettingsTile(isArabic: Boolean) {
        LogTileService.requestAddTile(appContext) { resultCode ->
            val msg = when (resultCode) {
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                    if (isArabic) "تمت إضافة زر سجّل سيجارة إلى الشريط السريع"
                    else "Quick Settings tile added"
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    if (isArabic) "الزر مضاف بالفعل في الشريط السريع"
                    else "Quick Settings tile is already added"
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                    if (isArabic) "لم يُضف الزر — اسحبه يدوياً من تحرير الشريط السريع"
                    else "Not added — drag it manually from Quick Settings edit"
                else ->
                    if (isArabic) "تعذّر الطلب — اسحب الزر يدوياً من تحرير الشريط السريع"
                    else "Request unavailable — add the tile manually from Quick Settings"
            }
            showToast(msg)
        }
    }

    fun deleteAllData(isArabic: Boolean) {
        viewModelScope.launch {
            HabitAlarmScheduler.cancelAll(appContext)
            HabitNotifications.cancelAll(appContext)
            repository.clearAllData()
            _uiState.update {
                HabitUiState(
                    isLoaded = true,
                    toastMessage = if (isArabic) "تم حذف جميع بيانات إيقاعي" else "All rhythm data deleted"
                )
            }
        }
    }

    private data class BaseSnapshot(
        val profile: HabitProfile?,
        val events: List<SmokeEvent>,
        val gapAnswers: List<GapAnswer>,
        val blockedPeriods: List<BlockedPeriod>,
        val dayNotes: List<DayNote>
    )

    private data class FullSnapshot(
        val base: BaseSnapshot,
        val offers: List<DelayOffer>
    )
}
