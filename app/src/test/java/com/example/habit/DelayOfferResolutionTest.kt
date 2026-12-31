package com.example.habit

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.habit.data.DelayOffer
import com.example.habit.data.HabitDatabase
import com.example.habit.data.HabitProfile
import com.example.habit.data.HabitRepository
import com.example.habit.domain.DelayOfferEngine
import com.example.habit.domain.PhaseMachine
import com.example.habit.system.HabitActionReceiver
import com.example.habit.system.HabitAlarmScheduler
import com.example.habit.system.HabitNotifications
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
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DelayOfferResolutionTest {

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
    fun delayOfferOutcomesResolveGraceWindowNoSmokeEarlyAndRefusedAccurately() {
        val urgeMs = 1_700_000_000_000L
        val delayMin = 10
        val offer = DelayOfferEngine.startOffer(urgeMs, delayMin, "P1", HabitPhase.ADAPT)
        val endMs = urgeMs + delayMin * 60_000L

        // Within 60s grace window before countdown ends -> SUCCESS
        val graceSuccess = DelayOfferEngine.resolveOnSmokeLogged(offer, endMs - 60_000L)
        assertEquals(HabitOutcome.SUCCESS, graceSuccess.outcome)

        // 1ms before grace window -> EARLY
        val early = DelayOfferEngine.resolveOnSmokeLogged(offer, endMs - 60_001L)
        assertEquals(HabitOutcome.EARLY, early.outcome)

        // After countdown end -> SUCCESS
        val afterSuccess = DelayOfferEngine.resolveOnSmokeLogged(offer, endMs + 5 * 60_000L)
        assertEquals(HabitOutcome.SUCCESS, afterSuccess.outcome)

        // No-smoke timeout before 60m -> still null
        assertNull(DelayOfferEngine.resolveOnNoSmokeTimeout(offer, endMs + 59 * 60_000L))

        // No-smoke timeout at 60m mark -> SUCCESS_NOSMOKE
        val noSmoke = DelayOfferEngine.resolveOnNoSmokeTimeout(offer, endMs + 60 * 60_000L)
        assertNotNull(noSmoke)
        assertEquals(HabitOutcome.SUCCESS_NOSMOKE, noSmoke?.outcome)

        // Explicit refusal -> REFUSED
        val refused = DelayOfferEngine.resolveOnRefused(offer, urgeMs + 2 * 60_000L)
        assertEquals(HabitOutcome.REFUSED, refused.outcome)

        // Unresolved offers are excluded from success rate formula
        val list = listOf(graceSuccess, noSmoke!!, early, refused, offer)
        val rate = DelayOfferEngine.successRate(list)
        assertNotNull(rate)
        assertEquals(0.50, rate!!, 0.0001)

        // Longest completed wait ignores EARLY and REFUSED
        val longEarly = DelayOfferEngine.resolveOnSmokeLogged(
            DelayOfferEngine.startOffer(urgeMs, 30, "P1", HabitPhase.ADAPT),
            urgeMs + 60_000L
        )
        assertEquals(10, DelayOfferEngine.longestCompletedWaitMin(list + longEarly))
    }

    @Test
    fun dismissAndDirectLogNeverCreateOfferOrRefused() = runTest {
        val t0 = 1_700_000_000_000L
        repo.saveProfile(HabitProfile(phase = HabitPhase.ADAPT, onboardingCompleted = true))

        // Direct log without active offer -> creates NO DelayOffer
        repo.logSmoke(source = HabitSource.APP, nowEpochMs = t0)
        assertNull(repo.resolveActiveOfferOnSmoke(t0))
        assertTrue(db.delayOfferDao().getAll().isEmpty())

        // Dismiss prompt ("ليس الآن") and SYNC "ليس بعد" -> create NO DelayOffer
        val receiver = HabitActionReceiver()
        receiver.onReceive(context, Intent(HabitNotifications.ACTION_DISMISS_PROMPT))
        receiver.onReceive(context, Intent(HabitNotifications.ACTION_SYNC_NOT_YET))
        Thread.sleep(150)

        assertTrue(db.delayOfferDao().getAll().isEmpty())
    }

    @Test
    fun schedulePromptIfAwakeSuppressesInsideWorkdayAndOffDaySleepWindows() {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val shadowAlarmManager = shadowOf(alarmManager)

        val offDaysMask = HabitScheduleResolver.dayBit(DayOfWeek.FRIDAY)
        val baseProfile = HabitProfile(
            sleepStartMin = 23 * 60,
            sleepEndMin = 7 * 60,
            offDaysBitmask = offDaysMask,
            offDaySleepMode = HabitOffDaySleepMode.LATER_2H,
            onboardingCompleted = true,
            paused = false,
            reducedNotifications = false
        )

        val monday = LocalDate.of(2026, 1, 5)
        val friday = LocalDate.of(2026, 1, 2)
        val nowMs = monday.minusDays(5).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        // Workday Monday 02:00 UTC (inside 23:00–07:00) -> suppressed
        val monSleepMs = monday.atTime(2, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertFalse(
            HabitAlarmScheduler.schedulePromptIfAwake(
                context = context,
                profile = baseProfile,
                triggerAtMs = monSleepMs,
                promptKind = HabitNotifications.PROMPT_KIND_SYNC,
                zoneOffsetSec = 0,
                nowEpochMs = nowMs
            )
        )
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Workday Monday 08:00 UTC (awake) -> scheduled
        val monAwakeMs = monday.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertTrue(
            HabitAlarmScheduler.schedulePromptIfAwake(
                context = context,
                profile = baseProfile,
                triggerAtMs = monAwakeMs,
                promptKind = HabitNotifications.PROMPT_KIND_SYNC,
                zoneOffsetSec = 0,
                nowEpochMs = nowMs
            )
        )
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        // Off-day Friday LATER_2H sleep is 01:00–09:00 -> 08:00 MUST be suppressed!
        val friLaterSleepMs = friday.atTime(8, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertFalse(
            HabitAlarmScheduler.schedulePromptIfAwake(
                context = context,
                profile = baseProfile,
                triggerAtMs = friLaterSleepMs,
                promptKind = HabitNotifications.PROMPT_KIND_DAY7,
                zoneOffsetSec = 0,
                nowEpochMs = nowMs
            )
        )
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        // Off-day Friday CUSTOM sleep 00:00–10:30 -> 10:00 suppressed, 10:30 allowed
        val customProfile = baseProfile.copy(
            offDaySleepMode = HabitOffDaySleepMode.CUSTOM,
            offDaySleepStartMin = 0,
            offDaySleepEndMin = 10 * 60 + 30
        )
        val friCustomSleepMs = friday.atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertFalse(
            HabitAlarmScheduler.schedulePromptIfAwake(
                context = context,
                profile = customProfile,
                triggerAtMs = friCustomSleepMs,
                promptKind = HabitNotifications.PROMPT_KIND_URGE,
                zoneOffsetSec = 0,
                nowEpochMs = nowMs
            )
        )
        val friCustomAwakeMs = friday.atTime(10, 30).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertTrue(
            HabitAlarmScheduler.schedulePromptIfAwake(
                context = context,
                profile = customProfile,
                triggerAtMs = friCustomAwakeMs,
                promptKind = HabitNotifications.PROMPT_KIND_URGE,
                zoneOffsetSec = 0,
                nowEpochMs = nowMs
            )
        )
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun quitSlipPreservesPhaseSpecialistSuggestionAndEmotionalDistressDetection() = runTest {
        val quitEpochDay = LocalDate.of(2026, 1, 10).toEpochDay()
        repo.saveProfile(
            HabitProfile(
                phase = HabitPhase.QUIT,
                quitDateEpochDay = quitEpochDay,
                onboardingCompleted = true
            )
        )
        // Logging a slip keeps QUIT phase and quitDateEpochDay intact
        repo.logSmoke(source = HabitSource.APP, nowEpochMs = 1_700_000_000_000L)
        repo.saveSlipTrigger("توتر")
        val after = repo.getProfile()
        assertEquals(HabitPhase.QUIT, after?.phase)
        assertEquals(quitEpochDay, after?.quitDateEpochDay)
        assertEquals("توتر", after?.lastSlipTrigger)

        // >= 3 slips/day triggers gentle specialist suggestion
        assertFalse(PhaseMachine.shouldSuggestSpecialist(2))
        assertTrue(PhaseMachine.shouldSuggestSpecialist(3))

        // Emotional distress detection catches AR and EN phrases without false positives
        assertTrue(PhaseMachine.detectEmotionalDistress("أشعر أنني منهار ولا أريد العيش"))
        assertTrue(PhaseMachine.detectEmotionalDistress("I want to hurt myself"))
        assertTrue(PhaseMachine.detectEmotionalDistress("feeling hopeless today"))
        assertFalse(PhaseMachine.detectEmotionalDistress("قهوة الصباح مع الأصدقاء"))
        assertFalse(PhaseMachine.detectEmotionalDistress("work stress and deadlines"))
    }
}
