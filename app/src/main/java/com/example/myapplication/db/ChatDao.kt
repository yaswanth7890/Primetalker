package com.example.myapplication.db

import androidx.room.*

@Dao
interface ChatDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(chat: ChatEntity)

    // Load messages for ONE chat (like WhatsApp conversation)
    @Query("""
        SELECT * FROM chats
        WHERE myIdentity = :me
          AND peerIdentity = :peer
        ORDER BY timestamp ASC
    """)
    suspend fun getConversation(me: String, peer: String): List<ChatEntity>

    // Load chat list (WhatsApp home screen)
    @Query("""
SELECT 
    peerIdentity,
   COUNT(CASE 
    WHEN isRead = false 
    AND fromIdentity != :me 
    THEN 1 
END) AS unreadCount,
    MAX(timestamp) AS lastTime,
    (
        SELECT originalText FROM chats c2
        WHERE c2.peerIdentity = chats.peerIdentity
          AND c2.myIdentity = :me
        ORDER BY timestamp DESC
        LIMIT 1
    ) AS lastMessage
FROM chats
WHERE myIdentity = :me
GROUP BY peerIdentity
ORDER BY lastTime DESC
""")
    suspend fun getChatList(me: String): List<ChatListItem>




    @Query("DELETE FROM chats WHERE messageId = :messageId")
    suspend fun deleteMessage(messageId: String)


    @Query("""
DELETE FROM chats
WHERE (myIdentity = :me AND peerIdentity = :peer)
   OR (myIdentity = :peer AND peerIdentity = :me)
""")
    suspend fun deleteChat(me: String, peer: String)



    @Query("""
UPDATE chats 
SET isRead = true 
WHERE myIdentity = :me 
AND peerIdentity = :peer
AND fromIdentity != :me
""")
    suspend fun markChatRead(me: String, peer: String)

    @Query("""SELECT * FROM chats WHERE status='PENDING' OR status='FAILED' ORDER BY timestamp ASC""")
    suspend fun getPendingMessages(): List<ChatEntity>
    @Query("""
UPDATE chats
SET status='SENT'
WHERE messageId=:messageId
AND status IN ('PENDING','FAILED')
""")
    suspend fun markMessageSent(messageId: String)



    @Query("""
SELECT *
FROM chats
WHERE status='DELIVERED'
AND deliveredSynced=0
""")
    suspend fun getUnsyncedDelivered(): List<ChatEntity>

    @Query("""
UPDATE chats
SET deliveredSynced=1
WHERE messageId=:messageId
""")
    suspend fun markDeliveredSynced(messageId:String)
    @Query("""
UPDATE chats
SET status='DELIVERED'
WHERE messageId=:messageId
AND status='SENT'
""")
    suspend fun markDelivered(messageId:String)


    @Query("""
UPDATE chats
SET deliveredSynced=0
WHERE messageId=:messageId
""")
    suspend fun markDeliveredUnsynced(messageId:String)

    @Query("""
UPDATE chats
SET status='READ'
WHERE messageId=:messageId
AND status!='READ'
""")
    suspend fun markRead(messageId:String)

    @Query("SELECT * FROM chats WHERE messageId = :id LIMIT 1")
    suspend fun getMessageById(id: String): ChatEntity?


    @Query("UPDATE chats SET originalText = :text WHERE messageId = :id")
    suspend fun updateMessageText(id: String, text: String)


    @Query("UPDATE chats SET readSynced = 1 WHERE messageId = :messageId")
    suspend fun markReadSynced(messageId: String)

    @Query("""
UPDATE chats
SET readSynced=0
WHERE messageId=:messageId
""")
    suspend fun markReadUnsynced(messageId:String)

    @Query("""
SELECT *
FROM chats
WHERE isRead = 1
AND readSynced = 0
AND fromIdentity != :me
""")
    suspend fun getUnsyncedReads(me: String): List<ChatEntity>



    @Query("""
UPDATE chats
SET status=:status
WHERE messageId=:messageId
AND (
    (status='PENDING' AND :status IN ('SENT','DELIVERED','READ'))
 OR (status='SENT' AND :status IN ('DELIVERED','READ'))
 OR (status='DELIVERED' AND :status='READ')
)
""")
    suspend fun advanceStatus(
        messageId:String,
        status:String
    )


    @Query("""
SELECT status
FROM chats
WHERE messageId=:messageId
LIMIT 1
""")
    suspend fun getStatus(messageId:String): String?


}
