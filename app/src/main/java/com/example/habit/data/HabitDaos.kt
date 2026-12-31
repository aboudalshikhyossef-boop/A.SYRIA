package com.example.habit.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.habit.HabitConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface SmokeEventDao {
    @Insert
    suspend fun insert(event: SmokeEvent): Long

    @Query("SELECT * FROM smoke_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SmokeEvent?

    @Query("SELECT * FROM smoke_events WHERE atEpochMs > :minExclusive AND atEpochMs < :maxExclusive ORDER BY atEpochMs DESC LIMIT 1")
    suspend fun findWithinWindow(minExclusive: Long, maxExclusive: Long): SmokeEvent?

    @Query("SELECT * FROM smoke_events ORDER BY atEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<SmokeEvent?>

    @Query("SELECT * FROM smoke_events ORDER BY atEpochMs DESC LIMIT 1")
    suspend fun getLatest(): SmokeEvent?

    @Query("SELECT * FROM smoke_events WHERE atEpochMs >= :sinceEpochMs ORDER BY atEpochMs ASC LIMIT 1")
    suspend fun getEarliestSince(sinceEpochMs: Long): SmokeEvent?

    @Query("SELECT * FROM smoke_events ORDER BY atEpochMs ASC")
    fun observeAll(): Flow<List<SmokeEvent>>

    @Query("SELECT * FROM smoke_events ORDER BY atEpochMs ASC")
    suspend fun getAll(): List<SmokeEvent>

    @Query("DELETE FROM smoke_events WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface GapAnswerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(answer: GapAnswer)

    @Query("SELECT * FROM gap_answers")
    fun observeAll(): Flow<List<GapAnswer>>

    @Query("SELECT * FROM gap_answers")
    suspend fun getAll(): List<GapAnswer>
}

@Dao
interface BlockedPeriodDao {
    @Insert
    suspend fun insert(period: BlockedPeriod): Long

    @Update
    suspend fun update(period: BlockedPeriod)

    @Query("SELECT * FROM blocked_periods WHERE endEpochMs IS NULL ORDER BY startEpochMs DESC LIMIT 1")
    fun observeActive(): Flow<BlockedPeriod?>

    @Query("SELECT * FROM blocked_periods WHERE endEpochMs IS NULL ORDER BY startEpochMs DESC LIMIT 1")
    suspend fun getActive(): BlockedPeriod?

    @Query("SELECT * FROM blocked_periods ORDER BY startEpochMs DESC")
    fun observeAll(): Flow<List<BlockedPeriod>>

    @Query("SELECT * FROM blocked_periods ORDER BY startEpochMs DESC")
    suspend fun getAll(): List<BlockedPeriod>
}

@Dao
interface DayNoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: DayNote)

    @Query("SELECT * FROM day_notes WHERE firstEventId = :firstEventId LIMIT 1")
    suspend fun getByFirstEventId(firstEventId: Long): DayNote?

    @Query("SELECT * FROM day_notes ORDER BY firstEventId DESC LIMIT 1")
    fun observeLatest(): Flow<DayNote?>

    @Query("SELECT * FROM day_notes")
    fun observeAll(): Flow<List<DayNote>>

    @Query("SELECT * FROM day_notes")
    suspend fun getAll(): List<DayNote>
}

@Dao
interface DelayOfferDao {
    @Insert
    suspend fun insert(offer: DelayOffer): Long

    @Update
    suspend fun update(offer: DelayOffer)

    @Query("SELECT * FROM delay_offers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DelayOffer?

    @Query("SELECT * FROM delay_offers WHERE outcome IS NULL ORDER BY urgeAtEpochMs DESC LIMIT 1")
    fun observeActive(): Flow<DelayOffer?>

    @Query("SELECT * FROM delay_offers WHERE outcome IS NULL ORDER BY urgeAtEpochMs DESC LIMIT 1")
    suspend fun getActive(): DelayOffer?

    @Query("SELECT * FROM delay_offers ORDER BY urgeAtEpochMs DESC")
    fun observeAll(): Flow<List<DelayOffer>>

    @Query("SELECT * FROM delay_offers ORDER BY urgeAtEpochMs DESC")
    suspend fun getAll(): List<DelayOffer>
}

@Dao
interface HabitProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: HabitProfile)

    @Query("SELECT * FROM habit_profile WHERE id = :id LIMIT 1")
    fun observe(id: Int = HabitConfig.PROFILE_SINGLETON_ID): Flow<HabitProfile?>

    @Query("SELECT * FROM habit_profile WHERE id = :id LIMIT 1")
    suspend fun get(id: Int = HabitConfig.PROFILE_SINGLETON_ID): HabitProfile?
}
