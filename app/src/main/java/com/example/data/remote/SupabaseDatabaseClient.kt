package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

/**
 * Small authenticated PostgREST client for Finora's offline-first sync layer.
 * Every request is bound to the currently authenticated Supabase user.
 */
class SupabaseDatabaseClient(
    private val auth: SupabaseAuthClient
) {
    companion object {
        private const val SUPABASE_URL = "https://mmwnjpvwnbanmbuvznvs.supabase.co"
        private const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_Q-SGwnbNU4es5r98zVaVJA_xEmSo6wI"
    }

    private fun requireCurrentUser(expectedUserId: String) {
        val current = auth.currentUser()?.id
            ?: throw IllegalStateException("লগইন সেশন পাওয়া যায়নি। আবার লগইন করুন।")
        check(current == expectedUserId) { "Authenticated user mismatch; refusing cross-account database access." }
    }

    suspend fun select(
        table: String,
        userId: String,
        query: Map<String, String> = emptyMap()
    ): Result<JSONArray> = withContext(Dispatchers.IO) {
        runCatching {
            requireCurrentUser(userId)
            val params = linkedMapOf("select" to "*", "user_id" to "eq.$userId")
            query.forEach { (key, value) ->
                require(key != "user_id" && key != "select") { "Reserved PostgREST filter: $key" }
                params[key] = value
            }
            val suffix = params.entries.joinToString("&") { (key, value) ->
                "${encode(key)}=${encode(value)}"
            }
            JSONArray(request("GET", "/rest/v1/${safeTable(table)}?$suffix", null))
        }
    }

    /** Fetch every row in bounded PostgREST pages; default server page caps must not truncate sync. */
    suspend fun selectAll(
        table: String,
        userId: String,
        pageSize: Int = 500
    ): Result<JSONArray> = withContext(Dispatchers.IO) {
        runCatching {
            require(pageSize in 1..1000)
            val all = JSONArray()
            var offset = 0
            while (true) {
                val page = select(
                    table,
                    userId,
                    mapOf("limit" to pageSize.toString(), "offset" to offset.toString(), "order" to "id.asc")
                ).getOrThrow()
                for (index in 0 until page.length()) all.put(page.getJSONObject(index))
                if (page.length() < pageSize) break
                offset += pageSize
            }
            all
        }
    }

    suspend fun upsert(
        table: String,
        userId: String,
        rows: JSONArray
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireCurrentUser(userId)
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                check(row.optString("user_id") == userId) {
                    "Refusing to upload a row owned by another user."
                }
            }
            if (rows.length() > 0) {
                request(
                    "POST",
                    "/rest/v1/${safeTable(table)}?on_conflict=user_id,id",
                    rows,
                    prefer = "resolution=merge-duplicates,return=minimal"
                )
                Unit
            }
        }
    }

    /** Update only supplied profile columns; omitted identity fields remain unchanged. */
    suspend fun patchProfile(userId: String, changes: JSONObject): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireCurrentUser(userId)
                request(
                    "PATCH",
                    "/rest/v1/profiles?user_id=eq.${encode(userId)}",
                    changes,
                    prefer = "return=minimal"
                )
                Unit
            }
        }

    suspend fun upsertProfile(userId: String, profile: JSONObject): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireCurrentUser(userId)
                check(profile.optString("user_id") == userId) {
                    "Refusing to write a profile for another user."
                }
                request(
                    "POST",
                    "/rest/v1/profiles?on_conflict=user_id",
                    JSONArray().put(profile),
                    prefer = "resolution=merge-duplicates,return=minimal"
                )
                Unit
            }
        }

    suspend fun deleteUserRows(table: String, userId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireCurrentUser(userId)
                request(
                    "DELETE",
                    "/rest/v1/${safeTable(table)}?user_id=eq.${encode(userId)}"
                )
                Unit
            }
        }

    private suspend fun request(
        method: String,
        path: String,
        body: Any? = null,
        prefer: String? = null
    ): String {
        val session = auth.refreshSession().getOrElse { throw it }
            ?: throw IllegalStateException("Supabase session expired. Please sign in again.")
        val connection = URL(SUPABASE_URL.trimEnd('/') + path)
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15000
            connection.readTimeout = 25000
            connection.setRequestProperty("apikey", SUPABASE_PUBLISHABLE_KEY)
            connection.setRequestProperty("Authorization", "Bearer ${session.accessToken}")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json")
            if (prefer != null) connection.setRequestProperty("Prefer", prefer)
            if (body != null) {
                connection.doOutput = true
                val payload = when (body) {
                    is JSONObject -> body.toString()
                    is JSONArray -> body.toString()
                    else -> error("Unsupported PostgREST request body")
                }
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching {
                    val json = JSONObject(response)
                    json.optString("message").ifBlank {
                        json.optString("hint").ifBlank { json.optString("details") }
                    }
                }.getOrDefault("")
                throw IllegalStateException(message.ifBlank { "Supabase Database error ($status)" })
            }
            return response
        } finally {
            connection.disconnect()
        }
    }

    private fun safeTable(table: String): String {
        require(table.matches(Regex("[a-z_]{1,48}"))) { "Invalid table name." }
        return table
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())
}
