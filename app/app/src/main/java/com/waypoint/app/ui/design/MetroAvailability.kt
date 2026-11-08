package com.waypoint.app.ui.design

import android.content.Context
import org.json.JSONObject
import java.time.OffsetDateTime
import java.time.ZoneId
import kotlin.math.*

/** Conservative local eligibility from the same supported station dataset as the backend.
 * Not a live train promise: backend still validates the complete scheduled journey. */
object MetroAvailability {
    private var stations: List<Pair<Double,Double>>? = null
    private fun stations(ctx: Context): List<Pair<Double,Double>> = stations ?: run {
        val obj=JSONObject(ctx.assets.open("pune_metro.json").bufferedReader().use { it.readText() }).getJSONObject("stations")
        obj.keys().asSequence().map { obj.getJSONObject(it).let { s -> s.getDouble("lat") to s.getDouble("lng") } }.toList().also { stations=it }
    }
    private fun near(ctx:Context,lat:Double?,lng:Double?):Set<Int> {
        if(lat==null || lng==null) return emptySet()
        return stations(ctx).mapIndexedNotNull { i,p -> if(distance(lat,lng,p.first,p.second)*1.4<=1500) i else null }.toSet()
    }
    fun home(ctx:Context,lat:Double?,lng:Double?)=runCatching { near(ctx,lat,lng).isNotEmpty() }.getOrDefault(false)
    fun event(ctx:Context,homeLat:Double?,homeLng:Double?,lat:Double?,lng:Double?,start:String):Boolean=runCatching {
        val a=near(ctx,homeLat,homeLng);val b=near(ctx,lat,lng)
        val t=OffsetDateTime.parse(start).atZoneSameInstant(ZoneId.of("Asia/Kolkata"))
        a.isNotEmpty() && b.isNotEmpty() && a.any { x -> b.any { it!=x } } && t.hour in 6..22
    }.getOrDefault(false)
    internal fun distance(a:Double,b:Double,c:Double,d:Double):Double {
        val x=Math.toRadians(c-a);val y=Math.toRadians(d-b)
        return 6371000*2*asin(sqrt(sin(x/2).pow(2)+cos(Math.toRadians(a))*cos(Math.toRadians(c))*sin(y/2).pow(2)).coerceIn(0.0,1.0))
    }
}
