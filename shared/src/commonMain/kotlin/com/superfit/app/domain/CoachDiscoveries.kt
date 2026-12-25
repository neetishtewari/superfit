package com.superfit.app.domain

import com.superfit.app.data.NutritionEntryEntity
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

/**
 * Things worth knowing that aren't a problem or a habit: where the calories and protein really come
 * from, which meal was the week's best, what the best days had in common, a fresh personal best.
 * They give the coach more to talk about than what's low. Counted here; the AI only words them.
 */
@OptIn(ExperimentalTime::class)
object CoachDiscoveries {

    /** Days of meals looked at. */
    private const val DAYS = 14
    private const val MIN_DAYS = 5

    fun find(
        today: LocalDate,
        report: CoachReport,
        nutrition: List<NutritionEntryEntity>,
        bests: List<PersonalBest> = emptyList(),
        zone: TimeZone = TimeZone.currentSystemDefault()
    ): List<CoachFinding> {
        val from = today.minus(DAYS, DateTimeUnit.DAY)
        val meals = nutrition.filter { dateOf(it.timestamp, zone) in from..today }
        return listOfNotNull(
            newBest(bests, today, zone),
            topProtein(meals, zone),
            topCalories(meals, zone),
            ratedMeals(meals, today, zone),
            bestProteinDays(report)
        )
    }

    private fun newBest(bests: List<PersonalBest>, today: LocalDate, zone: TimeZone): CoachFinding? {
        val best = bests.filter { it.rank == 1 && it.previousValue != null && dateOf(it.achievedAt, zone).daysUntil(today) in 0..3 }
            .maxByOrNull { it.achievedAt } ?: return null
        val day = dateOf(best.achievedAt, zone)
        val whenText = when (day.daysUntil(today)) {
            0 -> "today"
            1 -> "yesterday"
            else -> "on ${EnglishDates.weekday(day)}"
        }
        return CoachFinding(
            id = "best_${best.kind.name.lowercase()}",
            area = "best",
            kind = FindingKind.WIN,
            priority = 74,
            fact = "New personal best $whenText: ${best.kind.label.replaceFirstChar { it.lowercase() }}.",
            meaning = "A new best means your body is adapting to the training you've been putting in.",
            suggestion = "Take the next session easy so the gain sticks."
        )
    }

    private fun topProtein(meals: List<NutritionEntryEntity>, zone: TimeZone): CoachFinding? {
        if (daysOf(meals, zone) < MIN_DAYS) return null
        val total = meals.sumOf { it.proteinG }
        if (total <= 0) return null
        val foods = meals.flatMap { RatedFoods.of(it) }.groupBy { CalorieSourcesEngine.key(it.name) }
            .values.map { list -> commonName(list.map { it.name }) to list.sumOf { it.proteinG } }
            .sortedByDescending { it.second }.take(3)
        if (foods.size < 2) return null
        val top = foods.first()
        val share = (top.second / total * 100).roundToInt()
        if (share < 10) return null
        return CoachFinding(
            id = "topprotein_foods",
            area = "topprotein",
            kind = FindingKind.INSIGHT,
            priority = 57,
            fact = "Your biggest protein source is ${top.first}, about $share% of the protein you logged in the last $DAYS days. " +
                "Next: ${foods.drop(1).joinToString(" and ") { it.first }}.",
            meaning = "Knowing which foods carry your protein makes it easy to fix a light day: these already work for you.",
            suggestion = "Keep ${top.first} within reach for days when protein is running low."
        )
    }

    private fun topCalories(meals: List<NutritionEntryEntity>, zone: TimeZone): CoachFinding? {
        if (daysOf(meals, zone) < MIN_DAYS) return null
        val top = CalorieSourcesEngine.build(meals)?.top.orEmpty().take(3)
        if (top.size < 3 || top.first().pct < 8) return null
        return CoachFinding(
            id = "topcalories_foods",
            area = "topcalories",
            kind = FindingKind.INSIGHT,
            priority = 55,
            fact = "Most of your calories in the last $DAYS days came from ${top[0].name} (${top[0].pct}%), ${top[1].name} (${top[1].pct}%) and ${top[2].name} (${top[2].pct}%).",
            meaning = "Small changes to the foods you have most do more than cutting out something you eat once a month.",
            suggestion = "Next time you have ${top[0].name}, add a side of vegetables or a protein to balance the plate."
        )
    }

    /** The week's best-rated meal, next to the weakest one when there's a real gap. */
    private fun ratedMeals(meals: List<NutritionEntryEntity>, today: LocalDate, zone: TimeZone): CoachFinding? {
        val rated = meals.filter { dateOf(it.timestamp, zone).daysUntil(today) <= 7 && it.calories >= 200 }.mapNotNull { m ->
            val tags = MealTags.decode(m.qualityTags)?.takeIf { !it.estimated } ?: return@mapNotNull null
            m to DietScoreEngine.mealRating(m, tags)
        }
        if (rated.size < 5) return null
        val best = rated.maxWith(compareBy({ it.second }, { it.first.timestamp }))
        val low = rated.filter { !PersonalNutrition.isApproved(it.first, MealTags.decode(it.first.qualityTags)) }.minByOrNull { it.second } ?: return null
        if (best.second < 7 || best.second - low.second < 3) return null
        fun name(m: NutritionEntryEntity) = m.foodText.trim().take(50)
        fun day(m: NutritionEntryEntity) = EnglishDates.weekday(dateOf(m.timestamp, zone))
        return CoachFinding(
            id = "bestmeal_week",
            area = "bestmeal",
            kind = FindingKind.INSIGHT,
            priority = 56,
            fact = "Your best meal this week was ${name(best.first)} on ${day(best.first)}, rated ${best.second} out of 10. The weakest was ${name(low.first)}, rated ${low.second}.",
            meaning = "Ratings look at protein, vegetables, fibre and how the food was cooked, for your goal.",
            suggestion = "Plan ${name(best.first)} again in the next few days."
        )
    }

    /** What the days with the most protein had in common: one food that was mostly missing on the others. */
    private fun bestProteinDays(report: CoachReport): CoachFinding? {
        val days = report.days.take(21).filter { it.status == DayLogStatus.COMPLETE }.sortedByDescending { it.proteinG }
        if (days.size < 8) return null
        val good = days.take(days.size / 2)
        val rest = days.drop(days.size / 2)
        if (good.map { it.proteinG }.average() < rest.map { it.proteinG }.average() * 1.2) return null
        val names = mutableMapOf<String, String>()
        fun foods(d: DayLog) = d.entries.flatMap { RatedFoods.of(it) }.filter { it.proteinG >= 8 }
            .map { f -> CalorieSourcesEngine.key(f.name).also { names.getOrPut(it) { f.name } } }.toSet()
        val inGood = good.flatMap(::foods).groupingBy { it }.eachCount()
        val inRest = rest.flatMap(::foods).groupingBy { it }.eachCount()
        val (key, count) = inGood.entries.maxByOrNull { it.value - (inRest[it.key] ?: 0) } ?: return null
        val other = inRest[key] ?: 0
        if (count < good.size * 0.6 || other > rest.size * 0.3) return null
        val name = names.getValue(key)
        return CoachFinding(
            id = "bestdays_protein",
            area = "bestdays",
            kind = FindingKind.INSIGHT,
            priority = 59,
            fact = "$name was there on $count of your ${good.size} best protein days, and on ${if (other == 0) "none" else "only $other"} of the other ${rest.size}.",
            meaning = "One food often decides whether a day goes well. This looks like yours.",
            suggestion = "Have $name on the days you want to be sure of your protein."
        )
    }

    private fun commonName(names: List<String>): String = names.groupingBy { it }.eachCount().maxBy { it.value }.key

    private fun daysOf(meals: List<NutritionEntryEntity>, zone: TimeZone): Int = meals.map { dateOf(it.timestamp, zone) }.distinct().size

    private fun dateOf(ms: Long, zone: TimeZone): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone).date
}
