package com.drs.studyworld.core.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HTTPS client for the deployed DRS Study World authentication endpoints. */
class AuthHttpRepository(
    private val baseUrl: String = "https://drs-study-world-api.gyarasigujjar57.workers.dev"
) : AuthRepository {
    override suspend fun signIn(request: LoginRequest): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            parseSession(post("/v1/auth/login", JSONObject().put("email", request.email.trim()).put("password", request.password)))
        }
    }

    suspend fun register(invitationToken: String, password: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching {
            parseSession(post("/v1/auth/register", JSONObject().put("invitationToken", invitationToken.trim()).put("password", password)))
        }
    }

    override suspend fun refresh(refreshToken: String): Result<AuthSession> = withContext(Dispatchers.IO) {
        runCatching { parseSession(post("/v1/auth/refresh", JSONObject().put("refreshToken", refreshToken))) }
    }

    suspend fun currentUser(accessToken: String): Result<AuthUser> = withContext(Dispatchers.IO) {
        runCatching {
            val user = get("/v1/me", accessToken).getJSONObject("user")
            val rolesJson = user.optJSONArray("roles")
            val roles = buildList {
                if (rolesJson != null) for (i in 0 until rolesJson.length()) add(rolesJson.optString(i))
            }
            AuthUser(
                id = user.getString("id"),
                displayName = user.getString("displayName"),
                email = user.getString("email"),
                roles = roles
            )
        }
    }

    private fun get(path: String, accessToken: String): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (body.isBlank()) JSONObject() else JSONObject(body)
            if (status !in 200..299) {
                val code = json.optString("error", "REQUEST_FAILED")
                throw IllegalStateException(if (status == 401) "Session expire ho gaya. Refresh kar rahe hain." else "Profile load nahi hua ($status: $code).")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun signOut(refreshToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            post("/v1/auth/logout", JSONObject().put("refreshToken", refreshToken))
            Unit
        }
    }

    private fun post(path: String, payload: JSONObject): JSONObject {
        val connection = (URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = if (body.isBlank()) JSONObject() else JSONObject(body)
            if (status !in 200..299) {
                val code = json.optString("error", "REQUEST_FAILED")
                val message = when (code) {
                    "INVALID_CREDENTIALS" -> "Email ya password galat hai."
                    "TOO_MANY_ATTEMPTS" -> "Bahut attempts ho gaye. 15 minute baad try karein."
                    "INVALID_TOKEN" -> "Session expire ho gaya. Dobara login karein."
                    else -> "Login request fail hui ($status: $code)."
                }
                throw IllegalStateException(message)
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSession(json: JSONObject): AuthSession {
        val userJson = json.getJSONObject("user")
        val rolesJson = userJson.optJSONArray("roles")
        val roles = buildList {
            if (rolesJson != null) for (i in 0 until rolesJson.length()) add(rolesJson.optString(i))
        }
        return AuthSession(
            accessToken = json.getString("accessToken"),
            refreshToken = json.getString("refreshToken"),
            expiresAtEpochSeconds = json.getLong("expiresAt"),
            user = AuthUser(
                id = userJson.getString("id"),
                displayName = userJson.getString("displayName"),
                email = userJson.getString("email"),
                roles = roles
            )
        )
    }
}
