package com.example.pinpoint.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.pinpoint.data.local.ReportQueue
import com.example.pinpoint.data.remote.BackendException
import com.example.pinpoint.data.remote.SupabaseBackend

class OriginalUploadWorker(context: Context,parameters: WorkerParameters): CoroutineWorker(context,parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val backend=SupabaseBackend.create(applicationContext) ?: return@withContext Result.success()
        val owner=inputData.getString("owner") ?: return@withContext Result.failure()
        if(backend.auth.currentUser?.id!=owner) return@withContext Result.success()
        val queue=ReportQueue.get(applicationContext)
        for(item in queue.items(owner,backend.url).filter { it.state=="Synced" && it.originalFile!=null && it.originalState !in listOf("Uploaded","Failed") }) {
            try {
                queue.setOriginalState(item.id,"Uploading on Wi-Fi")
                WifiOriginals.create(applicationContext,backend).upload(item) { url -> queue.saveUploadSession(item.id,url) }
                backend.json("rest/v1/rpc/attach_original","POST",mapOf("p_report_id" to item.id),expectedUserId=owner)
                queue.setOriginalState(item.id,"Uploaded")
                queue.saveUploadSession(item.id,null)
                File(requireNotNull(item.originalFile)).delete()
            } catch(error: Exception) {
                val retryable=error is CancellationException || error is java.io.IOException &&
                    (error !is BackendException || error.status>=500 || error.status in listOf(408,409,429))
                queue.setOriginalState(item.id,if(retryable) "Waiting for Wi-Fi" else "Failed")
                if(error is CancellationException) throw error
                if(backend.auth.currentUser?.id!=owner) return@withContext Result.success()
                if(retryable) return@withContext Result.retry()
            }
        }
        Result.success()
    }
}
