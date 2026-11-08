package com.waypoint.app.ui.screens.settings

import java.io.IOException
import retrofit2.HttpException

sealed interface SavedDataDeleteResult {
    object Success : SavedDataDeleteResult
    object Unavailable : SavedDataDeleteResult
    object WrongPhrase : SavedDataDeleteResult
    object SignInAgain : SavedDataDeleteResult
    object NoConnection : SavedDataDeleteResult
    object Failed : SavedDataDeleteResult
}

fun SavedDataDeleteResult.message(): String? = when (this) {
    SavedDataDeleteResult.Success -> "Saved places and category settings were deleted."
    SavedDataDeleteResult.Unavailable -> "Deleting saved data is not available yet."
    SavedDataDeleteResult.WrongPhrase -> "The confirmation text did not match. Nothing was deleted."
    SavedDataDeleteResult.SignInAgain -> "Your session expired. Sign in again and retry."
    SavedDataDeleteResult.NoConnection -> "No connection. Check your internet and try again."
    SavedDataDeleteResult.Failed -> "Could not delete your saved data. Some of it may remain. Try again."
}

/**
 * Calls the atomic server route. [call] receives the confirm phrase; [afterAttempt] runs after any
 * request that reached the server (success or failure) so cached reads are dropped.
 */
class SavedDataDeleter(
    private val call: suspend (String) -> Unit,
    private val afterAttempt: suspend () -> Unit,
    private val available: Boolean = SavedDataDeleteCapability.AVAILABLE,
) {
    suspend fun delete(typed: String): SavedDataDeleteResult {
        if (!available) return SavedDataDeleteResult.Unavailable
        if (!SavedDataDeleteCapability.canConfirm(typed)) return SavedDataDeleteResult.WrongPhrase
        return try {
            call(SavedDataDeleteCapability.CONFIRM_PHRASE)
            afterAttempt()
            SavedDataDeleteResult.Success
        } catch (e: HttpException) {
            afterAttempt()
            when (e.code()) {
                400 -> SavedDataDeleteResult.WrongPhrase
                401, 403 -> SavedDataDeleteResult.SignInAgain
                404, 405 -> SavedDataDeleteResult.Unavailable
                else -> SavedDataDeleteResult.Failed
            }
        } catch (e: IOException) {
            SavedDataDeleteResult.NoConnection
        }
    }
}
