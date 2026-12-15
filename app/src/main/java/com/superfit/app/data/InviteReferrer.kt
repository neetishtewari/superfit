package com.superfit.app.data

import android.content.Context
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.superfit.app.domain.InviteLink

/**
 * Reads Google Play's install referrer once per install: if this install came from someone's invite
 * link, their (random) invite code is kept for groups later and "invite_joined" is counted. Play keeps
 * the referrer for 90 days after the install. Retries on a later open if Play couldn't be reached.
 */
object InviteReferrer {
    private const val PREFS = "superfit_invites"
    private const val KEY_CHECKED = "referrer_checked"
    private const val KEY_TRIES = "referrer_tries"
    private const val MAX_TRIES = 3

    fun check(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_CHECKED, false)) return
        val tries = prefs.getInt(KEY_TRIES, 0)
        if (tries >= MAX_TRIES) return
        prefs.edit().putInt(KEY_TRIES, tries + 1).apply()

        val client = try {
            InstallReferrerClient.newBuilder(app).build()
        } catch (e: Exception) {
            android.util.Log.w("InviteReferrer", "Install referrer unavailable", e)
            return
        }
        try {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    try {
                        when (responseCode) {
                            InstallReferrerClient.InstallReferrerResponse.OK -> {
                                val code = InviteLink.codeFromReferrer(client.installReferrer.installReferrer)
                                val share = ShareCardPrefs.of(app)
                                if (code != null && code != share.inviteCode) {
                                    share.invitedBy = code
                                    UsageEvents.inviteJoined()
                                }
                                prefs.edit().putBoolean(KEY_CHECKED, true).apply()
                            }
                            // Not installed from Play (for example the dev app): nothing to read, ever.
                            InstallReferrerClient.InstallReferrerResponse.FEATURE_NOT_SUPPORTED ->
                                prefs.edit().putBoolean(KEY_CHECKED, true).apply()
                            else -> Unit
                        }
                    } catch (e: Exception) {
                        android.util.Log.w("InviteReferrer", "Could not read install referrer", e)
                    } finally {
                        runCatching { client.endConnection() }
                    }
                }

                override fun onInstallReferrerServiceDisconnected() = Unit
            })
        } catch (e: Exception) {
            android.util.Log.w("InviteReferrer", "Install referrer connection failed", e)
        }
    }
}
