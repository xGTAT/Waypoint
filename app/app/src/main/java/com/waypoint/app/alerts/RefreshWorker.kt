package com.waypoint.app.alerts

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.waypoint.app.data.repository.PlanRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RefreshEntryPoint { fun planRepository(): PlanRepository }

/**
 * Pulls the next events, asks the backend for live-traffic leave times, and (re)arms alarms.
 * WorkManager can run late, so this is only the refresher: the alarm itself is set with
 * AlarmManager and a failed refresh never silently keeps a stale time as "current"
 * (the notification states the age of its traffic data).
 */
class RefreshWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        private const val HORIZON_MS = 12 * 3_600_000L
        fun schedulePeriodic(c: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("refresh_periodic", ExistingPeriodicWorkPolicy.KEEP, req)
        }
        fun runNow(c: Context) {
            WorkManager.getInstance(c).enqueueUniqueWork(
                "refresh_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().build(),
            )
        }
    }

    override suspend fun doWork(): Result {
        val repo = EntryPointAccessors.fromApplication(ctx, RefreshEntryPoint::class.java).planRepository()
        val now = System.currentTimeMillis()
        AlertScheduler.resetOnce(ctx)
        // Re-arm from the local store first: alarms are lost on reboot and the network may be down.
        for (id in LeaveAlertStore.ids(ctx)) LeaveAlertStore.get(ctx, id)?.let {
            AlertScheduler.rearmEntry(ctx, it, now)
        }
        val events = try { repo.range(2) } catch (e: retrofit2.HttpException) {
            if (e.code() == 401) { AlertScheduler.cancelAll(ctx); return Result.success() }   // signed out
            return Result.retry()
        } catch (e: Exception) { return Result.retry() }
        val lastFix = reportLocation(repo)
        val home = try { repo.profile() } catch (e: Exception) { null }
        val departure = DepartureStore.get(ctx)
        val today = java.time.LocalDate.now().toString()
        val live = HashSet<String>()
        val skips = SkipStore.active(ctx, now)
        for (ev in events) {
            val start = OffsetDateTime.parse(ev.startTime).toInstant().toEpochMilli()
            if (start <= now || start > now + HORIZON_MS || ev.lat == null) continue
            if (ev.id in skips) continue   // not going to this one: left for the cleanup below to disarm
            val p = try { repo.plan(ev.id) } catch (e: Exception) { live.add(ev.id); continue }   // keep prior alert, it will say how old it is
            val originLat: Double?
            val originLng: Double?
            if (p.origin == "home") { originLat = home?.homeLat; originLng = home?.homeLng }
            else { originLat = lastFix?.first; originLng = lastFix?.second }
            // The user already said they left from this place today: no more alerts for it.
            if (departure != null && AlertPolicy.departureSuppresses(
                    departure.day, departure.kind, departure.lat, departure.lng,
                    today, p.origin, originLat, originLng,
                )
            ) continue
            live.add(ev.id)
            val leave = OffsetDateTime.parse(p.leaveAt).toInstant().toEpochMilli()
            val alt = p.alternative
            val a = StoredAlert(
                ev.id, p.title ?: "your event", leave, start,
                OffsetDateTime.parse(p.computedAt).toInstant().toEpochMilli(),
                p.bufferMinutes, p.usual.travelMinutes, p.usual.trafficDelayMinutes,
                if (alt != null) p.usual.travelMinutes - alt.travelMinutes else 0, alt?.label, p.origin, ev.lat, ev.lng,
                originLat, originLng,
            )
            if (!AlertPolicy.persisted { LeaveAlertStore.put(ctx, a) }) continue   // not durable: never arm an alarm the receiver could not validate; retry next run
            if (leave > now) {
                AlertScheduler.scheduleLeave(ctx, ev.id, leave)
                val recheck = leave - 10 * 60_000L
                if (recheck > now) AlertScheduler.scheduleRecheck(ctx, ev.id, recheck)
            } else if (!alreadyNotified(ev.id, start)) {
                markNotified(ev.id, start)
                Notifier.leaveNow(ctx, a)
            }
        }
        for (id in (LeaveAlertStore.ids(ctx) + AlertScheduler.registered(ctx)) - live) AlertScheduler.cancel(ctx, id)
        return Result.success()
    }

    private fun alreadyNotified(id: String, start: Long) =
        ctx.getSharedPreferences("leave_notified", Context.MODE_PRIVATE).getLong(id, 0L) == start

    private fun markNotified(id: String, start: Long) =
        ctx.getSharedPreferences("leave_notified", Context.MODE_PRIVATE).edit().putLong(id, start).apply()

    /** Reports the phone's freshest fix and returns it, so alerts can remember where they leave from. */
    @SuppressLint("MissingPermission")
    private suspend fun reportLocation(repo: PlanRepository): Pair<Double, Double>? {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time } ?: return null
        // The backend only trusts fresh fixes. Send the fix's age so it stamps when the phone got the fix, not when this request arrives.
        val age = FixAge.usableAgeSeconds(System.currentTimeMillis(), loc.time) ?: return null
        try { repo.postLocation(loc.latitude, loc.longitude, age) } catch (_: Exception) {}
        return loc.latitude to loc.longitude
    }
}
