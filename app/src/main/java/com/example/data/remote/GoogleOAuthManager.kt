package com.example.data.remote

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.browser.customtabs.CustomTabsIntent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OAuthSignInResult(
    val accessToken: String,
    val email: String = ""
)

sealed class NativeAuthOutcome {
    data class Authorized(val result: OAuthSignInResult) : NativeAuthOutcome()
    data class NeedsResolution(val intentSender: IntentSender) : NativeAuthOutcome()
}

/**
 * Handles Google OAuth 2.0 on Android:
 *  - Mode 1 (Default & Recommended): Native Google Play Services (`Identity.getAuthorizationClient`)
 *    Automatically matches the app's Package Name + SHA-1 to the user's Android OAuth Client in
 *    Google Cloud Console — no browser redirect, no custom URI scheme errors, no client secret.
 *  - Mode 2: Desktop OAuth Client ID via Loopback Redirect (`http://127.0.0.1:<port>/oauth2redirect`)
 *  - Mode 3: Android OAuth Client ID via Custom URI Scheme (`com.aistudio.tasktracker.nvpdtx:/oauth2redirect`),
 *    requires "Enable custom URI scheme" in Google Cloud Console → Android OAuth Client → Advanced Settings.
 */
class GoogleOAuthManager(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("oauth_session_prefs", Context.MODE_PRIVATE)

    companion object {
        const val APP_PACKAGE_SCHEME = "com.aistudio.tasktracker.nvpdtx"
        const val REDIRECT_URI = "$APP_PACKAGE_SCHEME:/oauth2redirect"
        const val SCOPES =
            "openid email profile https://www.googleapis.com/auth/spreadsheets https://www.googleapis.com/auth/drive.file"
        private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        private const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
        private const val USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo"

        private const val KEY_PENDING_VERIFIER = "pending_verifier"
        private const val KEY_PENDING_STATE = "pending_state"
        private const val KEY_PENDING_CLIENT_ID = "pending_client_id"
        private const val KEY_PENDING_CLIENT_SECRET = "pending_client_secret"
        private const val KEY_PENDING_REDIRECT = "pending_redirect"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_NATIVE_AUTH_ACTIVE = "native_auth_active"
        private const val KEYSTORE_ALIAS = "tasker_oauth_refresh_aes_key"
        private const val ENC_PREFIX = "enc_v1:"

        private val NATIVE_SCOPE_URIS = listOf(
            "https://www.googleapis.com/auth/spreadsheets",
            "https://www.googleapis.com/auth/drive.file",
            "https://www.googleapis.com/auth/userinfo.email",
            "https://www.googleapis.com/auth/userinfo.profile"
        )

        fun sanitizeClientId(raw: String): String = raw.replace(Regex("\\s+"), "")

        fun isValidGoogleClientId(raw: String): Boolean {
            val clean = sanitizeClientId(raw)
            return clean.isNotEmpty() &&
                clean.endsWith(".apps.googleusercontent.com") &&
                clean.length > ".apps.googleusercontent.com".length + 4
        }

        fun isOAuthRedirect(scheme: String?, host: String?, path: String?): Boolean {
            if (scheme != APP_PACKAGE_SCHEME) return false
            return host == "oauth2redirect" || path?.startsWith("/oauth2redirect") == true
        }

        fun isOAuthRedirectUri(uri: Uri?): Boolean {
            if (uri == null) return false
            return isOAuthRedirect(uri.scheme, uri.host, uri.path)
        }

        @Suppress("DEPRECATION")
        fun getAppSigningSha1(context: Context): String = runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo?.hasMultipleSigners() == true) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo?.signingCertificateHistory
                }
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return@runCatching "Unavailable"

            val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
            digest.joinToString(":") { b -> "%02X".format(b) }
        }.getOrDefault("Unavailable")
    }

    private val refreshMutex = Mutex()

    @Volatile
    var accessToken: String? = null
        private set

    @Volatile
    var refreshToken: String? = loadStoredRefreshToken()
        private set

    @Volatile
    var tokenExpiresAtMs: Long = 0L
        private set

    @Volatile
    private var activeLoopbackServer: ServerSocket? = null

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    private fun encryptSecret(plain: String): String = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ct.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ct, 0, combined, iv.size, ct.size)
        ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrDefault(plain)

    private fun decryptSecret(stored: String?): String? {
        if (stored.isNullOrBlank()) return null
        if (!stored.startsWith(ENC_PREFIX)) return stored
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (raw.size <= 12) return null
            val iv = raw.copyOfRange(0, 12)
            val ct = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun loadStoredRefreshToken(): String? {
        val raw = prefs.getString(KEY_REFRESH_TOKEN, null) ?: return null
        val decoded = decryptSecret(raw)
        if (decoded != null && !raw.startsWith(ENC_PREFIX)) {
            // Migrate legacy plaintext token to encrypted storage
            prefs.edit().putString(KEY_REFRESH_TOKEN, encryptSecret(decoded)).apply()
        }
        return decoded
    }

    private fun persistRefreshToken(token: String) {
        refreshToken = token
        prefs.edit().putString(KEY_REFRESH_TOKEN, encryptSecret(token)).apply()
    }

    fun hasValidToken(): Boolean {
        val tok = accessToken ?: return false
        return tok.isNotBlank() && System.currentTimeMillis() < (tokenExpiresAtMs - 60_000L)
    }

    fun hasSavedRefreshToken(): Boolean = !refreshToken.isNullOrBlank()

    fun isUsingNativeAuthSession(): Boolean = prefs.getBoolean(KEY_NATIVE_AUTH_ACTIVE, false)

    fun hasAnyRestorableSession(): Boolean = isUsingNativeAuthSession() || hasSavedRefreshToken()

    fun setManualAccessToken(token: String, expiresInSeconds: Long = 3500L) {
        accessToken = token.trim()
        tokenExpiresAtMs = System.currentTimeMillis() + (expiresInSeconds - 120L).coerceAtLeast(60L) * 1000L
    }

    // =========================================================================
    // MODE 1: NATIVE ANDROID GOOGLE PLAY SERVICES (AuthorizationClient)
    // =========================================================================

    private fun buildNativeAuthRequest(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(NATIVE_SCOPE_URIS.map { Scope(it) })
            .build()

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { err ->
            if (cont.isActive) cont.resumeWithException(err)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

    private fun friendlyPlayServicesError(err: Throwable): String {
        val apiEx = err as? ApiException
        val code = apiEx?.statusCode
        return when (code) {
            CommonStatusCodes.DEVELOPER_ERROR ->
                "Android OAuth setup mismatch (Error 10): verify your Google Cloud Android OAuth Client has Package Name $APP_PACKAGE_SCHEME and the exact SHA-1 shown in Setup, and that Drive & Sheets APIs are enabled."
            CommonStatusCodes.CANCELED, 12501 ->
                "Google sign-in cancelled"
            CommonStatusCodes.NETWORK_ERROR ->
                "Network error contacting Google Play Services — check your internet connection"
            CommonStatusCodes.SIGN_IN_REQUIRED ->
                "Google account sign-in required — tap Sign in with Google again"
            1, // ConnectionResult.SERVICE_MISSING
            2, // ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED
            3, // ConnectionResult.SERVICE_DISABLED
            9, // ConnectionResult.SERVICE_INVALID
            CommonStatusCodes.API_NOT_CONNECTED ->
                "Google Play Services is unavailable or outdated on this device — switch to Desktop Client mode in Setup."
            else ->
                "Native Google sign-in failed${if (code != null) " (code $code)" else ""}: ${err.message ?: "Unknown error"}"
        }
    }

    /**
     * Initiates native Android OAuth via Google Play Services Identity AuthorizationClient.
     * Either returns an access token immediately (already consented) or an IntentSender to launch
     * the native Google consent bottom sheet.
     */
    suspend fun startNativeGoogleSignIn(context: Context): Result<NativeAuthOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val client = Identity.getAuthorizationClient(context)
            val authResult: AuthorizationResult = client.authorize(buildNativeAuthRequest()).awaitResult()
            if (authResult.hasResolution()) {
                val pending = authResult.pendingIntent
                    ?: throw IllegalStateException("Google Play Services requested consent but returned no launcher")
                NativeAuthOutcome.NeedsResolution(pending.intentSender)
            } else {
                val tok = authResult.accessToken
                    ?: throw IllegalStateException("Google Play Services did not return an access token")
                acceptNativeAccessToken(tok)
            }
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(IllegalStateException(friendlyPlayServicesError(it), it)) }
        )
    }

    /**
     * Completes native Android OAuth after the user approves the Google Play Services consent sheet.
     */
    suspend fun handleNativeAuthorizationIntent(
        resultCode: Int,
        data: Intent?
    ): Result<OAuthSignInResult> = withContext(Dispatchers.IO) {
        if (resultCode != Activity.RESULT_OK || data == null) {
            return@withContext Result.failure(IllegalStateException("Google sign-in cancelled"))
        }
        runCatching {
            val authResult = Identity.getAuthorizationClient(appContext).getAuthorizationResultFromIntent(data)
            val tok = authResult.accessToken
                ?: throw IllegalStateException("No access token returned by Google Play Services")
            val outcome = acceptNativeAccessToken(tok)
            outcome.result
        }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(IllegalStateException(friendlyPlayServicesError(it), it)) }
        )
    }

    private fun acceptNativeAccessToken(tok: String): NativeAuthOutcome.Authorized {
        accessToken = tok
        tokenExpiresAtMs = System.currentTimeMillis() + 50L * 60_000L
        prefs.edit().putBoolean(KEY_NATIVE_AUTH_ACTIVE, true).apply()
        val email = fetchUserEmailBlocking(tok)
        return NativeAuthOutcome.Authorized(OAuthSignInResult(accessToken = tok, email = email))
    }

    /**
     * Silently refreshes the access token using Google Play Services when no UI resolution is required.
     * When [forceInvalidateCurrentToken] is true (e.g. after HTTP 401), clears the cached token first
     * so Play Services fetches a fresh token instead of returning the expired one.
     */
    suspend fun refreshNativeTokenSilently(forceInvalidateCurrentToken: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!isUsingNativeAuthSession()) return@withContext false
        runCatching {
            val staleTok = accessToken
            if (forceInvalidateCurrentToken && !staleTok.isNullOrBlank()) {
                runCatching { GoogleAuthUtil.clearToken(appContext, staleTok) }
                accessToken = null
                tokenExpiresAtMs = 0L
            }
            val authResult = Identity.getAuthorizationClient(appContext)
                .authorize(buildNativeAuthRequest())
                .awaitResult()
            if (authResult.hasResolution()) return@runCatching false
            val tok = authResult.accessToken
            if (tok.isNullOrBlank()) return@runCatching false
            accessToken = tok
            tokenExpiresAtMs = System.currentTimeMillis() + 50L * 60_000L
            true
        }.getOrDefault(false)
    }

    // =========================================================================
    // MODE 2 & 3: BROWSER PKCE FLOWS (Desktop Loopback & Custom URI Scheme)
    // =========================================================================

    private fun generatePkcePair(): Triple<String, String, String> {
        val verifierBytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val codeVerifier =
            Base64.encodeToString(verifierBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val challengeBytes =
            MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val codeChallenge =
            Base64.encodeToString(challengeBytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val state = Base64.encodeToString(
            ByteArray(16).also { SecureRandom().nextBytes(it) },
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return Triple(codeVerifier, codeChallenge, state)
    }

    private fun buildAuthUri(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String
    ): Uri = Uri.parse(AUTH_ENDPOINT).buildUpon()
        .appendQueryParameter("client_id", clientId)
        .appendQueryParameter("redirect_uri", redirectUri)
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("scope", SCOPES)
        .appendQueryParameter("code_challenge", codeChallenge)
        .appendQueryParameter("code_challenge_method", "S256")
        .appendQueryParameter("access_type", "offline")
        .appendQueryParameter("prompt", "consent")
        .appendQueryParameter("state", state)
        .build()

    private fun openBrowserUrl(context: Context, uri: Uri) {
        try {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            if (context !is Activity) {
                customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            customTabs.launchUrl(context, uri)
        } catch (_: ActivityNotFoundException) {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    /**
     * Launches browser OAuth sign-in for an Android OAuth Client ID using custom URI scheme redirect.
     * Note: Google requires "Enable custom URI scheme" in Cloud Console → Android OAuth Client → Advanced Settings.
     */
    fun launchOAuthSignIn(context: Context, clientId: String, clientSecret: String = "") {
        val cleanClientId = sanitizeClientId(clientId)
        val (codeVerifier, codeChallenge, state) = generatePkcePair()

        prefs.edit()
            .putString(KEY_PENDING_VERIFIER, codeVerifier)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_CLIENT_ID, cleanClientId)
            .putString(KEY_PENDING_CLIENT_SECRET, clientSecret.trim())
            .putString(KEY_PENDING_REDIRECT, REDIRECT_URI)
            .apply()

        val authUri = buildAuthUri(cleanClientId, REDIRECT_URI, codeChallenge, state)
        openBrowserUrl(context, authUri)
    }

    /**
     * Launches OAuth sign-in for a Desktop OAuth Client ID using a temporary loopback HTTP listener
     * on `http://127.0.0.1:<port>/oauth2redirect` (RFC 8252 loopback).
     */
    suspend fun signInWithLoopback(
        context: Context,
        clientId: String,
        clientSecret: String = ""
    ): Result<OAuthSignInResult> = withContext(Dispatchers.IO) {
        cancelPendingLoopback()
        val cleanClientId = sanitizeClientId(clientId)
        val cleanSecret = clientSecret.trim()
        val (codeVerifier, codeChallenge, state) = generatePkcePair()

        val server = runCatching {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).apply {
                soTimeout = 180_000
            }
        }.getOrElse { err ->
            return@withContext Result.failure(IllegalStateException("Could not start local OAuth listener: ${err.message}"))
        }
        activeLoopbackServer = server

        val port = server.localPort
        val redirectUri = "http://127.0.0.1:$port/oauth2redirect"
        val authUri = buildAuthUri(cleanClientId, redirectUri, codeChallenge, state)

        withContext(Dispatchers.Main) {
            runCatching { openBrowserUrl(context, authUri) }
        }.onFailure { err ->
            runCatching { server.close() }
            activeLoopbackServer = null
            return@withContext Result.failure(IllegalStateException("Could not open browser: ${err.message}"))
        }

        val callbackUri: Uri = try {
            server.accept().use { socket ->
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val requestLine = reader.readLine().orEmpty()
                val rawPath = requestLine.split(" ").getOrNull(1).orEmpty()
                val parsed = Uri.parse("http://127.0.0.1:$port$rawPath")
                val hasError = !parsed.getQueryParameter("error").isNullOrBlank()
                val html = if (hasError) {
                    "<html><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>Sign-in cancelled</h2><p>You can close this tab and return to Task Tracker.</p></body></html>"
                } else {
                    "<html><body style='font-family:sans-serif;text-align:center;padding:48px'><h2>Signed in to Task Tracker</h2><p>You can close this tab and return to the app.</p></body></html>"
                }
                val httpResp = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Length: ${html.toByteArray().size}\r\nConnection: close\r\n\r\n$html"
                socket.getOutputStream().write(httpResp.toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()
                parsed
            }
        } catch (_: SocketTimeoutException) {
            return@withContext Result.failure(IllegalStateException("Sign-in timed out — please try again"))
        } catch (err: Exception) {
            return@withContext Result.failure(IllegalStateException("Sign-in cancelled (${err.message})"))
        } finally {
            runCatching { server.close() }
            if (activeLoopbackServer == server) activeLoopbackServer = null
        }

        exchangeRedirectParameters(
            uri = callbackUri,
            expectedState = state,
            codeVerifier = codeVerifier,
            clientId = cleanClientId,
            clientSecret = cleanSecret,
            redirectUri = redirectUri
        )
    }

    fun cancelPendingLoopback() {
        runCatching { activeLoopbackServer?.close() }
        activeLoopbackServer = null
    }

    suspend fun handleRedirectUri(uri: Uri): Result<OAuthSignInResult> = withContext(Dispatchers.IO) {
        val expectedState = prefs.getString(KEY_PENDING_STATE, null)
        val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
        val clientId = prefs.getString(KEY_PENDING_CLIENT_ID, null)
        val clientSecret = prefs.getString(KEY_PENDING_CLIENT_SECRET, "").orEmpty()
        val redirectUri = prefs.getString(KEY_PENDING_REDIRECT, REDIRECT_URI) ?: REDIRECT_URI

        val result = exchangeRedirectParameters(
            uri = uri,
            expectedState = expectedState,
            codeVerifier = verifier,
            clientId = clientId,
            clientSecret = clientSecret,
            redirectUri = redirectUri
        )
        clearPendingPkce()
        result
    }

    private fun clearPendingPkce() {
        prefs.edit()
            .remove(KEY_PENDING_VERIFIER)
            .remove(KEY_PENDING_STATE)
            .remove(KEY_PENDING_CLIENT_ID)
            .remove(KEY_PENDING_CLIENT_SECRET)
            .remove(KEY_PENDING_REDIRECT)
            .apply()
    }

    private fun exchangeRedirectParameters(
        uri: Uri,
        expectedState: String?,
        codeVerifier: String?,
        clientId: String?,
        clientSecret: String,
        redirectUri: String
    ): Result<OAuthSignInResult> {
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            return Result.failure(
                IllegalStateException(
                    when (error) {
                        "access_denied" ->
                            "Access denied — add your Google account as a Test user on the OAuth consent screen"
                        else -> "Google sign-in failed: $error"
                    }
                )
            )
        }
        val state = uri.getQueryParameter("state")
        if (!expectedState.isNullOrBlank() && state != expectedState) {
            return Result.failure(IllegalStateException("OAuth state mismatch — please try signing in again"))
        }
        val code = uri.getQueryParameter("code")
            ?: return Result.failure(IllegalStateException("Missing authorization code from Google"))
        if (codeVerifier.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Missing PKCE verifier — please start sign-in from the app"))
        }
        if (clientId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Missing OAuth Client ID"))
        }

        val formBuilder = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", code)
            .add("code_verifier", codeVerifier)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", redirectUri)
        if (clientSecret.isNotBlank()) {
            formBuilder.add("client_secret", clientSecret)
        }

        val req = Request.Builder().url(TOKEN_ENDPOINT).post(formBuilder.build()).build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val errCode = obj?.get("error")?.jsonPrimitive?.content.orEmpty()
                    val errDesc = obj?.get("error_description")?.jsonPrimitive?.content
                        ?: errCode.ifBlank { "HTTP ${resp.code}" }
                    val hint = if (errDesc.contains("client_secret", ignoreCase = true)) {
                        " (Desktop/Web OAuth clients require your Client Secret in Setup, or switch to Android Native sign-in)"
                    } else ""
                    throw IllegalStateException("Token exchange failed: $errDesc$hint")
                }
                val tok = obj?.get("access_token")?.jsonPrimitive?.content
                    ?: throw IllegalStateException("No access_token in response")
                val exp = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3500L
                val ref = obj["refresh_token"]?.jsonPrimitive?.content
                accessToken = tok
                prefs.edit().putBoolean(KEY_NATIVE_AUTH_ACTIVE, false).apply()
                if (!ref.isNullOrBlank()) {
                    persistRefreshToken(ref)
                }
                tokenExpiresAtMs = System.currentTimeMillis() + (exp - 120L).coerceAtLeast(60L) * 1000L
                val email = fetchUserEmailBlocking(tok)
                OAuthSignInResult(accessToken = tok, email = email)
            }
        }
    }

    suspend fun fetchUserEmail(): String = withContext(Dispatchers.IO) {
        val tok = accessToken ?: return@withContext ""
        fetchUserEmailBlocking(tok)
    }

    private fun fetchUserEmailBlocking(tok: String): String = runCatching {
        val req = Request.Builder()
            .url(USERINFO_ENDPOINT)
            .header("Authorization", "Bearer $tok")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use ""
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            obj["email"]?.jsonPrimitive?.content.orEmpty()
        }
    }.getOrDefault("")

    suspend fun refreshAccessTokenIfPossible(
        clientId: String,
        clientSecret: String = "",
        forceInvalidateCurrentToken: Boolean = false
    ): Boolean = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!forceInvalidateCurrentToken && hasValidToken()) {
                return@withContext true
            }
            if (isUsingNativeAuthSession()) {
                return@withContext refreshNativeTokenSilently(forceInvalidateCurrentToken)
            }
            val rt = refreshToken ?: loadStoredRefreshToken() ?: return@withContext false
            val cleanId = sanitizeClientId(clientId)
            if (cleanId.isBlank()) return@withContext false
            val formBuilder = FormBody.Builder()
                .add("client_id", cleanId)
                .add("refresh_token", rt)
                .add("grant_type", "refresh_token")
            if (clientSecret.isNotBlank()) {
                formBuilder.add("client_secret", clientSecret.trim())
            }
            val req = Request.Builder().url(TOKEN_ENDPOINT).post(formBuilder.build()).build()
            runCatching {
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        if (resp.code == 400 || resp.code == 401) {
                            val body = resp.body?.string().orEmpty()
                            if (body.contains("invalid_grant", ignoreCase = true)) {
                                refreshToken = null
                                prefs.edit().remove(KEY_REFRESH_TOKEN).apply()
                            }
                        }
                        return@use false
                    }
                    val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                    val tok = obj["access_token"]?.jsonPrimitive?.content ?: return@use false
                    val exp = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3500L
                    accessToken = tok
                    tokenExpiresAtMs = System.currentTimeMillis() + (exp - 120L).coerceAtLeast(60L) * 1000L
                    true
                }
            }.getOrDefault(false)
        }
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        cancelPendingLoopback()
        val tok = accessToken ?: refreshToken
        accessToken = null
        refreshToken = null
        tokenExpiresAtMs = 0L
        clearPendingPkce()
        prefs.edit()
            .remove(KEY_REFRESH_TOKEN)
            .putBoolean(KEY_NATIVE_AUTH_ACTIVE, false)
            .apply()
        if (!tok.isNullOrBlank()) {
            runCatching {
                val form = FormBody.Builder().add("token", tok).build()
                httpClient.newCall(Request.Builder().url(REVOKE_ENDPOINT).post(form).build()).execute().close()
            }
        }
    }
}
