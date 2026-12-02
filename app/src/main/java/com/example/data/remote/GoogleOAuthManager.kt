package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Handles Google OAuth 2.0 PKCE flow via Chrome Custom Tabs and token exchange/refresh.
 * Tokens are kept in memory (never written to persistent storage, matching web v1.1.0+ security rule).
 */
class GoogleOAuthManager(
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        const val REDIRECT_URI = "com.aistudio.tasktracker.nvpdtx:/oauth2redirect"
        const val SCOPES = "https://www.googleapis.com/auth/spreadsheets https://www.googleapis.com/auth/drive.file"
        private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        private const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
    }

    private var pendingCodeVerifier: String? = null
    private var pendingClientId: String? = null
    private var pendingState: String? = null

    @Volatile
    var accessToken: String? = null
        private set

    @Volatile
    var refreshToken: String? = null
        private set

    @Volatile
    var tokenExpiresAtMs: Long = 0L
        private set

    fun hasValidToken(): Boolean {
        val tok = accessToken ?: return false
        return tok.isNotBlank() && System.currentTimeMillis() < (tokenExpiresAtMs - 60_000L)
    }

    fun setManualAccessToken(token: String, expiresInSeconds: Long = 3500L) {
        accessToken = token.trim()
        tokenExpiresAtMs = System.currentTimeMillis() + (expiresInSeconds - 120L).coerceAtLeast(60L) * 1000L
    }

    fun launchOAuthSignIn(context: Context, clientId: String) {
        val cleanClientId = clientId.trim()
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val codeVerifier = Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val challengeBytes = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val codeChallenge = Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val state = Base64.encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) }, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

        pendingCodeVerifier = codeVerifier
        pendingClientId = cleanClientId
        pendingState = state

        val authUri = Uri.parse(AUTH_ENDPOINT).buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("access_type", "offline")
            .appendQueryParameter("prompt", "consent")
            .appendQueryParameter("state", state)
            .build()

        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
            .launchUrl(context, authUri)
    }

    suspend fun handleRedirectUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            return@withContext Result.failure(
                IllegalStateException(
                    if (error == "access_denied") {
                        "Access denied — add your Google account as a Test user on the OAuth consent screen"
                    } else {
                        "Google sign-in failed: $error"
                    }
                )
            )
        }
        val state = uri.getQueryParameter("state")
        if (pendingState != null && state != pendingState) {
            return@withContext Result.failure(IllegalStateException("OAuth state mismatch"))
        }
        val code = uri.getQueryParameter("code")
            ?: return@withContext Result.failure(IllegalStateException("Missing authorization code"))
        val verifier = pendingCodeVerifier
            ?: return@withContext Result.failure(IllegalStateException("Missing PKCE verifier"))
        val clientId = pendingClientId
            ?: return@withContext Result.failure(IllegalStateException("Missing OAuth Client ID"))

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", verifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", REDIRECT_URI)
            .build()

        val req = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                if (!resp.isSuccessful) {
                    val errDesc = obj["error_description"]?.jsonPrimitive?.content
                        ?: obj["error"]?.jsonPrimitive?.content
                        ?: "HTTP ${resp.code}"
                    throw IllegalStateException("Token exchange failed: $errDesc")
                }
                val tok = obj["access_token"]?.jsonPrimitive?.content
                    ?: throw IllegalStateException("No access_token in response")
                val exp = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3500L
                val ref = obj["refresh_token"]?.jsonPrimitive?.content
                accessToken = tok
                if (!ref.isNullOrBlank()) refreshToken = ref
                tokenExpiresAtMs = System.currentTimeMillis() + (exp - 120L).coerceAtLeast(60L) * 1000L
                pendingCodeVerifier = null
                pendingState = null
                tok
            }
        }
    }

    suspend fun refreshAccessTokenIfPossible(clientId: String): Boolean = withContext(Dispatchers.IO) {
        val rt = refreshToken ?: return@withContext false
        if (clientId.isBlank()) return@withContext false
        val form = FormBody.Builder()
            .add("client_id", clientId.trim())
            .add("refresh_token", rt)
            .add("grant_type", "refresh_token")
            .build()
        val req = Request.Builder().url(TOKEN_ENDPOINT).post(form).build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val tok = obj["access_token"]?.jsonPrimitive?.content ?: return@use false
                val exp = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3500L
                accessToken = tok
                tokenExpiresAtMs = System.currentTimeMillis() + (exp - 120L).coerceAtLeast(60L) * 1000L
                true
            }
        }.getOrDefault(false)
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val tok = accessToken
        accessToken = null
        refreshToken = null
        tokenExpiresAtMs = 0L
        if (!tok.isNullOrBlank()) {
            runCatching {
                val form = FormBody.Builder().add("token", tok).build()
                httpClient.newCall(Request.Builder().url(REVOKE_ENDPOINT).post(form).build()).execute().close()
            }
        }
    }
}
