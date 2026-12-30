package com.civiceye.app

import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.User

/** Clean in-memory implementation of [SecureTokenStorage] for fast Robolectric integration tests. */
class InMemoryTokenStorage : SecureTokenStorage {
    var token: String? = null
    var user: User? = null

    override fun getCachedToken(): String? = token

    override suspend fun getToken(): String? = token

    override suspend fun getUser(): User? = user

    override suspend fun saveSession(token: String, user: User) {
        this.token = token
        this.user = user
    }

    override suspend fun saveUser(user: User) {
        this.user = user
    }

    override suspend fun clear() {
        this.token = null
        this.user = null
    }
}
