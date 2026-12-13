package com.superfit.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM user_profile WHERE id = 0")
    fun getProfileFlow(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 0")
    suspend fun getProfile(): UserProfileEntity?
}

@Dao
interface TelemetryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivity(activity: ActivityTelemetryEntity)

    @Query("SELECT * FROM activity_telemetry WHERE date = :date")
    suspend fun getActivity(date: String): ActivityTelemetryEntity?

    @Query("SELECT * FROM activity_telemetry WHERE date = :date")
    fun getActivityFlow(date: String): Flow<ActivityTelemetryEntity?>

    @Query("SELECT * FROM activity_telemetry")
    suspend fun getAllActivity(): List<ActivityTelemetryEntity>

    @Query("SELECT * FROM activity_telemetry")
    fun getAllActivityFlow(): Flow<List<ActivityTelemetryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivities(activities: List<ActivityTelemetryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleep(sleep: SleepTelemetryEntity)

    @Query("SELECT * FROM sleep_telemetry WHERE date = :date")
    suspend fun getSleep(date: String): SleepTelemetryEntity?

    @Query("SELECT * FROM sleep_telemetry WHERE date = :date")
    fun getSleepFlow(date: String): Flow<SleepTelemetryEntity?>

    @Query("SELECT * FROM sleep_telemetry ORDER BY date DESC LIMIT 7")
    fun getRecentSleepFlow(): Flow<List<SleepTelemetryEntity>>

    @Query("SELECT * FROM sleep_telemetry")
    suspend fun getAllSleep(): List<SleepTelemetryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSleeps(sleeps: List<SleepTelemetryEntity>)
}

@Dao
interface NutritionDao {
    // Returns the row id, which the cloud backup uses as the entry's document name.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: NutritionEntryEntity): Long

    @Delete
    suspend fun deleteEntry(entry: NutritionEntryEntity)

    @Update
    suspend fun updateEntry(entry: NutritionEntryEntity)

    @Query("UPDATE nutrition_entries SET qualityTags = :tags WHERE id = :id")
    suspend fun setQualityTags(id: Long, tags: String)

    @Query("SELECT * FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay ORDER BY timestamp DESC")
    fun getEntriesForDayFlow(startOfDay: Long, endOfDay: Long): Flow<List<NutritionEntryEntity>>

    @Query("SELECT * FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay ORDER BY timestamp DESC")
    suspend fun getEntriesForDay(startOfDay: Long, endOfDay: Long): List<NutritionEntryEntity>

    @Query("SELECT SUM(calories) FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay")
    fun getCaloriesSumForDayFlow(startOfDay: Long, endOfDay: Long): Flow<Double?>

    @Query("SELECT SUM(proteinG) FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay")
    fun getProteinSumForDayFlow(startOfDay: Long, endOfDay: Long): Flow<Double?>

    @Query("SELECT SUM(carbsG) FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay")
    fun getCarbsSumForDayFlow(startOfDay: Long, endOfDay: Long): Flow<Double?>

    @Query("SELECT SUM(fatG) FROM nutrition_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay")
    fun getFatSumForDayFlow(startOfDay: Long, endOfDay: Long): Flow<Double?>

    @Query("SELECT * FROM nutrition_entries")
    suspend fun getAllEntries(): List<NutritionEntryEntity>

    @Query("SELECT * FROM nutrition_entries ORDER BY timestamp DESC")
    fun getAllEntriesFlow(): Flow<List<NutritionEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<NutritionEntryEntity>)

    // Used by the cloud restore: never overwrites an entry already on the phone.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntriesIfMissing(entries: List<NutritionEntryEntity>)

    @Query("DELETE FROM nutrition_entries")
    suspend fun deleteAllEntries()

    @Query("SELECT foodText FROM nutrition_entries GROUP BY foodText ORDER BY COUNT(foodText) DESC LIMIT :limit")
    suspend fun getFrequentFoodTexts(limit: Int): List<String>
}

@Dao
interface WorkoutDao {
    // Returns the row id, which the cloud backup uses as the entry's document name.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: WorkoutEntryEntity): Long

    @Query("SELECT * FROM workout_entries WHERE id = :id")
    suspend fun getEntry(id: Long): WorkoutEntryEntity?

    @Delete
    suspend fun deleteEntry(entry: WorkoutEntryEntity)

    @Query("SELECT * FROM workout_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay ORDER BY timestamp DESC")
    fun getEntriesForDayFlow(startOfDay: Long, endOfDay: Long): Flow<List<WorkoutEntryEntity>>

    @Query("SELECT * FROM workout_entries WHERE timestamp >= :startOfDay AND timestamp <= :endOfDay ORDER BY timestamp DESC")
    suspend fun getEntriesForDay(startOfDay: Long, endOfDay: Long): List<WorkoutEntryEntity>

    @Query("SELECT * FROM workout_entries")
    suspend fun getAllEntries(): List<WorkoutEntryEntity>

    @Query("SELECT * FROM workout_entries")
    fun getAllEntriesFlow(): Flow<List<WorkoutEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<WorkoutEntryEntity>)

    // Used by the cloud restore: never overwrites an entry already on the phone.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEntriesIfMissing(entries: List<WorkoutEntryEntity>)

    @Query("DELETE FROM workout_entries")
    suspend fun deleteAllEntries()
}

@Dao
interface ImportedWorkoutDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(workouts: List<ImportedWorkoutEntity>)

    @Query("SELECT * FROM imported_workouts WHERE startTime >= :from AND startTime <= :to")
    fun getBetweenFlow(from: Long, to: Long): Flow<List<ImportedWorkoutEntity>>

    @Query("SELECT * FROM imported_workouts WHERE startTime >= :from AND startTime <= :to")
    suspend fun getBetween(from: Long, to: Long): List<ImportedWorkoutEntity>

    @Query("SELECT * FROM imported_workouts")
    suspend fun getAll(): List<ImportedWorkoutEntity>

    @Query("SELECT COUNT(*) FROM imported_workouts")
    fun countFlow(): Flow<Int>

    @Query("SELECT * FROM imported_workouts")
    fun getAllFlow(): Flow<List<ImportedWorkoutEntity>>

    @Query("DELETE FROM imported_workouts WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM imported_workouts")
    suspend fun deleteAll()
}

@Dao
interface StrengthLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: StrengthLogEntity)

    @Query("SELECT * FROM strength_logs ORDER BY workoutStart DESC")
    fun getAllFlow(): Flow<List<StrengthLogEntity>>

    @Query("SELECT * FROM strength_logs ORDER BY workoutStart DESC")
    suspend fun getAll(): List<StrengthLogEntity>

    @Query("DELETE FROM strength_logs WHERE cloudId = :cloudId")
    suspend fun delete(cloudId: String)

    // Used by the cloud restore: never overwrites a log already on the phone.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(logs: List<StrengthLogEntity>)

    @Query("DELETE FROM strength_logs")
    suspend fun deleteAll()
}

@Dao
interface SavedWorkoutDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(workout: SavedWorkoutEntity)

    @Query("SELECT * FROM saved_workouts ORDER BY updatedAt DESC")
    fun getAllFlow(): Flow<List<SavedWorkoutEntity>>

    @Query("SELECT * FROM saved_workouts ORDER BY updatedAt DESC")
    suspend fun getAll(): List<SavedWorkoutEntity>

    @Query("DELETE FROM saved_workouts WHERE cloudId = :cloudId")
    suspend fun delete(cloudId: String)

    // Used by the cloud restore: never overwrites a workout already on the phone.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(workouts: List<SavedWorkoutEntity>)
}

@Dao
interface WeightDao {
    // Returns the row id, which the cloud backup uses as the entry's document name.
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeight(entry: WeightEntryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeights(entries: List<WeightEntryEntity>)

    // Used by the cloud restore: never overwrites an entry already on the phone.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWeightsIfMissing(entries: List<WeightEntryEntity>)

    @Delete
    suspend fun deleteWeight(entry: WeightEntryEntity)

    @Query("DELETE FROM weight_entries")
    suspend fun deleteAllWeights()

    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC")
    fun getAllWeightEntriesFlow(): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC")
    suspend fun getAllWeightEntries(): List<WeightEntryEntity>

    @Query("SELECT * FROM weight_entries ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestWeightEntry(): WeightEntryEntity?
}

@Dao
interface StreakDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStreakState(state: StreakStateEntity)

    @Query("DELETE FROM streak_state")
    suspend fun deleteAllStreak()

    @Query("SELECT * FROM streak_state WHERE id = 0")
    fun getStreakStateFlow(): Flow<StreakStateEntity?>

    @Query("SELECT * FROM streak_state WHERE id = 0")
    suspend fun getStreakState(): StreakStateEntity?
}

@Dao
interface HabitDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitEntry(entry: HabitEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitEntries(entries: List<HabitEntryEntity>)

    @Query("SELECT * FROM habit_entries")
    suspend fun getAllHabitEntries(): List<HabitEntryEntity>

    @Query("DELETE FROM habit_entries")
    suspend fun deleteAllHabits()

    @Query("SELECT * FROM habit_entries WHERE date = :date")
    fun getHabitEntryFlow(date: String): Flow<HabitEntryEntity?>

    @Query("SELECT * FROM habit_entries WHERE date = :date")
    suspend fun getHabitEntry(date: String): HabitEntryEntity?
}
