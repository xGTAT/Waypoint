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
        val statusId = "$id:${inputData.getString("kind")}"
        val account = inputData.getString("account") ?: return Result.failure()
        if (account != FeedbackStatusStore.account(ctx)) return Result.failure()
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
            if (inputData.getString("kind") != "ask") Notifier.feedbackStatus(ctx,statusId,null)
            Result.success()
        } catch(e: retrofit2.HttpException) {
            Notifier.feedbackStatus(ctx,statusId,if (e.code() in listOf(401,403,404,422) || (e.code()==409 && (inputData.getString("kind") != "outcome" || runAttemptCount>=8))) "Trip feedback could not be saved. Open Waypoint to check your connection and account." else "Trip feedback is waiting to sync. Waypoint will retry.")
            if(e.code() == 409 && inputData.getString("kind") == "outcome" && runAttemptCount < 8) Result.retry()
            else if(e.code() in listOf(401,403,404,409,422)) Result.failure() else Result.retry()
        } catch(e: kotlinx.coroutines.CancellationException) { throw e
        } catch(e: Exception) { Notifier.feedbackStatus(ctx,statusId,"Trip feedback is waiting to sync. Waypoint will retry."); Result.retry() }
    }
    companion object {
        fun recordDeparture(c:Context,a:StoredAlert) {
            Notifier.feedbackStatus(c,"${a.eventId}:depart","Departure saved on this device. Waiting to sync.")
            val data=Data.Builder().putString("account",FeedbackStatusStore.account(c)).putString("event",a.eventId).putString("kind","depart").putString("at",Instant.now().toString()).putString("observation",a.observationId).build()
            val request=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(data).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-depart-${a.eventId}",ExistingWorkPolicy.KEEP,request)
            val ask=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(Data.Builder().putString("account",FeedbackStatusStore.account(c)).putString("event",a.eventId).putString("kind","ask").putString("title",a.title).build())
                .setInitialDelay((a.eventStartMs+5*60_000L-System.currentTimeMillis()).coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-ask-${a.eventId}",ExistingWorkPolicy.KEEP,ask)
        }
        fun recordOutcome(c:Context,id:String,value:String) {
            Notifier.feedbackStatus(c,"$id:outcome","Trip feedback saved on this device. Waiting to sync.")
            val request=OneTimeWorkRequestBuilder<TripFeedbackWorker>().setInputData(Data.Builder().putString("account",FeedbackStatusStore.account(c)).putString("event",id).putString("kind","outcome").putString("value",value).build())
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(c).enqueueUniqueWork("trip-outcome-$id",ExistingWorkPolicy.REPLACE,request)
        }
    }
}
