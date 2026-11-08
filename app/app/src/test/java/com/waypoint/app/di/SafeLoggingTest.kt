package com.waypoint.app.di

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLoggingTest {
    private fun logged(debug: Boolean): String {
        val lines = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(safeLoggingInterceptor(debug, HttpLoggingInterceptor.Logger { lines.add(it) }))
            .addInterceptor(Interceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .header("Set-Cookie", "sid=SECRETCOOKIE")
                    .body("{\"token\":\"SECRETBODY\"}".toResponseBody("application/json".toMediaType())).build()
            }).build()
        val req = Request.Builder().url("https://example.test/x?lat=18.5&lng=73.8&token=SECRETQUERY")
            .header("Authorization", "Bearer SECRETTOKEN").header("Cookie", "c=SECRETCOOKIE")
            .post("{\"provider_token\":\"SECRETBODY\"}".toRequestBody("application/json".toMediaType())).build()
        client.newCall(req).execute().close()
        return lines.joinToString("\n")
    }

    @Test fun debugLogNeverContainsTokensHeadersOrBodies() {
        val out = logged(true)
        for (secret in listOf("SECRETTOKEN", "SECRETCOOKIE", "SECRETBODY", "Bearer", "SECRETQUERY", "18.5", "73.8")) assertFalse(secret, out.contains(secret))
        assertTrue(out.contains("POST https://example.test/x"))
    }

    @Test fun releaseLogsNothing() = assertEquals("", logged(false))
}
