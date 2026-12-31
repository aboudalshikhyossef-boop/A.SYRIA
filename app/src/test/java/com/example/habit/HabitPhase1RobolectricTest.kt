package com.example.habit

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.habit.data.DayNote
import com.example.habit.data.DelayOffer
import com.example.habit.data.GapAnswer
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitProfile
import com.example.habit.data.HabitRepository
import com.example.habit.data.LogSmokeResult
import com.example.habit.system.HabitAlarmScheduler
import com.example.habit.system.HabitScheduleResolver
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HabitPhase1RobolectricTest {

    private lateinit var context: Context
    private lateinit var db: HabitDatabase
    private lateinit var repo: HabitRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, HabitDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = HabitRepository(db)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun dedupeComparesActualAtEpochMsIncludingBackdatedTenMinLogs() = runTest {
        val baseMs = 1_700_000_000_000L

        val first = repo.logSmoke(source = HabitSource.APP, backdateMinutes = 0, nowEpochMs = baseMs)
        assertTrue(first is LogSmokeResult.Logged)

        // Tap 30s later (same window) -> deduplicated
        val dupImmediate = repo.logSmoke(source = HabitSource.TILE, backdateMinutes = 0, nowEpochMs = baseMs + 30_000L)
        assertTrue(dupImmediate is LogSmokeResult.Deduplicated)

        // Tap 10 min 20s later with backdate=10 min -> atEpochMs = baseMs + 20s -> deduplicated against first!
        val dupBackdated = repo.logSmoke(
            source = HabitSource.NOTIFICATION,
            backdateMinutes = 10,
            nowEpochMs = baseMs + 10 * 60_000L + 20_000L
        )
        assertTrue(dupBackdated is LogSmokeResult.Deduplicated)

        // Tap 10 min later with backdate=0 -> distinct event
        val distinct = repo.logSmoke(
            source = HabitSource.APP,
            backdateMinutes = 0,
            nowEpochMs = baseMs + 10 * 60_000L
        )
        assertTrue(distinct is LogSmokeResult.Logged)

        // Tap 20s later backdating 10 min -> matches second event (which is at baseMs + 10m)
        val dupAgainstSecond = repo.logSmoke(
            source = HabitSource.APP,
            backdateMinutes = 10,
            nowEpochMs = baseMs + 20 * 60_000L + 20_000L
        )
        assertTrue(dupAgainstSecond is LogSmokeResult.Deduplicated)

        // Boundary at exactly 60_000ms -> allowed (strictly < 60_000ms is deduped)
        val atBoundary = repo.logSmoke(
            source = HabitSource.APP,
            backdateMinutes = 0,
            nowEpochMs = baseMs + HabitConfig.DEDUPE_WINDOW_MS
        )
        assertTrue(atBoundary is LogSmokeResult.Logged)

        assertEquals(3, db.smokeEventDao().getAll().size)
    }

    @Test
    fun undoSucceedsWithinSixtySecondsIncludingBackdatedLogAndFailsAfter() = runTest {
        val baseMs = 1_700_001_000_000L

        val normal = repo.logSmoke(source = HabitSource.APP, backdateMinutes = 0, nowEpochMs = baseMs) as LogSmokeResult.Logged
        val undoneNormal = repo.undoLog(
            eventId = normal.event.id,
            loggedAtWallMs = baseMs,
            nowEpochMs = baseMs + 59_000L
        )
        assertTrue(undoneNormal)
        assertEquals(0, db.smokeEventDao().getAll().size)

        // Backdated 10 min ago, undone 15s after tap wall-clock time -> succeeds
        val backdated = repo.logSmoke(
            source = HabitSource.NOTIFICATION,
            backdateMinutes = 10,
            nowEpochMs = baseMs
        ) as LogSmokeResult.Logged
        assertTrue(backdated.event.estimated)
        val undoneBackdated = repo.undoLog(
            eventId = backdated.event.id,
            loggedAtWallMs = baseMs,
            nowEpochMs = baseMs + 15_000L
        )
        assertTrue(undoneBackdated)
        assertEquals(0, db.smokeEventDao().getAll().size)

        // Event older than 60s cannot be undone
        val expired = repo.logSmoke(source = HabitSource.TILE, backdateMinutes = 0, nowEpochMs = baseMs) as LogSmokeResult.Logged
        val undoneExpired = repo.undoLog(
            eventId = expired.event.id,
            loggedAtWallMs = baseMs,
            nowEpochMs = baseMs + HabitConfig.UNDO_WINDOW_MS + 1_000L
        )
        assertFalse(undoneExpired)
        assertEquals(1, db.smokeEventDao().getAll().size)
    }

    @Test
    fun blockedPeriodStartsAndEndsCorrectly() = runTest {
        val t0 = 1_700_002_000_000L
        val t1 = t0 + 15 * 60_000L

        assertNull(repo.getActiveBlockedPeriod())

        val started = repo.toggleBlockedPeriod(nowEpochMs = t0)
        assertNotNull(started)
        assertEquals(t0, started?.startEpochMs)
        assertNull(started?.endEpochMs)
        assertNotNull(repo.getActiveBlockedPeriod())

        val endedResult = repo.toggleBlockedPeriod(nowEpochMs = t1)
        assertNull(endedResult)
        assertNull(repo.getActiveBlockedPeriod())

        val all = db.blockedPeriodDao().getAll()
        assertEquals(1, all.size)
        assertEquals(t0, all[0].startEpochMs)
        assertEquals(t1, all[0].endEpochMs)
    }

    @Test
    fun offDaySleepWindowResolverHandlesSameLater2hAndCustomAndEveningCheckIn() {
        val friday = LocalDate.of(2026, 1, 2) // Friday
        val monday = LocalDate.of(2026, 1, 5) // Monday
        assertEquals(DayOfWeek.FRIDAY, friday.dayOfWeek)
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)

        val offDaysMask = HabitScheduleResolver.dayBit(DayOfWeek.FRIDAY) or
            HabitScheduleResolver.dayBit(DayOfWeek.SATURDAY)

        val baseProfile = HabitProfile(
            sleepStartMin = 23 * 60, // 23:00
            sleepEndMin = 7 * 60,    // 07:00
            offDaysBitmask = offDaysMask,
            offDaySleepMode = HabitOffDaySleepMode.LATER_2H,
            onboardingCompleted = true
        )

        // Workday -> unchanged
        val monWindow = HabitScheduleResolver.resolveSleepWindow(baseProfile, monday)
        assertEquals(23 * 60, monWindow.startMin)
        assertEquals(7 * 60, monWindow.endMin)

        // Off-day LATER_2H -> shifted +120m (wraps past midnight: 23:00 -> 01:00, 07:00 -> 09:00)
        val friLaterWindow = HabitScheduleResolver.resolveSleepWindow(baseProfile, friday)
        assertEquals(1 * 60, friLaterWindow.startMin)
        assertEquals(9 * 60, friLaterWindow.endMin)

        // Evening alarm on Thursday night before Friday's 01:00 sleepStart -> Friday 00:00
        val zone = ZoneId.of("UTC")
        val thuEvening = ZonedDateTime.of(2026, 1, 1, 20, 0, 0, 0, zone)
        val nextTrigger = HabitScheduleResolver.nextEveningCheckInTrigger(baseProfile, thuEvening)
        assertEquals(ZonedDateTime.of(2026, 1, 1, 22, 0, 0, 0, zone), nextTrigger)

        // Off-day SAME -> unchanged
        val sameProfile = baseProfile.copy(offDaySleepMode = HabitOffDaySleepMode.SAME)
        val friSameWindow = HabitScheduleResolver.resolveSleepWindow(sameProfile, friday)
        assertEquals(23 * 60, friSameWindow.startMin)
        assertEquals(7 * 60, friSameWindow.endMin)

        // Off-day CUSTOM -> custom times
        val customProfile = baseProfile.copy(
            offDaySleepMode = HabitOffDaySleepMode.CUSTOM,
            offDaySleepStartMin = 22 * 60 + 30,
            offDaySleepEndMin = 8 * 60 + 15
        )
        val friCustomWindow = HabitScheduleResolver.resolveSleepWindow(customProfile, friday)
        assertEquals(22 * 60 + 30, friCustomWindow.startMin)
        assertEquals(8 * 60 + 15, friCustomWindow.endMin)

        // Evening trigger on custom Friday at noon -> Friday 21:30 (60m before 22:30)
        val friNoon = ZonedDateTime.of(2026, 1, 2, 12, 0, 0, 0, zone)
        val friCheckIn = HabitScheduleResolver.nextEveningCheckInTrigger(customProfile, friNoon)
        assertEquals(ZonedDateTime.of(2026, 1, 2, 21, 30, 0, 0, zone), friCheckIn)
    }

    @Test
    fun fullDataWipeClearsEveryHabitTable() = runTest {
        repo.completeOnboarding(
            sleepStartMin = 23 * 60,
            sleepEndMin = 7 * 60,
            scheduleType = HabitScheduleType.FIXED,
            offDaysBitmask = HabitConfig.DEFAULT_OFF_DAYS_BITMASK,
            offDaySleepMode = HabitOffDaySleepMode.LATER_2H,
            offDaySleepStartMin = null,
            offDaySleepEndMin = null,
            paceStyle = HabitPaceStyle.GENTLE_3
        )
        val e1 = (repo.logSmoke(HabitSource.APP, nowEpochMs = 1_700_003_000_000L) as LogSmokeResult.Logged).event
        val e2 = (repo.logSmoke(HabitSource.TILE, nowEpochMs = 1_700_003_600_000L) as LogSmokeResult.Logged).event
        db.gapAnswerDao().upsert(GapAnswer(prevEventId = e1.id, nextEventId = e2.id, slept = false))
        repo.startBlockedPeriod(1_700_003_900_000L)
        db.dayNoteDao().upsert(DayNote(firstEventId = e1.id, missedBucket = "0", ttfcBucket = "M_6_30"))
        db.delayOfferDao().insert(
            DelayOffer(
                urgeAtEpochMs = 1_700_004_000_000L,
                delayMin = 5,
                period = "EVENING",
                phase = HabitPhase.BASELINE,
                outcome = "WAITED",
                resolvedAtEpochMs = 1_700_004_300_000L
            )
        )

        repo.clearAllData()

        assertNull(repo.getProfile())
        assertTrue(db.smokeEventDao().getAll().isEmpty())
        assertTrue(db.gapAnswerDao().getAll().isEmpty())
        assertTrue(db.blockedPeriodDao().getAll().isEmpty())
        assertTrue(db.dayNoteDao().getAll().isEmpty())
        assertTrue(db.delayOfferDao().getAll().isEmpty())
    }

    @Test
    fun eveningAlarmSchedulesSingleAlarmRespectingExactPermissionAndCancelsWhenPaused() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val shadowAlarmManager = shadowOf(alarmManager)

        val profile = HabitProfile(
            sleepStartMin = 23 * 60,
            sleepEndMin = 7 * 60,
            onboardingCompleted = true,
            paused = false
        )

        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        HabitAlarmScheduler.scheduleEveningCheckIn(context, profile)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        assertTrue(shadowAlarmManager.scheduledAlarms[0].triggerAtMs > 0L)

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        HabitAlarmScheduler.scheduleEveningCheckIn(context, profile)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        HabitAlarmScheduler.scheduleEveningCheckIn(context, profile.copy(paused = true))
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }
}
