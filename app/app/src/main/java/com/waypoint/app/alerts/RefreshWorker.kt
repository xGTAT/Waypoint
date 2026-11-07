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
interface RefreshEntryPoint { fun planRepository(): PlanRepository; fun authRepository(): com.waypoint.app.data.repository.AuthRepository }

/**
 * Pulls the next events, asks the backend for live-traffic leave times, and (re)arms alarms.
 * WorkManager can run late, so this is only the refresher: the alarm itself is set with
 * AlarmManager and a failed refresh never silently keeps a stale time as "current"
 * (the notification states the age of its traffic data).
 */
class RefreshWorker(private val ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        private const val HORIZON_MS = 12 * 3_600_000L
        private const val EXTRA_FORCE = "force_refresh"
        fun schedulePeriodic(c: Context) {
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(c).enqueueUniquePeriodicWork("refresh_periodic", ExistingPeriodicWorkPolicy.KEEP, req)
        }
        /** A user action, an alarm or a permission change happened: refresh now, ignoring the tier cadence. */
        fun runNow(c: Context) {
            val data = androidx.work.Data.Builder().putBoolean(EXTRA_FORCE, true).build()
            WorkManager.getInstance(c).enqueueUniqueWork(
                "refresh_now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().setInputData(data).build(),
            )
        }
    }

    override suspend fun doWork(): Result {
        val repo = EntryPointAccessors.fromApplication(ctx, RefreshEntryPoint::class.java).planRepository()
        val now = System.currentTimeMillis()
        val force = inputData.getBoolean(EXTRA_FORCE, false)
        AlertScheduler.resetOnce(ctx)
        // Re-arm from the local store first: alarms are lost on reboot and the network may be down.
        for (id in LeaveAlertStore.ids(ctx)) LeaveAlertStore.get(ctx, id)?.let {
            AlertScheduler.rearmEntry(ctx, it, now)
        }
        val events = try { repo.range(2) } catch (e: retrofit2.HttpException) {
            if (e.code() == 401) { AlertScheduler.cancelAll(ctx); return Result.success() }   // signed out
            return Result.retry()
        } catch (e: Exception) { return Result.retry() }
        val startFromLocation = OriginModeStore.get(ctx)
        // "Start from my location" off: no location read, no location upload, plans from home.
        val lastFix = if (startFromLocation) reportLocation(repo) else null
        val home = try { repo.profile() } catch (e: Exception) { null }
        val departure = DepartureStore.get(ctx)
        val today = java.time.LocalDate.now().toString()
        val live = HashSet<String>()
        val skips = SkipStore.active(ctx, now)
        for (ev in events) {
            val start = OffsetDateTime.parse(ev.startTime).toInstant().toEpochMilli()
            if (ev.isAllDay || start <= now || start > now + HORIZON_MS || ev.lat == null) continue
            if (ev.id in skips) continue   // not going to this one: left for the cleanup below to disarm
            // The user already said they left for this destination today: no alert, and no traffic
            // call either - the check runs before the plan fetch on purpose.
            if (departure != null && AlertPolicy.departureSuppressesDestination(
                    departure.day, departure.destLat, departure.destLng, today, ev.lat, ev.lng,
                )
            ) continue
            // Tiered cadence: far events only pay a traffic call on their tier's interval.
            // The stored alert stays and already says how old its traffic is.
            val minutesToStart = (start - now) / 60_000L
            if (!force && !TierPolicy.due(PlanFetchLog.last(ctx, ev.id), now, minutesToStart)) {
                live.add(ev.id); continue
            }
            val p = try { repo.plan(ev.id, origin = OriginPolicy.origin(startFromLocation)) } catch (e: Exception) { PlanFetchLog.mark(ctx, ev.id, System.currentTimeMillis()); live.add(ev.id); continue }   // keep prior alert, it will say how old it is
            PlanFetchLog.mark(ctx, ev.id, System.currentTimeMillis())
            val originLat: Double?
            val originLng: Double?
            if (p.origin == "home") { originLat = home?.homeLat; originLng = home?.homeLng }
            else { originLat = lastFix?.first; originLng = lastFix?.second }
            live.add(ev.id)
            val leave = OffsetDateTime.parse(p.leaveAt).toInstant().toEpochMilli()
            val alt = p.alternative
            val a = StoredAlert(
                ev.id, p.title ?: "your event", leave, start,
                OffsetDateTime.parse(p.computedAt).toInstant().toEpochMilli(),
                p.bufferMinutes, p.usual.travelMinutes, p.usual.trafficDelayMinutes,
                if (alt != null) p.usual.travelMinutes - alt.travelMinutes else 0, alt?.label, p.origin, ev.lat, ev.lng,
                originLat, originLng,
                observationId = p.observationId, travelMode = p.travelMode, travelHighMin = p.travelHighMinutes.takeIf { it > 0 } ?: p.usual.travelMinutes,
            )
            if (!AlertPolicy.persisted { LeaveAlertStore.put(ctx, a) }) continue   // not durable: never arm an alarm the receiver could not validate; retry next run
            if (leave > now) {
                AlertScheduler.scheduleLeave(ctx, ev.id, leave)
                val ready = leave - AlertPolicy.READY_LEAD_MS
                if (ready > now) AlertScheduler.scheduleReady(ctx, ev.id, ready)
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
        var loc = lm.getProviders(true).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        // No usable last-known fix: ask the provider for a fresh one, so plans for a new-location
        // event are computed from where the user is now, not from home or a stale fix.
        if (loc == null || FixAge.usableAgeSeconds(System.currentTimeMillis(), loc.time) == null) {
            loc = fetchCurrentFix(lm) ?: loc
        }
        val l = loc ?: return null
        // The backend only trusts fresh fixes. Send the fix's age so it stamps when the phone got the fix, not when this request arrives.
        val age = FixAge.usableAgeSeconds(System.currentTimeMillis(), l.time) ?: return null
        try { repo.postLocation(l.latitude, l.longitude, age) } catch (_: Exception) {}
        return l.latitude to l.longitude
    }

    /** One active location request, for when the last-known fix is missing or too old to use. */
    @SuppressLint("MissingPermission")
    private suspend fun fetchCurrentFix(lm: LocationManager): android.location.Location? {
        if (android.os.Build.VERSION.SDK_INT < 30) return null
        val providers = lm.getProviders(true)
        val fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val provider = when {
            fine && providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return null
        }
        return kotlinx.coroutines.withTimeoutOrNull(8_000L) {
            kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location?> { cont ->
                val signal = android.os.CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                    lm.getCurrentLocation(provider, signal, androidx.core.content.ContextCompat.getMainExecutor(ctx)) { l ->
                        if (cont.isActive) cont.resumeWith(kotlin.Result.success(l))
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resumeWith(kotlin.Result.success(null))
                }
            }
        }
    }
}
