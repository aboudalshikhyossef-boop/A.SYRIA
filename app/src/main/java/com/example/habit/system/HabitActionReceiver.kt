package com.example.habit.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import com.example.habit.HabitConfig
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.HabitSource
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitRepository
import com.example.habit.data.LogSmokeResult
import com.example.habit.data.RamadanCities
import com.example.habit.domain.BioDayResolver
import com.example.habit.domain.PaceEngine
import com.example.habit.domain.PacePeriod
import com.example.habit.domain.PhaseMachine
import com.example.habit.domain.RamadanCalendar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Handles silent one-tap actions from the `habit_pace` notification channel.
 * Contains zero Logcat output of timestamps, smoking counts, or user answers.
 *
 * CRITICAL rule:
 * - Only explicit `ACTION_START_WAIT` creates a `DelayOffer`.
 * - `ACTION_DISMISS_PROMPT` ("ليس الآن") and `ACTION_SYNC_NOT_YET` NEVER create a `DelayOffer`
 *   and NEVER count as `REFUSED`.
 */
class HabitActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val repo = HabitRepository(HabitDatabase.getInstance(appContext))
                val profile = repo.getProfile()
                val cal = RamadanCalendar()
                val isRamadan = profile?.ramadanState == HabitRamadanState.RAMADAN
                val (lat, lon) = RamadanCities.resolveCoordinates(profile)
                val nowWall = System.currentTimeMillis()
                val isRamadanDaytime = isRamadan && cal.isDaytimeFast(nowWall, lat, lon)
                val nightIndex = RamadanCalendar.ramadanNightIndex(cal.todayLocal(), profile?.ramadanStartEpochDay)
                val showWaitAction = when {
                    isRamadanDaytime -> false
                    isRamadan -> RamadanCalendar.isDelayAllowedInRamadan(nightIndex)
                    else -> profile?.phase == HabitPhase.PROBE || profile?.phase == HabitPhase.ADAPT
                }

                when (action) {
                    HabitNotifications.ACTION_LOG_NOW -> {
                        val nowMs = System.currentTimeMillis()
                        val result = repo.logSmoke(source = HabitSource.NOTIFICATION, nowEpochMs = nowMs)
                        HabitNotifications.pulseShortHaptic(appContext)
                        if (result is LogSmokeResult.Logged) {
                            repo.resolveActiveOfferOnSmoke(result.event.atEpochMs)
                            HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
                            if (!isRamadanDaytime) {
                                HabitNotifications.postLoggedConfirmation(
                                    context = appContext,
                                    eventId = result.event.id,
                                    loggedWallMs = nowMs,
                                    deduplicated = false
                                )
                                scheduleLoggerRestore(appContext, repo)
                            }
                        } else if (!isRamadanDaytime) {
                            HabitNotifications.postLoggedConfirmation(
                                context = appContext,
                                eventId = 0L,
                                loggedWallMs = nowMs,
                                deduplicated = true
                            )
                            scheduleLoggerRestore(appContext, repo)
                        }
                    }

                    HabitNotifications.ACTION_RAMADAN_YES -> {
                        HabitNotifications.cancelRamadanPrompt(appContext)
                        if (profile != null) {
                            repo.saveProfile(cal.onRamadanConfirmYes(profile))
                        }
                    }

                    HabitNotifications.ACTION_RAMADAN_NOT_YET -> {
                        HabitNotifications.cancelRamadanPrompt(appContext)
                        if (profile != null) {
                            repo.saveProfile(cal.onRamadanConfirmNotYet(profile))
                        }
                    }

                    HabitNotifications.ACTION_RAMADAN_OPT_OUT -> {
                        HabitNotifications.cancelRamadanPrompt(appContext)
                        if (profile != null) {
                            repo.saveProfile(cal.onRamadanOptOut(profile))
                        }
                    }

                    HabitNotifications.ACTION_EID_YES -> {
                        HabitNotifications.cancelRamadanPrompt(appContext)
                        if (profile != null) {
                            repo.saveProfile(cal.onEidConfirmYes(profile))
                        }
                    }

                    HabitNotifications.ACTION_EID_NOT_YET -> {
                        HabitNotifications.cancelRamadanPrompt(appContext)
                        if (profile != null) {
                            repo.saveProfile(cal.onEidConfirmNotYet(profile))
                        }
                    }

                    HabitNotifications.ACTION_START_WAIT -> {
                        HabitNotifications.cancelPrompt(appContext)
                        if (profile != null &&
                            (!isRamadan || (!isRamadanDaytime && RamadanCalendar.isDelayAllowedInRamadan(nightIndex)))
                        ) {
                            val delays = PhaseMachine.decodeDelayMap(profile.delayMinByPeriod)
                            val active = PhaseMachine.decodeActivePeriods(profile.activePeriods)
                            val events = repo.allEventsFlow.first()
                            val gapAnswers = repo.allGapAnswersFlow.first()
                            val dayNotes = repo.allDayNotesFlow.first()
                            val recordedPeriod = if (isRamadan) {
                                val today = cal.todayLocal()
                                val todaySun = cal.sunTimesFor(today, lat, lon)
                                val bounds = if (nowWall >= todaySun.maghribEpochMs) {
                                    val w = cal.nightWindowStartingOn(today, lat, lon)
                                    w.maghribEpochMs to w.nextFajrEpochMs
                                } else {
                                    val w = cal.nightWindowStartingOn(today.minusDays(1), lat, lon)
                                    w.maghribEpochMs to w.nextFajrEpochMs
                                }
                                RamadanCalendar.ramadanPeriodFor(nowWall, bounds.first, bounds.second)?.name ?: "R1"
                            } else {
                                val currentDay = BioDayResolver().resolve(
                                    events = events,
                                    profile = profile,
                                    gapAnswers = gapAnswers,
                                    dayNotes = dayNotes
                                ).days.lastOrNull()
                                if (currentDay != null) {
                                    val wakeMs = PaceEngine.estimatedWakeEpochMs(currentDay)
                                    PaceEngine.periodForElapsedMs(nowWall - wakeMs).name
                                } else {
                                    (active.firstOrNull() ?: PacePeriod.P1).name
                                }
                            }
                            val targetPeriod = PhaseMachine.parsePeriod(recordedPeriod) ?: active.firstOrNull() ?: PacePeriod.P1
                            val delayMin = delays[targetPeriod] ?: HabitConfig.PROBE_DELAY_MIN
                            val offer = repo.startDelayOffer(
                                delayMin = delayMin,
                                period = recordedPeriod,
                                phase = profile.phase
                            )
                            HabitAlarmScheduler.scheduleNoSmokeResolution(appContext, offer)
                            HabitNotifications.pulseShortHaptic(appContext)
                            HabitNotifications.postActiveCountdown(
                                context = appContext,
                                offer = offer,
                                reason = profile.reason,
                                copingChoices = profile.copingChoices
                            )
                        }
                    }

                    HabitNotifications.ACTION_REFUSE_WAIT -> {
                        val offerId = intent.getLongExtra(HabitNotifications.EXTRA_OFFER_ID, 0L)
                        val activeOffer = repo.getActiveDelayOffer()
                        if (offerId == 0L || activeOffer?.id == offerId) {
                            repo.refuseActiveOffer()
                            HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
                        }
                        val blocked = repo.getActiveBlockedPeriod() != null
                        HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWaitAction)
                    }

                    HabitNotifications.ACTION_LOG_AFTER_WAIT -> {
                        val nowMs = System.currentTimeMillis()
                        val result = repo.logSmoke(source = HabitSource.NOTIFICATION, nowEpochMs = nowMs)
                        HabitNotifications.pulseShortHaptic(appContext)
                        if (result is LogSmokeResult.Logged) {
                            repo.resolveActiveOfferOnSmoke(result.event.atEpochMs)
                            HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
                            HabitNotifications.postLoggedConfirmation(
                                context = appContext,
                                eventId = result.event.id,
                                loggedWallMs = nowMs,
                                deduplicated = false
                            )
                        } else {
                            HabitNotifications.postLoggedConfirmation(
                                context = appContext,
                                eventId = 0L,
                                loggedWallMs = nowMs,
                                deduplicated = true
                            )
                        }
                        scheduleLoggerRestore(appContext, repo)
                    }

                    HabitNotifications.ACTION_DISMISS_PROMPT,
                    HabitNotifications.ACTION_SYNC_NOT_YET -> {
                        // Intentionally creates NO DelayOffer and NEVER counts as REFUSED
                        HabitNotifications.cancelPrompt(appContext)
                    }

                    HabitNotifications.ACTION_SYNC_YES -> {
                        HabitNotifications.cancelPrompt(appContext)
                        HabitNotifications.pulseShortHaptic(appContext)
                    }

                    HabitNotifications.ACTION_SHOW_BACKDATE -> {
                        HabitNotifications.postBackdateChoices(appContext)
                    }

                    HabitNotifications.ACTION_LOG_BACKDATE -> {
                        val minutes = intent.getIntExtra(HabitNotifications.EXTRA_BACKDATE_MIN, 0)
                        if (minutes in 1..240) {
                            val nowMs = System.currentTimeMillis()
                            val result = repo.logSmoke(
                                source = HabitSource.NOTIFICATION,
                                backdateMinutes = minutes,
                                nowEpochMs = nowMs
                            )
                            HabitNotifications.pulseShortHaptic(appContext)
                            if (result is LogSmokeResult.Logged) {
                                repo.resolveActiveOfferOnSmoke(result.event.atEpochMs)
                                HabitAlarmScheduler.cancelNoSmokeResolution(appContext)
                                HabitNotifications.postLoggedConfirmation(
                                    context = appContext,
                                    eventId = result.event.id,
                                    loggedWallMs = nowMs,
                                    deduplicated = false
                                )
                            } else {
                                HabitNotifications.postLoggedConfirmation(
                                    context = appContext,
                                    eventId = 0L,
                                    loggedWallMs = nowMs,
                                    deduplicated = true
                                )
                            }
                            scheduleLoggerRestore(appContext, repo)
                        }
                    }

                    HabitNotifications.ACTION_UNDO -> {
                        val eventId = intent.getLongExtra(HabitNotifications.EXTRA_EVENT_ID, 0L)
                        val loggedWallMs = intent.getLongExtra(HabitNotifications.EXTRA_LOGGED_WALL_MS, 0L)
                        if (eventId > 0L && loggedWallMs > 0L) {
                            repo.undoLog(eventId = eventId, loggedAtWallMs = loggedWallMs)
                        }
                        val blocked = repo.getActiveBlockedPeriod() != null
                        HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWaitAction)
                    }

                    HabitNotifications.ACTION_TOGGLE_BLOCKED -> {
                        val active = repo.toggleBlockedPeriod()
                        HabitNotifications.pulseShortHaptic(appContext)
                        HabitNotifications.postQuietLogger(appContext, active != null, showWaitAction = showWaitAction)
                    }

                    HabitNotifications.ACTION_RESTORE_LOGGER -> {
                        val blocked = repo.getActiveBlockedPeriod() != null
                        HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWaitAction)
                    }

                    HabitNotifications.ACTION_EVENING_MORE -> {
                        HabitNotifications.postEveningCheckIn(appContext, expandedMore = true)
                    }

                    HabitNotifications.ACTION_EVENING_ANSWER -> {
                        val bucket = intent.getStringExtra(HabitNotifications.EXTRA_MISSED_BUCKET)
                        if (bucket != null && bucket in setOf("0", "1-2", "3-5", "6+")) {
                            repo.saveEveningMissedBucket(bucket)
                            HabitNotifications.pulseShortHaptic(appContext)
                        }
                        HabitNotifications.cancelEveningCheckIn(appContext)
                    }
                }
            } catch (_: Throwable) { /* avoid crashing process on background IO; never log PII */ } finally {
                pendingResult?.finish()
                scope.cancel()
            }
        }
    }

    private fun scheduleLoggerRestore(appContext: Context, repo: HabitRepository) {
        Handler(Looper.getMainLooper()).postDelayed({
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    val profile = repo.getProfile()
                    if (profile != null && profile.onboardingCompleted && !profile.paused && !profile.reducedNotifications) {
                        val blocked = repo.getActiveBlockedPeriod() != null
                      val isRamadan = profile.ramadanState == HabitRamadanState.RAMADAN
                        val showWait = !isRamadan && (profile.phase == HabitPhase.PROBE || profile.phase == HabitPhase.ADAPT)
                        HabitNotifications.postQuietLogger(appContext, blocked, showWaitAction = showWait)
                    }
                }
            }
        }, HabitConfig.UNDO_WINDOW_MS)
    }
}
