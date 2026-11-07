package com.waypoint.app.alerts

import android.content.Context
import androidx.work.*
import dagger.hilt.android.EntryPointAccessors
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Durable network work. A tap never waits for connectivity; retries preserve its original time. */
class TripFeedbackWorker(private val ctx: Context, params: WorkerParameters): CoroutineWorker(ctx,params) {
    override suspend fun doWork(): Result {
        val id=inputData.getString("event") ?: return Result.failure()
        val repo=EntryPointAccessors.fromApplication(ctx,RefreshEntryPoint::class.java).planRepository()
        return try {
            when(inputData.getString("kind")) {
                "depart" -> repo.tripStart(id,inputData.getString("at")!!,inputData.getString("observation"))
                "outcome" -> repo.tripOutcome(id,inputData.getString("value")!!)
                "ask" -> {
                    val prefs=ctx.getSharedPreferences("outcome_asked",Context.MODE_PRIVATE)
                    if (!prefs.getBoolean(id,false)) { Notifier.askOutcome(ctx,id,inputData.getString("title") ?: "your event"); prefs.edit().putBoolean(id,true).commit() }
                }
            }
            Result.success()
        } catch(e: retrofit2.HttpException) {
            if(e.code() == 409 && inputData.getString("kind") == "outcome" && runAttemptCount < 8) Result.retry()
            else if(e.code() in listOf(401,403,404,409,422)) Result.failure() else Result.retry()
        } catch(e: Exception) { Result.retry() }
    }
    companion object {
        fun recordDeparture(c:Context,a:StoredAlert) {
            val data=Data.Builder().putString("event",a.eventId).putString("kind","depart").putString("at",Instant.now().toString()).putString("observation",a.observationId).build()
            val request=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(data).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-depart-${a.eventId}",ExistingWorkPolicy.KEEP,request)
            val ask=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(Data.Builder().putString("event",a.eventId).putString("kind","ask").putString("title",a.title).build())
                .setInitialDelay((a.eventStartMs+5*60_000L-System.currentTimeMillis()).coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-ask-${a.eventId}",ExistingWorkPolicy.KEEP,ask)
        }
        fun recordOutcome(c:Context,id:String,value:String) {
            val request=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(Data.Builder().putString("event",id).putString("kind","outcome").putString("value",value).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-outcome-$id",ExistingWorkPolicy.REPLACE,request)
        }
    }
}
