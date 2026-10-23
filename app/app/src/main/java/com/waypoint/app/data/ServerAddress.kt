package com.waypoint.app.data

import android.content.Context
import com.waypoint.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Where the Waypoint backend runs. Changeable in the app, because a home PC's LAN address changes. */
@Singleton
class ServerAddress @Inject constructor(@ApplicationContext ctx: Context) {
    private val prefs = ctx.getSharedPreferences("server", Context.MODE_PRIVATE)

    fun current(): String = prefs.getString("url", null) ?: BuildConfig.BACKEND_BASE_URL

    /** Returns an error message, or null when saved. */
    fun set(raw: String): String? {
        var s = raw.trim().trimEnd('/')
        if (s.isEmpty()) return "Enter the address, for example http://192.168.1.20:8000"
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
        val u = s.toHttpUrlOrNull() ?: return "That is not a valid address."
        if (u.encodedPath != "/") return "Use only the host and port, like http://192.168.1.20:8000"
        prefs.edit().putString("url", s).apply()
        return null
    }

    fun reset() = prefs.edit().remove("url").apply()

    val interceptor = Interceptor { chain ->
        val target: HttpUrl? = current().toHttpUrlOrNull()
        val req = chain.request()
        if (target == null) chain.proceed(req)
        else chain.proceed(req.newBuilder().url(
            req.url.newBuilder().scheme(target.scheme).host(target.host).port(target.port).build(),
        ).build())
    }
}
