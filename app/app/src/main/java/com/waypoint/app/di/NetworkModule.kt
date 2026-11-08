package com.waypoint.app.di

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.waypoint.app.BuildConfig
import com.waypoint.app.data.api.WaypointApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/**
 * OkHttp interceptor that automatically injects the Supabase JWT
 * into every outgoing request's Authorization header.
 *
 * Uses the SupabaseClient directly (not AuthRepository) to avoid
 * circular Hilt dependency issues.
 *
 * If no session exists (e.g. pre-login), the header is simply skipped.
 */
class AuthInterceptor(
    private val supabase: SupabaseClient,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        // Skip auth for endpoints that don't need it
        if (originalRequest.url.encodedPath == "/health") {
            return chain.proceed(originalRequest)
        }

        // Fetch the current access token (blocking is fine on OkHttp's thread pool)
        val accessToken = runBlocking {
            supabase.auth.currentAccessTokenOrNull()
        }

        // If we have a token, attach it; otherwise proceed without
        val request = if (accessToken != null) {
            originalRequest.newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()
        } else {
            originalRequest
        }

        return chain.proceed(request)
    }
}

/**
 * HTTP logging that never writes tokens. Debug logs only method, URL path (query string hidden: it can hold coordinates) and status (no headers, no bodies);
 * release logs nothing. Authorization, cookie and key headers are redacted as a second guard.
 */
fun safeLoggingInterceptor(
    debug: Boolean,
    logger: HttpLoggingInterceptor.Logger = HttpLoggingInterceptor.Logger.DEFAULT,
): HttpLoggingInterceptor = HttpLoggingInterceptor { line -> logger.log(line.replace(Regex("\\?\\S*"), "?[query hidden]")) }.apply {
    redactHeader("Authorization"); redactHeader("Cookie"); redactHeader("Set-Cookie"); redactHeader("apikey")
    level = if (debug) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // ── Supabase Client ──────────────────────────────────────
    @Provides
    @Singleton
    fun provideSupabaseClient(): SupabaseClient {
        return createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY,
        ) {
            install(Auth) {
                scheme = "com.waypoint.app"
                host = "login-callback"
            }
            install(Postgrest)
        }
    }

    // ── Moshi JSON Parser ────────────────────────────────────
    @Provides
    @Singleton
    fun provideMoshi(): Moshi {
        return Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    // ── OkHttp Client (with AuthInterceptor) ─────────────────
    @Provides
    @Singleton
    fun provideOkHttpClient(supabase: SupabaseClient, server: com.waypoint.app.data.ServerAddress): OkHttpClient {
        val loggingInterceptor = safeLoggingInterceptor(BuildConfig.DEBUG)

        return OkHttpClient.Builder()
            .addInterceptor(server.interceptor)
            .addInterceptor(AuthInterceptor(supabase))
            .addInterceptor(loggingInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    // ── Retrofit ─────────────────────────────────────────────
    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit {
        return Retrofit.Builder()
            .baseUrl(BuildConfig.BACKEND_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    // ── API Interface ────────────────────────────────────────
    @Provides
    @Singleton
    fun provideWaypointApi(retrofit: Retrofit): WaypointApi {
        return retrofit.create(WaypointApi::class.java)
    }
}
