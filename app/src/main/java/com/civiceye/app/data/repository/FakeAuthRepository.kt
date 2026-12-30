package com.civiceye.app.data.repository

import com.civiceye.app.data.api.SessionEventBus
import com.civiceye.app.data.local.SecureTokenStorage
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.AuthResponse
import com.civiceye.app.data.models.User
import com.civiceye.app.data.models.UserRole
import kotlinx.coroutines.delay
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * In-memory mock implementation used when `BuildConfig.USE_MOCK_API == true`.
 *
 * Security note: Even in mock mode, passwords are stored only as salted SHA-256 hashes
 * in memory (never plaintext), and only the token + basic user info are saved to
 * [SecureTokenStorage].
 *
 * Demo accounts (also listed in README.md):
 * - Citizen : citizen@civiceye.in | 9876543210 | Citizen@123
 * - Officer : officer@civiceye.in | 9876543211 | Officer@123
 * - Worker  : worker@civiceye.in  | 9876543212 | Worker@123
 * - Admin   : admin@civiceye.in   | 9876543213 | Admin@123
 * Mock reset code for Forgot/Reset Password: 123456
 */
@Singleton
class FakeAuthRepository @Inject constructor(
    private val tokenStorage: SecureTokenStorage,
    private val sessionEventBus: SessionEventBus,
) : AuthRepository {

    private data class MockRecord(
        var user: User,
        var passwordHash: String,
        var salt: String,
    )

    private val random = SecureRandom()
    private val usersById = linkedMapOf<String, MockRecord>()
    private val activeTokens = linkedMapOf<String, String>() // token -> userId
    private val revokedTokens = mutableSetOf<String>()
    private val pendingResetCodes = mutableMapOf<String, String>() // userId -> code

    init {
        seedDemoUser(
            id = "u-citizen-1",
            fullName = "Ananya Sharma",
            email = "citizen@civiceye.in",
            mobile = "9876543210",
            district = "Bengaluru Urban",
            address = "14 MG Road, Indiranagar",
            role = UserRole.CITIZEN,
            demoSecret = "Citizen@123",
        )
        seedDemoUser(
            id = "u-officer-1",
            fullName = "Rohan Kulkarni",
            email = "officer@civiceye.in",
            mobile = "9876543211",
            district = "Bengaluru Urban",
            address = "BBMP Zonal Office, East Zone",
            role = UserRole.OFFICER,
            demoSecret = "Officer@123",
        )
        seedDemoUser(
            id = "u-worker-1",
            fullName = "Vikram Nair",
            email = "worker@civiceye.in",
            mobile = "9876543212",
            district = "Bengaluru Urban",
            address = "Ward 44 Maintenance Depot",
            role = UserRole.WORKER,
            demoSecret = "Worker@123",
        )
        seedDemoUser(
            id = "u-admin-1",
            fullName = "Meera Iyer",
            email = "admin@civiceye.in",
            mobile = "9876543213",
            district = "Bengaluru Urban",
            address = "Civic Eye Command Center",
            role = UserRole.ADMIN,
            demoSecret = "Admin@123",
        )
    }

    private fun seedDemoUser(
        id: String,
        fullName: String,
        email: String,
        mobile: String,
        district: String,
        address: String,
        role: UserRole,
        demoSecret: String,
    ) {
        val salt = generateSalt()
        usersById[id] = MockRecord(
            user = User(
                id = id,
                fullName = fullName,
                email = email,
                mobile = mobile,
                district = district,
                address = address,
                role = role.apiValue,
            ),
            passwordHash = hashPassword(demoSecret, salt),
            salt = salt,
        )
    }

    override suspend fun getSavedToken(): String? = tokenStorage.getToken()

    override suspend fun getCachedUser(): User? = tokenStorage.getUser()

    override suspend fun validateSession(): ApiResult<User> {
        delay(550)
        val token = tokenStorage.getToken()
        if (token.isNullOrBlank() || token in revokedTokens) {
            tokenStorage.clear()
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        }
        // Restores mock session across app restarts if the token matches the mock format.
        val mappedId = activeTokens[token] ?: token.removePrefix("mock_jwt_").substringBefore("_").takeIf {
            usersById.containsKey(it)
        }
        val record = mappedId?.let { usersById[it] }
        if (record == null) {
            // Check if a freshly registered user was cached before app process restart.
            val cachedUser = tokenStorage.getUser()
            if (cachedUser != null && token.startsWith("mock_jwt_")) {
                activeTokens[token] = cachedUser.id
                return ApiResult.Success(cachedUser)
            }
            tokenStorage.clear()
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        }
        activeTokens[token] = record.user.id
        tokenStorage.saveUser(record.user)
        return ApiResult.Success(record.user)
    }

    override suspend fun registerCitizen(
        fullName: String,
        email: String,
        mobile: String,
        district: String,
        password: String,
    ): ApiResult<AuthResponse> {
        delay(700)
        val cleanEmail = email.trim().lowercase()
        val cleanMobile = mobile.trim()

        val duplicateEmail = usersById.values.any { it.user.email.equals(cleanEmail, ignoreCase = true) }
        if (duplicateEmail) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "An account with this email already exists.")
        }
        val duplicateMobile = usersById.values.any { it.user.mobile == cleanMobile }
        if (duplicateMobile) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "An account with this mobile number already exists.")
        }

        val id = "u-${UUID.randomUUID().toString().take(8)}"
        val salt = generateSalt()
        // Self-registration is always restricted to citizen role.
        val newUser = User(
            id = id,
            fullName = fullName.trim(),
            email = cleanEmail,
            mobile = cleanMobile,
            district = district.trim(),
            address = "",
            role = UserRole.CITIZEN.apiValue,
        )
        usersById[id] = MockRecord(
            user = newUser,
            passwordHash = hashPassword(password, salt),
            salt = salt,
        )
        val token = issueToken(id)
        tokenStorage.saveSession(token, newUser)
        return ApiResult.Success(AuthResponse(accessToken = token, user = newUser))
    }

    override suspend fun login(identifier: String, password: String): ApiResult<AuthResponse> {
        delay(650)
        val record = findByIdentifier(identifier)
            ?: return ApiResult.Error(
                ApiErrorType.UNAUTHORIZED,
                "Incorrect email/mobile or password.",
            )

        val candidateHash = hashPassword(password, record.salt)
        if (!MessageDigest.isEqual(candidateHash.toByteArray(), record.passwordHash.toByteArray())) {
            return ApiResult.Error(
                ApiErrorType.UNAUTHORIZED,
                "Incorrect email/mobile or password.",
            )
        }

        val token = issueToken(record.user.id)
        tokenStorage.saveSession(token, record.user)
        return ApiResult.Success(AuthResponse(accessToken = token, user = record.user))
    }

    override suspend fun forgotPassword(identifier: String): ApiResult<String> {
        delay(600)
        val record = findByIdentifier(identifier)
            ?: return ApiResult.Error(
                ApiErrorType.NOT_FOUND,
                "No account found for that email or mobile number.",
            )
        pendingResetCodes[record.user.id] = MOCK_RESET_CODE
        return ApiResult.Success("Reset code sent. Use code $MOCK_RESET_CODE in mock mode.")
    }

    override suspend fun resetPassword(
        identifier: String,
        resetCode: String,
        newPassword: String,
    ): ApiResult<String> {
        delay(650)
        val record = findByIdentifier(identifier)
            ?: return ApiResult.Error(
                ApiErrorType.NOT_FOUND,
                "No account found for that email or mobile number.",
            )
        val expected = pendingResetCodes[record.user.id] ?: MOCK_RESET_CODE
        if (resetCode.trim() != expected) {
            return ApiResult.Error(
                ApiErrorType.VALIDATION,
                "Invalid reset code. Please check and try again.",
            )
        }
        val newSalt = generateSalt()
        record.salt = newSalt
        record.passwordHash = hashPassword(newPassword, newSalt)
        pendingResetCodes.remove(record.user.id)
        val staleTokens = activeTokens.filterValues { it == record.user.id }.keys.toList()
        staleTokens.forEach { stale ->
            activeTokens.remove(stale)
            revokedTokens += stale
        }
        return ApiResult.Success("Password reset successfully. You can now sign in.")
    }

    override suspend fun getProfile(): ApiResult<User> {
        delay(400)
        val record = requireCurrentRecord()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")
        tokenStorage.saveUser(record.user)
        return ApiResult.Success(record.user)
    }

    override suspend fun updateProfile(
        fullName: String,
        mobile: String,
        address: String,
        district: String,
    ): ApiResult<User> {
        delay(600)
        val record = requireCurrentRecord()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        val cleanMobile = mobile.trim()
        val mobileTaken = usersById.values.any {
            it.user.id != record.user.id && it.user.mobile == cleanMobile
        }
        if (mobileTaken) {
            return ApiResult.Error(ApiErrorType.CONFLICT, "That mobile number is already linked to another account.")
        }

        val updated = record.user.copy(
            fullName = fullName.trim(),
            mobile = cleanMobile,
            address = address.trim(),
            district = district.trim(),
        )
        record.user = updated
        tokenStorage.saveUser(updated)
        return ApiResult.Success(updated)
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String,
    ): ApiResult<String> {
        delay(650)
        val record = requireCurrentRecord()
            ?: return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Your session has expired. Please sign in again.")

        val currentHash = hashPassword(currentPassword, record.salt)
        if (!MessageDigest.isEqual(currentHash.toByteArray(), record.passwordHash.toByteArray())) {
            return ApiResult.Error(ApiErrorType.UNAUTHORIZED, "Current password is incorrect.")
        }
        val newSalt = generateSalt()
        record.salt = newSalt
        record.passwordHash = hashPassword(newPassword, newSalt)
        return ApiResult.Success("Password updated successfully.")
    }

    override suspend fun logout() {
        val token = tokenStorage.getToken()
        if (token != null) {
            activeTokens.remove(token)
            revokedTokens += token
        }
        tokenStorage.clear()
    }

    override suspend fun simulateExpiredSession() {
        val token = tokenStorage.getToken()
        if (token != null) {
            activeTokens.remove(token)
            revokedTokens += token
        }
        tokenStorage.clear()
        sessionEventBus.notifySessionExpired("Simulated 401: Your session has expired. Please sign in again.")
    }

    private suspend fun requireCurrentRecord(): MockRecord? {
        val token = tokenStorage.getToken() ?: return null
        if (token in revokedTokens) {
            tokenStorage.clear()
            sessionEventBus.notifySessionExpired()
            return null
        }
        val userId = activeTokens[token]
            ?: token.removePrefix("mock_jwt_").substringBefore("_").takeIf { usersById.containsKey(it) }
            ?: run {
                tokenStorage.clear()
                sessionEventBus.notifySessionExpired()
                return null
            }
        val record = usersById[userId] ?: run {
            tokenStorage.clear()
            sessionEventBus.notifySessionExpired()
            return null
        }
        return record
    }

    private fun findByIdentifier(rawIdentifier: String): MockRecord? {
        val cleaned = rawIdentifier.trim()
        return usersById.values.firstOrNull {
            it.user.email.equals(cleaned, ignoreCase = true) || it.user.mobile == cleaned
        }
    }

    private fun issueToken(userId: String): String {
        val token = "mock_jwt_${userId}_${UUID.randomUUID().toString().take(8)}"
        activeTokens[token] = userId
        return token
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hashPassword(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$password".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MOCK_RESET_CODE = "123456"
    }
}
