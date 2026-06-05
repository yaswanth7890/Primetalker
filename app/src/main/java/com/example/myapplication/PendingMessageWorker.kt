package com.example.myapplication

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.myapplication.db.DbProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

class PendingMessageWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {

        val db = DbProvider.db

        val pending = db.chatDao().getPendingMessages()

        var hasFailure = false

        pending.forEach {

            try {

                try {

                    ChatNetwork.send(
                        it.messageId,
                        it.fromIdentity,
                        it.peerIdentity,
                        it.originalText
                    )

                    // ✅ ONLY HERE mark SENT
                    db.chatDao().markMessageSent(it.messageId)

                    android.util.Log.d("Retry", "Message sent: ${it.messageId}")

                } catch (e: Exception) {

                    hasFailure = true
                    android.util.Log.e("Retry", "Failed: ${e.message}")
                }



            } catch (e: Exception) {

                hasFailure = true

                android.util.Log.e("Retry", "Failed: ${e.message}")
            }
        }

        // 🔥 RETRY UNSYNCED READS
        val unsyncedReads = db.chatDao().getUnsyncedReads()

        unsyncedReads.forEach {

            try {

                val json = org.json.JSONObject().apply {
                    put("messageId", it.messageId)

                }

                val body = json.toString()
                    .toRequestBody("application/json".toMediaType())

                val req = okhttp3.Request.Builder()
                    .url("${NetworkConfig.BASE_URL}/chat/read")
                    .post(body)
                    .build()

                val client = okhttp3.OkHttpClient()
                val response = client.newCall(req).execute()

                if (response.isSuccessful) {
                    db.chatDao().markReadSynced(it.messageId)
                } else {
                    throw Exception("Read sync failed")
                }

            } catch (e: Exception) {
                hasFailure = true
            }
        }

        return if (hasFailure) Result.retry() else Result.success()
    }
}