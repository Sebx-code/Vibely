package com.sebxcode.vibely.server.repositories

import com.google.cloud.Timestamp
import com.sebxcode.vibely.server.config.FirebaseService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.models.Conversation
import com.sebxcode.vibely.server.models.Message

class ConversationRepository {

    private val db get() = FirebaseService.firestore
    private val conversationsCol get() = db.collection("conversations")
    private val messagesCol get() = db.collection("messages")

    // ---- Conversations ----

    suspend fun createConversation(conversation: Conversation): Conversation =
        withContext(Dispatchers.IO) {
            val docRef = conversationsCol.add(conversation.toMap()).get()
            conversation.copy(id = docRef.id)
        }

    suspend fun getConversation(conversationId: String): Conversation? =
        withContext(Dispatchers.IO) {
            val doc = conversationsCol.document(conversationId).get().get()
            if (!doc.exists()) null
            else Conversation.fromMap(doc.data!!, doc.id)
        }

    suspend fun getConversationByMatch(matchId: String): Conversation? =
        withContext(Dispatchers.IO) {
            conversationsCol.whereEqualTo("matchId", matchId)
                .limit(1)
                .get().get()
                .documents.firstOrNull()?.let { Conversation.fromMap(it.data!!, it.id) }
        }

    suspend fun updateLastMessage(conversationId: String, content: String) =
        withContext(Dispatchers.IO) {
            conversationsCol.document(conversationId).update(
                mapOf(
                    "lastMessage" to content,
                    "lastMessageAt" to Timestamp.now()
                )
            ).get()
        }

    // ---- Messages ----

    suspend fun addMessage(message: Message, clientMessageId: String?): Message = withContext(Dispatchers.IO) {
        val id = clientMessageId?.let { recordId(message.conversationId, message.senderId, it) }
            ?: messagesCol.document().id
        val ref = messagesCol.document(id)
        db.runTransaction { tx ->
            val conversation=tx.get(conversationsCol.document(message.conversationId)).get()
            check(conversation.exists()) {"Conversation unavailable"}
            val match=tx.get(db.collection("matches").document(conversation.getString("matchId")!!)).get()
            check(match.exists() && match.getString("status")=="ACTIVE") {"Match unavailable"}
            val members=listOfNotNull(match.getString("user1Id"),match.getString("user2Id"))
            check(message.senderId in members) {"Not your conversation"}
            members.forEach {uid ->
                val user=tx.get(db.collection("users").document(uid)).get()
                check(user.exists() && user.getBoolean("deleting")!=true) {"Account unavailable"}
            }
            val existing = tx.get(ref).get()
            if (existing.exists()) {
                val stored = Message.fromMap(existing.data!!, existing.id)
                require(stored.content == message.content && stored.messageType == message.messageType) { "Message ID already used" }
                stored
            } else {
                val sent = message.copy(id = id, sentAt = Timestamp.now())
                tx.set(ref, sent.toMap())
                tx.update(conversationsCol.document(message.conversationId), mapOf("lastMessage" to sent.content, "lastMessageAt" to sent.sentAt))
                sent
            }
        }.get()
    }

    suspend fun getMessage(id: String): Message? = withContext(Dispatchers.IO) {
        val doc = messagesCol.document(id).get().get()
        if (doc.exists()) Message.fromMap(doc.data!!, doc.id) else null
    }

    suspend fun getMessages(conversationId: String, limit: Int = 50): List<Message> =
        withContext(Dispatchers.IO) {
            messagesCol
                .whereEqualTo("conversationId", conversationId)
                .orderBy("sentAt", com.google.cloud.firestore.Query.Direction.DESCENDING)
                .limit(limit)
                .get().get()
                .documents.map { Message.fromMap(it.data!!, it.id) }
        }

    suspend fun markAsRead(messageId: String) = withContext(Dispatchers.IO) {
        messagesCol.document(messageId).update("readAt", Timestamp.now()).get()
    }
}
