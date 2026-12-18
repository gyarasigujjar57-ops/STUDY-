package com.drs.studyworld.core.auth

/** Backend boundary. Implement with an HTTPS client after the server is deployed. */
interface AuthRepository {
    suspend fun signIn(request: LoginRequest): Result<AuthSession>
    suspend fun refresh(refreshToken: String): Result<AuthSession>
    suspend fun signOut(refreshToken: String): Result<Unit>
}
