package com.superfit.app.ui.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.theme.SuperfitTheme
import kotlinx.datetime.YearMonth

// Warm amber with dark text, like the recap's own amber cards, so it stands apart from the green app.
private val RecapAmber = Color(0xFFF2A33A)
private val RecapInk = Color(0xFF14201B)

/** "Your October review is ready": on Home from the 1st, and at the top of Progress for the first week. */
@Composable
fun RecapReadyCard(month: YearMonth, onOpen: () -> Unit, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(RecapAmber)
            .clickable(onClick = onOpen)
            .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = RecapInk, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Your ${monthName(month)} review is ready", color = RecapInk, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text("Your month in a few cards worth sharing.", color = RecapInk.copy(alpha = 0.8f), fontSize = 13.sp)
        }
        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = RecapInk, contentColor = Color.White)
        ) { Text("Open", fontWeight = FontWeight.Bold) }
        onClose?.let { CloseButton(it, RecapInk) }
    }
}

// The year card is the night green and gold of the year's own story cards, so it stands apart from the monthly amber.
private val YearBg = Color(0xFF14201B)
private val YearGoldTone = Color(0xFFF2C14E)

/** "Your 2026 is ready": on Home from 20 December until closed, and at the top of Progress. */
@Composable
fun YearRecapReadyCard(year: Int, onOpen: () -> Unit, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(YearBg)
            .border(1.5.dp, YearGoldTone.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .padding(start = 18.dp, top = 18.dp, bottom = 18.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Celebration, contentDescription = null, tint = YearGoldTone, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Your $year is ready", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text("Your whole year in story cards worth sharing.", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
        }
        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = YearGoldTone, contentColor = YearBg)
        ) { Text("Open", fontWeight = FontWeight.Bold) }
        onClose?.let { CloseButton(it, Color.White) }
    }
}

/** Closes a recap card on Home; it stays in Progress. */
@Composable
private fun CloseButton(onClose: () -> Unit, tint: Color) {
    IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
        Icon(Icons.Filled.Close, contentDescription = "Close", tint = tint.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
    }
}

/** Progress's "Past months": every earlier recap, newest first, with the year recaps above them. */
@Composable
fun PastMonthsList(months: List<YearMonth>, onOpen: (YearMonth) -> Unit, years: List<Int> = emptyList(), onOpenYear: (Int) -> Unit = {}) {
    if (months.isEmpty() && years.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (years.isEmpty()) "Past months" else "Your recaps", color = SuperfitTheme.colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        years.forEach { y ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenYear(y) }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Color(0xFFC8962A), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Your $y, the whole year", color = SuperfitTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SuperfitTheme.colors.textSecondary)
            }
        }
        months.forEach { m ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(m) }
                    .padding(vertical = 12.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Your ${monthName(m)} ${m.year}", color = SuperfitTheme.colors.textPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SuperfitTheme.colors.textSecondary)
            }
        }
    }
}
