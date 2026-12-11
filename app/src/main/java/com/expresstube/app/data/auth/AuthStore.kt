package com.expresstube.app.data.auth

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.expresstube.app.data.model.UserSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.authDataStore by preferencesDataStore(name = "expresstube_auth")

class AuthStore(private val context: Context) {

    private val cookieKey = stringPreferencesKey("youtube_cookies")
    private val accountNameKey = stringPreferencesKey("account_name")
    private val sponsorBlockEnabledKey = booleanPreferencesKey("sponsorblock_enabled")

    val sessionFlow: Flow<UserSession> = context.authDataStore.data.map { prefs ->
        UserSession(
            cookieHeader = prefs[cookieKey].orEmpty(),
            accountName = prefs[accountNameKey].orEmpty()
        )
    }

    val sponsorBlockEnabledFlow: Flow<Boolean> = context.authDataStore.data.map { prefs ->
        prefs[sponsorBlockEnabledKey] ?: true
    }

    suspend fun getSession(): UserSession = sessionFlow.first()

    suspend fun saveSession(cookieHeader: String, accountName: String = "Google Account") {
        context.authDataStore.edit { prefs ->
            prefs[cookieKey] = cookieHeader
            prefs[accountNameKey] = accountName
        }
    }

    suspend fun setSponsorBlockEnabled(enabled: Boolean) {
        context.authDataStore.edit { prefs ->
            prefs[sponsorBlockEnabledKey] = enabled
        }
    }

    suspend fun clearSession() {
        context.authDataStore.edit { prefs ->
            prefs.remove(cookieKey)
            prefs.remove(accountNameKey)
        }
    }

    fun buildAuthHeader(cookieHeader: String, origin: String = "https://www.youtube.com"): String? {
        val sapisid = extractCookieValue(cookieHeader, "SAPISID")
            ?: extractCookieValue(cookieHeader, "__Secure-3PAPISID")
            ?: return null

        val timestampSec = System.currentTimeMillis() / 1000L
        val raw = "$timestampSec $sapisid $origin"
        val hash = sha1Hex(raw)
        return "SAPISIDHASH ${timestampSec}_$hash"
    }

    private fun extractCookieValue(cookieHeader: String, name: String): String? {
        return cookieHeader.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("$name=") }
            ?.substringAfter("=")
            ?.takeIf { it.isNotBlank() }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
