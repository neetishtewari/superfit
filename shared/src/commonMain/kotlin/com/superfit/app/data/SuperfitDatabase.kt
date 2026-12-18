package com.superfit.app.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * The on-device database, shared by the Android app and, later, the iPhone app.
 *
 * Opening it (file name per signed-in user, upgrades from older versions) is done by each app:
 * Android in SuperfitDatabaseBuilder.kt. The iPhone starts with a fresh database, so it needs no
 * upgrades.
 */
@Database(
    entities = [
        UserProfileEntity::class,
        ActivityTelemetryEntity::class,
        SleepTelemetryEntity::class,
        NutritionEntryEntity::class,
        WorkoutEntryEntity::class,
        WeightEntryEntity::class,
        StreakStateEntity::class,
        HabitEntryEntity::class,
        ImportedWorkoutEntity::class,
        StrengthLogEntity::class,
        SavedWorkoutEntity::class
    ],
    version = 13,
    exportSchema = true
)
@ConstructedBy(SuperfitDatabaseConstructor::class)
abstract class SuperfitDatabase : RoomDatabase() {

    abstract fun profileDao(): ProfileDao
    abstract fun telemetryDao(): TelemetryDao
    abstract fun nutritionDao(): NutritionDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun weightDao(): WeightDao
    abstract fun streakDao(): StreakDao
    abstract fun habitDao(): HabitDao
    abstract fun importedWorkoutDao(): ImportedWorkoutDao
    abstract fun strengthLogDao(): StrengthLogDao
    abstract fun savedWorkoutDao(): SavedWorkoutDao

    // Each app adds its own opening code to this (Android: SuperfitDatabase.getDatabase).
    companion object
}

/** The version 11 to 12 change, run by both apps' migrations. */
val MIGRATION_11_12_SQL = listOf(
    "ALTER TABLE `strength_logs` ADD COLUMN `kind` TEXT NOT NULL DEFAULT ''",
    "ALTER TABLE `strength_logs` ADD COLUMN `name` TEXT NOT NULL DEFAULT ''",
    "CREATE TABLE IF NOT EXISTS `saved_workouts` (`cloudId` TEXT NOT NULL, `name` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
        "`exercises` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`cloudId`))"
)

/** The version 12 to 13 change, run by both apps' migrations: a workout's moving time, without its pauses. */
val MIGRATION_12_13_SQL = listOf(
    "ALTER TABLE `imported_workouts` ADD COLUMN `movingMillis` INTEGER"
)

// Room writes the body of this for each platform.
@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object SuperfitDatabaseConstructor : RoomDatabaseConstructor<SuperfitDatabase> {
    override fun initialize(): SuperfitDatabase
}
