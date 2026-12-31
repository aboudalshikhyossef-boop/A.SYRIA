package com.example.habit.data

import androidx.room.withTransaction
import com.example.habit.HabitConfig
import com.example.habit.HabitMode
import com.example.habit.HabitOffDaySleepMode
import com.example.habit.HabitPhase
import com.example.habit.HabitRamadanState
import com.example.habit.domain.DelayOfferEngine
import com.example.habit.domain.SleepWindowUpdate
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId
import kotlin.math.abs

sealed interface LogSmokeResult {
    data class Logged(val event: SmokeEvent) : LogSmokeResult
    data class Deduplicated(val existing: SmokeEvent) : LogSmokeResult
}

/**
 * Local-only repository backed exclusively by [HabitDatabase] (`habit.db`).
 * Performs zero network calls and emits no Logcat messages with timestamps,
 * smoking counts, or user answers.
 */
class HabitRepository(
    private val database: HabitDatabase
) {
    private val smokeEventDao = database.smokeEventDao()
    private val gapAnswerDao = database.gapAnswerDao()
    private val blockedPeriodDao = database.blockedPeriodDao()
    private val dayNoteDao = database.dayNoteDao()
    private val delayOfferDao = database.delayOfferDao()
    private val profileDao = database.habitProfileDao()

    val profileFlow: Flow<HabitProfile?> = profileDao.observe()
    val activeBlockedPeriodFlow: Flow<BlockedPeriod?> = blockedPeriodDao.observeActive()
    val latestEventFlow: Flow<SmokeEvent?> = smokeEventDao.observeLatest()
    val latestDayNoteFlow: Flow<DayNote?> = dayNoteDao.observeLatest()

    val allEventsFlow: Flow<List<SmokeEvent>> = smokeEventDao.observeAll()
    val allGapAnswersFlow: Flow<List<GapAnswer>> = gapAnswerDao.observeAll()
    val allBlockedPeriodsFlow: Flow<List<BlockedPeriod>> = blockedPeriodDao.observeAll()
    val allDayNotesFlow: Flow<List<DayNote>> = dayNoteDao.observeAll()
    val allDelayOffersFlow: Flow<List<DelayOffer>> = delayOfferDao.observeAll()
    val activeDelayOfferFlow: Flow<DelayOffer?> = delayOfferDao.observeActive()

    suspend fun getProfile(): HabitProfile? = profileDao.get()

    suspend fun saveProfile(profile: HabitProfile) {
        profileDao.upsert(profile.copy(id = HabitConfig.PROFILE_SINGLETON_ID))
    }

    suspend fun completeOnboarding(
        sleepStartMin: Int,
        sleepEndMin: Int,
        scheduleType: String,
        offDaysBitmask: Int,
        offDaySleepMode: String,
        offDaySleepStartMin: Int?,
        offDaySleepEndMin: Int?,
        paceStyle: String
    ): HabitProfile {
        val existing = profileDao.get()
        val profile = (existing ?: HabitProfile()).copy(
            id = HabitConfig.PROFILE_SINGLETON_ID,
            sleepStartMin = normalizeMinuteOfDay(sleepStartMin),
            sleepEndMin = normalizeMinuteOfDay(sleepEndMin),
            scheduleType = scheduleType,
            offDaysBitmask = offDaysBitmask,
            offDaySleepMode = offDaySleepMode,
            offDaySleepStartMin = offDaySleepStartMin?.let(::normalizeMinuteOfDay),
            offDaySleepEndMin = offDaySleepEndMin?.let(::normalizeMinuteOfDay),
            paceStyle = paceStyle,
            phase = existing?.phase ?: HabitPhase.BASELINE,
            ramadanState = existing?.ramadanState ?: HabitRamadanState.NONE,
            onboardingCompleted = true
        )
        profileDao.upsert(profile)
        return profile
    }

    suspend fun logSmoke(
        source: String,
        backdateMinutes: Int = 0,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneOffsetSec: Int = currentZoneOffsetSec(nowEpochMs),
        mode: String? = null
    ): LogSmokeResult {
        val safeBackdateMin = backdateMinutes.coerceAtLeast(0)
        val atEpochMs = nowEpochMs - safeBackdateMin * 60_000L
        val estimated = safeBackdateMin > 0

        return database.withTransaction {
            val resolvedMode = mode ?: activeMode(profileDao.get())
            val existing = smokeEventDao.findWithinWindow(
                minExclusive = atEpochMs - HabitConfig.DEDUPE_WINDOW_MS,
                maxExclusive = atEpochMs + HabitConfig.DEDUPE_WINDOW_MS
            )
            if (existing != null && abs(atEpochMs - existing.atEpochMs) < HabitConfig.DEDUPE_WINDOW_MS) {
                LogSmokeResult.Deduplicated(existing)
            } else {
                val event = SmokeEvent(
                    atEpochMs = atEpochMs,
                    zoneOffsetSec = zoneOffsetSec,
                    source = source,
                    estimated = estimated,
                    mode = resolvedMode
                )
                val insertedId = smokeEventDao.insert(event)
                LogSmokeResult.Logged(event.copy(id = insertedId))
            }
        }
    }

    /**
     * Removes a logged [SmokeEvent] only while within [HabitConfig.UNDO_WINDOW_MS].
     * When logging a backdated event, callers pass [loggedAtWallMs] so Undo stays
     * available for 60 seconds after the user tapped the log control.
     */
    suspend fun undoLog(
        eventId: Long,
        loggedAtWallMs: Long = 0L,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        return database.withTransaction {
            val event = smokeEventDao.getById(eventId) ?: return@withTransaction false
            val referenceMs = if (loggedAtWallMs > 0L) loggedAtWallMs else event.atEpochMs
            if (nowEpochMs - referenceMs > HabitConfig.UNDO_WINDOW_MS) {
                return@withTransaction false
            }
            smokeEventDao.deleteById(eventId) > 0
        }
    }

    suspend fun getActiveBlockedPeriod(): BlockedPeriod? = blockedPeriodDao.getActive()

    suspend fun toggleBlockedPeriod(nowEpochMs: Long = System.currentTimeMillis()): BlockedPeriod? {
        return database.withTransaction {
            val active = blockedPeriodDao.getActive()
            if (active != null) {
                blockedPeriodDao.update(active.copy(endEpochMs = maxOf(active.startEpochMs, nowEpochMs)))
                null
            } else {
                val newPeriod = BlockedPeriod(startEpochMs = nowEpochMs, endEpochMs = null)
                val id = blockedPeriodDao.insert(newPeriod)
                newPeriod.copy(id = id)
            }
        }
    }

    suspend fun startBlockedPeriod(nowEpochMs: Long = System.currentTimeMillis()): BlockedPeriod {
        return database.withTransaction {
            val active = blockedPeriodDao.getActive()
            if (active != null) return@withTransaction active
            val newPeriod = BlockedPeriod(startEpochMs = nowEpochMs, endEpochMs = null)
            val id = blockedPeriodDao.insert(newPeriod)
            newPeriod.copy(id = id)
        }
    }

    suspend fun endActiveBlockedPeriod(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        return database.withTransaction {
            val active = blockedPeriodDao.getActive() ?: return@withTransaction false
            blockedPeriodDao.update(active.copy(endEpochMs = maxOf(active.startEpochMs, nowEpochMs)))
            true
        }
    }

    suspend fun saveEveningMissedBucket(
        missedBucket: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DayNote {
        return database.withTransaction {
            val anchorId = resolveDayNoteAnchorId(nowEpochMs)
            val existing = dayNoteDao.getByFirstEventId(anchorId)
            val note = DayNote(
                firstEventId = anchorId,
                missedBucket = missedBucket,
                ttfcBucket = existing?.ttfcBucket
            )
            dayNoteDao.upsert(note)
            note
        }
    }

    suspend fun saveGapAnswer(prevEventId: Long, nextEventId: Long, slept: Boolean) {
        gapAnswerDao.upsert(
            GapAnswer(
                prevEventId = prevEventId,
                nextEventId = nextEventId,
                slept = slept
            )
        )
    }

    suspend fun resolveForgottenLog(
        prevEventId: Long,
        nextEventId: Long,
        missedBucket: String
    ) {
        database.withTransaction {
            val existing = dayNoteDao.getByFirstEventId(prevEventId)
            dayNoteDao.upsert(
                DayNote(
                    firstEventId = prevEventId,
                    missedBucket = missedBucket,
                    ttfcBucket = existing?.ttfcBucket
                )
            )
            gapAnswerDao.upsert(
                GapAnswer(
                    prevEventId = prevEventId,
                    nextEventId = nextEventId,
                    slept = true
                )
            )
        }
    }

    suspend fun applySleepWindowUpdate(update: SleepWindowUpdate): HabitProfile? {
        if (!update.hasChanges) return null
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val hasOffDayUpdate = update.offDayStartMin != null || update.offDayEndMin != null
            val currentOffStart = when (current.offDaySleepMode) {
                HabitOffDaySleepMode.CUSTOM -> current.offDaySleepStartMin ?: current.sleepStartMin
                HabitOffDaySleepMode.LATER_2H -> current.sleepStartMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN
                else -> current.sleepStartMin
            }
            val currentOffEnd = when (current.offDaySleepMode) {
                HabitOffDaySleepMode.CUSTOM -> current.offDaySleepEndMin ?: current.sleepEndMin
                HabitOffDaySleepMode.LATER_2H -> current.sleepEndMin + HabitConfig.DEFAULT_OFF_DAY_WAKE_SHIFT_MIN
                else -> current.sleepEndMin
            }
            val updated = current.copy(
                sleepStartMin = update.workdayStartMin?.let(::normalizeMinuteOfDay) ?: current.sleepStartMin,
                sleepEndMin = update.workdayEndMin?.let(::normalizeMinuteOfDay) ?: current.sleepEndMin,
                offDaySleepMode = if (hasOffDayUpdate) HabitOffDaySleepMode.CUSTOM else current.offDaySleepMode,
                offDaySleepStartMin = if (hasOffDayUpdate) {
                    normalizeMinuteOfDay(update.offDayStartMin ?: currentOffStart)
                } else {
                    current.offDaySleepStartMin
                },
                offDaySleepEndMin = if (hasOffDayUpdate) {
                    normalizeMinuteOfDay(update.offDayEndMin ?: currentOffEnd)
                } else {
                    current.offDaySleepEndMin
                }
            )
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun saveTtfcBucket(
        ttfcBucket: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DayNote {
        return database.withTransaction {
            val anchorId = resolveDayNoteAnchorId(nowEpochMs)
            val existing = dayNoteDao.getByFirstEventId(anchorId)
            val note = DayNote(
                firstEventId = anchorId,
                missedBucket = existing?.missedBucket ?: DEFAULT_MISSED_BUCKET_UNKNOWN,
                ttfcBucket = ttfcBucket
            )
            dayNoteDao.upsert(note)
            note
        }
    }

    suspend fun updateOptionalCard(
        waitTolerance: String? = null,
        calmPeriod: String? = null,
        copingChoices: String? = null,
        reason: String? = null
    ) {
        database.withTransaction {
            val current = profileDao.get() ?: HabitProfile()
            profileDao.upsert(
                current.copy(
                    id = HabitConfig.PROFILE_SINGLETON_ID,
                    waitTolerance = waitTolerance ?: current.waitTolerance,
                    calmPeriod = calmPeriod ?: current.calmPeriod,
                    copingChoices = copingChoices ?: current.copingChoices,
                    reason = reason ?: current.reason
                )
            )
        }
    }

    suspend fun getActiveDelayOffer(): DelayOffer? = delayOfferDao.getActive()

    suspend fun startDelayOffer(
        delayMin: Int,
        period: String,
        phase: String,
        urgeAtEpochMs: Long = System.currentTimeMillis()
    ): DelayOffer {
        return database.withTransaction {
            val existing = delayOfferDao.getActive()
            if (existing != null) return@withTransaction existing
            val offer = DelayOfferEngine.startOffer(
                urgeAtEpochMs = urgeAtEpochMs,
                delayMin = delayMin,
                period = period,
                phase = phase
            )
            val id = delayOfferDao.insert(offer)
            offer.copy(id = id)
        }
    }

    suspend fun resolveActiveOfferOnSmoke(smokeAtEpochMs: Long): DelayOffer? {
        return database.withTransaction {
            val active = delayOfferDao.getActive() ?: return@withTransaction null
            val resolved = DelayOfferEngine.resolveOnSmokeLogged(active, smokeAtEpochMs)
            delayOfferDao.update(resolved)
            resolved
        }
    }

    suspend fun refuseActiveOffer(nowEpochMs: Long = System.currentTimeMillis()): DelayOffer? {
        return database.withTransaction {
            val active = delayOfferDao.getActive() ?: return@withTransaction null
            val resolved = DelayOfferEngine.resolveOnRefused(active, nowEpochMs)
            delayOfferDao.update(resolved)
            resolved
        }
    }

    suspend fun resolveOfferNoSmokeIfExpired(
        offerId: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ): DelayOffer? {
        return database.withTransaction {
            val offer = delayOfferDao.getById(offerId) ?: return@withTransaction null
            val resolved = DelayOfferEngine.resolveOnNoSmokeTimeout(offer, nowEpochMs) ?: return@withTransaction null
            delayOfferDao.update(resolved)
            resolved
        }
    }

    suspend fun setQuitDate(quitDateEpochDay: Long?): HabitProfile? {
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val updated = current.copy(
                quitDateEpochDay = quitDateEpochDay,
                phase = if (quitDateEpochDay != null) com.example.habit.HabitPhase.QUIT else com.example.habit.HabitPhase.ADAPT,
                lastQuitCheckInDay = null
            )
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun saveSlipTrigger(trigger: String): HabitProfile? {
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val updated = current.copy(lastSlipTrigger = trigger.trim().take(240))
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun markQuitCheckInSent(day: Int): HabitProfile? {
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val updated = current.copy(lastQuitCheckInDay = day)
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun saveSyncPrediction(predictedEpochMs: Long, intervalMs: Long) {
        database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction
            profileDao.upsert(
                current.copy(
                    lastPredictedUrgeEpochMs = predictedEpochMs,
                    lastSyncIntervalMs = intervalMs
                )
            )
        }
    }

    suspend fun markDay7PromptSent() {
        database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction
            if (!current.day7PromptSent) {
                profileDao.upsert(current.copy(day7PromptSent = true))
            }
        }
    }

    suspend fun saveManualCity(city: RamadanCity): HabitProfile? {
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val updated = current.copy(
                manualCityKey = city.key,
                manualLat = city.lat,
                manualLon = city.lon,
                ramadanMaghribConfirmed = true
            )
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun confirmMaghribTime(): HabitProfile? {
        return database.withTransaction {
            val current = profileDao.get() ?: return@withTransaction null
            val updated = current.copy(ramadanMaghribConfirmed = true)
            profileDao.upsert(updated)
            updated
        }
    }

    suspend fun clearAllData() {
        database.clearAllTables()
    }

    fun activeMode(profile: HabitProfile?): String = when (profile?.ramadanState) {
        HabitRamadanState.RAMADAN -> HabitMode.RAMADAN
        HabitRamadanState.POST_RAMADAN -> HabitMode.POST_RAMADAN
        else -> HabitMode.NORMAL
    }

    private suspend fun resolveDayNoteAnchorId(nowEpochMs: Long): Long {
        val sinceMs = nowEpochMs - ONE_DAY_MS
        return smokeEventDao.getEarliestSince(sinceMs)?.id
            ?: smokeEventDao.getLatest()?.id
            ?: 0L
    }

    companion object {
        private const val ONE_DAY_MS = 24 * 60 * 60 * 1000L
        const val DEFAULT_MISSED_BUCKET_UNKNOWN = "UNSET"

        fun normalizeMinuteOfDay(minute: Int): Int {
            val mod = minute % 1440
            return if (mod < 0) mod + 1440 else mod
        }

        fun currentZoneOffsetSec(nowEpochMs: Long = System.currentTimeMillis()): Int {
            return ZoneId.systemDefault().rules.getOffset(java.time.Instant.ofEpochMilli(nowEpochMs)).totalSeconds
        }
    }
}
