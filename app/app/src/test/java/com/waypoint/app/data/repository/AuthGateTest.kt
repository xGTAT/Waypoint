package com.waypoint.app.data.repository

import io.github.jan.supabase.auth.status.RefreshFailureCause
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthGateTest {
    @Test fun initializingKeepsTheGateClosed() {
        assertNull(AuthRepository.gate(SessionStatus.Initializing))
    }

    @Test fun signedOutAndRevokedGoToSignIn() {
        assertEquals(false, AuthRepository.gate(SessionStatus.NotAuthenticated(false)))
        assertEquals(false, AuthRepository.gate(SessionStatus.NotAuthenticated(true)))
    }

    @Test fun validSessionIsLoggedIn() {
        val s = UserSession(accessToken = "a", refreshToken = "r", expiresIn = 3600, tokenType = "bearer")
        assertEquals(true, AuthRepository.gate(SessionStatus.Authenticated(s)))
    }

    @Test fun offlineRefreshFailureOpensTheAppInsteadOfStayingBlank() {
        assertEquals(true, AuthRepository.gate(SessionStatus.RefreshFailure(RefreshFailureCause.NetworkError(java.io.IOException("offline")))))
    }

    @Test fun debugSkipOnlyOpensASignedOutGateWhenDebugAndFlagAreBothOn() {
        assertEquals(true, AuthRepository.debugSkipLogin(false, debug = true, flag = true))
        assertEquals(false, AuthRepository.debugSkipLogin(false, debug = false, flag = true))
        assertEquals(false, AuthRepository.debugSkipLogin(false, debug = true, flag = false))
        assertNull(AuthRepository.debugSkipLogin(null, debug = true, flag = true))
        assertEquals(true, AuthRepository.debugSkipLogin(true, debug = false, flag = false))
    }
}
