package com.superfit.app.widget

import android.content.Context
import com.superfit.app.data.DataRepository
import com.superfit.app.data.HealthConnectManager
import com.superfit.app.data.ImportedWorkouts
import com.superfit.app.data.ShareCardPrefs
import com.superfit.app.data.WidgetLineData
import com.superfit.app.data.WorkoutImportPrefs
import com.superfit.app.data.of
import com.superfit.app.data.userPrefs
import com.superfit.app.domain.PhysiologyEngine
import com.superfit.app.domain.ShareOffer
import com.superfit.app.domain.WidgetLines
import java.time.LocalDate
import kotlinx.datetime.toKotlinLocalDate

/**
 * Works out the widget's second line for the rest of today and redraws the widget when it changed.
 * Runs from the app (Home, meals, workouts) and from the hourly background health sync, so it
 * reads everything from the phone's log rather than from a screen.
 */
object WidgetLineRefresher {

    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        try {
            if (!WidgetPin.isPlaced(app)) return
            val target = WidgetSnapshotStore.load(app)?.targetKcal?.takeIf { it > 0 } ?: return
            val repository = DataRepository(app, HealthConnectManager(app))
            val log = repository.log
            val prefs = userPrefs(app)
            val lines = WidgetLineData.schedule(log, prefs, target, shareOffer(app, repository))
            if (WidgetSnapshotStore.saveLines(app, WidgetLines.encode(lines))) SuperfitWidget.refresh(app)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("SuperfitWidget", "Widget line update failed", e)
        }
    }

    /** The run or walk Home offers to share, the same pick as the Home card. */
    private suspend fun shareOffer(context: Context, repository: DataRepository): com.superfit.app.domain.WorkoutView? {
        val profile = repository.getProfile() ?: return null
        val workoutPrefs = WorkoutImportPrefs(userPrefs(context))
        if (!workoutPrefs.enabled) return null
        val views = ImportedWorkouts.views(context, repository.log.importedWorkouts.getAll(), workoutPrefs, PhysiologyEngine.calculateBmr(profile), profile.weightKg)
        val share = ShareCardPrefs.of(context)
        return ShareOffer.pick(
            workouts = views,
            today = LocalDate.now().toKotlinLocalDate(),
            runsOn = share.offerRuns,
            walkMinMinutes = share.offerWalkMinutes,
            handledIds = share.handledOffers
        )
    }
}
