package com.waypoint.app.data

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.waypoint.app.data.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import javax.inject.Inject
import javax.inject.Singleton

/** Account-scoped display snapshots, not routing data. Refresh still uses the server.
 * Private app storage, excluded from backup. Never read across accounts or after sign-out. */
@Singleton
class SavedReadCache internal constructor(ctx: Context, private val account: () -> String?) {
    @Inject constructor(@ApplicationContext ctx: Context, supabase: SupabaseClient): this(ctx, { supabase.auth.currentUserOrNull()?.id })
    private var generation=0
    fun scope(): String? = account()?.let { "$it:$generation" }
    private val prefs=ctx.getSharedPreferences("saved_read_cache",Context.MODE_PRIVATE)
    private val moshi=Moshi.Builder().build()
    private fun key(name:String):String?=account()?.let { "$it:$name" }
    fun <T> read(name:String, type:java.lang.reflect.Type):T? = key(name)?.let { k ->
        runCatching { prefs.getString(k,null)?.let { moshi.adapter<T>(type).fromJson(it) } }.getOrNull()
    }
    fun <T> write(name:String, type:java.lang.reflect.Type, value:T, scope:String? = scope()) { if(scope==null || scope!=scope()) return; key(name)?.let { k ->
        prefs.edit().putString(k,moshi.adapter<T>(type).toJson(value)).apply()
    } }
    fun remove(name:String) { key(name)?.let { prefs.edit().remove(it).apply() } }
    fun clear() { generation++; prefs.edit().clear().commit() }
    companion object {
        val EVENTS=Types.newParameterizedType(List::class.java,CalendarEventDto::class.java)
        val PLACES=Types.newParameterizedType(List::class.java,PlaceDto::class.java)
    }
}
