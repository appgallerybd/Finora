package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import java.net.URLEncoder
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Supabase Auth REST client. The publishable key is a public client credential.
 * Database access must always be protected by Row Level Security.
 * Never place a service_role key in this Android application.
 */
class SupabaseAuthClient(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("finora_supabase_auth", Context.MODE_PRIVATE)
    private val refreshMutex = Mutex()
    private val sessionLock = Any()
    private val keyAlias = "finora_supabase_session_v1"

    data class User(val id: String, val email: String?, val displayName: String?)
    data class Session(val accessToken: String, val refreshToken: String, val user: User)

    companion object {
        private const val SUPABASE_URL = SupabaseConfig.URL
        private const val SUPABASE_PUBLISHABLE_KEY = SupabaseConfig.PUBLISHABLE_KEY
        private const val PREF_ACCESS = "access_token"
        private const val PREF_REFRESH = "refresh_token"
        private const val PREF_USER_ID = "user_id"
        private const val PREF_EMAIL = "email"
        private const val PREF_NAME = "display_name"
        private const val PREF_EXPIRES_AT = "expires_at"
    }

    private fun readSession(): JSONObject? = synchronized(sessionLock) {
        val encrypted = preferences.getString("encrypted_session", null)
        if (!encrypted.isNullOrBlank()) {
            return@synchronized runCatching { JSONObject(decrypt(encrypted)) }.getOrNull()
        }

        // One-time migration from the previous plaintext SharedPreferences format.
        val access = preferences.getString(PREF_ACCESS, null)
        val refresh = preferences.getString(PREF_REFRESH, null)
        val userId = preferences.getString(PREF_USER_ID, null)
        if (access.isNullOrBlank() || refresh.isNullOrBlank() || userId.isNullOrBlank()) {
            return@synchronized null
        }
        val legacy = JSONObject()
            .put("access_token", access)
            .put("refresh_token", refresh)
            .put("user_id", userId)
            .put("email", preferences.getString(PREF_EMAIL, "") ?: "")
            .put("display_name", preferences.getString(PREF_NAME, "") ?: "")
            .put("expires_at", preferences.getLong(PREF_EXPIRES_AT, 0L))
        runCatching {
            preferences.edit()
                .putString("encrypted_session", encrypt(legacy.toString()))
                .remove(PREF_ACCESS).remove(PREF_REFRESH).remove(PREF_USER_ID)
                .remove(PREF_EMAIL).remove(PREF_NAME).remove(PREF_EXPIRES_AT)
                .commit()
        }.getOrThrow()
        legacy
    }

    fun currentUser(): User? {
        val session = readSession() ?: return null
        val id = session.optString("user_id").takeIf { it.isNotBlank() } ?: return null
        return User(id, session.optString("email").takeIf { it.isNotBlank() }, session.optString("display_name").takeIf { it.isNotBlank() })
    }

    fun accessToken(): String? = readSession()?.optString("access_token")?.takeIf { it.isNotBlank() }

    /** Creates a PKCE-protected Google OAuth URL. The verifier stays on-device until callback. */
    suspend fun createGoogleOAuthUrl(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val verifier = Base64.encodeToString(
                ByteArray(64).also { java.security.SecureRandom().nextBytes(it) },
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            val challenge = Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)),
                Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
            )
            preferences.edit().putString("google_oauth_verifier", verifier).commit()
            val redirect = "com.aistudio.finora.mzkvqr://login-callback"
            val query = "provider=google&redirect_to=" + java.net.URLEncoder.encode(redirect, "UTF-8") +
                "&code_challenge=" + java.net.URLEncoder.encode(challenge, "UTF-8") +
                "&code_challenge_method=s256"
            "$SUPABASE_URL/auth/v1/authorize?$query"
        }
    }

    /** Exchanges the one-time PKCE authorization code and persists the Supabase session. */
    suspend fun exchangeGoogleOAuthCode(code: String): Result<Session> = withContext(Dispatchers.IO) {
        runCatching {
            require(code.isNotBlank()) { "Google থেকে authorization code পাওয়া যায়নি।" }
            val verifier = preferences.getString("google_oauth_verifier", null)
                ?: error("লগইন সেশন পাওয়া যায়নি। আবার Google দিয়ে চেষ্টা করুন।")
            val response = request(
                "POST",
                "/auth/v1/token?grant_type=pkce",
                JSONObject().put("auth_code", code).put("code_verifier", verifier)
            )
            parseSession(response).also {
                saveSession(it, response.optLong("expires_in", 3600L))
                preferences.edit().remove("google_oauth_verifier").commit()
            }
        }
    }

    suspend fun signIn(email: String, password: String): Result<Session> =
        authenticate("token?grant_type=password", email, password)

    suspend fun signUp(email: String, password: String, displayName: String): Result<Session> =
        authenticate(
            "signup",
            email,
            password,
            JSONObject().put("data", JSONObject().put("display_name", displayName.trim()))
        )

    /** Refreshes a near-expiry session and persists Supabase's rotated refresh token. */
    /** Serialize refresh-token rotation so concurrent requests cannot invalidate each other's tokens. */
    suspend fun refreshSession(force: Boolean = false): Result<Session?> = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            runCatching {
                val stored = readSession() ?: return@runCatching null
                val refresh = stored.optString("refresh_token").takeIf { it.isNotBlank() } ?: return@runCatching null
                val expiry = stored.optLong("expires_at", 0L)
                if (!force && expiry > System.currentTimeMillis() / 1000L + 90L) return@runCatching parseStoredSession(stored)
                val response = request("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh))
                val session = parseSession(response)
                saveSession(session, response.optLong("expires_in", 3600L))
                session
            }
        }
    }

    private fun parseStoredSession(json: JSONObject): Session {
        val user = User(json.optString("user_id"), json.optString("email").takeIf { it.isNotBlank() }, json.optString("display_name").takeIf { it.isNotBlank() })
        return Session(json.optString("access_token"), json.optString("refresh_token"), user)
    }

    /** Sends Supabase's password-recovery email. Configure the app redirect URL in Supabase Auth settings if using deep links. */
    suspend fun requestPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(email.isNotBlank()) { "পাসওয়ার্ড রিসেটের জন্য ইমেইল লিখুন।" }
            request("POST", "/auth/v1/recover", JSONObject().put("email", email.trim()))
            Unit
        }
    }

    private suspend fun authenticate(
        endpoint: String,
        email: String,
        password: String,
        extra: JSONObject = JSONObject()
    ): Result<Session> = withContext(Dispatchers.IO) {
        runCatching {
            require(email.isNotBlank()) { "ইমেইল লিখুন।" }
            require(password.length >= 6) { "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।" }
            val body = JSONObject(extra.toString())
                .put("email", email.trim())
                .put("password", password)
            val response = request("POST", "/auth/v1/$endpoint", body)
            if (response.optString("access_token").isBlank()) {
                throw IllegalStateException(
                    "অ্যাকাউন্ট তৈরি হয়েছে। ইমেইল ভেরিফিকেশন সম্পন্ন করে আবার লগইন করুন।"
                )
            }
            parseSession(response).also {
                saveSession(it, response.optLong("expires_in", 3600L))
            }
        }
    }

    private fun parseSession(response: JSONObject): Session {
        val access = response.optString("access_token")
        val refresh = response.optString("refresh_token")
        val userJson = response.optJSONObject("user") ?: response
        check(access.isNotBlank() && refresh.isNotBlank()) { "Supabase session token পাওয়া যায়নি।" }
        val metadata = userJson.optJSONObject("user_metadata")
        val user = User(
            id = userJson.optString("id"),
            email = userJson.optString("email").takeIf { it.isNotBlank() },
            displayName = metadata?.let { m -> m.optString("display_name").ifBlank { m.optString("full_name") }.ifBlank { m.optString("name") } }?.takeIf { it.isNotBlank() }
        )
        check(user.id.isNotBlank()) { "Supabase থেকে User ID পাওয়া যায়নি।" }
        return Session(access, refresh, user)
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = accessToken()
            try {
                if (!token.isNullOrBlank()) request("POST", "/auth/v1/logout", null, token)
            } finally {
                clearSession()
            }
        }
    }

    fun clearSession() {
        synchronized(sessionLock) { preferences.edit().remove("encrypted_session").commit() }
    }

    private fun saveSession(session: Session, expiresInSeconds: Long) {
        val expiresAt = System.currentTimeMillis() / 1000L + expiresInSeconds.coerceAtLeast(60L)
        val json = JSONObject().put("access_token", session.accessToken).put("refresh_token", session.refreshToken)
            .put("user_id", session.user.id).put("email", session.user.email ?: "")
            .put("display_name", session.user.displayName ?: "").put("expires_at", expiresAt)
        val encrypted = encrypt(json.toString())
        synchronized(sessionLock) { preferences.edit().putString("encrypted_session", encrypted).commit() }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(keyAlias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val combined = cipher.iv + cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val combined = Base64.decode(value, Base64.NO_WRAP)
        require(combined.size > 12) { "Invalid encrypted session" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, combined.copyOfRange(0, 12)))
        return String(cipher.doFinal(combined.copyOfRange(12, combined.size)), Charsets.UTF_8)
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        bearer: String? = null
    ): JSONObject {
        val connection = URL(SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching {
                    val json = JSONObject(responseText)
                    json.optString("msg").ifBlank {
                        json.optString("message").ifBlank {
                            json.optString("error_description").ifBlank { json.optString("error") }
                        }
                    }
                }.getOrDefault("")
                throw IllegalStateException(message.ifBlank { "Supabase Auth error ($code)" })
            }
            return if (responseText.isBlank()) JSONObject() else JSONObject(responseText)
        } finally {
            connection.disconnect()
        }
    }
}
