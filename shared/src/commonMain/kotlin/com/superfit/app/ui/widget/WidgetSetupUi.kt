package com.superfit.app.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.UsageEvents
import com.superfit.app.domain.LocalFormat
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.components.PrimaryButton

/**
 * Putting Superfit's widget on the home screen, the way each phone allows. Android launchers that
 * support it add the widget from inside the app with one tap; iPhone apps can't, so it shows how.
 */
interface WidgetSetup {
    /** The phone can add the widget itself after one tap. */
    val canAdd: Boolean

    /** A Superfit widget is already on the home screen. */
    fun isPlaced(): Boolean

    /** Asks the phone to add the widget; false when it couldn't (show [guideSteps] instead). */
    fun add(): Boolean

    /** How to add it by hand on this phone, in three short steps. */
    val guideSteps: List<String>
}

private val WidgetBg = Color(0xFF1C1C2B)
private val WidgetText2 = Color(0xFFB4B4C8)
private val WidgetButton = Color(0xFF2C2C40)
private val WidgetLineGreen = Color(0xFF5FD3A9)

/** A picture of the widget with this person's own numbers. */
@Composable
fun WidgetPreview(kcalLeft: Int, line: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(WidgetBg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("${LocalFormat.integer(kcalLeft.toLong())} kcal left", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, tint = WidgetLineGreen, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(line, color = WidgetText2, fontSize = 12.sp, maxLines = 1)
            }
        }
        RoundIcon(Icons.Default.Mic)
        Spacer(Modifier.width(8.dp))
        RoundIcon(Icons.Default.PhotoCamera)
    }
}

@Composable
private fun RoundIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(WidgetButton),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Numbered steps for adding the widget by hand. */
@Composable
fun WidgetGuideSteps(steps: List<String>) {
    val colors = SuperfitTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { i, step ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.brandSoft)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(NeonMint),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${i + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(step, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            }
        }
    }
}

/**
 * The onboarding step before "You're all set": the widget with this person's target, and one tap
 * to add it (or how to, on iPhone). [onNext] gets whether it was added.
 */
@Composable
fun WidgetOnboardingStep(targetKcal: Int, setup: WidgetSetup, onNext: (added: Boolean) -> Unit) {
    val colors = SuperfitTheme.colors
    Text("Log in one tap from your home screen", style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
    Text(
        "See calories left and how today's moving compares with a good day for you, and tap the mic or camera to log in seconds.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary
    )
    WidgetPreview(kcalLeft = targetKcal, line = "Your day vs a good day shows here")
    if (!setup.canAdd) WidgetGuideSteps(setup.guideSteps)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PrimaryButton(
            text = if (setup.canAdd) "Add to home screen" else "I've added it",
            onClick = {
                if (setup.canAdd) setup.add()
                UsageEvents.onboardingWidget("added")
                onNext(true)
            }
        )
        TextButton(onClick = {
            UsageEvents.onboardingWidget("skipped")
            onNext(false)
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Maybe later", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

/** "Show me how": the steps to add the widget by hand, for phones that can't add it themselves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetGuideSheet(setup: WidgetSetup, onDismiss: () -> Unit, onAdded: () -> Unit) {
    val colors = SuperfitTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.cardBg) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Add Superfit to your home screen", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            WidgetGuideSteps(setup.guideSteps)
            PrimaryButton(text = "I've added it", onClick = onAdded)
        }
    }
}
