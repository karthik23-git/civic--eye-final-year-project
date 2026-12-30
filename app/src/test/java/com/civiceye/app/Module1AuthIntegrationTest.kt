package com.civiceye.app

import com.civiceye.app.data.api.SessionEventBus
import com.civiceye.app.data.models.ApiErrorType
import com.civiceye.app.data.models.ApiResult
import com.civiceye.app.data.models.UserRole
import com.civiceye.app.data.repository.FakeAuthRepository
import com.civiceye.app.utils.Validators
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Integration tests for Module 1 (User Registration, Login, Role-Based Access, Profile, Session 401).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Module1AuthIntegrationTest {

    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var sessionEventBus: SessionEventBus
    private lateinit var repo: FakeAuthRepository

    @Before
    fun setUp() {
        tokenStorage = InMemoryTokenStorage()
        sessionEventBus = SessionEventBus()
        repo = FakeAuthRepository(tokenStorage, sessionEventBus)
    }

    @Test
    fun validators_enforceEmailMobilePasswordResetRules() {
        assertNull(Validators.validateFullName("Ananya Sharma"))
        assertNotNull(Validators.validateFullName("A"))

        assertNull(Validators.validateEmail("citizen@civiceye.in"))
        assertNotNull(Validators.validateEmail("not-an-email"))

        assertNull(Validators.validateIndianMobile("9876543210"))
        assertNotNull(Validators.validateIndianMobile("5123456789"))
        assertNotNull(Validators.validateIndianMobile("98765"))

        assertNull(Validators.validateIdentifier("citizen@civiceye.in"))
        assertNull(Validators.validateIdentifier("9876543210"))
        assertNotNull(Validators.validateIdentifier("12345"))

        assertNull(Validators.validatePassword("Citizen@123"))
        assertNotNull(Validators.validatePassword("short1"))
        assertNotNull(Validators.validatePassword("onlyletters"))
        assertNotNull(Validators.validatePassword("12345678"))

        assertNull(Validators.validateConfirmPassword("Pass@123", "Pass@123"))
        assertNotNull(Validators.validateConfirmPassword("Pass@123", "Pass@124"))

        assertNull(Validators.validateResetCode("123456"))
        assertNotNull(Validators.validateResetCode("12ab"))

        assertNull(Validators.validateDistrict("Erode"))
        assertNotNull(Validators.validateDistrict(""))
    }

    @Test
    fun login_allFourDemoRoles_succeedWithEmailAndMobile() = runTest {
        val accounts = listOf(
            Triple("citizen@civiceye.in", "Citizen@123", UserRole.CITIZEN),
            Triple("9876543211", "Officer@123", UserRole.OFFICER),
            Triple("worker@civiceye.in", "Worker@123", UserRole.WORKER),
            Triple("9876543213", "Admin@123", UserRole.ADMIN),
        )
        accounts.forEach { (id, secret, role) ->
            val res = repo.login(id, secret)
            assertTrue("Expected login success for $role", res is ApiResult.Success)
            val data = (res as ApiResult.Success).data
            assertEquals(role, data.user.userRole)
            assertTrue(data.accessToken.isNotBlank())
            repo.logout()
        }
    }

    @Test
    fun login_wrongPassword_returnsUnauthorizedWithoutStoringToken() = runTest {
        val res = repo.login("citizen@civiceye.in", "WrongPass9")
        assertTrue(res is ApiResult.Error)
        assertEquals(ApiErrorType.UNAUTHORIZED, (res as ApiResult.Error).type)
        assertNull(tokenStorage.getToken())
    }

    @Test
    fun registerCitizen_forcesCitizenRoleAndRejectsDuplicateEmailOrMobile() = runTest {
        val ok = repo.registerCitizen(
            fullName = "Karthik Raja",
            email = "karthik@example.in",
            mobile = "9000011111",
            district = "Erode",
            password = "Password1",
        )
        assertTrue(ok is ApiResult.Success)
        assertEquals(UserRole.CITIZEN, (ok as ApiResult.Success).data.user.userRole)

        val dupEmail = repo.registerCitizen("Dup", "KARTHIK@example.in", "9000022222", "Erode", "Password1")
        assertTrue(dupEmail is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (dupEmail as ApiResult.Error).type)

        val dupMobile = repo.registerCitizen("Dup", "other@example.in", "9000011111", "Erode", "Password1")
        assertTrue(dupMobile is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (dupMobile as ApiResult.Error).type)
    }

    @Test
    fun forgotAndResetPassword_updatesPasswordAndRevokesOldTokens() = runTest {
        val login = repo.login("citizen@civiceye.in", "Citizen@123") as ApiResult.Success
        val oldToken = login.data.accessToken
        val oldUser = login.data.user

        val forgot = repo.forgotPassword("citizen@civiceye.in")
        assertTrue(forgot is ApiResult.Success)

        val badCode = repo.resetPassword("citizen@civiceye.in", "000000", "NewPass@99")
        assertTrue(badCode is ApiResult.Error)

        val reset = repo.resetPassword("citizen@civiceye.in", FakeAuthRepository.MOCK_RESET_CODE, "NewPass@99")
        assertTrue(reset is ApiResult.Success)

        // Old token must be rejected even though it matches the mock_jwt_u-citizen-1_* prefix.
        tokenStorage.saveSession(oldToken, oldUser)
        val validateOld = repo.validateSession()
        assertTrue("Expected old token invalidated after reset", validateOld is ApiResult.Error)
        assertNull(tokenStorage.getToken())

        val oldPw = repo.login("citizen@civiceye.in", "Citizen@123")
        assertTrue(oldPw is ApiResult.Error)

        val newPw = repo.login("citizen@civiceye.in", "NewPass@99")
        assertTrue(newPw is ApiResult.Success)
    }

    @Test
    fun updateProfile_updatesFieldsAndRejectsDuplicateMobile() = runTest {
        repo.login("citizen@civiceye.in", "Citizen@123")

        val dup = repo.updateProfile("Ananya", "9876543211", "MG Road", "Erode")
        assertTrue(dup is ApiResult.Error)
        assertEquals(ApiErrorType.CONFLICT, (dup as ApiResult.Error).type)

        val ok = repo.updateProfile("Ananya S", "9876543210", "Brough Road", "Erode")
        assertTrue(ok is ApiResult.Success)
        val user = (ok as ApiResult.Success).data
        assertEquals("Ananya S", user.fullName)
        assertEquals("Brough Road", user.address)
        assertEquals("Erode", user.district)
    }

    @Test
    fun changePassword_validatesCurrentPasswordAndAppliesNewPassword() = runTest {
        repo.login("citizen@civiceye.in", "Citizen@123")

        val bad = repo.changePassword("Wrong@123", "Updated@123")
        assertTrue(bad is ApiResult.Error)

        val ok = repo.changePassword("Citizen@123", "Updated@123")
        assertTrue(ok is ApiResult.Success)

        repo.logout()
        assertTrue(repo.login("citizen@civiceye.in", "Citizen@123") is ApiResult.Error)
        assertTrue(repo.login("citizen@civiceye.in", "Updated@123") is ApiResult.Success)
    }

    @Test
    fun logoutAndExpiredSession_revokeTokenAndEmitSessionEvent() = runTest {
        val login = repo.login("citizen@civiceye.in", "Citizen@123") as ApiResult.Success
        val token = login.data.accessToken
        val user = login.data.user

        repo.logout()
        assertNull(tokenStorage.getToken())
        // Re-injecting logged-out token must fail validation.
        tokenStorage.saveSession(token, user)
        assertTrue(repo.validateSession() is ApiResult.Error)

        repo.login("citizen@civiceye.in", "Citizen@123")
        val expiredEvent = async(start = CoroutineStart.UNDISPATCHED) { sessionEventBus.sessionExpired.first() }
        repo.simulateExpiredSession()
        val msg = expiredEvent.await()
        assertTrue(msg.contains("401"))
        assertNull(tokenStorage.getToken())
    }
}
