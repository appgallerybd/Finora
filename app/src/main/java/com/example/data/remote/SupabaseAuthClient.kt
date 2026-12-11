package com.example.data.remote

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Supabase Auth REST client. The publishable key is intentionally a public
 * client credential; row-level security must protect every database table.
 * Never put a service_role key in the Android application.
 */
class SupabaseAuthClient(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("finora_supabase_auth", Context.MODE_PRIVATE)

    data class User(
        val id: String,
        val email: String?,
        val displayName: String?
    )

    data class Session(
        val accessToken: String,
        val refreshToken: String,
        val user: User
    )

    companion object {
        private const val SUPABASE_URL = "https://mmwnjpvwnbanmbuvznvs.supabase.co"
        private const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_Q-SGwnbNU4es5r98zVaVJA_xEmSo6wI"
        private const val PREF_ACCESS = "access_token"
        private const val PREF_REFRESH = "refresh_token"
        private const val PREF_USER_ID = "user_id"
        private const val PREF_EMAIL = "email"
        private const val PREF_NAME = "display_name"
    }

    fun currentUser(): User? {
        val id = preferences.getString(PREF_USER_ID, null) ?: return null
        return User(
            id = id,
            email = preferences.getString(PREF_EMAIL, null),
            displayName = preferences.getString(PREF_NAME, null)
        )
    }

    fun accessToken(): String? = preferences.getString(PREF_ACCESS, null)

    suspend fun signIn(email: String, password: String): Result<Session> =
        authenticate("token?grant_type=password", email, password)

    suspend fun signUp(email: String, password: String, displayName: String): Result<Session> =
        authenticate(
            "signup",
            email,
            password,
            JSONObject().put("data", JSONObject().put("display_name", displayName.trim()))
        )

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
            val access = response.optString("access_token")
            val refresh = response.optString("refresh_token")
            val userJson = response.optJSONObject("user") ?: response
            if (access.isBlank()) {
                throw IllegalStateException(
                    "অ্যাকাউন্ট তৈরি হয়েছে। ইমেইল ভেরিফিকেশন সম্পন্ন করে আবার লগইন করুন।"
                )
            }
            val user = User(
                id = userJson.optString("id"),
                email = userJson.optString("email").takeIf { it.isNotBlank() },
                displayName = userJson.optJSONObject("user_metadata")
                    ?.optString("display_name")?.takeIf { it.isNotBlank() }
            )
            check(user.id.isNotBlank()) { "Supabase থেকে User ID পাওয়া যায়নি।" }
            val session = Session(access, refresh, user)
            saveSession(session)
            session
        }
    }

    suspend fun signOut(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            accessToken()?.let { request("POST", "/auth/v1/logout", null, it) }
            clearSession()
        }
    }

    fun clearSession() {
        preferences.edit().clear().apply()
    }

    private fun saveSession(session: Session) {
        preferences.edit()
            .putString(PREF_ACCESS, session.accessToken)
            .putString(PREF_REFRESH, session.refreshToken)
            .putString(PREF_USER_ID, session.user.id)
            .putString(PREF_EMAIL, session.user.email)
            .putString(PREF_NAME, session.user.displayName)
            .apply()
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        bearer: String? = null
    ): JSONObject {
        val connection = (URL(SUPABASE_URL.trimEnd('/') + path).openConnection() as HttpURLConnection)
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
            val text = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching {
                    val json = JSONObject(text)
                    json.optString("msg").ifBlank {
                        json.optString("message").ifBlank {
                            json.optString("error_description").ifBlank { json.optString("error") }
                        }
                    }
                }.getOrDefault("")
                throw IllegalStateException(message.ifBlank { "Supabase Auth error ($code)" })
            }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }
}
