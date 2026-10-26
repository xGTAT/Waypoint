package com.waypoint.app.ui.screens.settings

import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class SavedDataDeleterTest {
    private fun http(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody(null)))

    @Test fun unavailableDoesNotCall() = runBlocking {
        var calls = 0
        val r = SavedDataDeleter({ calls++ }, {}, available = false).delete("DELETE SAVED DATA")
        assertEquals(SavedDataDeleteResult.Unavailable, r); assertEquals(0, calls)
    }
    @Test fun wrongPhraseDoesNotCall() = runBlocking {
        var calls = 0
        val r = SavedDataDeleter({ calls++ }, {}, available = true).delete("delete")
        assertEquals(SavedDataDeleteResult.WrongPhrase, r); assertEquals(0, calls)
    }
    @Test fun successSendsPhraseAndInvalidates() = runBlocking {
        var sent: String? = null; var after = 0
        val r = SavedDataDeleter({ sent = it }, { after++ }, available = true).delete(" DELETE SAVED DATA ")
        assertEquals(SavedDataDeleteResult.Success, r); assertEquals("DELETE SAVED DATA", sent); assertEquals(1, after)
    }
    @Test fun httpErrorsMapAndInvalidate() = runBlocking {
        val expected = mapOf(400 to SavedDataDeleteResult.WrongPhrase, 401 to SavedDataDeleteResult.SignInAgain,
            403 to SavedDataDeleteResult.SignInAgain, 404 to SavedDataDeleteResult.Unavailable,
            405 to SavedDataDeleteResult.Unavailable, 500 to SavedDataDeleteResult.Failed)
        for ((code, want) in expected) {
            var after = 0
            val r = SavedDataDeleter({ throw http(code) }, { after++ }, available = true).delete("DELETE SAVED DATA")
            assertEquals("code $code", want, r); assertEquals(1, after)
        }
    }
    @Test fun networkFailureIsDistinctAndNoInvalidate() = runBlocking {
        var after = 0
        val r = SavedDataDeleter({ throw java.io.IOException("x") }, { after++ }, available = true).delete("DELETE SAVED DATA")
        assertEquals(SavedDataDeleteResult.NoConnection, r); assertEquals(0, after)
        assertTrue(SavedDataDeleteResult.NoConnection.message()!!.startsWith("No connection"))
    }
}
