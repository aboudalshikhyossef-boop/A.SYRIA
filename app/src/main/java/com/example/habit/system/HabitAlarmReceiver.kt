package com.example.habit.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitRepository
import com.example.habit.data.RamadanCities
import com.example.habit.domain.PaceEngine
import com.example.habit.domain.RamadanCalendar
import com.example.habit.domain.RamadanPromptType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles daily evening check-in, sleep-guarded Phase 3 prompts (`SYNC`, `DAY7`, `URGE`),
 * `SUCCESS_NOSMOKE` auto-resolution, and rescheduling across reboot / time / timezone / update.
 */
class HabitAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        val isEveningAlarm = action == HabitAlarmScheduler.ACTION_HABIT_EVENING_CHECKIN
        val isPromptAlarm = action == HabitAlarmScheduler.ACTION_HABIT_PROMPT
        val isNoSmokeCheck = action == HabitAlarmScheduler.ACTION_HABIT_NOSMOKE_CHECK
        val isRamadanCheck = action == HabitAlarmScheduler.ACTION_HABIT_RAMADAN_CHECK
        if (!isReschedule && !isEveningAlarm && !isPromptAlarm && !isNoSmokeCheck && !isRamadanCheck) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val repo = HabitRepository(HabitDatabase.getInstance(appContext))
                val profile = repo.getProfile()

                if (isNoSmokeCheck) {
                    val offerId = intent.getLongExtra(HabitNotifications.EXTRA_OFFER_ID, 0L)
                    if (offerId > 0L) {
                        repo.resolveOfferNoSmokeIfExpired(offerId)
                    }
                    if (profile != null && profile.onboardingCompleted && !profile.paused && !profile.reducedNotifications) {
                        val blocked = repo.getActiveBlockedPeriod() != null
                        val isRamadan = profile.ramadanState == HabitRamadanState.RAMADAN
                        val showWait = !isRamadan && (profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT)
                        HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWait)
                    }
                    return@launch
                }

                if (profile == null || !profile.onboardingCompleted || profile.paused) {
                    HabitAlarmScheduler.cancelAll(appContext)
                    return@launch
                }

                val nowMs = System.currentTimeMillis()
                val offsetSec = HabitScheduleResolver.currentZoneOffsetSec(nowMs)

                when {
                    isEveningAlarm -> {
                        HabitNotifications.postEveningCheckIn(appContext)
                        HabitAlarmScheduler.scheduleEveningCheckIn(
                            context = appContext,
                            profile = profile,
                            nowEpochMs = nowMs + 60_000L
                        )
                    }

                    isPromptAlarm -> {
                        // Strict sleep-window AND Ramadan daytime/silent-night suppression
                        val isRamadan = profile.ramadanState == HabitRamadanState.RAMADAN
                        val (lat, lon) = RamadanCities.resolveCoordinates(profile)
                        val cal = RamadanCalendar()
                        val nightIdx = RamadanCalendar.ramadanNightIndex(cal.todayLocal(), profile.ramadanStartEpochDay)
                        if (profile.reducedNotifications ||
                            PaceEngine.isInsideSleepWindow(nowMs, profile, offsetSec) ||
                            (isRamadan && (cal.isDaytimeFast(nowMs, lat, lon) || !RamadanCalendar.isDelayAllowedInRamadan(nightIdx)))
                        ) {
                            return@launch
                        }
                        when (intent.getStringExtra(HabitNotifications.EXTRA_PROMPT_KIND)) {
                            HabitNotifications.PROMPT_KIND_SYNC -> HabitNotifications.postSyncPrompt(appContext)
                            HabitNotifications.PROMPT_KIND_DAY7 -> HabitNotifications.postDay7MorningPrompt(appContext)
                            HabitNotifications.PROMPT_KIND_URGE -> HabitNotifications.postOptionalUrgePrompt(appContext)
                        }
                    }

                    isRamadanCheck -> {
                        val cal = RamadanCalendar()
                        when (cal.evaluatePrompt(profile)) {
                            RamadanPromptType.RAMADAN_CONFIRM -> {
                                repo.saveProfile(cal.recordRamadanPromptShown(profile))
                                if (!profile.reducedNotifications) {
                                    HabitNotifications.postRamadanConfirmPrompt(appContext)
                                }
                            }
                            RamadanPromptType.EID_CONFIRM -> {
                                repo.saveProfile(cal.recordEidPromptShown(profile))
                                if (!profile.reducedNotifications) {
                                    HabitNotifications.postEidConfirmPrompt(appContext)
                                }
                            }
                            RamadanPromptType.AUTO_ADOPT_RAMADAN -> {
                                repo.saveProfile(cal.autoAdoptRamadan(profile))
                            }
                            RamadanPromptType.AUTO_ADOPT_EID -> {
                                repo.saveProfile(cal.autoAdoptEid(profile))
                            }
                            RamadanPromptType.NONE -> Unit
                        }
                        HabitAlarmScheduler.scheduleRamadanCheck(appContext, profile, nowMs + 60_000L)
                    }

                    isReschedule -> {
                        HabitAlarmScheduler.scheduleEveningCheckIn(appContext, profile)
                        HabitAlarmScheduler.scheduleRamadanCheck(appContext, profile, nowMs)
                        val activeOffer = repo.getActiveDelayOffer()
                        if (activeOffer != null) {
                            HabitAlarmScheduler.scheduleNoSmokeResolution(appContext, activeOffer)
                            if (!profile.reducedNotifications) {
                                HabitNotifications.postActiveCountdown(
                                    context = appContext,
                                    offer = activeOffer,
                                    reason = profile.reason,
                                    copingChoices = profile.copingChoices
                                )
                            }
                        } else if (!profile.reducedNotifications) {
                            val blocked = repo.getActiveBlockedPeriod() != null
                            val isRamadan = profile.ramadanState == HabitRamadanState.RAMADAN
                            val showWait = !isRamadan && (profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT)
                            HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWait)
                        }
                    }
                }
            } catch (_: Throwable) {
                /* avoid crashing process on background IO; never log PII */
            } finally {
                pendingResult?.finish()
                scope.cancel()
            }
        }
    }
}
