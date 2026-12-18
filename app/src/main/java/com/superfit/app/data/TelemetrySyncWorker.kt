package com.superfit.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.LocalDate

class TelemetrySyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val database = SuperfitDatabase.getDatabase(applicationContext)
        val healthConnectManager = HealthConnectManager(applicationContext)

        if (!healthConnectManager.isAvailable() || !healthConnectManager.hasAllPermissions()) {
            return Result.failure()
        }

        try {
            val telemetryDao = database.telemetryDao()
            val today = LocalDate.now()

            // Sync today's activity telemetry
            // A failed read returns null; skip it rather than overwrite today's steps with 0.
            healthConnectManager.readDailyTelemetry(today)?.let {
                telemetryDao.insertActivity(it)
                WidgetLineData.markHealthRead(userPrefs(applicationContext))
            }

            // Sync yesterday's activity telemetry to ensure final values are captured
            val yesterday = today.minusDays(1)
            healthConnectManager.readDailyTelemetry(yesterday)?.let { telemetryDao.insertActivity(it) }

            // Sync today's sleep telemetry
            val todaySleep = healthConnectManager.readSleepTelemetry(today)
            if (todaySleep != null) {
                telemetryDao.insertSleep(todaySleep)
            }

            // Sync yesterday's sleep telemetry
            val yesterdaySleep = healthConnectManager.readSleepTelemetry(yesterday)
            if (yesterdaySleep != null) {
                telemetryDao.insertSleep(yesterdaySleep)
            }

            // Workouts from other apps. Health Connect may refuse reads in the background; the
            // next app open catches up.
            val workoutPrefs = WorkoutImportPrefs(userPrefs(applicationContext))
            val client = healthConnectManager.healthConnectClient
            if (workoutPrefs.enabled && client != null) {
                WorkoutImporter.import(client, database.importedWorkoutDao(), workoutPrefs)
            }

            // Fresh steps, burn and workouts: the widget's second line follows without the app open.
            com.superfit.app.widget.WidgetLineRefresher.refresh(applicationContext)

            return Result.success()
        } catch (e: Exception) {
            return Result.retry()
        }
    }
}
