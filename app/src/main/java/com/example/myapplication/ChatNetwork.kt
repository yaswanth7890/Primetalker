package com.example.myapplication

import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

object ChatNetwork {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    fun send(
        messageId: String,
        from: String,
        to: String,
        text: String
    ) {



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

        try {

            client.newCall(req).execute().use { response ->

                val bodyStr = response.body?.string() ?: "{}"

                JSONObject(bodyStr)

                if (!response.isSuccessful) {
                    throw Exception("Send failed")
                }

            }

        } catch (e: Exception) {

            throw Exception("Network failed")

        }


    }
}