package com.example.pinpoint.sync

import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.pinpoint.data.local.ReportQueue
import com.example.pinpoint.data.remote.BackendException
import com.example.pinpoint.data.remote.SupabaseBackend
import com.example.pinpoint.data.repository.PinPointRepository

class ReportSyncWorker(context: Context,parameters: WorkerParameters) : CoroutineWorker(context,parameters) {
    // WorkManager uses a foreground service for expedited requests on Android 11 and earlier.
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val channel="pinpoint-report-uploads"
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) {
            applicationContext.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel,"Report uploads",NotificationManager.IMPORTANCE_LOW))
        }
        val notification=NotificationCompat.Builder(applicationContext,channel)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Sending saved reports")
            .setContentText("Your report is being sent when a connection is available.")
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        return ForegroundInfo(0x10000000 or (id.hashCode() and 0x0fffffff),notification)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val workerStartedAt=System.currentTimeMillis()
        val backend=SupabaseBackend.create(applicationContext) ?: return@withContext Result.success()
        val owner=inputData.getString("owner") ?: return@withContext Result.failure()
        if (backend.auth.currentUser?.id!=owner) return@withContext Result.success()
        val queue=ReportQueue.get(applicationContext)
        for(listed in queue.items(owner,backend.url).filter { it.state in listOf("Queued","Sending") }) {
            if(backend.auth.currentUser?.id!=owner) return@withContext Result.success()
            val submitStartedAt=System.currentTimeMillis()
            val prior=recentTimings[listed.id]
            val attemptNumber=(prior?.attempts ?: 0)+1
            try {
                // The list above is a snapshot: re-claim the row and use its CURRENT content (it may have been deleted or edited).
                val item=queue.claimForSend(owner,backend.url,listed.id) ?: continue
                val photo=item.photoFile?.let { path ->
                    val file=File(path)
                    check(file.isFile) { "Saved photo is missing. This report needs attention." }
                    file.readBytes()
                }
                PinPointRepository(backend).submit(item.id,item.draft,photo,owner)
                val syncedAt=System.currentTimeMillis()
                recordTiming(item.id,SyncTiming(
                    firstWorkerStartMs=prior?.firstWorkerStartMs ?: workerStartedAt,
                    lastSubmitStartMs=submitStartedAt,
                    syncedMs=syncedAt,
                    attempts=attemptNumber,
                    lastErrorKind=prior?.lastErrorKind
                ))
                queue.setState(item.id,"Synced")
                item.photoFile?.let { File(it).delete() }
                if(item.originalFile!=null) queue.scheduleOriginals(owner)
            } catch(error: Exception) {
                recordTiming(listed.id,SyncTiming(
                    firstWorkerStartMs=prior?.firstWorkerStartMs ?: workerStartedAt,
                    lastSubmitStartMs=submitStartedAt,
                    syncedMs=null,
                    attempts=attemptNumber,
                    lastErrorKind=error.javaClass.simpleName
                ))
                if(error is CancellationException) { queue.setState(listed.id,"Queued"); throw error }
                if(backend.auth.currentUser?.id!=owner) { queue.setState(listed.id,"Queued");return@withContext Result.success() }
                val retryable=error is java.io.IOException && (error !is BackendException || error.status>=500 || error.status in listOf(408,429))
                queue.setState(listed.id,if(retryable) "Queued" else "Failed","${error.javaClass.simpleName}: ${error.message}")
                if(retryable) return@withContext Result.retry()
            }
        }
        queue.scheduleOriginals(owner)
        Result.success()
    }

    /** In-process non-sensitive timing markers for diagnosing submission latency. */
    data class SyncTiming(
        val firstWorkerStartMs: Long,
        val lastSubmitStartMs: Long,
        val syncedMs: Long?,
        val attempts: Int,
        val lastErrorKind: String?
    )

    companion object {
        val recentTimings: ConcurrentHashMap<String,SyncTiming> = ConcurrentHashMap()
        private fun recordTiming(reportId: String,timing: SyncTiming) {
            if(recentTimings.size>=64 && !recentTimings.containsKey(reportId)) {
                recentTimings.entries.minByOrNull { it.value.firstWorkerStartMs }?.key?.let { recentTimings.remove(it) }
            }
            recentTimings[reportId]=timing
        }
    }
}
