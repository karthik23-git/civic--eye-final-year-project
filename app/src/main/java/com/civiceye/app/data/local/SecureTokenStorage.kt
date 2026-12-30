package com.civiceye.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.civiceye.app.data.models.User
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.secureDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "civic_eye_secure_prefs",
)

/**
 * Contract for storing the active auth token and basic user profile locally.
 * Passwords are NEVER accepted or stored here.
 */
interface SecureTokenStorage {
    fun getCachedToken(): String?
    suspend fun getToken(): String?
    suspend fun getUser(): User?
    suspend fun saveSession(token: String, user: User)
    suspend fun saveUser(user: User)
    suspend fun clear()
}

/**
 * DataStore implementation where both the JWT token and cached basic user JSON
 * are encrypted with Android Keystore AES-256-GCM before touching disk.
 *
 * A volatile in-memory copy of the token is kept so OkHttp's interceptor can
 * read it safely without blocking threads.
 */
@Singleton
class EncryptedDataStoreTokenStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    private val crypto: KeystoreCrypto,
    moshi: Moshi,
) : SecureTokenStorage {

    private val userAdapter = moshi.adapter(User::class.java)

    @Volatile
    private var cachedToken: String? = null

    override fun getCachedToken(): String? = cachedToken

    override suspend fun getToken(): String? {
        val prefs = context.secureDataStore.data.first()
        val encrypted = prefs[KEY_ACCESS_TOKEN] ?: return null.also { cachedToken = null }
        val decrypted = crypto.decrypt(encrypted)
        cachedToken = decrypted
        return decrypted
    }

    override suspend fun getUser(): User? {
        val prefs = context.secureDataStore.data.first()
        val encrypted = prefs[KEY_USER_PROFILE] ?: return null
        val json = crypto.decrypt(encrypted) ?: return null
        return try {
            userAdapter.fromJson(json)
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun saveSession(token: String, user: User) {
        cachedToken = token
        val encryptedToken = crypto.encrypt(token)
        val encryptedUser = crypto.encrypt(userAdapter.toJson(user))
        context.secureDataStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = encryptedToken
            prefs[KEY_USER_PROFILE] = encryptedUser
        }
    }

    override suspend fun saveUser(user: User) {
        val encryptedUser = crypto.encrypt(userAdapter.toJson(user))
        context.secureDataStore.edit { prefs ->
            prefs[KEY_USER_PROFILE] = encryptedUser
        }
    }

    override suspend fun clear() {
        cachedToken = null
        context.secureDataStore.edit { prefs ->
            prefs.remove(KEY_ACCESS_TOKEN)
            prefs.remove(KEY_USER_PROFILE)
        }
    }

    private companion object {
        val KEY_ACCESS_TOKEN = stringPreferencesKey("enc_access_token")
        val KEY_USER_PROFILE = stringPreferencesKey("enc_user_profile")
    }
}
