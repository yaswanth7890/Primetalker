package com.example.myapplication

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.myapplication.db.DbProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import okhttp3.Request

class PendingMessageWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    private val client = okhttp3.OkHttpClient()

    override suspend fun doWork(): Result {
        Log.d("Retry", "Worker started")

        val db = DbProvider.db

        val pending = db.chatDao().getPendingMessages()
        Log.d("Retry", "Pending count = ${pending.size}")
        var hasFailure = false

        pending.forEach {
            Log.d("Retry", "Retrying ${it.messageId}")
            try {

                try {

                    ChatNetwork.send(
                        it.messageId,
                        it.fromIdentity,
                        it.peerIdentity,
                        it.originalText
                    )

                    // ✅ ONLY HERE mark SENT
                    db.chatDao().advanceStatus(
                        it.messageId,
                        "SENT"
                    )

                    android.util.Log.d(
                        "Retry",
                        "Message sent: ${it.messageId}"
                    )

                } catch (e: Exception) {

                    hasFailure = true
                    android.util.Log.e("Retry", "Failed: ${e.message}")
                }



            } catch (e: Exception) {

                hasFailure = true

                android.util.Log.e("Retry", "Failed: ${e.message}")
            }
        }


        val unsyncedDelivered =
            db.chatDao().getUnsyncedDelivered()

        unsyncedDelivered.forEach {

            try {

                val json = JSONObject().apply {

                    put("messageId", it.messageId)

                }

                val body =
                    json.toString()
                        .toRequestBody(
                            "application/json".toMediaType()
                        )

                val req =
                    Request.Builder()
                        .url("${NetworkConfig.BASE_URL}/chat/delivered")
                        .post(body)
                        .build()

                client.newCall(req).execute().use { response ->

                    if (response.isSuccessful) {

                        db.chatDao().advanceStatus(
                            it.messageId,
                            "DELIVERED"
                        )

                        db.chatDao().markDeliveredSynced(
                            it.messageId
                        )

                    } else {

                        hasFailure = true

                    }

                }

            }catch(e:Exception){

                hasFailure=true

            }

        }

        // 🔥 RETRY UNSYNCED READS
        val prefs = applicationContext.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        val me = prefs.getString("identity", "") ?: ""

        val unsyncedReads =
            db.chatDao().getUnsyncedReads(me)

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


                client.newCall(req).execute().use { response ->

                    if (response.isSuccessful) {

                        db.chatDao().markReadSynced(it.messageId)

                    } else {

                        throw Exception("Read sync failed")

                    }

                }

            } catch (e: Exception) {
                hasFailure = true
            }
        }

        return if (hasFailure) Result.retry() else Result.success()
    }
}