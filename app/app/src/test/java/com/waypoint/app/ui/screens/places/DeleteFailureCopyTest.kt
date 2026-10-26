package com.waypoint.app.ui.screens.places

import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class DeleteFailureCopyTest {
    private fun http(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody(null)))
    @Test fun conflictGetsInUseCopy() = assertEquals(DELETE_IN_USE, deleteFailureFor(http(409)))
    @Test fun serverErrorKeepsGenericCopy() = assertEquals(DELETE_FAILED, deleteFailureFor(http(500)))
    @Test fun networkErrorKeepsGenericCopy() = assertEquals(DELETE_FAILED, deleteFailureFor(java.io.IOException("x")))
    @Test fun keepsEitherFailureCopy() {
        assertEquals(DELETE_IN_USE, keepDeleteFailure(DELETE_IN_USE, null))
        assertEquals(DELETE_FAILED, keepDeleteFailure(DELETE_FAILED, null))
    }
}
