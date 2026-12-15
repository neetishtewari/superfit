package com.superfit.app.ui.share

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.superfit.app.data.UsageEvents
import com.superfit.app.domain.InviteLink
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.settings.SettingsCard

/**
 * Settings > Sharing: "Invite family and friends". Sends one link that opens the right store on any
 * phone, so an iPhone user's invite works for an Android friend and the other way round.
 */
@Composable
fun InviteCard() {
    val host = LocalShareCardHost.current
    SettingsCard(spacing = 6) {
        Text("Invite family and friends", style = MaterialTheme.typography.titleSmall, color = SuperfitTheme.colors.textPrimary)
        Text(
            "One link that works on Android and iPhone. It's more fun together.",
            style = MaterialTheme.typography.bodySmall,
            color = SuperfitTheme.colors.textSecondary
        )
        Button(
            onClick = {
                host.shareText(InviteLink.inviteMessage(host.prefs.inviteCode))
                UsageEvents.inviteSent()
            },
            colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Send an invite", fontWeight = FontWeight.Bold)
        }
    }
}
