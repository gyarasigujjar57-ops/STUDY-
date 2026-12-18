package com.drs.studyworld.core.auth

/** Authentication transport models. Passwords must never be persisted locally. */
data class LoginRequest(val email: String, val password: String)
data class AuthUser(val id: String, val displayName: String, val email: String, val roles: List<String>)
data class AuthSession(val accessToken: String, val refreshToken: String, val expiresAtEpochSeconds: Long, val user: AuthUser)
data class AuthError(val code: String, val message: String)
