package com.superfit.app.ui.recap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.superfit.app.domain.Decimals
import com.superfit.app.domain.RecapCard
import com.superfit.app.domain.RecapWriter
import com.superfit.app.domain.StrengthSessions
import com.superfit.app.domain.YearBest
import com.superfit.app.domain.YearCard
import com.superfit.app.domain.YearRecapWriter
import com.superfit.app.domain.YearType
import com.superfit.app.domain.YearlyRecap
import com.superfit.app.domain.localMonthName
import com.superfit.app.theme.Manrope
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.number

/** The big moment of each "Your 2026" card. Shares Big, Small, Bar and FactRow with the monthly cards. */
@Composable
internal fun YearMoment(card: YearCard, p: StoryPalette) {
    when (card) {
        is YearCard.Hello -> {
            Big("${card.days}", if (card.days == 1) "day" else "days", p)
            Spacer(Modifier.height(6.dp))
            Small(card.since?.let { "with Superfit, since ${it.day} ${localMonthName(it.month)}" } ?: "with Superfit this year", p, bold = true)
        }
        is YearCard.Totals -> Tiles(
            listOfNotNull(
                card.meals.takeIf { it > 0 }?.let { g(it) to "meals logged" },
                card.workouts.takeIf { it > 0 }?.let { g(it) to "workouts" },
                card.km.takeIf { it >= 1 }?.let { g(it.toLong()) to "km moved" },
                card.steps.takeIf { it > 0 }?.let { short(it) to "steps" }
            ),
            p
        )
        is YearCard.Goal -> {
            Big(RecapWriter.fmt(card.kgDone), "of ${RecapWriter.fmt(card.kgTotal)} kg ${if (card.lose) "down" else "up"}", p)
            Spacer(Modifier.height(12.dp))
            if (card.monthly.count { it != null } >= 2) {
                WeightLine(card, p)
            } else {
                Bar((card.kgDone / card.kgTotal.coerceAtLeast(0.1)).toFloat(), p)
            }
            card.eta?.takeIf { !card.reached }?.let {
                Spacer(Modifier.height(8.dp))
                Small("Goal around ${it.day} ${localMonthName(it.month)} ${it.year}", p, bold = true)
            }
        }
        is YearCard.Days -> {
            YearDots(card, p)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                card.bestMonth?.let { Small("Best month: ${localMonthName(it)}", p, bold = true) }
                if (card.longestStreak >= 3) Small("Longest streak: ${card.longestStreak} days", p, bold = true)
            }
        }
        is YearCard.Plate -> CalorieMoment(RecapCard.Calories(card.sources, 0), p)
        is YearCard.Better -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Small("${localMonthName(card.from.month)} → ${localMonthName(card.to.month)}", p, bold = true)
            card.rows.forEach { MacroRow(it.label, "${it.from} → ${it.to}", it.fraction, p) }
        }
        is YearCard.Distance -> {
            Big(g(card.km.toLong()), "km", p)
            Spacer(Modifier.height(8.dp))
            Text(
                "That's ${Decimals.one(YearlyRecap.marathons(card.km))} marathons.",
                color = p.text,
                fontFamily = Manrope,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(10.dp))
            Small("Active on ${card.activeDays} days", p, bold = true)
        }
        is YearCard.Bests -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            card.items.forEach { b -> BestRow(b, p) }
        }
        is YearCard.Strength -> {
            Big("${card.sessions}", "sessions", p)
            Spacer(Modifier.height(10.dp))
            MacroRow("Weeks with strength", "${card.weeksWith} of ${card.weeks}", card.weeksWith.toFloat() / card.weeks, p)
            card.detail?.takeIf { it.areas.isNotEmpty() }?.let { d ->
                Spacer(Modifier.height(10.dp))
                Text(StrengthSessions.areasText(d), color = p.text, fontFamily = Manrope, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        is YearCard.Type -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xFF14201B)),
                contentAlignment = Alignment.Center
            ) {
                Icon(typeIcon(card.type), contentDescription = null, tint = Color(0xFFF2A33A), modifier = Modifier.size(54.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(card.type.label, color = p.text, fontFamily = Manrope, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 1.05.em)
            Spacer(Modifier.height(6.dp))
            Small(card.stat, p, bold = true)
        }
        is YearCard.Next -> {
            Text("ONE THING FOR ${card.nextYear}", color = p.accent, fontFamily = Manrope, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            Spacer(Modifier.height(8.dp))
            Text(
                if (card.treat != null) "Swap the ${card.treat.lowercase()}" else card.focus.headline,
                color = p.text,
                fontFamily = Manrope,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 1.12.em
            )
        }
    }
}

@Composable
private fun Tiles(items: List<Pair<String, String>>, p: StoryPalette) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.track)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(value, color = p.text, fontFamily = Manrope, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(label, color = p.soft, fontFamily = Manrope, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Average weight month by month, drawn as a line that grows in with the card. */
@Composable
private fun WeightLine(card: YearCard.Goal, p: StoryPalette) {
    val fractions = YearRecapWriter.lineFractions(card.monthly)
    val reveal = revealFraction()
    val points = fractions.mapIndexedNotNull { i, f -> f?.let { i to it } }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(84.dp)
    ) {
        val top = 6.dp.toPx()
        val h = size.height - 2 * top
        fun at(i: Int, f: Float) = Offset(size.width * i / 11f, top + (1f - f) * h)
        drawLine(p.track, Offset(0f, size.height - 1), Offset(size.width, size.height - 1), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
        val shown = (points.size * reveal).toInt().coerceIn(1, points.size)
        val path = Path()
        points.take(shown).forEachIndexed { n, (i, f) ->
            val o = at(i, f)
            if (n == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, p.accent, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        points.take(shown).lastOrNull()?.let { (i, f) -> drawCircle(p.accent, 5.dp.toPx(), at(i, f)) }
    }
    Spacer(Modifier.height(4.dp))
    val firstKg = card.monthly.firstOrNull { it != null }
    val lastKg = card.monthly.lastOrNull { it != null }
    val firstMonth = Month.entries[card.monthly.indexOfFirst { it != null }]
    val lastMonth = Month.entries[card.monthly.indexOfLast { it != null }]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Small("${localMonthName(firstMonth).take(3)} ${RecapWriter.fmt(firstKg!!)} kg", p, bold = true)
        Small("Goal ${RecapWriter.fmt(card.targetKg)} kg", p, bold = true)
        Small("${localMonthName(lastMonth).take(3)} ${RecapWriter.fmt(lastKg!!)} kg", p, bold = true)
    }
}

/** Every day of the year as a small square, filled on days with a log or a move; one column a month. */
@Composable
private fun YearDots(card: YearCard.Days, p: StoryPalette) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Month.entries.forEach { m ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val length = if (m == Month.FEBRUARY) {
                    (if (leap(card.year)) 29 else 28)
                } else if (m.number in listOf(4, 6, 9, 11)) {
                    30
                } else {
                    31
                }
                (1..length).chunked(3).forEach { triple ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                        triple.forEach { d ->
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(if (LocalDate(card.year, m, d) in card.marked) p.accent else p.track)
                            )
                        }
                        repeat(3 - triple.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(1.5.dp))
                }
                Spacer(Modifier.height(3.dp))
                Text(localMonthName(m).take(1), color = p.soft, fontFamily = Manrope, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BestRow(b: YearBest, p: StoryPalette) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(bestIcon(b.kind), contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(b.kind.label, color = p.text, fontFamily = Manrope, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("${b.date.day} ${localMonthName(b.date.month)}", color = p.soft, fontFamily = Manrope, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Text(b.value, color = p.text, fontFamily = Manrope, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

private fun bestIcon(k: YearBest.Kind): ImageVector = when (k) {
    YearBest.Kind.FASTEST_RUN -> Icons.Rounded.Bolt
    YearBest.Kind.LONGEST_DISTANCE -> Icons.Rounded.Route
    YearBest.Kind.BIGGEST_STEP_DAY -> Icons.AutoMirrored.Rounded.DirectionsWalk
    YearBest.Kind.LONGEST_WORKOUT -> Icons.Rounded.Timer
    YearBest.Kind.BEST_WEEK -> Icons.Rounded.CalendarMonth
}

private fun typeIcon(t: YearType): ImageVector = when (t) {
    YearType.IRON_REGULAR -> Icons.Rounded.FitnessCenter
    YearType.EARLY_RISER -> Icons.Rounded.WbTwilight
    YearType.NIGHT_MOVER -> Icons.Rounded.NightsStay
    YearType.WEEKEND_WARRIOR -> Icons.Rounded.Weekend
    YearType.STRONG_FINISHER -> Icons.AutoMirrored.Rounded.TrendingUp
    YearType.PROTEIN_PRO -> Icons.Rounded.Egg
    YearType.STEADY_STEPPER -> Icons.AutoMirrored.Rounded.DirectionsWalk
    YearType.FAITHFUL_LOGGER -> Icons.Rounded.EditNote
}

private fun leap(y: Int) = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

/** 2,912,345 -> "2.9 M"; smaller numbers grouped. */
private fun short(n: Long): String = if (n >= 1_000_000) "${Decimals.one(n / 1_000_000.0)} M" else g(n)
