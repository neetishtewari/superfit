package com.superfit.app.data

import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

/**
 * The iPhone's own folder for Superfit's files (Application Support, private to the app and
 * cleared when the app is deleted). Everything is also in the cloud backup.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun iosAppFolder(): String {
    val url: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null
    )
    return requireNotNull(url?.path) { "No Application Support folder" }
}

/**
 * Birth month and year (version 10), for iPhone test installs made at version 9. Same change as
 * Android's MIGRATION_9_10.
 */
private val IOS_MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE `user_profile` ADD COLUMN `birthYearMonth` INTEGER NOT NULL DEFAULT 0")
    }
}

/** Sets, reps and weights added to watch workouts (version 11). Same change as Android's MIGRATION_10_11. */
private val IOS_MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `strength_logs` (`cloudId` TEXT NOT NULL, `workoutStart` INTEGER NOT NULL, `workoutEnd` " +
                "INTEGER NOT NULL, `exercises` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`cloudId`))"
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_strength_logs_workoutStart` ON `strength_logs` (`workoutStart`)")
    }
}

/** Workout types and names, and saved workouts (version 12). Same change as Android's MIGRATION_11_12. */
private val IOS_MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(connection: SQLiteConnection) {
        MIGRATION_11_12_SQL.forEach(connection::execSQL)
    }
}

/** A workout's moving time (version 13). Same change as Android's MIGRATION_12_13. */
private val IOS_MIGRATION_12_13 = object : Migration(12, 13) {
    override fun migrate(connection: SQLiteConnection) {
        MIGRATION_12_13_SQL.forEach(connection::execSQL)
    }
}

/**
 * Opens the database of the person signed in now, one file per account like on Android. The
 * iPhone started at version 9, so it needs none of Android's older upgrade steps.
 */
fun openIosDatabase(uid: String): SuperfitDatabase =
    Room.databaseBuilder<SuperfitDatabase>(name = "${iosAppFolder()}/superfit_database_$uid.db")
        .setDriver(BundledSQLiteDriver())
        .addMigrations(IOS_MIGRATION_9_10, IOS_MIGRATION_10_11, IOS_MIGRATION_11_12, IOS_MIGRATION_12_13)
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
