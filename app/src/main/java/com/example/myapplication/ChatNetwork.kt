package com.example.myapplication

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object ChatNetwork {


    fun send(
        messageId: String,
        from: String,
        to: String,
        text: String
    ) {

        val client = OkHttpClient.Builder()
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        val json = JSONObject().apply {
            put("messageId", messageId)
            put("from", from)
            put("to", to)
            put("original", text)
        }

        val body =
            json.toString()
                .toRequestBody("application/json".toMediaType())

        val req =
            Request.Builder()
                .url("${NetworkConfig.BASE_URL}/chat/send")
                .post(body)
                .build()

        val response = try {
            client.newCall(req).execute()
        } catch (e: Exception) {
            throw Exception("Network failed")
        }
        val bodyStr = response.body?.string() ?: "{}"
        val responseJson = JSONObject(bodyStr)

        val delivered = responseJson.optBoolean("delivered", false)

        if (!response.isSuccessful) {
            throw Exception("Send failed")
        }

// 🔥 IMPORTANT FIX
        if (!delivered) {
            throw Exception("Not delivered → retry")
        }
    }
}