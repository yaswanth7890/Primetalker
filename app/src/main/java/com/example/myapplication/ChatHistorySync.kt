package com.example.myapplication

import android.content.Context
import com.example.myapplication.db.DbProvider
import com.example.myapplication.db.ChatEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ChatHistorySync {
    private val client = OkHttpClient()
    private const val URL =
        "${NetworkConfig.BASE_URL}/chat/history"

    suspend fun sync(context: Context, identity: String) {

        withContext(Dispatchers.IO) {


            try {

                val req = Request.Builder()
                    .url("$URL?identity=$identity")
                    .build()

                client.newCall(req).execute().use { res ->

                    if (!res.isSuccessful) return@use

                    val body = res.body?.string() ?: return@use

                    val json = JSONObject(body)
                    val arr = json.getJSONArray("messages")

                    val dao = DbProvider.db.chatDao()

                    for (i in 0 until arr.length()) {

                        val m = arr.getJSONObject(i)

                        val messageId = m.getString("id")
                        val from = m.getString("from_identity")
                        val to = m.getString("to_identity")

                        val text = m.getString("original_text")

                        val peer =
                            if (from == identity) to else from

                        val exists = dao.getMessageById(messageId)

                        if (exists == null) {

                            if (text.isBlank()) continue

                            dao.insert(
                                ChatEntity(
                                    messageId = messageId,
                                    myIdentity = identity,
                                    peerIdentity = peer,
                                    fromIdentity = from,
                                    originalText = text,
                                    timestamp = if (m.has("timestamp")) m.getLong("timestamp") else System.currentTimeMillis(),
                                    isRead = (from != identity),
                                    status = if (from == identity) "SENT" else "DELIVERED",
                                    readSynced = true
                                )
                            )

                        } else {

                            if (text.isNotBlank()) {
                                dao.updateMessageText(messageId, text)
                            }

                        }

                    }
                }
                } catch (e: Exception) {

                // 🔥 VERY IMPORTANT
                // Never crash the app if history sync fails

                android.util.Log.e(
                    "ChatHistorySync",
                    "History sync failed: ${e.message}"
                )
            }

        }

    }
    private fun looksEncrypted(text: String): Boolean {
        return try {
            val decoded = android.util.Base64.decode(text, android.util.Base64.NO_WRAP)
            decoded.size > 20
        } catch (e: Exception) {
            false
        }
    }
}