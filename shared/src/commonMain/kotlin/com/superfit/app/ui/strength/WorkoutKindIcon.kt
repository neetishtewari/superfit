package com.superfit.app.ui.strength

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.superfit.app.domain.WorkoutKind
import com.superfit.app.theme.ElectricCyan
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SuperfitTheme

/** Each kind's own colour, the same on Today, History, the workout sheet and share cards. */
fun WorkoutKind.color(): Color = when (this) {
    WorkoutKind.STRENGTH -> NeonMint
    WorkoutKind.CARDIO -> ElectricCyan
    WorkoutKind.HYBRID -> Color(0xFF3D6FE0)
    WorkoutKind.SPORT -> Color(0xFFC2558A)
    WorkoutKind.STRETCH -> Color(0xFF7A8F2E)
}

fun WorkoutKind.icon(): ImageVector = when (this) {
    WorkoutKind.STRENGTH -> Icons.Default.FitnessCenter
    WorkoutKind.CARDIO -> Icons.AutoMirrored.Filled.DirectionsRun
    WorkoutKind.HYBRID -> Icons.Default.Bolt
    WorkoutKind.SPORT -> Icons.Default.SportsTennis
    WorkoutKind.STRETCH -> Icons.Default.SelfImprovement
}

/** A small rounded square in the kind's colour with its icon; null kind = a watch workout not labelled yet. */
@Composable
fun WorkoutKindIcon(kind: WorkoutKind?, size: Dp = 34.dp) {
    val tint = kind?.color() ?: SuperfitTheme.colors.textSecondary
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size / 3.4f))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(kind?.icon() ?: Icons.Default.Watch, contentDescription = kind?.label, tint = tint, modifier = Modifier.size(size * 0.58f))
    }
}
