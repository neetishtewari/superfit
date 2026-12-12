package com.superfit.app.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.superfit.app.data.CloudStore
import com.superfit.app.data.Feedback
import com.superfit.app.data.FeedbackDevice
import com.superfit.app.data.FeedbackKind
import com.superfit.app.data.FeedbackResult
import com.superfit.app.data.Now
import com.superfit.app.data.Prefs
import com.superfit.app.data.RateCard
import com.superfit.app.data.UsageEvents
import com.superfit.app.theme.NeonMint
import com.superfit.app.theme.SuperfitTheme
import com.superfit.app.ui.components.LocalVoiceTyping
import com.superfit.app.ui.components.MicButton
import com.superfit.app.ui.components.SuperfitField
import kotlinx.coroutines.launch

/** The public support address, shown under the feedback option. */
const val SUPPORT_EMAIL = "ntlabssupport@gmail.com"

/** A screenshot the person picked: JPEG bytes to send, and a small picture to show on the form. */
class PickedScreenshot(val jpeg: ByteArray, val preview: ImageBitmap)

/**
 * The phone's side of "How is Superfit working for you?": the store to rate in, the phone details,
 * the photo picker and where feedback is saved. Android and iPhone each provide one through
 * [LocalFeedbackHost].
 */
interface FeedbackHost {
    /** "Play Store" or "App Store". */
    val storeName: String

    /** Opens Superfit's page in the store, where people leave stars and a review. */
    fun openStoreForRating()

    fun device(): FeedbackDevice

    /** The signed-in account's email, offered for a reply; null for guests. */
    fun signedInEmail(): String?

    /** The coach style in use, sent along (it changes how the app talks). */
    fun coachStyle(): String?

    val store: CloudStore?

    fun uid(): String?

    /**
     * Returns what opens the phone's photo picker. The picked picture arrives shrunk to at most
     * [Feedback.SCREENSHOT_EDGE] on its longest side and [Feedback.MAX_SCREENSHOT_BYTES], or null
     * when it couldn't be read. Nothing is asked when the person cancels.
     */
    @Composable
    fun rememberScreenshotPicker(onPicked: (PickedScreenshot?) -> Unit): () -> Unit
}

/** A host that can't do anything, until the app provides its own. */
private object NoFeedbackHost : FeedbackHost {
    override val storeName = "store"
    override fun openStoreForRating() = Unit
    override fun device() = FeedbackDevice("", "", 0, "", "", "")
    override fun signedInEmail(): String? = null
    override fun coachStyle(): String? = null
    override val store: CloudStore? = null
    override fun uid(): String? = null

    @Composable
    override fun rememberScreenshotPicker(onPicked: (PickedScreenshot?) -> Unit): () -> Unit = { onPicked(null) }
}

val LocalFeedbackHost = staticCompositionLocalOf<FeedbackHost> { NoFeedbackHost }

private const val QUESTION = "How is Superfit working for you?"

/** Settings › Help & feedback: one row that offers rating the app or sending feedback. */
@Composable
fun HelpFeedbackSettings() {
    var open by remember { mutableStateOf(false) }
    SettingsGroupLabel("Help & feedback")
    SettingsCard(spacing = 8) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(NeonMint, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(QUESTION, style = MaterialTheme.typography.titleSmall, color = SuperfitTheme.colors.textPrimary)
                Text("Rate us or share feedback", style = MaterialTheme.typography.bodySmall, color = SuperfitTheme.colors.textSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = SuperfitTheme.colors.textSecondary)
        }
        Text(
            "Or email $SUPPORT_EMAIL",
            style = MaterialTheme.typography.bodySmall,
            color = SuperfitTheme.colors.textSecondary
        )
    }
    if (open) RateOrFeedbackSheet(where = "settings", onDismiss = { open = false })
}

/** The two choices: rate in the store, or write to the developers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RateOrFeedbackSheet(where: String, onDismiss: () -> Unit) {
    val host = LocalFeedbackHost.current
    var writing by remember { mutableStateOf(false) }
    if (writing) {
        FeedbackSheet(onDismiss = onDismiss)
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SuperfitTheme.colors.cardBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = SuperfitTheme.colors.textSecondary) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(QUESTION, style = MaterialTheme.typography.titleLarge, color = SuperfitTheme.colors.textPrimary)
            RateAndFeedbackButtons(
                storeName = host.storeName,
                onRate = {
                    UsageEvents.rateOrFeedback("rate", where)
                    host.openStoreForRating()
                    onDismiss()
                },
                onFeedback = {
                    UsageEvents.rateOrFeedback("feedback", where)
                    writing = true
                }
            )
        }
    }
}

/** Rating first (filled), feedback second (outlined), as on the Today card. */
@Composable
private fun RateAndFeedbackButtons(storeName: String, onRate: () -> Unit, onFeedback: () -> Unit) {
    Button(
        onClick = onRate,
        colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = Color.White),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("  Rate us on $storeName", fontWeight = FontWeight.Bold)
    }
    OutlinedButton(
        onClick = onFeedback,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonMint),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, NeonMint),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
        Text("  Share feedback with the developers", fontWeight = FontWeight.Bold)
    }
}

/**
 * The one-time Today card, shown when [eligible] (meals on [RateCard.MEAL_DAYS] different days) and
 * not answered before on this account. Any button answers it for good.
 */
@Composable
fun RateUsCard(eligible: Boolean, prefs: Prefs, modifier: Modifier = Modifier) {
    val host = LocalFeedbackHost.current
    var done by remember { mutableStateOf(RateCard.isDone(prefs)) }
    var writing by remember { mutableStateOf(false) }
    fun answer(action: String) {
        UsageEvents.rateOrFeedback(action, "today")
        RateCard.markDone(prefs)
        done = true
    }
    if (writing) FeedbackSheet(onDismiss = { writing = false })
    if (!eligible || done) return
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SuperfitTheme.colors.cardBgTranslucent),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, NeonMint.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(QUESTION, style = MaterialTheme.typography.titleMedium, color = SuperfitTheme.colors.textPrimary)
            Text(
                "A rating helps other people find Superfit. Ideas and problems go straight to the developers.",
                style = MaterialTheme.typography.bodySmall,
                color = SuperfitTheme.colors.textSecondary
            )
            RateAndFeedbackButtons(
                storeName = host.storeName,
                onRate = {
                    answer("rate")
                    host.openStoreForRating()
                },
                onFeedback = {
                    answer("feedback")
                    writing = true
                }
            )
            TextButton(onClick = { answer("not_now") }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Not now", color = SuperfitTheme.colors.textSecondary)
            }
        }
    }
}

/** The feedback form: what it's about, the words (typed or spoken), an optional screenshot and a reply address. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FeedbackSheet(onDismiss: () -> Unit) {
    val host = LocalFeedbackHost.current
    val scope = rememberCoroutineScope()
    val device = remember { host.device() }
    val accountEmail = remember { host.signedInEmail()?.takeIf { it.isNotBlank() } }
    var kind by remember { mutableStateOf<FeedbackKind?>(null) }
    var text by remember { mutableStateOf("") }
    var shot by remember { mutableStateOf<PickedScreenshot?>(null) }
    var replyOk by remember { mutableStateOf(accountEmail != null) }
    var typedEmail by remember { mutableStateOf("") }
    var showDetails by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<FeedbackResult?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val pick = host.rememberScreenshotPicker { picked ->
        if (picked == null) {
            notice = "Couldn't open that picture. Please try another."
        } else {
            shot = picked
            notice = null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SuperfitTheme.colors.cardBg,
        dragHandle = { BottomSheetDefaults.DragHandle(color = SuperfitTheme.colors.textSecondary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val done = result
            if (done == FeedbackResult.SENT || done == FeedbackResult.QUEUED) {
                Text("Thanks!", style = MaterialTheme.typography.titleLarge, color = SuperfitTheme.colors.textPrimary)
                Text(
                    if (done == FeedbackResult.SENT) {
                        "The Superfit team reads every message."
                    } else {
                        "You're offline, so it will send by itself when you're back online. The Superfit team reads every message."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SuperfitTheme.colors.textSecondary
                )
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = Color.White),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Done", fontWeight = FontWeight.Bold) }
                return@Column
            }

            Text("Share feedback with the developers", style = MaterialTheme.typography.titleLarge, color = SuperfitTheme.colors.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FeedbackKind.entries.forEach { k ->
                    FilterChip(
                        selected = kind == k,
                        onClick = { kind = if (kind == k) null else k },
                        label = { Text(k.label, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonMint,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            val speak = LocalVoiceTyping.current("Say your feedback") { said ->
                text = (if (text.isBlank()) said else text.trimEnd() + " " + said).take(Feedback.MAX_TEXT)
            }
            SuperfitField(
                value = text,
                onValueChange = { text = it.take(Feedback.MAX_TEXT) },
                placeholder = { Text("What's working, what isn't, or what you'd like to see", fontSize = 13.sp) },
                trailingIcon = speak?.let { { MicButton(onClick = it, modifier = Modifier.padding(end = 6.dp)) } },
                supportingText = if (text.length > Feedback.MAX_TEXT - 300) {
                    { Text("${text.length} / ${Feedback.MAX_TEXT}", fontSize = 12.sp, color = SuperfitTheme.colors.textTertiary) }
                } else {
                    null
                },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
            )

            val picked = shot
            if (picked == null) {
                TextButton(onClick = pick) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = NeonMint, modifier = Modifier.size(20.dp))
                    Text("  Add a screenshot", color = NeonMint, fontWeight = FontWeight.Bold)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(
                        bitmap = picked.preview,
                        contentDescription = "Your screenshot",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(56.dp).height(80.dp).clip(RoundedCornerShape(8.dp))
                    )
                    Text("Screenshot added", style = MaterialTheme.typography.bodyMedium, color = SuperfitTheme.colors.textPrimary, modifier = Modifier.weight(1f))
                    IconButton(onClick = { shot = null }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove screenshot", tint = SuperfitTheme.colors.textSecondary)
                    }
                }
            }
            notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = SuperfitTheme.colors.textSecondary) }

            if (accountEmail != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("You can email me back at", style = MaterialTheme.typography.bodyMedium, color = SuperfitTheme.colors.textPrimary)
                        Text(accountEmail, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = SuperfitTheme.colors.textPrimary)
                    }
                    Switch(
                        checked = replyOk,
                        onCheckedChange = { replyOk = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = NeonMint, checkedThumbColor = Color.White)
                    )
                }
            } else {
                SuperfitField(
                    value = typedEmail,
                    onValueChange = { typedEmail = it.take(200) },
                    placeholder = { Text("Your email, if you'd like a reply (optional)", fontSize = 13.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Text(
                "Also sends: app version, phone model, ${device.platformOsName()} version and language.",
                style = MaterialTheme.typography.bodySmall,
                color = SuperfitTheme.colors.textSecondary
            )
            Text(
                if (showDetails) device.summary else "See what's sent",
                style = MaterialTheme.typography.bodySmall,
                color = if (showDetails) SuperfitTheme.colors.textSecondary else NeonMint,
                fontWeight = if (showDetails) FontWeight.Normal else FontWeight.Bold,
                modifier = Modifier.clickable { showDetails = !showDetails }.padding(vertical = 4.dp)
            )
            if (done == FeedbackResult.FAILED) {
                Text(
                    "Couldn't send. Please try again, or email $SUPPORT_EMAIL.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SuperfitTheme.colors.textPrimary
                )
            }
            Button(
                enabled = Feedback.canSend(text) && !sending,
                onClick = {
                    sending = true
                    result = null
                    val now = Now.millis()
                    val email = if (accountEmail != null) accountEmail.takeIf { replyOk } else typedEmail.takeIf { it.contains("@") }
                    val data = Feedback.doc(text, kind, email, device, host.coachStyle(), shot?.jpeg, now)
                    scope.launch {
                        val outcome = host.store?.let { Feedback.send(it, host.uid(), data, now) } ?: FeedbackResult.FAILED
                        if (outcome != FeedbackResult.FAILED) UsageEvents.feedbackSent(kind?.id ?: "none", shot != null)
                        result = outcome
                        sending = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonMint, contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text(if (sending) "Sending…" else "Send", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun FeedbackDevice.platformOsName() = if (platform == "iPhone") "iOS" else "Android"
