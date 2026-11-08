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
    @android.annotation.SuppressLint("MissingPermission")
    fun origin(ctx:Context,homeLat:Double?,homeLng:Double?):Pair<Double?,Double?> {
        if(!com.waypoint.app.alerts.OriginModeStore.get(ctx)) return homeLat to homeLng
        return runCatching {
            val lm=ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            val fix=lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.elapsedRealtimeNanos }
            if(fix!=null && (android.os.SystemClock.elapsedRealtimeNanos()-fix.elapsedRealtimeNanos) in 0..60_000_000_000L) fix.latitude to fix.longitude else null to null
        }.getOrDefault(null to null)
    }
    fun home(ctx:Context,lat:Double?,lng:Double?)=runCatching { near(ctx,lat,lng).isNotEmpty() }.getOrDefault(false)
    fun event(ctx:Context,homeLat:Double?,homeLng:Double?,lat:Double?,lng:Double?,start:String):Boolean=runCatching {
        val origin=near(ctx,homeLat,homeLng);val destination=near(ctx,lat,lng)
        if(origin.isEmpty() || destination.isEmpty()) return@runCatching false
        val data=JSONObject(ctx.assets.open("pune_metro.json").bufferedReader().use { it.readText() })
        val keys=data.getJSONObject("stations").keys().asSequence().toList()
        val points=stations(ctx)
        val graph=Array(keys.size) { mutableListOf<Triple<Int,Double,String>>() }
        val lines=data.getJSONArray("lines")
        for(i in 0 until lines.length()) {
            val line=lines.getJSONObject(i);val ids=line.getJSONArray("stations")
            val indices=(0 until ids.length()).map { keys.indexOf(ids.getString(it)) }
            val pairs=indices.zipWithNext();val total=pairs.sumOf { (a,b)->distance(points[a].first,points[a].second,points[b].first,points[b].second) }
            for((a,b) in pairs) {
                val minutes=line.getDouble("end_to_end_min")*distance(points[a].first,points[a].second,points[b].first,points[b].second)/total
                graph[a].add(Triple(b,minutes,line.getString("id")));graph[b].add(Triple(a,minutes,line.getString("id")))
            }
        }
        val time=OffsetDateTime.parse(start).atZoneSameInstant(ZoneId.of("Asia/Kolkata"))
        val service=data.getJSONObject("service");val windows=service.getJSONArray("peak_windows")
        val peak=(0 until windows.length()).any { time.hour>=windows.getJSONArray(it).getInt(0) && time.hour<windows.getJSONArray(it).getInt(1) }
        val wait=service.getDouble(if(peak) "peak_headway_min" else "offpeak_headway_min")
        data class Node(val minutes:Double,val station:Int,val line:String)
        for(a in origin) for(b in destination) {
            if(a==b) continue
            val queue=java.util.PriorityQueue<Node>(compareBy { it.minutes });queue.add(Node(0.0,a,""));val seen=mutableSetOf<Pair<Int,String>>()
            while(queue.isNotEmpty()) {
                val n=queue.remove();if(!seen.add(n.station to n.line)) continue
                if(n.station==b) {
                    val walk=distance(homeLat!!,homeLng!!,points[a].first,points[a].second)*1.4/75
                    val board=time.hour*60+time.minute+walk+5
                    if(board>=service.getInt("start_hour")*60 && board+wait+n.minutes<=service.getInt("end_hour")*60) return@runCatching true
                    break
                }
                for((next,minutes,line) in graph[n.station]) queue.add(Node(n.minutes+minutes+if(n.line.isNotEmpty()&&n.line!=line) wait+5 else 0.0,next,line))
            }
        }
        false
    }.getOrDefault(false)
    internal fun distance(a:Double,b:Double,c:Double,d:Double):Double {
        val x=Math.toRadians(c-a);val y=Math.toRadians(d-b)
        return 6371000*2*asin(sqrt(sin(x/2).pow(2)+cos(Math.toRadians(a))*cos(Math.toRadians(c))*sin(y/2).pow(2)).coerceIn(0.0,1.0))
    }
}
