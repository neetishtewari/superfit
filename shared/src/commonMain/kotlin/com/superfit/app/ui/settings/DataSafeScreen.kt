package com.superfit.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.superfit.app.theme.SuperfitTheme

/** The privacy policy on Superfit's website. */
const val PRIVACY_POLICY_URL = "https://superfit-cb643.web.app/privacy_policy.html"

/**
 * "Your data is safe": what happens to the person's data, in plain words, on both phones. Every
 * line must stay true: it matches the privacy policy and the store privacy forms, and changes in
 * the same release as anything it describes. No security badges, no "we store nothing" (meals are
 * backed up), and no AI provider named (the provider can change; the policy names it).
 */
@Composable
fun DataSafeScreen(onBack: () -> Unit) {
    val colors = SuperfitTheme.colors
    val uri = LocalUriHandler.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgStart)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            // Opened from sign-in there is no menu below, so the last row must clear the phone's own buttons.
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textPrimary)
            }
            Text("Your data is safe", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
        }
        SettingsCard(spacing = 4) {
            Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(32.dp))
            Text("Your data is yours", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Text("Here's exactly what Superfit does with it, in plain words.", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        SettingsCard(spacing = 14) {
            Promise(Icons.Filled.Lock, "Only you can see it", "Your meals, workouts and weight belong to your account. No one else using Superfit can open them.")
            Promise(
                Icons.Filled.CloudDone,
                "Backed up and encrypted",
                "Kept on your phone and backed up to your own account, so a new phone gets it all back. Encrypted on the way and where it's stored."
            )
            Promise(Icons.Filled.Block, "Never sold, never used for ads", "No ad tracking, no data brokers, no selling. Ever.")
            Promise(
                Icons.Filled.AutoAwesome,
                "How the AI uses it",
                "When you log a meal or ask your coach, what you typed, said or snapped goes securely to an AI service, without your name, email or account, to work it out. It's used only to answer you, never to train the AI."
            )
            Promise(Icons.Filled.VisibilityOff, "We don't read your logs", "The Superfit team only sees what you choose to send us in feedback.")
            Promise(
                Icons.Filled.Insights,
                "Anonymous app stats",
                "Which screens get used, and crash reports. Never your meals or weight. You can turn this off in Settings."
            )
            Promise(Icons.Filled.DeleteForever, "Delete everything, any time", "Settings › Delete account removes your account and every backup.")
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardBg)
                .clickable { uri.openUri(PRIVACY_POLICY_URL) }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text("Full privacy policy", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Promise(icon: ImageVector, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = SuperfitTheme.colors.primaryAccent, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = SuperfitTheme.colors.textPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = SuperfitTheme.colors.textSecondary)
        }
    }
}

/** Settings › Privacy: the way into [DataSafeScreen]. */
@Composable
fun DataSafeRow(onClick: () -> Unit) {
    val colors = SuperfitTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.cardBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = colors.primaryAccent, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text("Your data is safe", style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text("What Superfit does with your data", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary)
    }
}
