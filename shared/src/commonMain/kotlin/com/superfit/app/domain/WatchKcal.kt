package com.superfit.app.domain

/**
 * Whether a workout's calories are shown as the total the watch app shows (Samsung Health and most
 * Android apps show everything burned during the workout, resting burn included) rather than the
 * part above resting burn. On iPhone the Apple Watch leads with active calories, which is the part
 * above resting burn, so that one is shown there. Either way the food budget only adds the part
 * above resting burn, because resting burn is already in the daily target.
 */
internal expect val WorkoutKcalShowsTotal: Boolean
